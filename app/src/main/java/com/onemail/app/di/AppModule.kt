package com.onemail.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.onemail.app.data.local.AccountDao
import com.onemail.app.data.local.AttachmentDao
import com.onemail.app.data.local.DraftDao
import com.onemail.app.data.local.MessageDao
import com.onemail.app.data.local.OneMailDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): OneMailDatabase {
        val migration1To2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_accountId_folder_dateEpochMs ON messages(accountId, folder, dateEpochMs)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_messages_folder_dateEpochMs ON messages(folder, dateEpochMs)")
            }
        }
        return Room.databaseBuilder(
            context,
            OneMailDatabase::class.java,
            "onemail.db"
        ).addMigrations(migration1To2)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    @Provides
    fun provideAccountDao(db: OneMailDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideMessageDao(db: OneMailDatabase): MessageDao = db.messageDao()

    @Provides
    fun provideAttachmentDao(db: OneMailDatabase): AttachmentDao = db.attachmentDao()

    @Provides
    fun provideDraftDao(db: OneMailDatabase): DraftDao = db.draftDao()
}
