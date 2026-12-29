package com.onemail.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountEntity::class,
        MessageEntity::class,
        AttachmentEntity::class,
        DraftEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class OneMailDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun messageDao(): MessageDao
    abstract fun attachmentDao(): AttachmentDao
    abstract fun draftDao(): DraftDao
}
