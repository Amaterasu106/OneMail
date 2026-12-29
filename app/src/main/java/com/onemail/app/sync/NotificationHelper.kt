package com.onemail.app.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.onemail.app.MainActivity
import com.onemail.app.R
import com.onemail.app.data.local.AccountEntity
import com.onemail.app.data.local.MessageEntity
import com.onemail.app.data.model.UserPreferences
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    fun ensureDefaultChannels() {
        val general = NotificationChannel(
            CHANNEL_SYNC_GENERAL,
            "One Mail Sync",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "General new email notifications across One Mail accounts"
        }
        manager.createNotificationChannel(general)
    }

    fun ensureAccountChannel(account: AccountEntity): String {
        val channelId = accountChannelId(account.id)
        val channel = NotificationChannel(
            channelId,
            account.email,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Instant new mail alerts for ${account.displayName} (${account.email})"
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
        return channelId
    }

    fun accountChannelId(accountId: String): String = "onemail_acc_v2_$accountId"

    fun showNewMessagesNotification(
        account: AccountEntity,
        newMessages: List<MessageEntity>,
        prefs: UserPreferences
    ) {
        if (!prefs.notificationsEnabled || newMessages.isEmpty()) return
        if (isInQuietHours(prefs)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val channelId = ensureAccountChannel(account)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            account.id.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val latest = newMessages.first()
        val title = if (newMessages.size == 1) {
            latest.fromName.ifBlank { latest.fromEmail }
        } else {
            "${newMessages.size} new emails • ${account.displayName}"
        }
        val body = if (newMessages.size == 1) {
            "${latest.subject} — ${latest.snippet}"
        } else {
            newMessages.take(3).joinToString("\n") {
                "${it.fromName.ifBlank { it.fromEmail }}: ${it.subject}"
            }
        }

        val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
        newMessages.take(5).forEach { msg ->
            style.addLine("${msg.fromName.ifBlank { msg.fromEmail }}: ${msg.subject}")
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_onemail)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(style)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_EMAIL)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        NotificationManagerCompat.from(context).notify(account.id.hashCode(), notification)
    }

    fun isInQuietHours(prefs: UserPreferences, nowMinutesOfDay: Int = currentMinutesOfDay()): Boolean {
        if (!prefs.quietHoursEnabled) return false
        val start = prefs.quietStartMinutes
        val end = prefs.quietEndMinutes
        return if (start <= end) {
            nowMinutesOfDay in start until end
        } else {
            // Spans midnight (e.g. 22:00 -> 07:00)
            nowMinutesOfDay >= start || nowMinutesOfDay < end
        }
    }

    private fun currentMinutesOfDay(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    companion object {
        const val CHANNEL_SYNC_GENERAL = "onemail_sync_general"
    }
}
