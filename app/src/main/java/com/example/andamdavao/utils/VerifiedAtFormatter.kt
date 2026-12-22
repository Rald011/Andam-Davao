package com.example.andamdavao.utils

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Displays a Firestore verifiedAt timestamp as a readable local date.
 * minSdk is 24, so this uses java.text/java.util (available since API 1)
 * instead of java.time, which only exists on API 26+.
 */
object VerifiedAtFormatter {

    private val ISO_UTC = Regex("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,3})?Z$""")

    /**
     * Turns "2026-12-10T01:14:40.061Z" into "Dec 10, 2026, 9:14 AM" in [timeZone]
     * (default: the device time zone). Anything that is not an exact ISO 8601 UTC
     * string -- "Yesterday at 04:00 PM", "Pending Verification", "Recently" -- is
     * returned unchanged, so callers never invent a date.
     */
    fun formatVerifiedAt(value: String, timeZone: TimeZone = TimeZone.getDefault()): String {
        val text = value.trim()
        if (!ISO_UTC.matches(text)) return text
        return try {
            val instant = parseUtc(text) ?: return text
            SimpleDateFormat("MMM d, yyyy, h:mm a", Locale.US).apply {
                this.timeZone = timeZone
            }.format(instant)
        } catch (e: Exception) {
            text
        }
    }

    private fun parseUtc(text: String): Date? {
        val pattern = if (text.indexOf('.') > 0) {
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"
        } else {
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        }
        return SimpleDateFormat(pattern, Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }.parse(text)
    }
}
