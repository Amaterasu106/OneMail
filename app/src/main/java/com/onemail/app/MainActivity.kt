package com.onemail.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.onemail.app.sync.MailSyncScheduler
import com.onemail.app.ui.navigation.OneMailRoot
import com.onemail.app.ui.navigation.PendingMailtoIntent
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var syncScheduler: MailSyncScheduler

    private var pendingMailto by mutableStateOf<PendingMailtoIntent?>(null)
    private var lastResumeSyncMs: Long = 0L

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* handled gracefully via NotificationHelper check */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        parseIntent(intent)
        maybeRequestNotificationsPermission()

        setContent {
            OneMailRoot(
                pendingMailto = pendingMailto,
                onConsumedMailto = { pendingMailto = null }
            )
        }
    }

    override fun onResume() {
        super.onResume()
        val now = System.currentTimeMillis()
        if (now - lastResumeSyncMs > 45_000L) {
            lastResumeSyncMs = now
            syncScheduler.triggerImmediateSync()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIntent(intent)
    }

    private fun parseIntent(intent: Intent?) {
        if (intent == null) return
        val data = intent.data
        if (data != null && data.scheme.equals("mailto", ignoreCase = true)) {
            val raw = data.schemeSpecificPart.orEmpty()
            val toPart = raw.substringBefore("?").trim()
            val queryUri = Uri.parse("https://dummy/?${raw.substringAfter("?", "")}")
            val ccExtra = intent.getStringArrayExtra(Intent.EXTRA_EMAIL)?.joinToString(", ").orEmpty()
            val to = toPart.ifBlank { ccExtra }
            val subject = queryUri.getQueryParameter("subject")
                ?: intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
            val body = queryUri.getQueryParameter("body")
                ?: intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            pendingMailto = PendingMailtoIntent(to = to, subject = subject, body = body)
        } else if (intent.action == Intent.ACTION_SEND) {
            val to = intent.getStringArrayExtra(Intent.EXTRA_EMAIL)?.joinToString(", ").orEmpty()
            val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT).orEmpty()
            val body = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            if (to.isNotBlank() || subject.isNotBlank() || body.isNotBlank()) {
                pendingMailto = PendingMailtoIntent(to = to, subject = subject, body = body)
            }
        }
    }

    private fun maybeRequestNotificationsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
