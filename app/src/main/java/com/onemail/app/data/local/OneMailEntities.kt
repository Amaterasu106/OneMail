package com.onemail.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val provider: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String = "",
    val accentColorHex: Long,
    val signature: String = "",
    val lastSyncedAtMs: Long = 0L,
    val status: String = "connected",
    val lastError: String? = null
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index("accountId"),
        Index("threadId"),
        Index("folder"),
        Index("dateEpochMs"),
        Index(value = ["accountId", "folder", "dateEpochMs"]),
        Index(value = ["folder", "dateEpochMs"])
    ]
)
data class MessageEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val threadId: String,
    val providerMessageId: String,
    val folder: String,
    val fromName: String,
    val fromEmail: String,
    val toJson: String,
    val ccJson: String = "[]",
    val bccJson: String = "[]",
    val subject: String,
    val snippet: String,
    val htmlBody: String = "",
    val textBody: String = "",
    val dateEpochMs: Long,
    val isUnread: Boolean,
    val isStarred: Boolean,
    val hasAttachments: Boolean,
    val labelsJson: String = "[]",
    val messageIdHeader: String = "",
    val inReplyToHeader: String = "",
    val referencesHeader: String = "",
    val unsubscribeUrl: String? = null,
    val unsubscribeMailto: String? = null,
    val snoozedUntilMs: Long? = null,
    val isDraft: Boolean = false,
    val draftServerId: String? = null,
    val isCalendarInvite: Boolean = false
)

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("messageId"), Index("accountId")]
)
data class AttachmentEntity(
    @PrimaryKey val id: String,
    val messageId: String,
    val accountId: String,
    val filename: String,
    val mimeType: String,
    val sizeBytes: Long,
    val providerAttachmentId: String,
    val localFilePath: String? = null,
    val isInline: Boolean = false,
    val contentId: String? = null
)

@Entity(
    tableName = "drafts",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("accountId"), Index("updatedAtMs")]
)
data class DraftEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val serverDraftId: String? = null,
    val threadId: String? = null,
    val toRecipients: String = "",
    val ccRecipients: String = "",
    val bccRecipients: String = "",
    val subject: String = "",
    val bodyHtml: String = "",
    val inReplyTo: String? = null,
    val references: String? = null,
    val attachmentsJson: String = "[]",
    val updatedAtMs: Long = System.currentTimeMillis(),
    val isDirty: Boolean = true
)
