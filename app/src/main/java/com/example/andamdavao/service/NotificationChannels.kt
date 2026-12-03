package com.example.andamdavao.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.annotation.RequiresApi

/**
 * Notification channels. Created before a notification is posted and when the
 * user opens the notification settings, so a push that names a channel finds it
 * already there.
 *
 * Android cannot change a channel's vibration after it is created, so each
 * category has a vibrate and a no-vibration channel.
 */
object NotificationChannels {
    const val CATEGORY_EMERGENCY = "emergency"
    const val CATEGORY_WEATHER = "weather"
    const val CATEGORY_EVACUATION = "evacuation"

    fun channelId(category: String, vibrate: Boolean): String =
        "andam_davao_${category}_${if (vibrate) "vibrate" else "silent"}"

    fun patternFor(category: String): LongArray =
        if (category == CATEGORY_EMERGENCY) {
            longArrayOf(0, 800, 300, 800, 300, 800, 300, 1200)
        } else {
            longArrayOf(0, 400, 200, 400)
        }

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        ensureCategory(
            manager,
            CATEGORY_EMERGENCY,
            "Emergency Alerts",
            "Urgent, alarm-style alerts from NDRRMC and Davao City authorities.",
            alarmSound = true
        )
        ensureCategory(
            manager,
            CATEGORY_WEATHER,
            "Weather Warnings",
            "Flood warnings, typhoon advisories, and weather alerts for Davao City.",
            alarmSound = false
        )
        ensureCategory(
            manager,
            CATEGORY_EVACUATION,
            "Evacuation Center Updates",
            "Evacuation center openings, closures, and status updates.",
            alarmSound = false
        )
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun ensureCategory(
        manager: NotificationManager,
        category: String,
        name: String,
        description: String,
        alarmSound: Boolean
    ) {
        createChannel(manager, category, "$name (vibrate)", description, true, alarmSound)
        createChannel(manager, category, "$name (no vibration)", description, false, alarmSound)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createChannel(
        manager: NotificationManager,
        category: String,
        name: String,
        description: String,
        vibrate: Boolean,
        alarmSound: Boolean
    ) {
        manager.createNotificationChannel(
            NotificationChannel(
                channelId(category, vibrate),
                name,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                this.description = description
                enableVibration(vibrate)
                if (vibrate) vibrationPattern = patternFor(category)
                if (alarmSound) {
                    val alarm = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                        ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                    setSound(
                        alarm,
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                }
                if (category == CATEGORY_EMERGENCY) {
                    enableLights(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
            }
        )
    }
}
