package com.onemail.app.data.local

import androidx.compose.runtime.Immutable
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Immutable
data class MessageListItem(
    val id: String,
    val accountId: String,
    val threadId: String,
    val providerMessageId: String,
    val folder: String,
    val fromName: String,
    val fromEmail: String,
    val subject: String,
    val snippet: String,
    val dateEpochMs: Long,
    val isUnread: Boolean,
    val isStarred: Boolean,
    val hasAttachments: Boolean,
    val isDraft: Boolean,
    val isCalendarInvite: Boolean
)

data class CachedMessageMeta(
    val id: String,
    val providerMessageId: String,
    val isUnread: Boolean,
    val isStarred: Boolean,
    val hasBody: Boolean
)

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY email ASC")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY email ASC")
    suspend fun getAllAccounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :accountId LIMIT 1")
    suspend fun getAccountById(accountId: String): AccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccount(account: AccountEntity)

    @Query("UPDATE accounts SET signature = :signature WHERE id = :accountId")
    suspend fun updateSignature(accountId: String, signature: String)

    @Query("UPDATE accounts SET lastSyncedAtMs = :syncedAtMs, status = :status, lastError = :lastError WHERE id = :accountId")
    suspend fun updateSyncStatus(accountId: String, syncedAtMs: Long, status: String, lastError: String?)

    @Query("DELETE FROM accounts WHERE id = :accountId")
    suspend fun deleteAccount(accountId: String)
}

@Dao
interface MessageDao {
    @Query(
        """
        SELECT id, accountId, threadId, providerMessageId, folder,
               fromName, fromEmail, subject, snippet, dateEpochMs,
               isUnread, isStarred, hasAttachments, isDraft, isCalendarInvite
        FROM messages
        WHERE (:accountId IS NULL OR accountId = :accountId)
          AND (
            (:folder = 'STARRED' AND isStarred = 1 AND folder != 'TRASH')
            OR (:folder != 'STARRED' AND folder = :folder)
          )
          AND (snoozedUntilMs IS NULL OR snoozedUntilMs <= :nowMs)
          AND (
            :query = ''
            OR subject LIKE '%' || :query || '%'
            OR fromName LIKE '%' || :query || '%'
            OR fromEmail LIKE '%' || :query || '%'
            OR snippet LIKE '%' || :query || '%'
          )
          AND (:onlyUnread = 0 OR isUnread = 1)
          AND (:onlyStarred = 0 OR isStarred = 1)
          AND (:onlyAttachments = 0 OR hasAttachments = 1)
        ORDER BY dateEpochMs DESC
        LIMIT 100
        """
    )
    fun observeMessageSummaries(
        accountId: String?,
        folder: String,
        query: String,
        onlyUnread: Boolean,
        onlyStarred: Boolean,
        onlyAttachments: Boolean,
        nowMs: Long
    ): Flow<List<MessageListItem>>

    @Query("SELECT * FROM messages WHERE accountId = :accountId AND folder = :folder AND htmlBody = '' AND textBody = '' ORDER BY dateEpochMs DESC LIMIT :limit")
    suspend fun getMessagesNeedingBodyHydration(accountId: String, folder: String, limit: Int = 8): List<MessageEntity>

    @Query(
        """
        SELECT * FROM messages
        WHERE accountId = :accountId AND threadId = :threadId
        ORDER BY dateEpochMs ASC
        """
    )
    fun observeThreadMessages(accountId: String, threadId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE accountId = :accountId AND threadId = :threadId ORDER BY dateEpochMs ASC")
    suspend fun getThreadMessages(accountId: String, threadId: String): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE id = :messageId LIMIT 1")
    suspend fun getMessageById(messageId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE snoozedUntilMs IS NOT NULL AND snoozedUntilMs <= :nowMs")
    suspend fun getExpiredSnoozedMessages(nowMs: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE isCalendarInvite = 1 AND folder = 'INBOX' ORDER BY dateEpochMs DESC LIMIT 3")
    fun observeUpcomingInvites(): Flow<List<MessageEntity>>

    @Query("SELECT COUNT(*) FROM messages WHERE folder = 'INBOX' AND isUnread = 1 AND (snoozedUntilMs IS NULL OR snoozedUntilMs <= :nowMs)")
    fun observeUnreadInboxCount(nowMs: Long): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessages(messages: List<MessageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMessage(message: MessageEntity)

    @Query("UPDATE messages SET isUnread = :isUnread WHERE id = :messageId")
    suspend fun setUnread(messageId: String, isUnread: Boolean)

    @Query("UPDATE messages SET isStarred = :isStarred WHERE id = :messageId")
    suspend fun setStarred(messageId: String, isStarred: Boolean)

    @Query("UPDATE messages SET folder = :folder WHERE id = :messageId")
    suspend fun setFolder(messageId: String, folder: String)

    @Query("UPDATE messages SET snoozedUntilMs = :snoozedUntilMs WHERE id = :messageId")
    suspend fun setSnoozedUntil(messageId: String, snoozedUntilMs: Long?)

    @Query("DELETE FROM messages WHERE accountId = :accountId AND folder = :folder")
    suspend fun clearFolderForAccount(accountId: String, folder: String)

    @Query(
        """
        SELECT id, providerMessageId, isUnread, isStarred,
               (length(htmlBody) > 0 OR length(textBody) > 0) AS hasBody
        FROM messages
        WHERE accountId = :accountId AND folder = :folder
        """
    )
    suspend fun getCachedMetaForFolder(accountId: String, folder: String): List<CachedMessageMeta>

    @Query("UPDATE messages SET isUnread = :isUnread, isStarred = :isStarred WHERE id = :messageId")
    suspend fun updateFlags(messageId: String, isUnread: Boolean, isStarred: Boolean)

    @Query("DELETE FROM messages WHERE accountId = :accountId AND folder = :folder AND id NOT IN (:keepIds)")
    suspend fun deleteRemovedFromFolder(accountId: String, folder: String, keepIds: List<String>)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessage(messageId: String)

    @Query("DELETE FROM messages WHERE accountId = :accountId")
    suspend fun deleteAllForAccount(accountId: String)

    @Query("UPDATE messages SET htmlBody = '', textBody = ''")
    suspend fun clearCachedBodies()

    @Transaction
    suspend fun replaceFolderMessages(accountId: String, folder: String, items: List<MessageEntity>) {
        // Preserve locally snoozed timestamps if message still exists
        val incomingIds = items.map { it.id }.toSet()
        clearFolderForAccount(accountId, folder)
        if (items.isNotEmpty()) {
            upsertMessages(items)
        }
    }
}

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments WHERE messageId = :messageId")
    fun observeAttachmentsForMessage(messageId: String): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE messageId IN (:messageIds)")
    fun observeAttachmentsForMessages(messageIds: List<String>): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE id = :attachmentId LIMIT 1")
    suspend fun getAttachmentById(attachmentId: String): AttachmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAttachments(attachments: List<AttachmentEntity>)

    @Query("UPDATE attachments SET localFilePath = :path WHERE id = :attachmentId")
    suspend fun updateLocalPath(attachmentId: String, path: String)

    @Query("DELETE FROM attachments WHERE messageId = :messageId")
    suspend fun deleteForMessage(messageId: String)
}

@Dao
interface DraftDao {
    @Query("SELECT * FROM drafts WHERE (:accountId IS NULL OR accountId = :accountId) ORDER BY updatedAtMs DESC")
    fun observeDrafts(accountId: String?): Flow<List<DraftEntity>>

    @Query("SELECT * FROM drafts WHERE id = :draftId LIMIT 1")
    suspend fun getDraftById(draftId: String): DraftEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDraft(draft: DraftEntity)

    @Query("DELETE FROM drafts WHERE id = :draftId")
    suspend fun deleteDraft(draftId: String)

    @Query("DELETE FROM drafts WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String)
}
