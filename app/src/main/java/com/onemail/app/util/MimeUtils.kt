package com.onemail.app.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.onemail.app.data.model.DraftAttachmentRef
import com.onemail.app.data.model.EmailAddress
import jakarta.activation.DataHandler
import jakarta.mail.Message
import jakarta.mail.Session
import jakarta.mail.internet.InternetAddress
import jakarta.mail.internet.MimeBodyPart
import jakarta.mail.internet.MimeMessage
import jakarta.mail.internet.MimeMultipart
import jakarta.mail.util.ByteArrayDataSource
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.util.Properties

object MimeUtils {

    private val json = Json { ignoreUnknownKeys = true }

    fun parseAddressHeader(raw: String?): EmailAddress {
        if (raw.isNullOrBlank()) return EmailAddress()
        val parsed = runCatching { InternetAddress.parse(raw, false).firstOrNull() }.getOrNull()
        if (parsed != null) {
            return EmailAddress(
                name = parsed.personal?.trim().orEmpty().ifBlank {
                    parsed.address.orEmpty().substringBefore("@")
                },
                email = parsed.address.orEmpty().trim()
            )
        }
        val trimmed = raw.trim()
        return EmailAddress(
            name = trimmed.substringBefore("@"),
            email = trimmed
        )
    }

    fun parseAddressList(raw: String?): List<EmailAddress> {
        if (raw.isNullOrBlank()) return emptyList()
        val parsed = runCatching { InternetAddress.parse(raw, false) }.getOrNull()
        if (parsed != null && parsed.isNotEmpty()) {
            return parsed.map { addr ->
                EmailAddress(
                    name = addr.personal?.trim().orEmpty().ifBlank {
                        addr.address.orEmpty().substringBefore("@")
                    },
                    email = addr.address.orEmpty().trim()
                )
            }
        }
        return raw.split(",").mapNotNull { part ->
            val t = part.trim()
            if (t.isBlank()) null else parseAddressHeader(t)
        }
    }

    fun encodeAddressList(addresses: List<EmailAddress>): String = json.encodeToString(addresses)

    fun decodeAddressList(rawJson: String): List<EmailAddress> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<EmailAddress>>(rawJson) }
            .getOrDefault(emptyList())
    }

    fun encodeStringList(items: List<String>): String = json.encodeToString(items)

    fun decodeStringList(rawJson: String): List<String> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching { json.decodeFromString<List<String>>(rawJson) }
            .getOrDefault(emptyList())
    }

    fun normalizeSubjectForThread(subject: String): String {
        var s = subject.trim()
        val prefixRegex = Regex("^(re|fwd|fw|aw|sv)\\s*:\\s*", RegexOption.IGNORE_CASE)
        while (prefixRegex.containsMatchIn(s)) {
            s = s.replaceFirst(prefixRegex, "").trim()
        }
        return s.lowercase().ifBlank { "(no subject)" }
    }

    /**
     * Parses RFC 2369 List-Unsubscribe header into (httpUrl, mailtoAddress).
     */
    fun parseListUnsubscribe(headerValue: String?): Pair<String?, String?> {
        if (headerValue.isNullOrBlank()) return null to null
        val matches = Regex("<([^>]+)>").findAll(headerValue).map { it.groupValues[1].trim() }.toList()
        val candidates = if (matches.isNotEmpty()) matches else headerValue.split(",").map { it.trim() }
        val httpUrl = candidates.firstOrNull {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        val mailto = candidates.firstOrNull { it.startsWith("mailto:", ignoreCase = true) }
        return httpUrl to mailto
    }

    fun buildMimeMessage(
        context: Context,
        fromEmail: String,
        fromName: String,
        to: String,
        cc: String = "",
        bcc: String = "",
        subject: String,
        htmlBody: String,
        inReplyTo: String? = null,
        references: String? = null,
        attachments: List<DraftAttachmentRef> = emptyList(),
        session: Session = Session.getInstance(Properties())
    ): MimeMessage {
        val message = MimeMessage(session)
        message.setFrom(
            if (fromName.isNotBlank()) InternetAddress(fromEmail, fromName, "UTF-8")
            else InternetAddress(fromEmail)
        )
        if (to.isNotBlank()) message.setRecipients(Message.RecipientType.TO, InternetAddress.parse(to, false))
        if (cc.isNotBlank()) message.setRecipients(Message.RecipientType.CC, InternetAddress.parse(cc, false))
        if (bcc.isNotBlank()) message.setRecipients(Message.RecipientType.BCC, InternetAddress.parse(bcc, false))
        message.setSubject(subject.ifBlank { "(No subject)" }, "UTF-8")

        if (!inReplyTo.isNullOrBlank()) {
            message.setHeader("In-Reply-To", inReplyTo)
        }
        if (!references.isNullOrBlank()) {
            message.setHeader("References", references)
        }

        val plainText = EmailHtmlSanitizer.extractPlainText(htmlBody)
        val alternativePart = MimeMultipart("alternative").apply {
            addBodyPart(MimeBodyPart().apply {
                setText(plainText.ifBlank { " " }, "UTF-8")
            })
            addBodyPart(MimeBodyPart().apply {
                setContent(htmlBody.ifBlank { "<p></p>" }, "text/html; charset=UTF-8")
            })
        }

        if (attachments.isEmpty()) {
            message.setContent(alternativePart)
        } else {
            val mixed = MimeMultipart("mixed")
            val bodyContainer = MimeBodyPart().apply { setContent(alternativePart) }
            mixed.addBodyPart(bodyContainer)

            attachments.forEach { att ->
                val uri = Uri.parse(att.uriString)
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                if (bytes != null) {
                    val attPart = MimeBodyPart().apply {
                        dataHandler = DataHandler(ByteArrayDataSource(bytes, att.mimeType.ifBlank { "application/octet-stream" }))
                        fileName = att.filename
                    }
                    mixed.addBodyPart(attPart)
                }
            }
            message.setContent(mixed)
        }
        message.saveChanges()
        return message
    }

    fun mimeMessageToBase64Url(message: MimeMessage): String {
        val baos = ByteArrayOutputStream()
        message.writeTo(baos)
        return Base64.encodeToString(baos.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
    }

    fun readAttachmentMeta(context: Context, uri: Uri): DraftAttachmentRef? {
        val resolver = context.contentResolver
        val mimeType = resolver.getType(uri) ?: "application/octet-stream"
        var name = "attachment"
        var size = 0L
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx) ?: name
                if (sizeIdx >= 0) size = cursor.getLong(sizeIdx)
            }
        }
        return DraftAttachmentRef(
            uriString = uri.toString(),
            filename = name,
            mimeType = mimeType,
            sizeBytes = size
        )
    }
}
