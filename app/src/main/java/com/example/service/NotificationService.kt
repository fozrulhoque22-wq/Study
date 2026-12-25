package com.example.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.CapturedNotification
import com.example.data.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class NotificationService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        AssistantStateBus.setNotificationListenerConnected(true)
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        AssistantStateBus.setNotificationListenerConnected(false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || sbn.isOngoing) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return

        val appName = try {
            val info = packageManager.getApplicationInfo(pkg, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: Exception) {
            pkg.substringAfterLast('.')
        }

        val item = CapturedNotification(
            id = "${sbn.key}_${sbn.postTime}",
            appName = appName,
            packageName = pkg,
            title = title.ifEmpty { appName },
            content = text,
            timestampMillis = sbn.postTime,
        )
        AssistantStateBus.pushNotification(item)

        val readerEnabled = try {
            runBlocking { SettingsRepository(this@NotificationService).preferencesFlow.first().notificationReaderEnabled }
        } catch (_: Exception) {
            false
        }
        if (readerEnabled) {
            val spoken = buildString {
                append("$appName se notification aaya hai. ")
                if (title.isNotEmpty()) append("$title. ")
                if (text.isNotEmpty()) append(text.take(160))
            }
            TtsManager.speak(this, spoken, flush = false)
        }
    }
}
