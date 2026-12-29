package com.onemail.app.data.security

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.onemail.app.data.model.TlsMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class OAuthCredentials(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMs: Long,
    val idToken: String = ""
)

@Serializable
data class ImapSmtpCredentials(
    val imapHost: String,
    val imapPort: Int,
    val imapTls: TlsMode,
    val smtpHost: String,
    val smtpPort: Int,
    val smtpTls: TlsMode,
    val username: String,
    val password: String
)

/**
 * Hardware-backed Android Keystore + EncryptedSharedPreferences credential vault.
 * OAuth refresh tokens and IMAP/SMTP passwords are never persisted in plaintext or logged.
 */
@Singleton
class SecureCredentialStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json
) {
    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            "onemail_secure_credentials_vault",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    fun saveOAuthCredentials(accountId: String, credentials: OAuthCredentials) {
        val serialized = json.encodeToString(credentials)
        prefs.edit().putString(oauthKey(accountId), serialized).apply()
    }

    fun getOAuthCredentials(accountId: String): OAuthCredentials? {
        val raw = prefs.getString(oauthKey(accountId), null) ?: return null
        return runCatching { json.decodeFromString<OAuthCredentials>(raw) }.getOrNull()
    }

    fun saveImapCredentials(accountId: String, credentials: ImapSmtpCredentials) {
        val serialized = json.encodeToString(credentials)
        prefs.edit().putString(imapKey(accountId), serialized).apply()
    }

    fun getImapCredentials(accountId: String): ImapSmtpCredentials? {
        val raw = prefs.getString(imapKey(accountId), null) ?: return null
        return runCatching { json.decodeFromString<ImapSmtpCredentials>(raw) }.getOrNull()
    }

    fun clearCredentials(accountId: String) {
        prefs.edit()
            .remove(oauthKey(accountId))
            .remove(imapKey(accountId))
            .apply()
    }

    private fun oauthKey(accountId: String) = "oauth_$accountId"
    private fun imapKey(accountId: String) = "imap_$accountId"
}
