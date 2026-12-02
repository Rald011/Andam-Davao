package com.example.andamdavao.utils

import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale

object TimeUtils {

    fun isExpired(expiresAt: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (expiresAt.isBlank()) return false
        return try {
            val format = SimpleDateFormat("yyyy-MM-dd hh:mm a", Locale.US)
            val expires = format.parse(expiresAt) ?: return false
            expires.time < nowMillis
        } catch (e: ParseException) {
            false
        }
    }

    fun formatAgo(thenMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val minutes = (nowMillis - thenMillis).coerceAtLeast(0L) / 60_000L
        return when {
            minutes < 1 -> "just now"
            minutes < 60 -> "$minutes min ago"
            minutes < 60 * 24 -> {
                val hours = minutes / 60
                if (hours == 1L) "1 hour ago" else "$hours hours ago"
            }
            else -> {
                val days = minutes / (60 * 24)
                if (days == 1L) "1 day ago" else "$days days ago"
            }
        }
    }
}
