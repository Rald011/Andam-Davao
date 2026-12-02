package com.example.andamdavao.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.andamdavao.MainActivity
import com.example.andamdavao.R
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class AndamFirebaseMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)

        val status = remoteMessage.data["status"] ?: "published"
        if (!status.equals("published", ignoreCase = true)) return

        val title = remoteMessage.notification?.title ?: remoteMessage.data["title"] ?: "Emergency Advisory"
        val body = remoteMessage.notification?.body ?: remoteMessage.data["body"]
            ?: "A new public safety alert has been issued for Davao City."
        val severity = remoteMessage.data["severity"].orEmpty()
        val emergency = severity.equals("Urgent", ignoreCase = true) ||
            severity.equals("Emergency", ignoreCase = true)

        showNotification(title, body, emergency)
    }

    override fun onNewToken(token: String) {
        super.onNewToken(token)
    }

    private fun showNotification(title: String, message: String, emergency: Boolean) {
        NotificationChannels.ensure(this)
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channelId = if (emergency) NotificationChannels.EMERGENCY else NotificationChannels.PUBLIC_ALERTS

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_stat_notification)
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

        manager.notify(System.currentTimeMillis().toInt(), builder.build())
    }
}
