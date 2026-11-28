package com.example.matchdelay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.util.concurrent.ConcurrentHashMap

/** Pure policy for deciding whether a posted notification should be held. */
internal fun shouldDelayNotification(
    sourcePackage: String,
    ownPackage: String,
    selectedPackages: Set<String>,
    delayEnabled: Boolean,
    notificationsEnabled: Boolean,
    delayChannelEnabled: Boolean,
    ongoing: Boolean,
    groupSummary: Boolean,
    delaySeconds: Int,
): Boolean = sourcePackage != ownPackage && delayEnabled && notificationsEnabled &&
    delayChannelEnabled && !ongoing && !groupSummary && sourcePackage in selectedPackages &&
    delaySeconds > 0

/** Holds notification payloads in process memory only; settings are stored separately. */
class DelayNotificationListener : NotificationListenerService() {
    private val main = Handler(Looper.getMainLooper())
    private val waiting = ConcurrentHashMap<String, Runnable>()
    private lateinit var manager: NotificationManager
    @Volatile private var listenerConnected = false

    override fun onCreate() {
        super.onCreate()
        manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(DELAY_CHANNEL, "Delayed notifications", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        listenerConnected = true
    }

    override fun onListenerDisconnected() {
        listenerConnected = false
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val prefs = getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE)
        val selected = prefs.getStringSet(MainActivity.KEY_SELECTED, emptySet()) ?: emptySet()
        val delaySeconds = prefs.getInt(MainActivity.appDelayKey(sbn.packageName), prefs.getInt(MainActivity.KEY_GLOBAL_DELAY, 30))
        val channelEnabled = manager.getNotificationChannel(DELAY_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        if (!shouldDelayNotification(
                sourcePackage = sbn.packageName,
                ownPackage = packageName,
                selectedPackages = selected,
                delayEnabled = prefs.getBoolean("delay_enabled", true),
                notificationsEnabled = manager.areNotificationsEnabled(),
                delayChannelEnabled = channelEnabled,
                ongoing = sbn.isOngoing,
                groupSummary = sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
                delaySeconds = delaySeconds,
            )) return

        // Cancel the original immediately; its text and metadata remain only in this process's memory.
        try { cancelNotification(sbn.key) } catch (_: Exception) { return }
        val key = sbn.key
        waiting.remove(key)?.let(main::removeCallbacks)
        // Snapshot only the fields needed to recreate the notification. Keep the payload in
        // memory; Notification objects and their extras must never be written to preferences.
        val original = sbn.notification
        val snapshot = PendingNotification(
            source = sbn.packageName,
            contentIntent = original.contentIntent,
            title = original.extras.getCharSequence(Notification.EXTRA_TITLE),
            body = original.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: original.extras.getCharSequence(Notification.EXTRA_TEXT),
            subText = original.extras.getCharSequence(Notification.EXTRA_SUB_TEXT),
            category = original.category,
        )
        val runnable = Runnable {
            if (listenerConnected && manager.areNotificationsEnabled() && manager.getNotificationChannel(DELAY_CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE) {
                try {
                    // The key is the tag, so hash collisions cannot replace another app's alert.
                    manager.notify(key, 0, rebuild(snapshot))
                } catch (_: Exception) { }
            }
            waiting.remove(key)
        }
        waiting[key] = runnable
        main.postDelayed(runnable, delaySeconds * 1000L)
    }

    private data class PendingNotification(
        val source: String,
        val contentIntent: android.app.PendingIntent?,
        val title: CharSequence?,
        val body: CharSequence?,
        val subText: CharSequence?,
        val category: String?,
    )

    private fun rebuild(original: PendingNotification): Notification {
        val b = NotificationCompat.Builder(this, DELAY_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentIntent(original.contentIntent)
            .setContentTitle(original.title ?: getApplicationLabel(original.source))
            .setContentText(original.body)
            .setSubText(original.subText)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(original.category)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        if (original.body != null) b.setStyle(NotificationCompat.BigTextStyle().bigText(original.body))
        try {
            val d = packageManager.getApplicationIcon(original.source)
            val bmp = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, 96, 96); d.draw(android.graphics.Canvas(bmp)); b.setLargeIcon(bmp)
        } catch (_: Exception) { }
        return b.build()
    }

    private fun getApplicationLabel(pkg: String): CharSequence = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)) } catch (_: Exception) { pkg }

    override fun onDestroy() {
        waiting.values.forEach(main::removeCallbacks)
        waiting.clear()
        super.onDestroy()
    }

    companion object { const val DELAY_CHANNEL = "delayed_notifications" }
}
