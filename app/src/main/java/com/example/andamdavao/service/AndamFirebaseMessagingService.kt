package com.example.andamdavao.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.andamdavao.MainActivity
import com.example.andamdavao.R
import com.example.andamdavao.data.local.LocalCache
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AndamFirebaseMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        // The README contract requires status: published, so a missing status is not published.
        val status = remoteMessage.data["status"].orEmpty()
        if (!status.equals("published", ignoreCase = true)) return

        val title = remoteMessage.notification?.title ?: remoteMessage.data["title"] ?: "Emergency Advisory"
        val body = remoteMessage.notification?.body ?: remoteMessage.data["body"]
            ?: "A new public safety alert has been issued for Davao City."
        val severity = remoteMessage.data["severity"].orEmpty()
        val announcementId = remoteMessage.data["announcementId"].orEmpty().trim()
        val emergency = severity.equals("Urgent", ignoreCase = true) ||
            severity.equals("Emergency", ignoreCase = true)

        val category = resolveCategory(remoteMessage.data, title, body, emergency)
        val settings = LocalCache(this).loadNotificationSettings()
        val enabled = when (category) {
            NotificationChannels.CATEGORY_WEATHER -> settings.weatherWarnings
            NotificationChannels.CATEGORY_EVACUATION -> settings.evacuationUpdates
            else -> settings.emergencyAlerts
        }
        if (!enabled) return

        showNotification(title, body, emergency, category, settings.vibration, announcementId)
    }

    // Uses the "category" data value when the sender provides one. Without it, urgent alerts
    // stay emergency and everything else is sorted by keywords, so weather and evacuation
    // pushes still follow their own toggles.
    private fun resolveCategory(
        data: Map<String, String>,
        title: String,
        body: String,
        emergency: Boolean
    ): String {
        when ((data["category"] ?: data["type"])?.trim()?.lowercase()) {
            NotificationChannels.CATEGORY_WEATHER -> return NotificationChannels.CATEGORY_WEATHER
            NotificationChannels.CATEGORY_EVACUATION -> return NotificationChannels.CATEGORY_EVACUATION
            NotificationChannels.CATEGORY_EMERGENCY -> return NotificationChannels.CATEGORY_EMERGENCY
        }
        if (emergency) return NotificationChannels.CATEGORY_EMERGENCY

        val text = "$title $body".lowercase()
        return when {
            EVACUATION_WORDS.any { text.contains(it) } -> NotificationChannels.CATEGORY_EVACUATION
            WEATHER_WORDS.any { text.contains(it) } -> NotificationChannels.CATEGORY_WEATHER
            else -> NotificationChannels.CATEGORY_EMERGENCY
        }
    }

    private companion object {
        val EVACUATION_WORDS = listOf("evacuat", "shelter", "relocat")
        val WEATHER_WORDS = listOf(
            "weather", "rain", "typhoon", "storm", "thunder", "wind",
            "flood", "pagasa", "cyclone", "heat", "forecast"
        )
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
    }

    private fun showNotification(
        title: String,
        message: String,
        emergency: Boolean,
        category: String,
        vibrate: Boolean,
        announcementId: String
    ) {
        NotificationChannels.ensure(this)
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channelId = NotificationChannels.channelId(category, vibrate)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (announcementId.isNotEmpty()) {
                putExtra(MainActivity.EXTRA_ANNOUNCEMENT_ID, announcementId)
            }
        }
        // A distinct request code per notification keeps each PendingIntent's extra intact.
        val notificationId = System.currentTimeMillis().toInt()
        val pendingIntent = PendingIntent.getActivity(
            this, notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_andam)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (emergency) {
            builder.setPriority(NotificationCompat.PRIORITY_MAX)
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setColor(0xFFC62828.toInt())
        }

        // Below Android 8 there are no channels, so vibration is set on the builder.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O && vibrate) {
            builder.setVibrate(NotificationChannels.patternFor(category))
        }

        manager.notify(notificationId, builder.build())
    }
}
