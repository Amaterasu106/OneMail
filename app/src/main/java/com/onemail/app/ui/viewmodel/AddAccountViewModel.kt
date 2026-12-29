package com.onemail.app.ui.viewmodel

import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.ImapConfigInput
import com.onemail.app.data.model.ProviderPresets
import com.onemail.app.data.model.TlsMode
import com.onemail.app.data.repository.MailRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AddAccountUiState(
    val selectedImapProvider: EmailProviderType? = null,
    val displayName: String = "",
    val email: String = "",
    val username: String = "",
    val password: String = "",
    val imapHost: String = "",
    val imapPort: String = "993",
    val imapTls: TlsMode = TlsMode.SSL_TLS,
    val smtpHost: String = "",
    val smtpPort: String = "465",
    val smtpTls: TlsMode = TlsMode.SSL_TLS,
    val isTestingConnection: Boolean = false,
    val connectionTestedOk: Boolean = false,
    val isConnecting: Boolean = false,
    val pendingOAuthProvider: EmailProviderType? = null,
    val errorMessage: String? = null,
    val connectedSuccess: Boolean = false
)

@HiltViewModel
class AddAccountViewModel @Inject constructor(
    private val repository: MailRepository
) : ViewModel() {

    private val _state = MutableStateFlow(AddAccountUiState())
    val state: StateFlow<AddAccountUiState> = _state.asStateFlow()

    fun isOAuthConfigured(provider: EmailProviderType): Boolean =
        repository.isOAuthProviderConfigured(provider)

    fun prepareOAuthIntent(provider: EmailProviderType): Result<Intent> {
        _state.update { it.copy(pendingOAuthProvider = provider, errorMessage = null) }
        return runCatching { repository.buildOAuthIntent(provider) }
            .onFailure { err ->
                _state.update { it.copy(errorMessage = err.message ?: "Unable to launch OAuth flow") }
            }
    }

    fun handleOAuthActivityResult(resultIntent: Intent?) {
        val provider = _state.value.pendingOAuthProvider ?: return
        if (resultIntent == null) {
            _state.update { it.copy(pendingOAuthProvider = null, errorMessage = "Sign-in was cancelled") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(isConnecting = true, errorMessage = null) }
            runCatching { repository.completeOAuthConnection(provider, resultIntent) }
                .onSuccess {
                    _state.update {
                        it.copy(isConnecting = false, pendingOAuthProvider = null, connectedSuccess = true)
                    }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isConnecting = false,
                            pendingOAuthProvider = null,
                            errorMessage = err.message ?: "OAuth authentication failed"
                        )
                    }
                }
        }
    }

    fun openImapPreset(provider: EmailProviderType) {
        val preset = ProviderPresets.forProvider(provider)
        _state.value = AddAccountUiState(
            selectedImapProvider = provider,
            imapHost = preset.imapHost,
            imapPort = preset.imapPort.toString(),
            imapTls = preset.imapTls,
            smtpHost = preset.smtpHost,
            smtpPort = preset.smtpPort.toString(),
            smtpTls = preset.smtpTls
        )
    }

    fun backToProviderPicker() {
        _state.value = AddAccountUiState()
    }

    fun applyZohoRegion(imapHost: String, smtpHost: String) {
        _state.update { it.copy(imapHost = imapHost, smtpHost = smtpHost, connectionTestedOk = false) }
    }

    fun updateEmail(value: String) {
        _state.update { cur ->
            val syncUsername = if (cur.username.isBlank() || cur.username == cur.email) value else cur.username
            cur.copy(email = value, username = syncUsername, connectionTestedOk = false, errorMessage = null)
        }
    }

    fun updateDisplayName(value: String) = _state.update { it.copy(displayName = value) }
    fun updateUsername(value: String) = _state.update { it.copy(username = value, connectionTestedOk = false) }
    fun updatePassword(value: String) = _state.update { it.copy(password = value, connectionTestedOk = false) }
    fun updateImapHost(value: String) = _state.update { it.copy(imapHost = value, connectionTestedOk = false) }
    fun updateImapPort(value: String) = _state.update { it.copy(imapPort = value.filter(Char::isDigit), connectionTestedOk = false) }
    fun updateImapTls(mode: TlsMode) = _state.update { it.copy(imapTls = mode, connectionTestedOk = false) }
    fun updateSmtpHost(value: String) = _state.update { it.copy(smtpHost = value, connectionTestedOk = false) }
    fun updateSmtpPort(value: String) = _state.update { it.copy(smtpPort = value.filter(Char::isDigit), connectionTestedOk = false) }
    fun updateSmtpTls(mode: TlsMode) = _state.update { it.copy(smtpTls = mode, connectionTestedOk = false) }

    fun testConnection() {
        val input = buildImapInputOrReportError() ?: return
        viewModelScope.launch {
            _state.update { it.copy(isTestingConnection = true, connectionTestedOk = false, errorMessage = null) }
            repository.testImapConnection(input)
                .onSuccess {
                    _state.update { it.copy(isTestingConnection = false, connectionTestedOk = true) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isTestingConnection = false,
                            connectionTestedOk = false,
                            errorMessage = err.message ?: "IMAP/SMTP connection test failed"
                        )
                    }
                }
        }
    }

    fun saveImapAccount() {
        val input = buildImapInputOrReportError() ?: return
        viewModelScope.launch {
            _state.update { it.copy(isConnecting = true, errorMessage = null) }
            runCatching { repository.connectImapAccount(input) }
                .onSuccess {
                    _state.update { it.copy(isConnecting = false, connectedSuccess = true) }
                }
                .onFailure { err ->
                    _state.update {
                        it.copy(
                            isConnecting = false,
                            errorMessage = err.message ?: "Unable to verify and save account"
                        )
                    }
                }
        }
    }

    fun resetSuccess() {
        _state.value = AddAccountUiState()
    }

    private fun buildImapInputOrReportError(): ImapConfigInput? {
        val cur = _state.value
        val provider = cur.selectedImapProvider ?: EmailProviderType.CUSTOM
        if (cur.email.isBlank() || !cur.email.contains("@")) {
            _state.update { it.copy(errorMessage = "Please enter a valid email address.") }
            return null
        }
        if (cur.password.isBlank()) {
            _state.update { it.copy(errorMessage = "Please enter your password or App-Specific Password.") }
            return null
        }
        if (cur.imapHost.isBlank() || cur.smtpHost.isBlank()) {
            _state.update { it.copy(errorMessage = "IMAP and SMTP hostnames are required.") }
            return null
        }
        return ImapConfigInput(
            provider = provider,
            displayName = cur.displayName.ifBlank { cur.email.substringBefore("@") },
            email = cur.email.trim(),
            username = cur.username.ifBlank { cur.email.trim() },
            password = cur.password,
            imapHost = cur.imapHost.trim(),
            imapPort = cur.imapPort.toIntOrNull() ?: 993,
            imapTls = cur.imapTls,
            smtpHost = cur.smtpHost.trim(),
            smtpPort = cur.smtpPort.toIntOrNull() ?: 465,
            smtpTls = cur.smtpTls
        )
    }
}
