package com.onemail.app.data.remote

import android.content.Context
import android.util.Base64
import com.onemail.app.data.local.AttachmentEntity
import com.onemail.app.data.local.CachedMessageMeta
import com.onemail.app.data.local.MessageEntity
import com.onemail.app.data.model.DraftAttachmentRef
import com.onemail.app.data.model.EmailAddress
import com.onemail.app.data.model.MailFolder
import com.onemail.app.util.EmailHtmlSanitizer
import com.onemail.app.util.MimeUtils
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

data class FolderSyncPayload(
    val messages: List<MessageEntity>,
    val attachments: List<AttachmentEntity>,
    val flagUpdates: List<FlagUpdate> = emptyList(),
    val activeIdsInFolder: Set<String> = emptySet()
)

data class FlagUpdate(
    val compositeId: String,
    val isUnread: Boolean,
    val isStarred: Boolean
)

@Singleton
class GmailApiService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val baseUrl = "https://gmail.googleapis.com/gmail/v1/users/me"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchFolderMessages(
        accountId: String,
        accessToken: String,
        folder: MailFolder,
        cachedMeta: Map<String, CachedMessageMeta> = emptyMap(),
        syncWindowDays: Int = 60,
        maxResults: Int = 60
    ): FolderSyncPayload = withContext(Dispatchers.IO) {
        if (folder == MailFolder.DRAFTS) {
            return@withContext fetchDrafts(accountId, accessToken, maxResults.coerceAtMost(30))
        }

        val urlBuilder = StringBuilder("$baseUrl/messages?maxResults=$maxResults")
        val daysQuery = "newer_than:${syncWindowDays.coerceAtLeast(1)}d"
        when (folder) {
            MailFolder.INBOX -> urlBuilder.append("&labelIds=INBOX&q=").append(URLEncoder.encode(daysQuery, "UTF-8"))
            MailFolder.STARRED -> urlBuilder.append("&labelIds=STARRED")
            MailFolder.SENT -> urlBuilder.append("&labelIds=SENT&q=").append(URLEncoder.encode(daysQuery, "UTF-8"))
            MailFolder.TRASH -> urlBuilder.append("&labelIds=TRASH&q=").append(URLEncoder.encode(daysQuery, "UTF-8"))
            MailFolder.ARCHIVE -> urlBuilder.append("&q=").append(URLEncoder.encode("-in:inbox -in:trash -in:spam -in:drafts $daysQuery", "UTF-8"))
            MailFolder.DRAFTS -> Unit
        }

        val listJson = getJson(urlBuilder.toString(), accessToken)
        val refs = listJson["messages"]?.jsonArray ?: JsonArray(emptyList())
        val activeIds = mutableSetOf<String>()
        val flagUpdates = mutableListOf<FlagUpdate>()

        val details = coroutineScope {
            refs.map { item ->
                val id = item.jsonObject["id"]?.jsonPrimitive?.content.orEmpty()
                val compositeId = "${accountId}::$id"
                if (id.isNotBlank()) activeIds.add(compositeId)
                val cached = cachedMeta[id]
                async {
                    if (id.isBlank()) null
                    else if (cached != null && cached.hasBody) {
                        // Fast incremental flag-only check (tiny payload)
                        runCatching {
                            val minJson = getJson("$baseUrl/messages/$id?format=minimal&fields=id,labelIds", accessToken)
                            val labels = minJson["labelIds"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()
                            FlagUpdate(
                                compositeId = compositeId,
                                isUnread = labels.contains("UNREAD"),
                                isStarred = labels.contains("STARRED")
                            )
                        }.getOrNull()?.let { flagUpdates.add(it) }
                        null
                    } else {
                        runCatching {
                            val msgJson = getJson("$baseUrl/messages/$id?format=full", accessToken)
                            parseMessage(accountId, msgJson, folder)
                        }.getOrNull()
                    }
                }
            }.awaitAll().filterNotNull()
        }

        FolderSyncPayload(
            messages = details.map { it.first },
            attachments = details.flatMap { it.second },
            flagUpdates = flagUpdates,
            activeIdsInFolder = activeIds
        )
    }

    private suspend fun fetchDrafts(
        accountId: String,
        accessToken: String,
        maxResults: Int
    ): FolderSyncPayload = coroutineScope {
        val listJson = getJson("$baseUrl/drafts?maxResults=$maxResults", accessToken)
        val refs = listJson["drafts"]?.jsonArray ?: JsonArray(emptyList())

        val details = refs.map { item ->
            val draftId = item.jsonObject["id"]?.jsonPrimitive?.content.orEmpty()
            async {
                if (draftId.isBlank()) null
                else runCatching {
                    val draftJson = getJson("$baseUrl/drafts/$draftId?format=full", accessToken)
                    val msgObj = draftJson["message"]?.jsonObject ?: return@runCatching null
                    parseMessage(accountId, msgObj, MailFolder.DRAFTS, draftId)
                }.getOrNull()
            }
        }.awaitAll().filterNotNull()

        FolderSyncPayload(
            messages = details.map { it.first },
            attachments = details.flatMap { it.second }
        )
    }

    suspend fun fetchThread(
        accountId: String,
        accessToken: String,
        threadId: String
    ): FolderSyncPayload = withContext(Dispatchers.IO) {
        val threadJson = getJson("$baseUrl/threads/$threadId?format=full", accessToken)
        val msgs = threadJson["messages"]?.jsonArray ?: JsonArray(emptyList())
        val parsed = msgs.map { parseMessage(accountId, it.jsonObject, null) }
        FolderSyncPayload(
            messages = parsed.map { it.first },
            attachments = parsed.flatMap { it.second }
        )
    }

    suspend fun downloadAttachment(
        accessToken: String,
        providerMessageId: String,
        providerAttachmentId: String
    ): ByteArray = withContext(Dispatchers.IO) {
        val attJson = getJson(
            "$baseUrl/messages/$providerMessageId/attachments/$providerAttachmentId",
            accessToken
        )
        val data = attJson["data"]?.jsonPrimitive?.content.orEmpty()
        Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP)
    }

    suspend fun sendMessage(
        accessToken: String,
        fromEmail: String,
        fromName: String,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        inReplyTo: String?,
        references: String?,
        threadId: String?,
        attachments: List<DraftAttachmentRef>,
        serverDraftId: String? = null
    ) = withContext(Dispatchers.IO) {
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
        val raw = MimeUtils.mimeMessageToBase64Url(mime)
        val payload = buildJsonObject {
            put("raw", raw)
            if (!threadId.isNullOrBlank()) put("threadId", threadId)
        }
        postJson("$baseUrl/messages/send", accessToken, payload.toString())

        if (!serverDraftId.isNullOrBlank()) {
            runCatching { deleteDraft(accessToken, serverDraftId) }
        }
    }

    suspend fun saveDraft(
        accessToken: String,
        existingServerDraftId: String?,
        fromEmail: String,
        fromName: String,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        inReplyTo: String?,
        references: String?,
        threadId: String?,
        attachments: List<DraftAttachmentRef>
    ): String = withContext(Dispatchers.IO) {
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
        val raw = MimeUtils.mimeMessageToBase64Url(mime)
        val payload = buildJsonObject {
            put("message", buildJsonObject {
                put("raw", raw)
                if (!threadId.isNullOrBlank()) put("threadId", threadId)
            })
        }

        val resp = if (!existingServerDraftId.isNullOrBlank()) {
            putJson("$baseUrl/drafts/$existingServerDraftId", accessToken, payload.toString())
        } else {
            postJson("$baseUrl/drafts", accessToken, payload.toString())
        }
        resp["id"]?.jsonPrimitive?.content.orEmpty()
    }

    suspend fun deleteDraft(accessToken: String, serverDraftId: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/drafts/$serverDraftId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                throw IllegalStateException("Failed deleting Gmail draft (${resp.code})")
            }
        }
    }

    suspend fun modifyMessage(
        accessToken: String,
        providerMessageId: String,
        action: RemoteMailAction
    ) = withContext(Dispatchers.IO) {
        when (action) {
            RemoteMailAction.TRASH -> {
                postJson("$baseUrl/messages/$providerMessageId/trash", accessToken, "{}")
                return@withContext
            }
            RemoteMailAction.UNTRASH -> {
                postJson("$baseUrl/messages/$providerMessageId/untrash", accessToken, "{}")
                return@withContext
            }
            else -> Unit
        }

        val addLabels = mutableListOf<String>()
        val removeLabels = mutableListOf<String>()
        when (action) {
            RemoteMailAction.MARK_READ -> removeLabels.add("UNREAD")
            RemoteMailAction.MARK_UNREAD -> addLabels.add("UNREAD")
            RemoteMailAction.STAR -> addLabels.add("STARRED")
            RemoteMailAction.UNSTAR -> removeLabels.add("STARRED")
            RemoteMailAction.ARCHIVE -> removeLabels.add("INBOX")
            RemoteMailAction.UNARCHIVE -> addLabels.add("INBOX")
            else -> Unit
        }

        val body = buildJsonObject {
            putJsonArray("addLabelIds") { addLabels.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
            putJsonArray("removeLabelIds") { removeLabels.forEach { add(kotlinx.serialization.json.JsonPrimitive(it)) } }
        }
        postJson("$baseUrl/messages/$providerMessageId/modify", accessToken, body.toString())
    }

    private fun parseMessage(
        accountId: String,
        msgObj: JsonObject,
        forcedFolder: MailFolder?,
        draftId: String? = null
    ): Pair<MessageEntity, List<AttachmentEntity>> {
        val providerMsgId = msgObj["id"]?.jsonPrimitive?.content.orEmpty()
        val threadId = msgObj["threadId"]?.jsonPrimitive?.content ?: providerMsgId
        val snippet = msgObj["snippet"]?.jsonPrimitive?.content.orEmpty()
        val internalDate = msgObj["internalDate"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
        val labelIds = msgObj["labelIds"]?.jsonArray?.mapNotNull { it.jsonPrimitive.content } ?: emptyList()

        val payload = msgObj["payload"]?.jsonObject
        val headers = payload?.get("headers")?.jsonArray ?: JsonArray(emptyList())

        fun header(name: String): String =
            headers.firstOrNull {
                it.jsonObject["name"]?.jsonPrimitive?.content.equals(name, ignoreCase = true)
            }?.jsonObject?.get("value")?.jsonPrimitive?.content.orEmpty()

        val from = MimeUtils.parseAddressHeader(header("From"))
        val toList = MimeUtils.parseAddressList(header("To"))
        val ccList = MimeUtils.parseAddressList(header("Cc"))
        val bccList = MimeUtils.parseAddressList(header("Bcc"))
        val subject = header("Subject").ifBlank { "(No subject)" }
        val dateStr = header("Date")
        val dateEpochMs = parseRfc2822Date(dateStr) ?: internalDate
        val (unsubUrlHeader, unsubMailto) = MimeUtils.parseListUnsubscribe(header("List-Unsubscribe"))

        val extracted = ExtractedContent()
        extractParts(accountId, "${accountId}::$providerMsgId", payload, extracted)

        val sanitizedHtml = EmailHtmlSanitizer.sanitize(extracted.htmlBuilder.toString())
        val plainText = extracted.textBuilder.toString().ifBlank {
            EmailHtmlSanitizer.extractPlainText(sanitizedHtml)
        }
        val unsubUrl = unsubUrlHeader ?: EmailHtmlSanitizer.extractUnsubscribeLinkFromHtml(sanitizedHtml)

        val folder = forcedFolder?.id ?: when {
            labelIds.contains("TRASH") -> MailFolder.TRASH.id
            labelIds.contains("DRAFT") -> MailFolder.DRAFTS.id
            labelIds.contains("SENT") && !labelIds.contains("INBOX") -> MailFolder.SENT.id
            labelIds.contains("INBOX") -> MailFolder.INBOX.id
            else -> MailFolder.ARCHIVE.id
        }

        val entity = MessageEntity(
            id = "${accountId}::$providerMsgId",
            accountId = accountId,
            threadId = threadId,
            providerMessageId = providerMsgId,
            folder = folder,
            fromName = from.name,
            fromEmail = from.email,
            toJson = MimeUtils.encodeAddressList(toList),
            ccJson = MimeUtils.encodeAddressList(ccList),
            bccJson = MimeUtils.encodeAddressList(bccList),
            subject = subject,
            snippet = snippet.ifBlank { plainText.take(140) },
            htmlBody = sanitizedHtml,
            textBody = plainText,
            dateEpochMs = dateEpochMs,
            isUnread = labelIds.contains("UNREAD"),
            isStarred = labelIds.contains("STARRED"),
            hasAttachments = extracted.attachments.any { !it.isInline },
            labelsJson = MimeUtils.encodeStringList(labelIds),
            messageIdHeader = header("Message-ID"),
            inReplyToHeader = header("In-Reply-To"),
            referencesHeader = header("References"),
            unsubscribeUrl = unsubUrl,
            unsubscribeMailto = unsubMailto,
            isDraft = draftId != null || labelIds.contains("DRAFT"),
            draftServerId = draftId,
            isCalendarInvite = extracted.hasCalendarInvite
        )
        return entity to extracted.attachments
    }

    private class ExtractedContent {
        val htmlBuilder = StringBuilder()
        val textBuilder = StringBuilder()
        val attachments = mutableListOf<AttachmentEntity>()
        var hasCalendarInvite = false
    }

    private fun extractParts(
        accountId: String,
        compositeMsgId: String,
        part: JsonObject?,
        acc: ExtractedContent
    ) {
        if (part == null) return
        val mimeType = part["mimeType"]?.jsonPrimitive?.content.orEmpty().lowercase()
        val filename = part["filename"]?.jsonPrimitive?.content.orEmpty()
        val bodyObj = part["body"]?.jsonObject
        val attachmentId = bodyObj?.get("attachmentId")?.jsonPrimitive?.content
        val data = bodyObj?.get("data")?.jsonPrimitive?.content
        val size = bodyObj?.get("size")?.jsonPrimitive?.longOrNull ?: 0L
        val headers = part["headers"]?.jsonArray ?: JsonArray(emptyList())

        fun partHeader(name: String): String =
            headers.firstOrNull {
                it.jsonObject["name"]?.jsonPrimitive?.content.equals(name, ignoreCase = true)
            }?.jsonObject?.get("value")?.jsonPrimitive?.content.orEmpty()

        if (mimeType == "text/calendar" || filename.endsWith(".ics", ignoreCase = true)) {
            acc.hasCalendarInvite = true
        }

        val disposition = partHeader("Content-Disposition").lowercase()
        val cid = partHeader("Content-ID").trim('<', '>')

        if (!attachmentId.isNullOrBlank() && (filename.isNotBlank() || cid.isNotBlank() || mimeType.startsWith("image/"))) {
            acc.attachments.add(
                AttachmentEntity(
                    id = "${compositeMsgId}::$attachmentId",
                    messageId = compositeMsgId,
                    accountId = accountId,
                    filename = filename.ifBlank { cid.ifBlank { "inline_image" } },
                    mimeType = mimeType.ifBlank { "application/octet-stream" },
                    sizeBytes = size,
                    providerAttachmentId = attachmentId,
                    isInline = disposition.contains("inline") || cid.isNotBlank(),
                    contentId = cid.ifBlank { null }
                )
            )
        } else if (mimeType == "text/html" && !data.isNullOrBlank()) {
            acc.htmlBuilder.append(decodeBase64Url(data))
        } else if (mimeType == "text/plain" && !data.isNullOrBlank()) {
            acc.textBuilder.append(decodeBase64Url(data))
        }

        part["parts"]?.jsonArray?.forEach { child ->
            extractParts(accountId, compositeMsgId, child.jsonObject, acc)
        }
    }

    private fun decodeBase64Url(data: String): String =
        String(Base64.decode(data, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)

    private fun parseRfc2822Date(raw: String): Long? {
        if (raw.isBlank()) return null
        return runCatching {
            ZonedDateTime.parse(raw.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli()
        }.getOrNull()
    }

    private fun getJson(url: String, accessToken: String): JsonObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gmail API error (${resp.code})")
            }
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun postJson(url: String, accessToken: String, jsonBody: String): JsonObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .post(jsonBody.toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gmail API write error (${resp.code})")
            }
            return if (body.isBlank()) buildJsonObject {} else json.parseToJsonElement(body).jsonObject
        }
    }

    private fun putJson(url: String, accessToken: String, jsonBody: String): JsonObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .put(jsonBody.toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gmail API update error (${resp.code})")
            }
            return if (body.isBlank()) buildJsonObject {} else json.parseToJsonElement(body).jsonObject
        }
    }
}
