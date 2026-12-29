package com.onemail.app.auth

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.onemail.app.BuildConfig
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.security.OAuthCredentials
import com.onemail.app.data.security.SecureCredentialStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import net.openid.appauth.TokenRequest
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OAuthProfileResult(
    val provider: EmailProviderType,
    val email: String,
    val displayName: String,
    val avatarUrl: String,
    val credentials: OAuthCredentials
)

@Singleton
class OAuthManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json,
    private val credentialStore: SecureCredentialStore
) {
    private val authService by lazy { AuthorizationService(context) }

    fun isProviderConfigured(provider: EmailProviderType): Boolean = when (provider) {
        EmailProviderType.GMAIL -> BuildConfig.GOOGLE_CLIENT_ID.isNotBlank()
        EmailProviderType.OUTLOOK -> BuildConfig.MICROSOFT_CLIENT_ID.isNotBlank()
        else -> true
    }

    fun buildAuthorizationIntent(provider: EmailProviderType): Intent {
        val redirectUri = Uri.parse(BuildConfig.OAUTH_REDIRECT_URI)
        return when (provider) {
            EmailProviderType.GMAIL -> {
                require(BuildConfig.GOOGLE_CLIENT_ID.isNotBlank()) {
                    "Google OAuth Client ID is not configured in local.properties (GOOGLE_CLIENT_ID)."
                }
                val config = AuthorizationServiceConfiguration(
                    Uri.parse("https://accounts.google.com/o/oauth2/v2/auth"),
                    Uri.parse("https://oauth2.googleapis.com/token")
                )
                val request = AuthorizationRequest.Builder(
                    config,
                    BuildConfig.GOOGLE_CLIENT_ID,
                    ResponseTypeValues.CODE,
                    redirectUri
                )
                    .setScopes(
                        "https://www.googleapis.com/auth/gmail.modify",
                        "https://www.googleapis.com/auth/gmail.compose",
                        "email",
                        "profile"
                    )
                    .setAdditionalParameters(
                        mapOf(
                            "access_type" to "offline",
                            "prompt" to "consent"
                        )
                    )
                    .build()
                authService.getAuthorizationRequestIntent(request)
            }

            EmailProviderType.OUTLOOK -> {
                require(BuildConfig.MICROSOFT_CLIENT_ID.isNotBlank()) {
                    "Microsoft Entra ID Client ID is not configured in local.properties (MICROSOFT_CLIENT_ID)."
                }
                val tenant = BuildConfig.MICROSOFT_TENANT_ID.ifBlank { "common" }
                val config = AuthorizationServiceConfiguration(
                    Uri.parse("https://login.microsoftonline.com/$tenant/oauth2/v2.0/authorize"),
                    Uri.parse("https://login.microsoftonline.com/$tenant/oauth2/v2.0/token")
                )
                val request = AuthorizationRequest.Builder(
                    config,
                    BuildConfig.MICROSOFT_CLIENT_ID,
                    ResponseTypeValues.CODE,
                    redirectUri
                )
                    .setScopes(
                        "offline_access",
                        "Mail.ReadWrite",
                        "Mail.Send",
                        "User.Read"
                    )
                    .setPrompt("select_account")
                    .build()
                authService.getAuthorizationRequestIntent(request)
            }

            else -> throw IllegalArgumentException("Provider $provider does not use OAuth 2.0")
        }
    }

    suspend fun completeOAuthFlow(
        provider: EmailProviderType,
        resultIntent: Intent
    ): OAuthProfileResult {
        val response = AuthorizationResponse.fromIntent(resultIntent)
        val exception = AuthorizationException.fromIntent(resultIntent)
        if (exception != null) {
            throw IllegalStateException(exception.errorDescription ?: exception.message ?: "OAuth cancelled")
        }
        if (response == null) {
            throw IllegalStateException("Missing OAuth authorization response")
        }

        val tokenReq = response.createTokenExchangeRequest()
        val tokenResponse = performTokenRequest(tokenReq)

        val accessToken = tokenResponse.accessToken
            ?: throw IllegalStateException("OAuth provider did not return an access token")
        val refreshToken = tokenResponse.refreshToken.orEmpty()
        val expiresAtMs = tokenResponse.accessTokenExpirationTime ?: (System.currentTimeMillis() + 3600_000L)
        val idToken = tokenResponse.idToken.orEmpty()

        val credentials = OAuthCredentials(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtMs = expiresAtMs,
            idToken = idToken
        )

        return when (provider) {
            EmailProviderType.GMAIL -> fetchGoogleProfile(credentials)
            EmailProviderType.OUTLOOK -> fetchMicrosoftProfile(credentials)
            else -> throw IllegalArgumentException("Unsupported OAuth provider $provider")
        }
    }

    suspend fun getValidAccessToken(accountId: String, provider: EmailProviderType): String {
        val current = credentialStore.getOAuthCredentials(accountId)
            ?: throw IllegalStateException("No stored OAuth credentials for account")

        if (current.accessToken.isNotBlank() && System.currentTimeMillis() < current.expiresAtMs - 60_000L) {
            return current.accessToken
        }

        if (current.refreshToken.isBlank()) {
            throw IllegalStateException("Session expired and no refresh token is available. Please reconnect account.")
        }

        val refreshed = refreshAccessToken(provider, current.refreshToken)
        credentialStore.saveOAuthCredentials(accountId, refreshed)
        return refreshed.accessToken
    }

    private suspend fun refreshAccessToken(
        provider: EmailProviderType,
        refreshToken: String
    ): OAuthCredentials = withContext(Dispatchers.IO) {
        val (tokenUrl, clientId, scopes) = when (provider) {
            EmailProviderType.GMAIL -> Triple(
                "https://oauth2.googleapis.com/token",
                BuildConfig.GOOGLE_CLIENT_ID,
                "https://www.googleapis.com/auth/gmail.modify https://www.googleapis.com/auth/gmail.compose email profile"
            )
            EmailProviderType.OUTLOOK -> Triple(
                "https://login.microsoftonline.com/${BuildConfig.MICROSOFT_TENANT_ID.ifBlank { "common" }}/oauth2/v2.0/token",
                BuildConfig.MICROSOFT_CLIENT_ID,
                "offline_access Mail.ReadWrite Mail.Send User.Read"
            )
            else -> throw IllegalArgumentException("Unsupported refresh provider $provider")
        }

        val form = FormBody.Builder()
            .add("client_id", clientId)
            .add("grant_type", "refresh_token")
            .add("refresh_token", refreshToken)
            .apply {
                if (provider == EmailProviderType.OUTLOOK) {
                    add("scope", scopes)
                }
            }
            .build()

        val request = Request.Builder().url(tokenUrl).post(form).build()
        httpClient.newCall(request).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Token refresh failed (${resp.code})")
            }
            val obj = json.parseToJsonElement(body).jsonObject
            val newAccess = obj["access_token"]?.jsonPrimitive?.content
                ?: throw IllegalStateException("Refresh response missing access_token")
            val newRefresh = obj["refresh_token"]?.jsonPrimitive?.content ?: refreshToken
            val expiresInSec = obj["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600L

            OAuthCredentials(
                accessToken = newAccess,
                refreshToken = newRefresh,
                expiresAtMs = System.currentTimeMillis() + expiresInSec * 1000L
            )
        }
    }

    private suspend fun performTokenRequest(request: TokenRequest) =
        suspendCancellableCoroutine { continuation ->
            authService.performTokenRequest(request) { response, ex ->
                if (!continuation.isActive) return@performTokenRequest
                when {
                    ex != null -> continuation.resumeWithException(
                        IllegalStateException(ex.errorDescription ?: ex.message ?: "Token exchange failed")
                    )
                    response != null -> continuation.resume(response)
                    else -> continuation.resumeWithException(IllegalStateException("Empty token response"))
                }
            }
        }

    private suspend fun fetchGoogleProfile(credentials: OAuthCredentials): OAuthProfileResult =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("https://www.googleapis.com/oauth2/v2/userinfo")
                .header("Authorization", "Bearer ${credentials.accessToken}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Failed to read Google profile (${resp.code})")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                val email = obj["email"]?.jsonPrimitive?.content
                    ?: throw IllegalStateException("Google profile missing email")
                val name = obj["name"]?.jsonPrimitive?.content ?: email.substringBefore("@")
                val picture = obj["picture"]?.jsonPrimitive?.content.orEmpty()
                OAuthProfileResult(
                    provider = EmailProviderType.GMAIL,
                    email = email.lowercase(),
                    displayName = name,
                    avatarUrl = picture,
                    credentials = credentials
                )
            }
        }

    private suspend fun fetchMicrosoftProfile(credentials: OAuthCredentials): OAuthProfileResult =
        withContext(Dispatchers.IO) {
            val req = Request.Builder()
                .url("https://graph.microsoft.com/v1.0/me")
                .header("Authorization", "Bearer ${credentials.accessToken}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Failed to read Microsoft profile (${resp.code})")
                }
                val obj = json.parseToJsonElement(body).jsonObject
                val email = obj["mail"]?.jsonPrimitive?.content
                    ?: obj["userPrincipalName"]?.jsonPrimitive?.content
                    ?: throw IllegalStateException("Microsoft profile missing email")
                val name = obj["displayName"]?.jsonPrimitive?.content ?: email.substringBefore("@")
                OAuthProfileResult(
                    provider = EmailProviderType.OUTLOOK,
                    email = email.lowercase(),
                    displayName = name,
                    avatarUrl = "",
                    credentials = credentials
                )
            }
        }
}
