package com.onemail.app.ui.viewmodel

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.model.DraftAttachmentRef
import com.onemail.app.data.repository.MailRepository
import com.onemail.app.util.MimeUtils
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject

data class ComposeUiState(
    val draftId: String? = null,
    val serverDraftId: String? = null,
    val selectedAccountId: String = "",
    val to: String = "",
    val cc: String = "",
    val bcc: String = "",
    val showCcBcc: Boolean = false,
    val subject: String = "",
    val bodyText: String = "",
    val threadId: String? = null,
    val inReplyTo: String? = null,
    val references: String? = null,
    val attachments: List<DraftAttachmentRef> = emptyList(),
    val isSavingDraft: Boolean = false,
    val lastSavedLabel: String = "",
    val pendingUndoSendSeconds: Int? = null,
    val errorMessage: String? = null,
    val sentSuccess: Boolean = false
)

@HiltViewModel
class ComposeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MailRepository,
    private val json: Json
) : ViewModel() {

    private val _state = MutableStateFlow(ComposeUiState())
    val state: StateFlow<ComposeUiState> = _state.asStateFlow()

    val accounts: StateFlow<List<AccountEntity>> = repository.observeAccounts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var autoSaveJob: Job? = null
    private var undoSendJob: Job? = null
    private var initializedKey: String? = null

    fun initialize(
        replyToMessageId: String? = null,
        replyMode: String? = null,
        draftId: String? = null,
        mailtoTo: String? = null,
        mailtoSubject: String? = null,
        mailtoBody: String? = null
    ) {
        val key = listOf(replyToMessageId, replyMode, draftId, mailtoTo, mailtoSubject, mailtoBody).joinToString("|")
        if (initializedKey == key) return
        initializedKey = key

        viewModelScope.launch {
            val allAccounts = repository.getAllAccounts()
            val defaultAcc = allAccounts.firstOrNull()

            if (!draftId.isNullOrBlank()) {
                val draft = repository.getDraftById(draftId)
                if (draft != null) {
                    val atts = runCatching {
                        json.decodeFromString<List<DraftAttachmentRef>>(draft.attachmentsJson)
                    }.getOrDefault(emptyList())
                    _state.value = ComposeUiState(
                        draftId = draft.id,
                        serverDraftId = draft.serverDraftId,
                        selectedAccountId = draft.accountId,
                        to = draft.toRecipients,
                        cc = draft.ccRecipients,
                        bcc = draft.bccRecipients,
                        showCcBcc = draft.ccRecipients.isNotBlank() || draft.bccRecipients.isNotBlank(),
                        subject = draft.subject,
                        bodyText = com.onemail.app.util.EmailHtmlSanitizer.extractPlainText(draft.bodyHtml),
                        threadId = draft.threadId,
                        inReplyTo = draft.inReplyTo,
                        references = draft.references,
                        attachments = atts
                    )
                    return@launch
                }

                // Fallback: server-synced draft stored in messages table
                val msgDraft = repository.getMessageById(draftId)
                if (msgDraft != null && msgDraft.isDraft) {
                    val toStr = MimeUtils.decodeAddressList(msgDraft.toJson).joinToString(", ") { it.email }
                    val ccStr = MimeUtils.decodeAddressList(msgDraft.ccJson).joinToString(", ") { it.email }
                    val bccStr = MimeUtils.decodeAddressList(msgDraft.bccJson).joinToString(", ") { it.email }
                    _state.value = ComposeUiState(
                        serverDraftId = msgDraft.draftServerId ?: msgDraft.providerMessageId,
                        selectedAccountId = msgDraft.accountId,
                        to = toStr,
                        cc = ccStr,
                        bcc = bccStr,
                        showCcBcc = ccStr.isNotBlank() || bccStr.isNotBlank(),
                        subject = if (msgDraft.subject == "(No subject)") "" else msgDraft.subject,
                        bodyText = msgDraft.textBody.ifBlank {
                            com.onemail.app.util.EmailHtmlSanitizer.extractPlainText(msgDraft.htmlBody)
                        },
                        threadId = msgDraft.threadId,
                        inReplyTo = msgDraft.inReplyToHeader.ifBlank { null },
                        references = msgDraft.referencesHeader.ifBlank { null }
                    )
                    return@launch
                }
            }

            if (!replyToMessageId.isNullOrBlank()) {
                val msg = repository.getMessageById(replyToMessageId)
                if (msg != null) {
                    val acc = allAccounts.firstOrNull { it.id == msg.accountId } ?: defaultAcc
                    val sig = acc?.signature?.takeIf { it.isNotBlank() }?.let { "\n\n--\n$it" }.orEmpty()
                    val quoted = "\n\nOn ${msg.fromName} <${msg.fromEmail}> wrote:\n> ${msg.textBody.take(400).replace("\n", "\n> ")}"

                    val subj = when (replyMode) {
                        "forward" -> if (msg.subject.startsWith("Fwd:", ignoreCase = true)) msg.subject else "Fwd: ${msg.subject}"
                        else -> if (msg.subject.startsWith("Re:", ignoreCase = true)) msg.subject else "Re: ${msg.subject}"
                    }
                    val toAddr = when (replyMode) {
                        "forward" -> ""
                        "reply_all" -> {
                            val others = MimeUtils.decodeAddressList(msg.toJson)
                                .map { it.email }
                                .filter { it.isNotBlank() && !it.equals(acc?.email, ignoreCase = true) }
                            (listOf(msg.fromEmail) + others).distinct().joinToString(", ")
                        }
                        else -> msg.fromEmail
                    }
                    val refs = listOf(msg.referencesHeader, msg.messageIdHeader)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")

                    _state.value = ComposeUiState(
                        selectedAccountId = acc?.id.orEmpty(),
                        to = toAddr,
                        subject = subj,
                        bodyText = "$sig$quoted",
                        threadId = if (replyMode == "forward") null else msg.threadId,
                        inReplyTo = if (replyMode == "forward") null else msg.messageIdHeader.ifBlank { null },
                        references = if (replyMode == "forward") null else refs.ifBlank { null }
                    )
                    return@launch
                }
            }

            val sig = defaultAcc?.signature?.takeIf { it.isNotBlank() }?.let { "\n\n--\n$it" }.orEmpty()
            _state.value = ComposeUiState(
                selectedAccountId = defaultAcc?.id.orEmpty(),
                to = mailtoTo.orEmpty(),
                subject = mailtoSubject.orEmpty(),
                bodyText = listOfNotNull(mailtoBody?.takeIf { it.isNotBlank() }, sig.takeIf { it.isNotBlank() })
                    .joinToString("")
            )
        }
    }

    fun selectFromAccount(accountId: String) {
        _state.update { it.copy(selectedAccountId = accountId) }
        scheduleAutoSave()
    }

    fun updateTo(value: String) {
        _state.update { it.copy(to = value, errorMessage = null) }
        scheduleAutoSave()
    }

    fun updateCc(value: String) {
        _state.update { it.copy(cc = value) }
        scheduleAutoSave()
    }

    fun updateBcc(value: String) {
        _state.update { it.copy(bcc = value) }
        scheduleAutoSave()
    }

    fun toggleCcBcc() {
        _state.update { it.copy(showCcBcc = !it.showCcBcc) }
    }

    fun updateSubject(value: String) {
        _state.update { it.copy(subject = value) }
        scheduleAutoSave()
    }

    fun updateBody(value: String) {
        _state.update { it.copy(bodyText = value) }
        scheduleAutoSave()
    }

    fun addAttachments(uris: List<Uri>) {
        val added = uris.mapNotNull { MimeUtils.readAttachmentMeta(context, it) }
        if (added.isNotEmpty()) {
            _state.update { cur ->
                val existingUris = cur.attachments.map { it.uriString }.toSet()
                cur.copy(attachments = cur.attachments + added.filter { it.uriString !in existingUris })
            }
            scheduleAutoSave()
        }
    }

    fun removeAttachment(uriString: String) {
        _state.update { cur ->
            cur.copy(attachments = cur.attachments.filterNot { it.uriString == uriString })
        }
        scheduleAutoSave()
    }

    fun saveDraftNow(syncRemote: Boolean = true) {
        val cur = _state.value
        if (cur.selectedAccountId.isBlank()) return
        if (cur.to.isBlank() && cur.subject.isBlank() && cur.bodyText.isBlank() && cur.attachments.isEmpty()) return

        viewModelScope.launch {
            _state.update { it.copy(isSavingDraft = true) }
            val html = "<p>${cur.bodyText.replace("\n", "<br/>")}</p>"
            val saved = repository.saveDraft(
                draftId = cur.draftId,
                accountId = cur.selectedAccountId,
                serverDraftId = cur.serverDraftId,
                threadId = cur.threadId,
                to = cur.to,
                cc = cur.cc,
                bcc = cur.bcc,
                subject = cur.subject,
                bodyHtml = html,
                inReplyTo = cur.inReplyTo,
                references = cur.references,
                attachmentsJson = json.encodeToString(cur.attachments),
                attachments = cur.attachments,
                syncToServer = syncRemote
            )
            _state.update {
                it.copy(
                    draftId = saved.id,
                    serverDraftId = saved.serverDraftId,
                    isSavingDraft = false,
                    lastSavedLabel = if (syncRemote) "Draft synced" else "Saved locally"
                )
            }
        }
    }

    /**
     * Initiates a 5-second Undo Send countdown before dispatching the email over network.
     */
    fun triggerSendWithUndo() {
        val cur = _state.value
        if (cur.selectedAccountId.isBlank()) {
            _state.update { it.copy(errorMessage = "Please connect an email account first.") }
            return
        }
        if (cur.to.isBlank()) {
            _state.update { it.copy(errorMessage = "Enter at least one recipient in the To field.") }
            return
        }
        if (undoSendJob?.isActive == true) return

        autoSaveJob?.cancel()
        undoSendJob = viewModelScope.launch {
            for (sec in 5 downTo 1) {
                _state.update { it.copy(pendingUndoSendSeconds = sec, errorMessage = null) }
                delay(1_000L)
            }
            _state.update { it.copy(pendingUndoSendSeconds = null) }
            dispatchSendNow()
        }
    }

    fun cancelPendingSend() {
        undoSendJob?.cancel()
        undoSendJob = null
        _state.update { it.copy(pendingUndoSendSeconds = null) }
    }

    private suspend fun dispatchSendNow() {
        val cur = _state.value
        val html = "<p>${cur.bodyText.replace("\n", "<br/>")}</p>"
        runCatching {
            repository.sendEmail(
                fromAccountId = cur.selectedAccountId,
                to = cur.to,
                cc = cur.cc,
                bcc = cur.bcc,
                subject = cur.subject,
                htmlBody = html,
                inReplyTo = cur.inReplyTo,
                references = cur.references,
                threadId = cur.threadId,
                attachments = cur.attachments,
                localDraftId = cur.draftId,
                serverDraftId = cur.serverDraftId
            )
        }.onSuccess {
            _state.update { it.copy(sentSuccess = true) }
        }.onFailure { err ->
            _state.update { it.copy(errorMessage = err.message ?: "Failed to send message") }
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(800L)
            saveDraftNow(syncRemote = false)
        }
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }
}
