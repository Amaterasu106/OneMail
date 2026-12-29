package com.onemail.app.ui.viewmodel

import android.util.Base64
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.local.AttachmentEntity
import com.onemail.app.data.local.MessageEntity
import com.onemail.app.data.model.UserPreferences
import com.onemail.app.data.preferences.SettingsDataStore
import com.onemail.app.data.remote.RemoteMailAction
import com.onemail.app.data.repository.MailRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ThreadViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: MailRepository,
    private val settingsDataStore: SettingsDataStore
) : ViewModel() {

    val accountId: String = savedStateHandle["accountId"] ?: ""
    val threadId: String = savedStateHandle["threadId"] ?: ""

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _account = MutableStateFlow<AccountEntity?>(null)
    val account: StateFlow<AccountEntity?> = _account.asStateFlow()

    private val _inlineReplyBody = MutableStateFlow("")
    val inlineReplyBody: StateFlow<String> = _inlineReplyBody.asStateFlow()

    private val _isSendingReply = MutableStateFlow(false)
    val isSendingReply: StateFlow<Boolean> = _isSendingReply.asStateFlow()

    private val _downloadingAttachmentId = MutableStateFlow<String?>(null)
    val downloadingAttachmentId: StateFlow<String?> = _downloadingAttachmentId.asStateFlow()

    private val _messageEvent = MutableStateFlow<String?>(null)
    val messageEvent: StateFlow<String?> = _messageEvent.asStateFlow()

    private val _cidImageMap = MutableStateFlow<Map<String, String>>(emptyMap())
    val cidImageMap: StateFlow<Map<String, String>> = _cidImageMap.asStateFlow()

    val preferences: StateFlow<UserPreferences> = settingsDataStore.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val messages: StateFlow<List<MessageEntity>> =
        repository.observeThreadMessages(accountId, threadId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val attachments: StateFlow<List<AttachmentEntity>> = messages
        .flatMapLatest { list -> repository.observeAttachmentsForMessages(list.map { it.id }) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            _account.value = repository.getAllAccounts().firstOrNull { it.id == accountId }
            _isRefreshing.value = true
            repository.refreshThread(accountId, threadId)
            _isRefreshing.value = false
        }

        // Automatically mark unread messages in the opened thread as read
        viewModelScope.launch {
            messages.collect { list ->
                list.filter { it.isUnread }.forEach { msg ->
                    repository.modifyMessage(msg, RemoteMailAction.MARK_READ)
                }
            }
        }

        // Automatically resolve inline cid: images to base64 data URIs
        viewModelScope.launch {
            attachments.collect { attList ->
                val inlineAtts = attList.filter { it.isInline && !it.contentId.isNullOrBlank() }
                if (inlineAtts.isEmpty()) return@collect
                val resolved = mutableMapOf<String, String>()
                resolved.putAll(_cidImageMap.value)
                for (att in inlineAtts) {
                    val cid = att.contentId ?: continue
                    if (cid in resolved) continue
                    runCatching {
                        val file = repository.downloadAttachment(att)
                        val b64 = withContext(Dispatchers.IO) {
                            Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
                        }
                        resolved[cid] = "data:${att.mimeType};base64,$b64"
                    }
                }
                if (resolved.size != _cidImageMap.value.size) {
                    _cidImageMap.value = resolved
                }
            }
        }
    }

    fun updateInlineReply(text: String) {
        _inlineReplyBody.value = text
    }

    fun toggleStar(message: MessageEntity) {
        viewModelScope.launch {
            val action = if (message.isStarred) RemoteMailAction.UNSTAR else RemoteMailAction.STAR
            repository.modifyMessage(message, action)
        }
    }

    fun archiveThread(onDone: () -> Unit) {
        viewModelScope.launch {
            messages.value.forEach { repository.modifyMessage(it, RemoteMailAction.ARCHIVE) }
            onDone()
        }
    }

    fun trashThread(onDone: () -> Unit) {
        viewModelScope.launch {
            messages.value.forEach { repository.modifyMessage(it, RemoteMailAction.TRASH) }
            onDone()
        }
    }

    fun downloadAndOpenAttachment(attachment: AttachmentEntity, onReady: (File) -> Unit) {
        viewModelScope.launch {
            _downloadingAttachmentId.value = attachment.id
            runCatching { repository.downloadAttachment(attachment) }
                .onSuccess { file -> onReady(file) }
                .onFailure { _messageEvent.value = it.message ?: "Failed to download attachment" }
            _downloadingAttachmentId.value = null
        }
    }

    fun sendInlineReply() {
        val bodyText = _inlineReplyBody.value.trim()
        val latest = messages.value.lastOrNull() ?: return
        val acc = _account.value ?: return
        if (bodyText.isBlank()) return

        viewModelScope.launch {
            _isSendingReply.value = true
            val replySubject = if (latest.subject.startsWith("Re:", ignoreCase = true)) {
                latest.subject
            } else {
                "Re: ${latest.subject}"
            }
            val refs = listOf(latest.referencesHeader, latest.messageIdHeader)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            val sigHtml = if (acc.signature.isNotBlank()) "<br/><br/>--<br/>${acc.signature.replace("\n", "<br/>")}" else ""
            val html = "<p>${bodyText.replace("\n", "<br/>")}</p>$sigHtml"

            runCatching {
                repository.sendEmail(
                    fromAccountId = acc.id,
                    to = latest.fromEmail,
                    cc = "",
                    bcc = "",
                    subject = replySubject,
                    htmlBody = html,
                    inReplyTo = latest.messageIdHeader.ifBlank { null },
                    references = refs.ifBlank { null },
                    threadId = latest.threadId,
                    attachments = emptyList(),
                    localDraftId = null,
                    serverDraftId = null
                )
            }.onSuccess {
                _inlineReplyBody.value = ""
                _messageEvent.value = "Reply sent"
                repository.refreshThread(accountId, threadId)
            }.onFailure {
                _messageEvent.value = it.message ?: "Failed sending reply"
            }
            _isSendingReply.value = false
        }
    }

    fun clearEvent() {
        _messageEvent.value = null
    }
}
