package com.example.andamdavao.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build

/**
 * Notification channels. Created at app start so a push that names a channel
 * (for example from the Firebase console) finds it already there.
 */
object NotificationChannels {
    const val PUBLIC_ALERTS = "andam_davao_public_alerts"

    /** Loud, alarm-style channel for urgent alerts (typhoon, flood, earthquake, evacuation orders). */
    const val EMERGENCY = "andam_davao_emergency"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        manager.createNotificationChannel(
            NotificationChannel(
                PUBLIC_ALERTS,
                "Official Public Safety Advisories",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Flood warnings, typhoon advisories, and disaster alerts for Davao City."
            }
        )

        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        manager.createNotificationChannel(
            NotificationChannel(
                EMERGENCY,
                "Emergency Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Urgent, alarm-style alerts from NDRRMC and Davao City authorities."
                setSound(
                    alarmSound,
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 800, 300, 800, 300, 800, 300, 1200)
                enableLights(true)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                // Not set: bypassing Do Not Disturb. Android only allows that if the person grants it.
            }
        )
    }
}
