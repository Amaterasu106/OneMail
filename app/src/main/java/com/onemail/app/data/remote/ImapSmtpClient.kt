package com.onemail.app.data.remote

import android.content.Context
import com.onemail.app.data.local.AttachmentEntity
import com.onemail.app.data.local.CachedMessageMeta
import com.onemail.app.data.local.MessageEntity
import com.onemail.app.data.model.DraftAttachmentRef
import com.onemail.app.data.model.EmailAddress
import com.onemail.app.data.model.ImapConfigInput
import com.onemail.app.data.model.MailFolder
import com.onemail.app.data.model.TlsMode
import com.onemail.app.data.security.ImapSmtpCredentials
import com.onemail.app.util.EmailHtmlSanitizer
import com.onemail.app.util.MimeUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import jakarta.mail.FetchProfile
import jakarta.mail.Flags
import jakarta.mail.Folder
import jakarta.mail.Message
import jakarta.mail.Multipart
import jakarta.mail.Part
import jakarta.mail.Session
import jakarta.mail.Store
import jakarta.mail.UIDFolder
import jakarta.mail.event.MessageCountAdapter
import jakarta.mail.event.MessageCountEvent
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeUtility
import jakarta.mail.search.ComparisonTerm
import jakarta.mail.search.FlagTerm
import jakarta.mail.search.ReceivedDateTerm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.eclipse.angus.mail.imap.IMAPFolder
import java.io.ByteArrayOutputStream
import java.util.Date
import java.util.Properties
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ImapSmtpClient @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val resolvedFolderCache = ConcurrentHashMap<String, String>()
    private inline fun <T> withMailClassLoader(block: () -> T): T {
        val current = Thread.currentThread().contextClassLoader
        return try {
            Thread.currentThread().contextClassLoader = ImapSmtpClient::class.java.classLoader
            block()
        } finally {
            Thread.currentThread().contextClassLoader = current
        }
    }

    suspend fun testConnection(config: ImapConfigInput): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            withMailClassLoader {
                val imapCreds = ImapSmtpCredentials(
                    imapHost = config.imapHost.trim(),
                    imapPort = config.imapPort,
                    imapTls = config.imapTls,
                    smtpHost = config.smtpHost.trim(),
                    smtpPort = config.smtpPort,
                    smtpTls = config.smtpTls,
                    username = config.username.trim(),
                    password = config.password
                )

                // 1. Verify IMAP login
                val store = connectImapStore(imapCreds)
                store.close()

                // 2. Verify SMTP login
                val smtpProtocol = if (imapCreds.smtpTls == TlsMode.SSL_TLS) "smtps" else "smtp"
                val smtpSession = createSmtpSession(imapCreds)
                val transport = smtpSession.getTransport(smtpProtocol)
                try {
                    transport.connect(imapCreds.smtpHost, imapCreds.smtpPort, imapCreds.username, imapCreds.password)
                } finally {
                    runCatching { transport.close() }
                }
            }
        }
    }

    suspend fun fetchFolderMessages(
        accountId: String,
        creds: ImapSmtpCredentials,
        folder: MailFolder,
        cachedMeta: Map<String, CachedMessageMeta> = emptyMap(),
        syncWindowDays: Int = 60,
        maxResults: Int = 100
    ): FolderSyncPayload = withContext(Dispatchers.IO) {
        withMailClassLoader {
            val store = connectImapStore(creds)
            try {
                val targetFolder = resolveImapFolder(store, folder, accountId)
                    ?: return@withMailClassLoader FolderSyncPayload(emptyList(), emptyList())

                targetFolder.open(Folder.READ_ONLY)
                try {
                    val rawMessages = when (folder) {
                        MailFolder.STARRED -> {
                            targetFolder.search(FlagTerm(Flags(Flags.Flag.FLAGGED), true))
                        }
                        MailFolder.DRAFTS -> {
                            val total = targetFolder.messageCount
                            if (total <= 0) emptyArray()
                            else targetFolder.getMessages((total - maxResults + 1).coerceAtLeast(1), total)
                        }
                        else -> {
                            val cutoff = Date(System.currentTimeMillis() - syncWindowDays.coerceAtLeast(1) * 86_400_000L)
                            val searched = runCatching {
                                targetFolder.search(ReceivedDateTerm(ComparisonTerm.GE, cutoff))
                            }.getOrNull()
                            if (searched != null && searched.isNotEmpty()) {
                                searched
                            } else {
                                val total = targetFolder.messageCount
                                if (total <= 0) emptyArray()
                                else targetFolder.getMessages((total - maxResults + 1).coerceAtLeast(1), total)
                            }
                        }
                    }

                    if (rawMessages.isEmpty()) {
                        return@withMailClassLoader FolderSyncPayload(emptyList(), emptyList())
                    }

                    val newestSlice = rawMessages.reversed().take(maxResults).toTypedArray()

                    // Single batch FETCH for ENVELOPE + FLAGS + UID (sub-second!)
                    val fp = FetchProfile().apply {
                        add(FetchProfile.Item.FLAGS)
                        add(UIDFolder.FetchProfileItem.UID)
                        add(FetchProfile.Item.ENVELOPE)
                    }
                    targetFolder.fetch(newestSlice, fp)

                    val uidFolder = targetFolder as? UIDFolder
                    val mailboxName = targetFolder.fullName
                    val parsedMessages = mutableListOf<MessageEntity>()
                    val parsedAttachments = mutableListOf<AttachmentEntity>()
                    val flagUpdates = mutableListOf<FlagUpdate>()
                    val activeIds = mutableSetOf<String>()

                    var fullBodyCount = 0
                    for (msg in newestSlice) {
                        val uid = uidFolder?.getUID(msg) ?: msg.messageNumber.toLong()
                        val providerMsgId = "$mailboxName::$uid"
                        val compositeId = "${accountId}::$providerMsgId"
                        activeIds.add(compositeId)

                        val isUnread = !msg.isSet(Flags.Flag.SEEN)
                        val isStarred = msg.isSet(Flags.Flag.FLAGGED)
                        val cached = cachedMeta[providerMsgId]

                        if (cached != null) {
                            if (cached.isUnread != isUnread || cached.isStarred != isStarred) {
                                flagUpdates.add(FlagUpdate(compositeId, isUnread, isStarred))
                            }
                            continue
                        }

                        // Hydrate full MIME body immediately for top 4 newest emails;
                        // remaining headers load instantly from ENVELOPE and hydrate on-demand on tap.
                        if (fullBodyCount < 4) {
                            fullBodyCount++
                            val (entity, atts) = parseImapMessage(
                                accountId = accountId,
                                compositeId = compositeId,
                                providerMsgId = providerMsgId,
                                mailboxName = mailboxName,
                                uid = uid,
                                folder = folder,
                                message = msg
                            )
                            parsedMessages.add(entity)
                            parsedAttachments.addAll(atts)
                        } else {
                            parsedMessages.add(
                                parseEnvelopeSummary(
                                    accountId = accountId,
                                    compositeId = compositeId,
                                    providerMsgId = providerMsgId,
                                    folder = folder,
                                    message = msg
                                )
                            )
                        }
                    }

                    FolderSyncPayload(
                        messages = parsedMessages,
                        attachments = parsedAttachments,
                        flagUpdates = flagUpdates,
                        activeIdsInFolder = activeIds
                    )
                } finally {
                    runCatching { targetFolder.close(false) }
                }
            } finally {
                runCatching { store.close() }
            }
        }
    }

    /**
     * Fetches and parses the full MIME body + attachments for a single IMAP message on demand.
     */
    suspend fun fetchSingleMessage(
        accountId: String,
        creds: ImapSmtpCredentials,
        providerMessageId: String,
        folder: MailFolder
    ): FolderSyncPayload? = withContext(Dispatchers.IO) {
        withMailClassLoader {
            val parts = providerMessageId.split("::")
            if (parts.size < 2) return@withMailClassLoader null
            val mailboxName = parts[0]
            val uid = parts[1].toLongOrNull() ?: return@withMailClassLoader null

            val store = connectImapStore(creds)
            try {
                val imapFolder = store.getFolder(mailboxName)
                if (!imapFolder.exists()) return@withMailClassLoader null
                imapFolder.open(Folder.READ_ONLY)
                try {
                    val uidFolder = imapFolder as? UIDFolder ?: return@withMailClassLoader null
                    val msg = uidFolder.getMessageByUID(uid) ?: return@withMailClassLoader null
                    val compositeId = "${accountId}::$providerMessageId"
                    val (entity, atts) = parseImapMessage(
                        accountId = accountId,
                        compositeId = compositeId,
                        providerMsgId = providerMessageId,
                        mailboxName = mailboxName,
                        uid = uid,
                        folder = folder,
                        message = msg
                    )
                    FolderSyncPayload(messages = listOf(entity), attachments = atts)
                } finally {
                    runCatching { imapFolder.close(false) }
                }
            } finally {
                runCatching { store.close() }
            }
        }
    }

    /**
     * Listens for new mail push events via IMAP IDLE (RFC 2177) when supported by the server.
     * Returns true if new mail arrived before timeout.
     */
    suspend fun awaitNewMailWithIdle(creds: ImapSmtpCredentials): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            withMailClassLoader {
                val store = connectImapStore(creds)
                try {
                    val inbox = store.getFolder("INBOX") as? IMAPFolder ?: return@withMailClassLoader false
                    inbox.open(Folder.READ_ONLY)
                    var arrived = false
                    inbox.addMessageCountListener(object : MessageCountAdapter() {
                        override fun messagesAdded(e: MessageCountEvent) {
                            arrived = true
                        }
                    })
                    try {
                        inbox.idle(true)
                    } finally {
                        runCatching { inbox.close(false) }
                    }
                    arrived
                } finally {
                    runCatching { store.close() }
                }
            }
        }.getOrDefault(false)
    }

    suspend fun downloadAttachment(
        creds: ImapSmtpCredentials,
        providerAttachmentId: String
    ): ByteArray = withContext(Dispatchers.IO) {
        withMailClassLoader {
            // Format: mailboxName::uid::attachmentIndex
            val parts = providerAttachmentId.split("::")
            require(parts.size >= 3) { "Invalid IMAP attachment identifier" }
            val mailboxName = parts[0]
            val uid = parts[1].toLong()
            val targetIndex = parts[2].toInt()

            val store = connectImapStore(creds)
            try {
                val folder = store.getFolder(mailboxName)
                folder.open(Folder.READ_ONLY)
                try {
                    val uidFolder = folder as? UIDFolder
                        ?: throw IllegalStateException("Server does not support IMAP UIDs")
                    val msg = uidFolder.getMessageByUID(uid)
                        ?: throw IllegalStateException("Message no longer exists on server")

                    val collected = mutableListOf<Part>()
                    collectAttachmentParts(msg, collected)
                    val target = collected.getOrNull(targetIndex)
                        ?: throw IllegalStateException("Attachment not found in message")

                    val baos = ByteArrayOutputStream()
                    target.inputStream.use { it.copyTo(baos) }
                    baos.toByteArray()
                } finally {
                    runCatching { folder.close(false) }
                }
            } finally {
                runCatching { store.close() }
            }
        }
    }

    suspend fun sendMessage(
        creds: ImapSmtpCredentials,
        fromEmail: String,
        fromName: String,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        inReplyTo: String?,
        references: String?,
        attachments: List<DraftAttachmentRef>
    ) = withContext(Dispatchers.IO) {
        withMailClassLoader {
            val smtpSession = createSmtpSession(creds)
            val mime = MimeUtils.buildMimeMessage(
                context = context,
                fromEmail = fromEmail,
                fromName = fromName,
                to = to,
                cc = cc,
                bcc = bcc,
                subject = subject,
                htmlBody = htmlBody,
                inReplyTo = inReplyTo,
                references = references,
                attachments = attachments,
                session = smtpSession
            )

            val smtpProtocol = if (creds.smtpTls == TlsMode.SSL_TLS) "smtps" else "smtp"
            val transport = smtpSession.getTransport(smtpProtocol)
            try {
                transport.connect(creds.smtpHost, creds.smtpPort, creds.username, creds.password)
                transport.sendMessage(mime, mime.allRecipients)
            } finally {
                runCatching { transport.close() }
            }

            // Append sent copy to IMAP Sent folder if available
            runCatching {
                val store = connectImapStore(creds)
                try {
                    val sentFolder = resolveImapFolder(store, MailFolder.SENT)
                    if (sentFolder != null && sentFolder.exists()) {
                        mime.setFlag(Flags.Flag.SEEN, true)
                        sentFolder.appendMessages(arrayOf(mime))
                    }
                } finally {
                    runCatching { store.close() }
                }
            }
        }
    }

    suspend fun saveDraft(
        creds: ImapSmtpCredentials,
        fromEmail: String,
        fromName: String,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        inReplyTo: String?,
        references: String?,
        attachments: List<DraftAttachmentRef>
    ): String? = withContext(Dispatchers.IO) {
        withMailClassLoader {
            val store = connectImapStore(creds)
            try {
                val draftsFolder = resolveImapFolder(store, MailFolder.DRAFTS) ?: return@withMailClassLoader null
                if (!draftsFolder.exists()) return@withMailClassLoader null
                val mime = MimeUtils.buildMimeMessage(
                    context = context,
                    fromEmail = fromEmail,
                    fromName = fromName,
                    to = to,
                    cc = cc,
                    bcc = bcc,
                    subject = subject,
                    htmlBody = htmlBody,
                    inReplyTo = inReplyTo,
                    references = references,
                    attachments = attachments
                )
                mime.setFlag(Flags.Flag.DRAFT, true)
                mime.setFlag(Flags.Flag.SEEN, true)
                draftsFolder.appendMessages(arrayOf(mime))
                mime.messageID
            } finally {
                runCatching { store.close() }
            }
        }
    }

    suspend fun modifyMessage(
        creds: ImapSmtpCredentials,
        providerMessageId: String,
        action: RemoteMailAction
    ) = withContext(Dispatchers.IO) {
        withMailClassLoader {
            val parts = providerMessageId.split("::")
            if (parts.size < 2) return@withMailClassLoader
            val mailboxName = parts[0]
            val uid = parts[1].toLongOrNull() ?: return@withMailClassLoader

            val store = connectImapStore(creds)
            try {
                val sourceFolder = store.getFolder(mailboxName)
                sourceFolder.open(Folder.READ_WRITE)
                try {
                    val uidFolder = sourceFolder as? UIDFolder ?: return@withMailClassLoader
                    val msg = uidFolder.getMessageByUID(uid) ?: return@withMailClassLoader

                    when (action) {
                        RemoteMailAction.MARK_READ -> msg.setFlag(Flags.Flag.SEEN, true)
                        RemoteMailAction.MARK_UNREAD -> msg.setFlag(Flags.Flag.SEEN, false)
                        RemoteMailAction.STAR -> msg.setFlag(Flags.Flag.FLAGGED, true)
                        RemoteMailAction.UNSTAR -> msg.setFlag(Flags.Flag.FLAGGED, false)
                        RemoteMailAction.ARCHIVE -> moveMessage(store, sourceFolder, msg, MailFolder.ARCHIVE)
                        RemoteMailAction.TRASH -> moveMessage(store, sourceFolder, msg, MailFolder.TRASH)
                        RemoteMailAction.UNARCHIVE, RemoteMailAction.UNTRASH ->
                            moveMessage(store, sourceFolder, msg, MailFolder.INBOX)
                    }
                } finally {
                    runCatching { sourceFolder.close(true) }
                }
            } finally {
                runCatching { store.close() }
            }
        }
    }

    private fun moveMessage(store: Store, sourceFolder: Folder, msg: Message, target: MailFolder) {
        val destFolder = resolveImapFolder(store, target) ?: run {
            if (target == MailFolder.ARCHIVE) {
                store.getFolder("Archive").also {
                    if (!it.exists()) it.create(Folder.HOLDS_MESSAGES)
                }
            } else null
        } ?: return

        if (destFolder.fullName.equals(sourceFolder.fullName, ignoreCase = true)) return
        sourceFolder.copyMessages(arrayOf(msg), destFolder)
        msg.setFlag(Flags.Flag.DELETED, true)
    }

    private fun connectImapStore(creds: ImapSmtpCredentials): Store {
        val protocol = if (creds.imapTls == TlsMode.SSL_TLS) "imaps" else "imap"
        val props = Properties().apply {
            put("mail.store.protocol", protocol)
            put("mail.$protocol.host", creds.imapHost)
            put("mail.$protocol.port", creds.imapPort.toString())
            put("mail.$protocol.connectiontimeout", "10000")
            put("mail.$protocol.timeout", "15000")
            put("mail.$protocol.writetimeout", "12000")
            put("mail.$protocol.ssl.checkserveridentity", "true")
            put("mail.$protocol.ssl.protocols", "TLSv1.2 TLSv1.3")
            if (creds.imapTls == TlsMode.SSL_TLS) {
                put("mail.$protocol.ssl.enable", "true")
            } else if (creds.imapTls == TlsMode.STARTTLS) {
                put("mail.$protocol.starttls.enable", "true")
                put("mail.$protocol.starttls.required", "true")
            }
        }
        val session = Session.getInstance(props)
        val store = session.getStore(protocol)
        store.connect(creds.imapHost, creds.imapPort, creds.username, creds.password)
        return store
    }

    private fun createSmtpSession(creds: ImapSmtpCredentials): Session {
        val protocol = if (creds.smtpTls == TlsMode.SSL_TLS) "smtps" else "smtp"
        val props = Properties().apply {
            put("mail.transport.protocol", protocol)
            put("mail.$protocol.host", creds.smtpHost)
            put("mail.$protocol.port", creds.smtpPort.toString())
            put("mail.$protocol.auth", "true")
            put("mail.$protocol.connectiontimeout", "10000")
            put("mail.$protocol.timeout", "15000")
            put("mail.$protocol.writetimeout", "12000")
            put("mail.$protocol.ssl.checkserveridentity", "true")
            put("mail.$protocol.ssl.protocols", "TLSv1.2 TLSv1.3")
            if (creds.smtpTls == TlsMode.SSL_TLS) {
                put("mail.$protocol.ssl.enable", "true")
            } else if (creds.smtpTls == TlsMode.STARTTLS) {
                put("mail.$protocol.starttls.enable", "true")
                put("mail.$protocol.starttls.required", "true")
            }
        }
        return Session.getInstance(props)
    }

    private fun resolveImapFolder(
        store: Store,
        folder: MailFolder,
        cacheKeyPrefix: String = ""
    ): Folder? {
        if (folder == MailFolder.INBOX || folder == MailFolder.STARRED) {
            return store.getFolder("INBOX")
        }

        val cacheKey = if (cacheKeyPrefix.isNotBlank()) "$cacheKeyPrefix::${folder.id}" else ""
        if (cacheKey.isNotBlank()) {
            resolvedFolderCache[cacheKey]?.let { cachedName ->
                val f = store.getFolder(cachedName)
                if (runCatching { f.exists() }.getOrDefault(false)) return f
            }
        }

        val candidateNames = when (folder) {
            MailFolder.SENT -> listOf("Sent", "Sent Messages", "Sent Items", "INBOX.Sent", "[Gmail]/Sent Mail")
            MailFolder.DRAFTS -> listOf("Drafts", "INBOX.Drafts", "[Gmail]/Drafts")
            MailFolder.TRASH -> listOf("Trash", "Deleted Messages", "Deleted Items", "Bin", "INBOX.Trash", "[Gmail]/Trash")
            MailFolder.ARCHIVE -> listOf("Archive", "All Mail", "INBOX.Archive", "[Gmail]/All Mail")
            else -> listOf("INBOX")
        }

        val specialUseAttr = when (folder) {
            MailFolder.SENT -> "\\Sent"
            MailFolder.DRAFTS -> "\\Drafts"
            MailFolder.TRASH -> "\\Trash"
            MailFolder.ARCHIVE -> "\\Archive"
            else -> ""
        }

        // Fast single top-level LIST "%" instead of slow recursive LIST "*"
        val topFolders = runCatching { store.defaultFolder.list("%") }.getOrDefault(emptyArray())
        val gmailFolder = topFolders.firstOrNull { it.fullName.equals("[Gmail]", ignoreCase = true) }
        val inboxChildren = if (topFolders.none { it.name.equals("Sent", ignoreCase = true) }) {
            runCatching { store.getFolder("INBOX").list("%") }.getOrDefault(emptyArray())
        } else {
            emptyArray()
        }
        val gmailChildren = if (gmailFolder != null) {
            runCatching { gmailFolder.list("%") }.getOrDefault(emptyArray())
        } else {
            emptyArray()
        }
        val searchableFolders = topFolders + inboxChildren + gmailChildren

        val matched = if (specialUseAttr.isNotBlank()) {
            searchableFolders.firstOrNull { f ->
                val attrs = (f as? org.eclipse.angus.mail.imap.IMAPFolder)?.attributes ?: emptyArray()
                attrs.any { it.equals(specialUseAttr, ignoreCase = true) }
            }
        } else {
            null
        } ?: candidateNames.firstNotNullOfOrNull { name ->
            searchableFolders.firstOrNull {
                it.fullName.equals(name, ignoreCase = true) || it.name.equals(name, ignoreCase = true)
            }
        }

        if (matched != null && cacheKey.isNotBlank()) {
            resolvedFolderCache[cacheKey] = matched.fullName
        }
        return matched
    }

    private fun parseEnvelopeSummary(
        accountId: String,
        compositeId: String,
        providerMsgId: String,
        folder: MailFolder,
        message: Message
    ): MessageEntity {
        val fromAddr = (message.from?.firstOrNull() as? InternetAddress)?.let {
            EmailAddress(
                name = it.personal.orEmpty().ifBlank { it.address.orEmpty().substringBefore("@") },
                email = it.address.orEmpty()
            )
        } ?: EmailAddress(name = "Unknown", email = "")

        val toList = message.getRecipients(Message.RecipientType.TO)?.mapNotNull { addr ->
            (addr as? InternetAddress)?.let {
                EmailAddress(
                    name = it.personal.orEmpty().ifBlank { it.address.orEmpty().substringBefore("@") },
                    email = it.address.orEmpty()
                )
            }
        } ?: emptyList()

        val subject = runCatching { MimeUtility.decodeText(message.subject ?: "(No subject)") }
            .getOrDefault("(No subject)")
        val threadKey = MimeUtils.normalizeSubjectForThread(subject)

        return MessageEntity(
            id = compositeId,
            accountId = accountId,
            threadId = threadKey,
            providerMessageId = providerMsgId,
            folder = folder.id,
            fromName = fromAddr.name,
            fromEmail = fromAddr.email,
            toJson = MimeUtils.encodeAddressList(toList),
            subject = subject,
            snippet = "",
            htmlBody = "",
            textBody = "",
            dateEpochMs = (message.sentDate ?: message.receivedDate)?.time ?: System.currentTimeMillis(),
            isUnread = !message.isSet(Flags.Flag.SEEN),
            isStarred = message.isSet(Flags.Flag.FLAGGED),
            hasAttachments = false,
            labelsJson = MimeUtils.encodeStringList(listOf(folder.id)),
            isDraft = folder == MailFolder.DRAFTS
        )
    }

    private fun parseImapMessage(
        accountId: String,
        compositeId: String,
        providerMsgId: String,
        mailboxName: String,
        uid: Long,
        folder: MailFolder,
        message: Message
    ): Pair<MessageEntity, List<AttachmentEntity>> {
        val fromAddr = (message.from?.firstOrNull() as? InternetAddress)?.let {
            EmailAddress(
                name = it.personal.orEmpty().ifBlank { it.address.orEmpty().substringBefore("@") },
                email = it.address.orEmpty()
            )
        } ?: EmailAddress(name = "Unknown", email = "")

        fun recipientList(type: Message.RecipientType): List<EmailAddress> =
            message.getRecipients(type)?.mapNotNull { addr ->
                (addr as? InternetAddress)?.let {
                    EmailAddress(
                        name = it.personal.orEmpty().ifBlank { it.address.orEmpty().substringBefore("@") },
                        email = it.address.orEmpty()
                    )
                }
            } ?: emptyList()

        val subject = runCatching { MimeUtility.decodeText(message.subject ?: "(No subject)") }
            .getOrDefault("(No subject)")
        val messageIdHeader = message.getHeader("Message-ID")?.firstOrNull().orEmpty()
        val inReplyTo = message.getHeader("In-Reply-To")?.firstOrNull().orEmpty()
        val references = message.getHeader("References")?.firstOrNull().orEmpty()
        val (unsubUrlHeader, unsubMailto) = MimeUtils.parseListUnsubscribe(
            message.getHeader("List-Unsubscribe")?.firstOrNull()
        )

        val extracted = ImapExtractedContent()
        extractImapContent(message, extracted)

        val sanitizedHtml = EmailHtmlSanitizer.sanitize(extracted.htmlBuilder.toString())
        val plainText = extracted.textBuilder.toString().ifBlank {
            EmailHtmlSanitizer.extractPlainText(sanitizedHtml)
        }
        val unsubUrl = unsubUrlHeader ?: EmailHtmlSanitizer.extractUnsubscribeLinkFromHtml(sanitizedHtml)

        val threadKey = references.split(Regex("\\s+")).firstOrNull { it.isNotBlank() }
            ?: inReplyTo.ifBlank { null }
            ?: MimeUtils.normalizeSubjectForThread(subject)

        val attachments = extracted.attachmentParts.mapIndexed { index, part ->
            val fname = runCatching { MimeUtility.decodeText(part.fileName ?: "attachment_$index") }
                .getOrDefault("attachment_$index")
            val mimeType = part.contentType?.substringBefore(";")?.trim().orEmpty().ifBlank { "application/octet-stream" }
            val cid = part.getHeader("Content-ID")?.firstOrNull()?.trim('<', '>')
            AttachmentEntity(
                id = "${compositeId}::att::$index",
                messageId = compositeId,
                accountId = accountId,
                filename = fname,
                mimeType = mimeType,
                sizeBytes = part.size.toLong().coerceAtLeast(0L),
                providerAttachmentId = "$mailboxName::$uid::$index",
                isInline = Part.INLINE.equals(part.disposition, ignoreCase = true) || !cid.isNullOrBlank(),
                contentId = cid
            )
        }

        val entity = MessageEntity(
            id = compositeId,
            accountId = accountId,
            threadId = threadKey,
            providerMessageId = providerMsgId,
            folder = folder.id,
            fromName = fromAddr.name,
            fromEmail = fromAddr.email,
            toJson = MimeUtils.encodeAddressList(recipientList(Message.RecipientType.TO)),
            ccJson = MimeUtils.encodeAddressList(recipientList(Message.RecipientType.CC)),
            bccJson = MimeUtils.encodeAddressList(recipientList(Message.RecipientType.BCC)),
            subject = subject,
            snippet = plainText.replace(Regex("\\s+"), " ").take(140),
            htmlBody = sanitizedHtml,
            textBody = plainText,
            dateEpochMs = (message.sentDate ?: message.receivedDate)?.time ?: System.currentTimeMillis(),
            isUnread = !message.isSet(Flags.Flag.SEEN),
            isStarred = message.isSet(Flags.Flag.FLAGGED),
            hasAttachments = attachments.any { !it.isInline },
            labelsJson = MimeUtils.encodeStringList(listOf(folder.id)),
            messageIdHeader = messageIdHeader,
            inReplyToHeader = inReplyTo,
            referencesHeader = references,
            unsubscribeUrl = unsubUrl,
            unsubscribeMailto = unsubMailto,
            isDraft = folder == MailFolder.DRAFTS,
            isCalendarInvite = extracted.hasCalendarInvite
        )
        return entity to attachments
    }

    private class ImapExtractedContent {
        val htmlBuilder = StringBuilder()
        val textBuilder = StringBuilder()
        val attachmentParts = mutableListOf<Part>()
        var hasCalendarInvite = false
    }

    private fun extractImapContent(part: Part, acc: ImapExtractedContent) {
        val contentType = part.contentType.orEmpty().lowercase()
        val disposition = part.disposition.orEmpty()
        val hasFileName = !part.fileName.isNullOrBlank()

        if (contentType.startsWith("text/calendar") || part.fileName?.endsWith(".ics", ignoreCase = true) == true) {
            acc.hasCalendarInvite = true
        }

        val hasCid = !part.getHeader("Content-ID").isNullOrEmpty()
        if (Part.ATTACHMENT.equals(disposition, ignoreCase = true) ||
            ((hasFileName || hasCid || Part.INLINE.equals(disposition, ignoreCase = true)) &&
                !contentType.startsWith("text/plain") &&
                !contentType.startsWith("text/html") &&
                !contentType.startsWith("multipart/"))
        ) {
            acc.attachmentParts.add(part)
            return
        }

        val content = runCatching { part.content }.getOrNull() ?: return
        when (content) {
            is String -> {
                if (part.isMimeType("text/html")) acc.htmlBuilder.append(content)
                else if (part.isMimeType("text/plain")) acc.textBuilder.append(content)
            }
            is Multipart -> {
                for (i in 0 until content.count) {
                    extractImapContent(content.getBodyPart(i), acc)
                }
            }
        }
    }

    private fun collectAttachmentParts(part: Part, acc: MutableList<Part>) {
        val contentType = part.contentType.orEmpty().lowercase()
        val disposition = part.disposition.orEmpty()
        val hasFileName = !part.fileName.isNullOrBlank()
        val hasCid = !part.getHeader("Content-ID").isNullOrEmpty()
        if (Part.ATTACHMENT.equals(disposition, ignoreCase = true) ||
            ((hasFileName || hasCid || Part.INLINE.equals(disposition, ignoreCase = true)) &&
                !contentType.startsWith("text/plain") &&
                !contentType.startsWith("text/html") &&
                !contentType.startsWith("multipart/"))
        ) {
            acc.add(part)
            return
        }
        val content = runCatching { part.content }.getOrNull()
        if (content is Multipart) {
            for (i in 0 until content.count) {
                collectAttachmentParts(content.getBodyPart(i), acc)
            }
        }
    }
}
