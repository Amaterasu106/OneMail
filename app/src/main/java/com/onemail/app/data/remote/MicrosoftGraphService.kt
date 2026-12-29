package com.onemail.app.data.remote

import android.content.Context
import android.net.Uri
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
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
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
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

enum class RemoteMailAction {
    MARK_READ,
    MARK_UNREAD,
    STAR,
    UNSTAR,
    ARCHIVE,
    UNARCHIVE,
    TRASH,
    UNTRASH
}

@Singleton
class MicrosoftGraphService @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
    private val json: Json
) {
    private val baseUrl = "https://graph.microsoft.com/v1.0/me"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchFolderMessages(
        accountId: String,
        accessToken: String,
        folder: MailFolder,
        cachedMeta: Map<String, CachedMessageMeta> = emptyMap(),
        syncWindowDays: Int = 60,
        maxResults: Int = 60
    ): FolderSyncPayload = withContext(Dispatchers.IO) {
        val cutoffIso = Instant.now().minus(syncWindowDays.coerceAtLeast(1).toLong(), ChronoUnit.DAYS).toString()
        val dateFilter = URLEncoder.encode("receivedDateTime ge $cutoffIso", "UTF-8")
        val lightSelect = "id,isRead,flag"
        val lightUrl = when (folder) {
            MailFolder.INBOX -> "$baseUrl/mailFolders/inbox/messages?\$top=$maxResults&\$filter=$dateFilter&\$orderby=receivedDateTime desc&\$select=$lightSelect"
            MailFolder.SENT -> "$baseUrl/mailFolders/sentitems/messages?\$top=$maxResults&\$filter=$dateFilter&\$orderby=receivedDateTime desc&\$select=$lightSelect"
            MailFolder.DRAFTS -> "$baseUrl/mailFolders/drafts/messages?\$top=$maxResults&\$orderby=receivedDateTime desc&\$select=$lightSelect"
            MailFolder.ARCHIVE -> "$baseUrl/mailFolders/archive/messages?\$top=$maxResults&\$filter=$dateFilter&\$orderby=receivedDateTime desc&\$select=$lightSelect"
            MailFolder.TRASH -> "$baseUrl/mailFolders/deleteditems/messages?\$top=$maxResults&\$filter=$dateFilter&\$orderby=receivedDateTime desc&\$select=$lightSelect"
            MailFolder.STARRED -> "$baseUrl/messages?\$top=$maxResults&\$filter=${URLEncoder.encode("flag/flagStatus eq 'flagged'", "UTF-8")}&\$select=$lightSelect"
        }

        val resp = getJson(lightUrl, accessToken)
        val items = resp["value"]?.jsonArray ?: JsonArray(emptyList())
        val activeIds = mutableSetOf<String>()
        val flagUpdates = mutableListOf<FlagUpdate>()
        val missingIds = mutableListOf<String>()

        items.forEach { item ->
            val obj = item.jsonObject
            val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
            if (id.isBlank()) return@forEach
            val compositeId = "${accountId}::$id"
            activeIds.add(compositeId)
            val isUnread = !(obj["isRead"]?.jsonPrimitive?.booleanOrNull ?: true)
            val isStarred = obj["flag"]?.jsonObject?.get("flagStatus")?.jsonPrimitive?.content
                .equals("flagged", ignoreCase = true)

            val cached = cachedMeta[id]
            if (cached != null && cached.hasBody) {
                if (cached.isUnread != isUnread || cached.isStarred != isStarred) {
                    flagUpdates.add(FlagUpdate(compositeId, isUnread, isStarred))
                }
            } else {
                missingIds.add(id)
            }
        }

        val fullSelect = "id,conversationId,subject,bodyPreview,body,from,toRecipients,ccRecipients,bccRecipients,receivedDateTime,isRead,flag,hasAttachments,isDraft,internetMessageId"
        val parsed = coroutineScope {
            missingIds.map { id ->
                async {
                    runCatching {
                        val obj = getJson("$baseUrl/messages/$id?\$select=$fullSelect", accessToken)
                        val msg = parseGraphMessage(accountId, obj, folder)
                        val attachments = if (msg.hasAttachments) {
                            fetchAttachmentsMetadata(accountId, accessToken, msg.providerMessageId, msg.id)
                        } else {
                            emptyList()
                        }
                        msg to attachments
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull()
        }

        FolderSyncPayload(
            messages = parsed.map { it.first },
            attachments = parsed.flatMap { it.second },
            flagUpdates = flagUpdates,
            activeIdsInFolder = activeIds
        )
    }

    suspend fun fetchThread(
        accountId: String,
        accessToken: String,
        conversationId: String
    ): FolderSyncPayload = withContext(Dispatchers.IO) {
        val filter = URLEncoder.encode("conversationId eq '$conversationId'", "UTF-8")
        val url = "$baseUrl/messages?\$filter=$filter&\$top=25"
        val resp = getJson(url, accessToken)
        val items = resp["value"]?.jsonArray ?: JsonArray(emptyList())

        val parsed = coroutineScope {
            items.map { item ->
                async {
                    val msg = parseGraphMessage(accountId, item.jsonObject, null)
                    val attachments = if (msg.hasAttachments) {
                        fetchAttachmentsMetadata(accountId, accessToken, msg.providerMessageId, msg.id)
                    } else {
                        emptyList()
                    }
                    msg to attachments
                }
            }.awaitAll()
        }

        FolderSyncPayload(
            messages = parsed.map { it.first }.sortedBy { it.dateEpochMs },
            attachments = parsed.flatMap { it.second }
        )
    }

    suspend fun downloadAttachment(
        accessToken: String,
        providerMessageId: String,
        attachmentId: String
    ): ByteArray = withContext(Dispatchers.IO) {
        val attObj = getJson("$baseUrl/messages/$providerMessageId/attachments/$attachmentId", accessToken)
        val b64 = attObj["contentBytes"]?.jsonPrimitive?.content.orEmpty()
        Base64.decode(b64, Base64.DEFAULT)
    }

    suspend fun sendMessage(
        accessToken: String,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        attachments: List<DraftAttachmentRef>,
        serverDraftId: String? = null
    ) = withContext(Dispatchers.IO) {
        val messageObj = buildGraphMessageJson(to, cc, bcc, subject, htmlBody, attachments)
        val payload = buildJsonObject {
            put("message", messageObj)
            put("saveToSentItems", true)
        }
        postJson("$baseUrl/sendMail", accessToken, payload.toString())

        if (!serverDraftId.isNullOrBlank()) {
            runCatching { deleteDraft(accessToken, serverDraftId) }
        }
    }

    suspend fun saveDraft(
        accessToken: String,
        existingServerDraftId: String?,
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        attachments: List<DraftAttachmentRef>
    ): String = withContext(Dispatchers.IO) {
        val messageObj = buildGraphMessageJson(to, cc, bcc, subject, htmlBody, attachments)
        val resp = if (!existingServerDraftId.isNullOrBlank()) {
            patchJson("$baseUrl/messages/$existingServerDraftId", accessToken, messageObj.toString())
        } else {
            postJson("$baseUrl/messages", accessToken, messageObj.toString())
        }
        resp["id"]?.jsonPrimitive?.content.orEmpty()
    }

    suspend fun deleteDraft(accessToken: String, serverDraftId: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$baseUrl/messages/$serverDraftId")
            .header("Authorization", "Bearer $accessToken")
            .delete()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful && resp.code != 404) {
                throw IllegalStateException("Failed deleting Microsoft draft (${resp.code})")
            }
        }
    }

    suspend fun modifyMessage(
        accessToken: String,
        providerMessageId: String,
        action: RemoteMailAction
    ) = withContext(Dispatchers.IO) {
        when (action) {
            RemoteMailAction.MARK_READ -> {
                patchJson("$baseUrl/messages/$providerMessageId", accessToken, """{"isRead":true}""")
            }
            RemoteMailAction.MARK_UNREAD -> {
                patchJson("$baseUrl/messages/$providerMessageId", accessToken, """{"isRead":false}""")
            }
            RemoteMailAction.STAR -> {
                patchJson("$baseUrl/messages/$providerMessageId", accessToken, """{"flag":{"flagStatus":"flagged"}}""")
            }
            RemoteMailAction.UNSTAR -> {
                patchJson("$baseUrl/messages/$providerMessageId", accessToken, """{"flag":{"flagStatus":"notFlagged"}}""")
            }
            RemoteMailAction.ARCHIVE -> {
                postJson("$baseUrl/messages/$providerMessageId/move", accessToken, """{"destinationId":"archive"}""")
            }
            RemoteMailAction.UNARCHIVE, RemoteMailAction.UNTRASH -> {
                postJson("$baseUrl/messages/$providerMessageId/move", accessToken, """{"destinationId":"inbox"}""")
            }
            RemoteMailAction.TRASH -> {
                postJson("$baseUrl/messages/$providerMessageId/move", accessToken, """{"destinationId":"deleteditems"}""")
            }
        }
    }

    private fun fetchAttachmentsMetadata(
        accountId: String,
        accessToken: String,
        providerMessageId: String,
        compositeMsgId: String
    ): List<AttachmentEntity> {
        return runCatching {
            val resp = getJson(
                "$baseUrl/messages/$providerMessageId/attachments?\$select=id,name,contentType,size,isInline,contentId",
                accessToken
            )
            val arr = resp["value"]?.jsonArray ?: JsonArray(emptyList())
            arr.mapNotNull { item ->
                val obj = item.jsonObject
                val attId = obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                AttachmentEntity(
                    id = "${compositeMsgId}::$attId",
                    messageId = compositeMsgId,
                    accountId = accountId,
                    filename = obj["name"]?.jsonPrimitive?.content ?: "attachment",
                    mimeType = obj["contentType"]?.jsonPrimitive?.content ?: "application/octet-stream",
                    sizeBytes = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                    providerAttachmentId = attId,
                    isInline = obj["isInline"]?.jsonPrimitive?.booleanOrNull ?: false,
                    contentId = obj["contentId"]?.jsonPrimitive?.content
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun parseGraphMessage(
        accountId: String,
        obj: JsonObject,
        forcedFolder: MailFolder?
    ): MessageEntity {
        val providerId = obj["id"]?.jsonPrimitive?.content.orEmpty()
        val conversationId = obj["conversationId"]?.jsonPrimitive?.content ?: providerId
        val fromObj = obj["from"]?.jsonObject?.get("emailAddress")?.jsonObject
        val fromName = fromObj?.get("name")?.jsonPrimitive?.content.orEmpty()
        val fromEmail = fromObj?.get("address")?.jsonPrimitive?.content.orEmpty()

        fun extractRecipients(field: String): List<EmailAddress> {
            val arr = obj[field]?.jsonArray ?: return emptyList()
            return arr.mapNotNull { r ->
                val ea = r.jsonObject["emailAddress"]?.jsonObject ?: return@mapNotNull null
                EmailAddress(
                    name = ea["name"]?.jsonPrimitive?.content.orEmpty(),
                    email = ea["address"]?.jsonPrimitive?.content.orEmpty()
                )
            }
        }

        val bodyObj = obj["body"]?.jsonObject
        val bodyType = bodyObj?.get("contentType")?.jsonPrimitive?.content.orEmpty()
        val bodyContent = bodyObj?.get("content")?.jsonPrimitive?.content.orEmpty()

        val sanitizedHtml = if (bodyType.equals("html", ignoreCase = true)) {
            EmailHtmlSanitizer.sanitize(bodyContent)
        } else {
            ""
        }
        val plainText = if (bodyType.equals("text", ignoreCase = true)) {
            bodyContent
        } else {
            EmailHtmlSanitizer.extractPlainText(sanitizedHtml)
        }

        val dateStr = obj["receivedDateTime"]?.jsonPrimitive?.content.orEmpty()
        val dateEpochMs = runCatching { Instant.parse(dateStr).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
        val isUnread = !(obj["isRead"]?.jsonPrimitive?.booleanOrNull ?: true)
        val flagStatus = obj["flag"]?.jsonObject?.get("flagStatus")?.jsonPrimitive?.content.orEmpty()
        val isStarred = flagStatus.equals("flagged", ignoreCase = true)
        val isDraft = obj["isDraft"]?.jsonPrimitive?.booleanOrNull ?: false
        val hasAttachments = obj["hasAttachments"]?.jsonPrimitive?.booleanOrNull ?: false
        val subject = obj["subject"]?.jsonPrimitive?.content?.ifBlank { "(No subject)" } ?: "(No subject)"

        return MessageEntity(
            id = "${accountId}::$providerId",
            accountId = accountId,
            threadId = conversationId,
            providerMessageId = providerId,
            folder = forcedFolder?.id ?: if (isDraft) MailFolder.DRAFTS.id else MailFolder.INBOX.id,
            fromName = fromName.ifBlank { fromEmail.substringBefore("@") },
            fromEmail = fromEmail,
            toJson = MimeUtils.encodeAddressList(extractRecipients("toRecipients")),
            ccJson = MimeUtils.encodeAddressList(extractRecipients("ccRecipients")),
            bccJson = MimeUtils.encodeAddressList(extractRecipients("bccRecipients")),
            subject = subject,
            snippet = obj["bodyPreview"]?.jsonPrimitive?.content.orEmpty().ifBlank { plainText.take(140) },
            htmlBody = sanitizedHtml,
            textBody = plainText,
            dateEpochMs = dateEpochMs,
            isUnread = isUnread,
            isStarred = isStarred,
            hasAttachments = hasAttachments,
            labelsJson = MimeUtils.encodeStringList(listOf(forcedFolder?.id ?: MailFolder.INBOX.id)),
            messageIdHeader = obj["internetMessageId"]?.jsonPrimitive?.content.orEmpty(),
            unsubscribeUrl = EmailHtmlSanitizer.extractUnsubscribeLinkFromHtml(sanitizedHtml),
            isDraft = isDraft,
            draftServerId = if (isDraft) providerId else null,
            isCalendarInvite = subject.contains("invitation", ignoreCase = true) ||
                subject.contains("meeting", ignoreCase = true)
        )
    }

    private fun buildGraphMessageJson(
        to: String,
        cc: String,
        bcc: String,
        subject: String,
        htmlBody: String,
        attachments: List<DraftAttachmentRef>
    ): JsonObject {
        fun addRecipients(raw: String) = MimeUtils.parseAddressList(raw)

        return buildJsonObject {
            put("subject", subject.ifBlank { "(No subject)" })
            put("body", buildJsonObject {
                put("contentType", "HTML")
                put("content", htmlBody)
            })
            putJsonArray("toRecipients") {
                addRecipients(to).forEach { addr ->
                    add(buildJsonObject {
                        put("emailAddress", buildJsonObject {
                            put("address", addr.email)
                            if (addr.name.isNotBlank()) put("name", addr.name)
                        })
                    })
                }
            }
            val ccList = addRecipients(cc)
            if (ccList.isNotEmpty()) {
                putJsonArray("ccRecipients") {
                    ccList.forEach { addr ->
                        add(buildJsonObject {
                            put("emailAddress", buildJsonObject {
                                put("address", addr.email)
                            })
                        })
                    }
                }
            }
            val bccList = addRecipients(bcc)
            if (bccList.isNotEmpty()) {
                putJsonArray("bccRecipients") {
                    bccList.forEach { addr ->
                        add(buildJsonObject {
                            put("emailAddress", buildJsonObject {
                                put("address", addr.email)
                            })
                        })
                    }
                }
            }
            if (attachments.isNotEmpty()) {
                putJsonArray("attachments") {
                    attachments.forEach { att ->
                        val bytes = context.contentResolver.openInputStream(Uri.parse(att.uriString))
                            ?.use { it.readBytes() }
                        if (bytes != null) {
                            add(buildJsonObject {
                                put("@odata.type", "#microsoft.graph.fileAttachment")
                                put("name", att.filename)
                                put("contentType", att.mimeType)
                                put("contentBytes", Base64.encodeToString(bytes, Base64.NO_WRAP))
                            })
                        }
                    }
                }
            }
        }
    }

    private fun getJson(url: String, accessToken: String): JsonObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Microsoft Graph error (${resp.code})")
            }
            return json.parseToJsonElement(body).jsonObject
        }
    }

    private fun postJson(url: String, accessToken: String, bodyJson: String): JsonObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Microsoft Graph write error (${resp.code})")
            }
            return if (body.isBlank()) buildJsonObject {} else json.parseToJsonElement(body).jsonObject
        }
    }

    private fun patchJson(url: String, accessToken: String, bodyJson: String): JsonObject {
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .patch(bodyJson.toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Microsoft Graph update error (${resp.code})")
            }
            return if (body.isBlank()) buildJsonObject {} else json.parseToJsonElement(body).jsonObject
        }
    }
}
