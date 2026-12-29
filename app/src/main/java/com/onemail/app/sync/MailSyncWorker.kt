package com.onemail.app.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.onemail.app.data.model.MailFolder
import com.onemail.app.data.preferences.SettingsDataStore
import com.onemail.app.data.repository.MailRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first

@HiltWorker
class MailSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val repository: MailRepository,
    private val settingsDataStore: SettingsDataStore,
    private val notificationHelper: NotificationHelper
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val accounts = repository.getAllAccounts()
        if (accounts.isEmpty()) return Result.success()

        val prefs = settingsDataStore.preferencesFlow.first()
        var hadAnySuccess = false

        coroutineScope {
            accounts.map { account ->
                async {
                    val result = repository.syncFolderDetailed(
                        accountId = account.id,
                        folder = MailFolder.INBOX,
                        syncWindowDays = prefs.syncWindowDays,
                        maxResults = 40
                    )
                    if (result.isSuccess) {
                        hadAnySuccess = true
                        val brandNew = result.getOrDefault(emptyList())
                        if (brandNew.isNotEmpty()) {
                            notificationHelper.showNewMessagesNotification(account, brandNew, prefs)
                        }
                    }
                }
            }.awaitAll()
        }

        return if (hadAnySuccess) Result.success() else Result.retry()
    }
}
