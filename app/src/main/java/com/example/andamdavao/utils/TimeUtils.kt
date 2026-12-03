package com.example.andamdavao.utils

import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

object TimeUtils {

    /** Strict "yyyy-MM-dd HH:mm a" with a 24 hour clock and an explicit meridiem. */
    private val EXPIRES_PATTERN = Regex("""(\d{4})-(\d{2})-(\d{2}) (\d{2}):(\d{2}) (AM|PM)""")

    private val MANILA = TimeZone.getTimeZone("Asia/Manila")

    /**
     * Expiry timestamps are server authored Manila local time. A timestamp that does not
     * parse exactly counts as expired, so a malformed value cannot pin a stale advisory
     * in the feed. A blank value means the announcement has no expiry and stays active.
     */
    fun isExpired(expiresAt: String, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val value = expiresAt.trim()
        if (value.isEmpty()) return false

        val match = EXPIRES_PATTERN.matchEntire(value) ?: return true
        val hour = match.groupValues[4].toInt()
        val meridiem = match.groupValues[6]
        val meridiemFitsHour = if (hour < 12) meridiem == "AM" else meridiem == "PM"
        if (!meridiemFitsHour) return true

        val format = SimpleDateFormat("yyyy-MM-dd HH:mm a", Locale.US).apply {
            isLenient = false
            timeZone = MANILA
        }
        val position = ParsePosition(0)
        val expires = format.parse(value, position) ?: return true
        if (position.index != value.length) return true

        return expires.time < nowMillis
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
