package com.onemail.app.data.repository

import android.content.Context
import android.content.Intent
import com.onemail.app.auth.OAuthManager
import com.onemail.app.data.local.AccountDao
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.local.AttachmentDao
import com.onemail.app.data.local.AttachmentEntity
import com.onemail.app.data.local.DraftDao
import com.onemail.app.data.local.DraftEntity
import com.onemail.app.data.local.MessageDao
import com.onemail.app.data.local.MessageEntity
import com.onemail.app.data.local.MessageListItem
import com.onemail.app.data.model.DraftAttachmentRef
import com.onemail.app.data.model.EmailProviderType
import com.onemail.app.data.model.ImapConfigInput
import com.onemail.app.data.model.MailFilter
import com.onemail.app.data.model.MailFolder
import com.onemail.app.data.remote.GmailApiService
import com.onemail.app.data.remote.ImapSmtpClient
import com.onemail.app.data.remote.MicrosoftGraphService
import com.onemail.app.data.remote.RemoteMailAction
import com.onemail.app.data.security.ImapSmtpCredentials
import com.onemail.app.data.security.SecureCredentialStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MailRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val accountDao: AccountDao,
    private val messageDao: MessageDao,
    private val attachmentDao: AttachmentDao,
    private val draftDao: DraftDao,
    private val credentialStore: SecureCredentialStore,
    private val oauthManager: OAuthManager,
    private val gmailApi: GmailApiService,
    private val microsoftGraph: MicrosoftGraphService,
    private val imapSmtp: ImapSmtpClient
) {
    private val accountSyncLocks = ConcurrentHashMap<String, Mutex>()

    private fun lockForAccount(accountId: String): Mutex =
        accountSyncLocks.getOrPut(accountId) { Mutex() }
    fun observeAccounts(): Flow<List<AccountEntity>> = accountDao.observeAccounts()

    fun observeMessageSummaries(
        accountId: String?,
        folder: MailFolder,
        query: String,
        filter: MailFilter
    ): Flow<List<MessageListItem>> {
        return messageDao.observeMessageSummaries(
            accountId = accountId,
            folder = folder.id,
            query = query.trim(),
            onlyUnread = filter == MailFilter.UNREAD,
            onlyStarred = filter == MailFilter.STARRED,
            onlyAttachments = filter == MailFilter.HAS_ATTACHMENT,
            nowMs = System.currentTimeMillis()
        )
    }

    fun observeThreadMessages(accountId: String, threadId: String): Flow<List<MessageEntity>> =
        messageDao.observeThreadMessages(accountId, threadId)

    fun observeAttachmentsForMessages(messageIds: List<String>): Flow<List<AttachmentEntity>> =
        if (messageIds.isEmpty()) kotlinx.coroutines.flow.flowOf(emptyList())
        else attachmentDao.observeAttachmentsForMessages(messageIds)

    fun observeDrafts(accountId: String?): Flow<List<DraftEntity>> = draftDao.observeDrafts(accountId)

    fun observeUpcomingInvites(): Flow<List<MessageEntity>> = messageDao.observeUpcomingInvites()

    fun observeUnreadInboxCount(): Flow<Int> = messageDao.observeUnreadInboxCount(System.currentTimeMillis())

    suspend fun getAllAccounts(): List<AccountEntity> = accountDao.getAllAccounts()

    suspend fun getMessageById(messageId: String): MessageEntity? = messageDao.getMessageById(messageId)

    suspend fun getDraftById(draftId: String): DraftEntity? = draftDao.getDraftById(draftId)

    fun isOAuthProviderConfigured(provider: EmailProviderType): Boolean =
        oauthManager.isProviderConfigured(provider)

    fun buildOAuthIntent(provider: EmailProviderType): Intent =
        oauthManager.buildAuthorizationIntent(provider)

    suspend fun completeOAuthConnection(provider: EmailProviderType, resultIntent: Intent): AccountEntity {
        val profile = oauthManager.completeOAuthFlow(provider, resultIntent)
        val existing = accountDao.getAllAccounts().firstOrNull {
            it.provider == provider.id && it.email.equals(profile.email, ignoreCase = true)
        }
        val accountId = existing?.id ?: "acc_${UUID.randomUUID()}"
        credentialStore.saveOAuthCredentials(accountId, profile.credentials)

        val account = AccountEntity(
            id = accountId,
            provider = provider.id,
            email = profile.email,
            displayName = profile.displayName,
            avatarUrl = profile.avatarUrl,
            accentColorHex = provider.brandColorHex,
            signature = existing?.signature.orEmpty(),
            lastSyncedAtMs = System.currentTimeMillis(),
            status = "connected",
            lastError = null
        )
        accountDao.upsertAccount(account)
        runCatching { syncFolder(account.id, MailFolder.INBOX) }
        return account
    }

    suspend fun testImapConnection(config: ImapConfigInput): Result<Unit> =
        imapSmtp.testConnection(config)

    suspend fun connectImapAccount(config: ImapConfigInput): AccountEntity {
        imapSmtp.testConnection(config).getOrThrow()
        val email = config.email.trim().lowercase()
        val existing = accountDao.getAllAccounts().firstOrNull {
            it.provider == config.provider.id && it.email.equals(email, ignoreCase = true)
        }
        val accountId = existing?.id ?: "acc_${UUID.randomUUID()}"

        credentialStore.saveImapCredentials(
            accountId,
            ImapSmtpCredentials(
                imapHost = config.imapHost.trim(),
                imapPort = config.imapPort,
                imapTls = config.imapTls,
                smtpHost = config.smtpHost.trim(),
                smtpPort = config.smtpPort,
                smtpTls = config.smtpTls,
                username = config.username.trim().ifBlank { email },
                password = config.password
            )
        )

        val account = AccountEntity(
            id = accountId,
            provider = config.provider.id,
            email = email,
            displayName = config.displayName.trim().ifBlank { email.substringBefore("@") },
            avatarUrl = "",
            accentColorHex = config.provider.brandColorHex,
            signature = existing?.signature.orEmpty(),
            lastSyncedAtMs = System.currentTimeMillis(),
            status = "connected",
            lastError = null
        )
        accountDao.upsertAccount(account)
        runCatching { syncFolder(account.id, MailFolder.INBOX) }
        return account
    }

    suspend fun updateAccountSignature(accountId: String, signature: String) {
        accountDao.updateSignature(accountId, signature)
    }

    suspend fun disconnectAccount(accountId: String) {
        credentialStore.clearCredentials(accountId)
        draftDao.deleteForAccount(accountId)
        messageDao.deleteAllForAccount(accountId)
        accountDao.deleteAccount(accountId)
    }

    suspend fun clearLocalCache() {
        messageDao.clearCachedBodies()
        File(context.cacheDir, "attachments").deleteRecursively()
    }

    data class SyncWindowResult(
        val totalFetchedInWindow: Int,
        val newlyArrivedUnread: List<MessageEntity>
    )

    suspend fun syncFolder(accountId: String?, folder: MailFolder): Result<Int> =
        syncFolderDetailed(accountId, folder).map { it.size }

    suspend fun syncFolderDetailed(
        accountId: String?,
        folder: MailFolder,
        syncWindowDays: Int = 60,
        maxResults: Int = 80
    ): Result<List<MessageEntity>> =
        syncFolderWindow(accountId, folder, syncWindowDays, maxResults).map { it.newlyArrivedUnread }

    suspend fun syncFolderWindow(
        accountId: String?,
        folder: MailFolder,
        syncWindowDays: Int = 60,
        maxResults: Int = 80,
        onAccountBatchSynced: ((fetchedSoFar: Int) -> Unit)? = null
    ): Result<SyncWindowResult> = withContext(Dispatchers.IO) {
        runCatching {
            val targets = if (accountId == null) {
                accountDao.getAllAccounts()
            } else {
                listOfNotNull(accountDao.getAccountById(accountId))
            }
            if (targets.isEmpty()) return@runCatching SyncWindowResult(0, emptyList())

            // Wake up expired snoozed messages
            val expired = messageDao.getExpiredSnoozedMessages(System.currentTimeMillis())
            expired.forEach { messageDao.setSnoozedUntil(it.id, null) }

            val newlyArrivedUnread = mutableListOf<MessageEntity>()
            var totalActiveCount = 0
            coroutineScope {
                targets.map { account ->
                    async {
                        lockForAccount(account.id).withLock {
                            runCatching {
                                val cachedList = messageDao.getCachedMetaForFolder(account.id, folder.id)
                                val cachedMap = cachedList.associateBy { it.providerMessageId }
                                val payload = fetchRemoteFolder(account, folder, cachedMap, syncWindowDays, maxResults)

                                if (payload.activeIdsInFolder.isNotEmpty()) {
                                    if (payload.messages.isNotEmpty()) {
                                        messageDao.upsertMessages(payload.messages)
                                    }
                                    if (payload.attachments.isNotEmpty()) {
                                        attachmentDao.upsertAttachments(payload.attachments)
                                    }
                                    payload.flagUpdates.forEach { upd ->
                                        messageDao.updateFlags(upd.compositeId, upd.isUnread, upd.isStarred)
                                    }
                                    if (maxResults >= 50) {
                                        messageDao.deleteRemovedFromFolder(
                                            account.id,
                                            folder.id,
                                            payload.activeIdsInFolder.toList()
                                        )
                                    }
                                    synchronized(newlyArrivedUnread) {
                                        totalActiveCount += payload.activeIdsInFolder.size
                                    }
                                } else {
                                    messageDao.replaceFolderMessages(account.id, folder.id, payload.messages)
                                    if (payload.attachments.isNotEmpty()) {
                                        attachmentDao.upsertAttachments(payload.attachments)
                                    }
                                    synchronized(newlyArrivedUnread) {
                                        totalActiveCount += payload.messages.size
                                    }
                                }

                                accountDao.updateSyncStatus(account.id, System.currentTimeMillis(), "connected", null)

                                val brandNew = payload.messages.filter {
                                    it.isUnread && it.providerMessageId !in cachedMap
                                }
                                synchronized(newlyArrivedUnread) {
                                    newlyArrivedUnread.addAll(brandNew)
                                }
                                onAccountBatchSynced?.invoke(totalActiveCount)
                            }.onFailure { err ->
                                accountDao.updateSyncStatus(
                                    account.id,
                                    account.lastSyncedAtMs,
                                    "error",
                                    err.message ?: "Sync failed"
                                )
                            }
                        }
                    }
                }.awaitAll()
            }
            SyncWindowResult(totalActiveCount, newlyArrivedUnread)
        }
    }

    /**
     * Low-priority background hydration of un-fetched IMAP email bodies so opening any recent
     * email feels instantaneous offline without blocking list scrolling.
     */
    suspend fun hydrateMissingBodiesInBackground(
        accountId: String?,
        folder: MailFolder,
        limit: Int = 8
    ) = withContext(Dispatchers.IO) {
        val targets = if (accountId == null) {
            accountDao.getAllAccounts()
        } else {
            listOfNotNull(accountDao.getAccountById(accountId))
        }
        for (acc in targets) {
            val provider = EmailProviderType.fromId(acc.provider)
            if (provider == EmailProviderType.GMAIL || provider == EmailProviderType.OUTLOOK) continue
            val creds = credentialStore.getImapCredentials(acc.id) ?: continue
            val pending = messageDao.getMessagesNeedingBodyHydration(acc.id, folder.id, limit)
            for (msg in pending) {
                runCatching {
                    val hydrated = imapSmtp.fetchSingleMessage(acc.id, creds, msg.providerMessageId, folder)
                    if (hydrated != null && hydrated.messages.isNotEmpty()) {
                        messageDao.upsertMessages(hydrated.messages)
                        if (hydrated.attachments.isNotEmpty()) attachmentDao.upsertAttachments(hydrated.attachments)
                    }
                }
            }
        }
    }

    suspend fun modifyMessageById(messageId: String, action: RemoteMailAction): MessageEntity? {
        val msg = messageDao.getMessageById(messageId) ?: return null
        modifyMessage(msg, action)
        return msg
    }

    suspend fun awaitImapIdle(accountId: String): Boolean {
        val creds = credentialStore.getImapCredentials(accountId) ?: return false
        return imapSmtp.awaitNewMailWithIdle(creds)
    }

    suspend fun refreshThread(accountId: String, threadId: String) = withContext(Dispatchers.IO) {
        val account = accountDao.getAccountById(accountId) ?: return@withContext
        val provider = EmailProviderType.fromId(account.provider)
        runCatching {
            when (provider) {
                EmailProviderType.GMAIL -> {
                    val token = oauthManager.getValidAccessToken(account.id, provider)
                    val payload = gmailApi.fetchThread(account.id, token, threadId)
                    if (payload.messages.isNotEmpty()) {
                        messageDao.upsertMessages(payload.messages)
                        if (payload.attachments.isNotEmpty()) attachmentDao.upsertAttachments(payload.attachments)
                    }
                }
                EmailProviderType.OUTLOOK -> {
                    val token = oauthManager.getValidAccessToken(account.id, provider)
                    val payload = microsoftGraph.fetchThread(account.id, token, threadId)
                    if (payload.messages.isNotEmpty()) {
                        messageDao.upsertMessages(payload.messages)
                        if (payload.attachments.isNotEmpty()) attachmentDao.upsertAttachments(payload.attachments)
                    }
                }
                else -> {
                    // On-demand hydration for any IMAP message in this thread missing its body
                    val creds = credentialStore.getImapCredentials(account.id) ?: return@runCatching
                    val threadMsgs = messageDao.getThreadMessages(account.id, threadId)
                    for (msg in threadMsgs) {
                        if (msg.htmlBody.isBlank() && msg.textBody.isBlank()) {
                            val hydrated = imapSmtp.fetchSingleMessage(
                                accountId = account.id,
                                creds = creds,
                                providerMessageId = msg.providerMessageId,
                                folder = MailFolder.fromId(msg.folder)
                            )
                            if (hydrated != null && hydrated.messages.isNotEmpty()) {
                                messageDao.upsertMessages(hydrated.messages)
                                if (hydrated.attachments.isNotEmpty()) {
                                    attachmentDao.upsertAttachments(hydrated.attachments)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    suspend fun downloadAttachment(attachment: AttachmentEntity): File = withContext(Dispatchers.IO) {
        attachment.localFilePath?.let { path ->
            val existing = File(path)
            if (existing.exists() && existing.length() > 0L) return@withContext existing
        }

        val account = accountDao.getAccountById(attachment.accountId)
            ?: throw IllegalStateException("Account not found")
        val msg = messageDao.getMessageById(attachment.messageId)
            ?: throw IllegalStateException("Message not found")
        val provider = EmailProviderType.fromId(account.provider)

        val bytes = when (provider) {
            EmailProviderType.GMAIL -> {
                val token = oauthManager.getValidAccessToken(account.id, provider)
                gmailApi.downloadAttachment(token, msg.providerMessageId, attachment.providerAttachmentId)
            }
            EmailProviderType.OUTLOOK -> {
                val token = oauthManager.getValidAccessToken(account.id, provider)
                microsoftGraph.downloadAttachment(token, msg.providerMessageId, attachment.providerAttachmentId)
            }
            else -> {
                val creds = credentialStore.getImapCredentials(account.id)
                    ?: throw IllegalStateException("Missing IMAP credentials")
                imapSmtp.downloadAttachment(creds, attachment.providerAttachmentId)
            }
        }

        val dir = File(context.cacheDir, "attachments").apply { mkdirs() }
        val safeName = attachment.filename.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val outFile = File(dir, "${System.currentTimeMillis()}_$safeName")
        outFile.writeBytes(bytes)
        attachmentDao.updateLocalPath(attachment.id, outFile.absolutePath)
        outFile
    }

    suspend fun modifyMessage(message: MessageEntity, action: RemoteMailAction) {
        val account = accountDao.getAccountById(message.accountId) ?: return
        val provider = EmailProviderType.fromId(account.provider)

        // Optimistic Room update
        when (action) {
            RemoteMailAction.MARK_READ -> messageDao.setUnread(message.id, false)
            RemoteMailAction.MARK_UNREAD -> messageDao.setUnread(message.id, true)
            RemoteMailAction.STAR -> messageDao.setStarred(message.id, true)
            RemoteMailAction.UNSTAR -> messageDao.setStarred(message.id, false)
            RemoteMailAction.ARCHIVE -> messageDao.setFolder(message.id, MailFolder.ARCHIVE.id)
            RemoteMailAction.TRASH -> messageDao.setFolder(message.id, MailFolder.TRASH.id)
            RemoteMailAction.UNARCHIVE, RemoteMailAction.UNTRASH ->
                messageDao.setFolder(message.id, MailFolder.INBOX.id)
        }

        withContext(Dispatchers.IO) {
            runCatching {
                when (provider) {
                    EmailProviderType.GMAIL -> {
                        val token = oauthManager.getValidAccessToken(account.id, provider)
                        gmailApi.modifyMessage(token, message.providerMessageId, action)
                    }
                    EmailProviderType.OUTLOOK -> {
                        val token = oauthManager.getValidAccessToken(account.id, provider)
                        microsoftGraph.modifyMessage(token, message.providerMessageId, action)
                    }
                    else -> {
                        val creds = credentialStore.getImapCredentials(account.id) ?: return@runCatching
                        imapSmtp.modifyMessage(creds, message.providerMessageId, action)
                    }
                }
            }
        }
    }

    suspend fun snoozeMessage(messageId: String, durationMs: Long = 4 * 60 * 60 * 1000L) {
        messageDao.setSnoozedUntil(messageId, System.currentTimeMillis() + durationMs)
    }

    suspend fun unsnoozeMessage(messageId: String) {
        messageDao.setSnoozedUntil(messageId, null)
    }

    suspend fun saveDraft(
        draftId: String?,
        accountId: String,
        serverDraftId: String?,
        threadId: String?,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        bodyHtml: String,
        inReplyTo: String?,
        references: String?,
        attachmentsJson: String,
        attachments: List<DraftAttachmentRef>,
        syncToServer: Boolean = false
    ): DraftEntity = withContext(Dispatchers.IO) {
        val id = draftId ?: "draft_${UUID.randomUUID()}"
        var resolvedServerDraftId = serverDraftId

        if (syncToServer) {
            val account = accountDao.getAccountById(accountId)
            if (account != null) {
                val provider = EmailProviderType.fromId(account.provider)
                runCatching {
                    resolvedServerDraftId = when (provider) {
                        EmailProviderType.GMAIL -> {
                            val token = oauthManager.getValidAccessToken(account.id, provider)
                            gmailApi.saveDraft(
                                token, serverDraftId, account.email, account.displayName,
                                to, cc, bcc, subject, bodyHtml, inReplyTo, references, threadId, attachments
                            )
                        }
                        EmailProviderType.OUTLOOK -> {
                            val token = oauthManager.getValidAccessToken(account.id, provider)
                            microsoftGraph.saveDraft(
                                token, serverDraftId, to, cc, bcc, subject, bodyHtml, attachments
                            )
                        }
                        else -> {
                            val creds = credentialStore.getImapCredentials(account.id)
                            if (creds != null) {
                                imapSmtp.saveDraft(
                                    creds, account.email, account.displayName,
                                    to, cc, bcc, subject, bodyHtml, inReplyTo, references, attachments
                                )
                            } else serverDraftId
                        }
                    }
                }
            }
        }

        val entity = DraftEntity(
            id = id,
            accountId = accountId,
            serverDraftId = resolvedServerDraftId,
            threadId = threadId,
            toRecipients = to,
            ccRecipients = cc,
            bccRecipients = bcc,
            subject = subject,
            bodyHtml = bodyHtml,
            inReplyTo = inReplyTo,
            references = references,
            attachmentsJson = attachmentsJson,
            updatedAtMs = System.currentTimeMillis(),
            isDirty = !syncToServer
        )
        draftDao.upsertDraft(entity)
        entity
    }

    suspend fun deleteDraft(draft: DraftEntity) = withContext(Dispatchers.IO) {
        draftDao.deleteDraft(draft.id)
        if (!draft.serverDraftId.isNullOrBlank()) {
            val account = accountDao.getAccountById(draft.accountId) ?: return@withContext
            val provider = EmailProviderType.fromId(account.provider)
            runCatching {
                when (provider) {
                    EmailProviderType.GMAIL -> {
                        val token = oauthManager.getValidAccessToken(account.id, provider)
                        gmailApi.deleteDraft(token, draft.serverDraftId)
                    }
                    EmailProviderType.OUTLOOK -> {
                        val token = oauthManager.getValidAccessToken(account.id, provider)
                        microsoftGraph.deleteDraft(token, draft.serverDraftId)
                    }
                    else -> Unit
                }
            }
        }
    }

    suspend fun sendEmail(
        fromAccountId: String,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        inReplyTo: String?,
        references: String?,
        threadId: String?,
        attachments: List<DraftAttachmentRef>,
        localDraftId: String?,
        serverDraftId: String?
    ) = withContext(Dispatchers.IO) {
        val account = accountDao.getAccountById(fromAccountId)
            ?: throw IllegalStateException("Sending account not found")
        val provider = EmailProviderType.fromId(account.provider)

        when (provider) {
            EmailProviderType.GMAIL -> {
                val token = oauthManager.getValidAccessToken(account.id, provider)
                gmailApi.sendMessage(
                    accessToken = token,
                    fromEmail = account.email,
                    fromName = account.displayName,
                    to = to,
                    cc = cc,
                    bcc = bcc,
                    subject = subject,
                    htmlBody = htmlBody,
                    inReplyTo = inReplyTo,
                    references = references,
                    threadId = threadId,
                    attachments = attachments,
                    serverDraftId = serverDraftId
                )
            }
            EmailProviderType.OUTLOOK -> {
                val token = oauthManager.getValidAccessToken(account.id, provider)
                microsoftGraph.sendMessage(
                    accessToken = token,
                    to = to,
                    cc = cc,
                    bcc = bcc,
                    subject = subject,
                    htmlBody = htmlBody,
                    attachments = attachments,
                    serverDraftId = serverDraftId
                )
            }
            else -> {
                val creds = credentialStore.getImapCredentials(account.id)
                    ?: throw IllegalStateException("Missing SMTP credentials for ${account.email}")
                imapSmtp.sendMessage(
                    creds = creds,
                    fromEmail = account.email,
                    fromName = account.displayName,
                    to = to,
                    cc = cc,
                    bcc = bcc,
                    subject = subject,
                    htmlBody = htmlBody,
                    inReplyTo = inReplyTo,
                    references = references,
                    attachments = attachments
                )
            }
        }

        if (!localDraftId.isNullOrBlank()) {
            draftDao.deleteDraft(localDraftId)
        }
    }

    private suspend fun fetchRemoteFolder(
        account: AccountEntity,
        folder: MailFolder,
        cachedMeta: Map<String, com.onemail.app.data.local.CachedMessageMeta>,
        syncWindowDays: Int,
        maxResults: Int
    ) =
        when (val provider = EmailProviderType.fromId(account.provider)) {
            EmailProviderType.GMAIL -> {
                val token = oauthManager.getValidAccessToken(account.id, provider)
                gmailApi.fetchFolderMessages(account.id, token, folder, cachedMeta, syncWindowDays, maxResults)
            }
            EmailProviderType.OUTLOOK -> {
                val token = oauthManager.getValidAccessToken(account.id, provider)
                microsoftGraph.fetchFolderMessages(account.id, token, folder, cachedMeta, syncWindowDays, maxResults)
            }
            else -> {
                val creds = credentialStore.getImapCredentials(account.id)
                    ?: throw IllegalStateException("Missing IMAP credentials")
                imapSmtp.fetchFolderMessages(account.id, creds, folder, cachedMeta, syncWindowDays, maxResults)
            }
        }
}
