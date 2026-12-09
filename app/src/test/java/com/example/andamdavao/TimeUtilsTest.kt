package com.example.andamdavao

import com.example.andamdavao.utils.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class TimeUtilsTest {
    private val min = 60_000L

    private fun manilaMillis(text: String): Long =
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Manila")
        }.parse(text)!!.time

    @Test
    fun formatsRelativeTimes() {
        val now = 10_000_000_000L
        assertEquals("just now", TimeUtils.formatAgo(now - 20_000L, now))
        assertEquals("5 min ago", TimeUtils.formatAgo(now - 5 * min, now))
        assertEquals("1 hour ago", TimeUtils.formatAgo(now - 60 * min, now))
        assertEquals("3 hours ago", TimeUtils.formatAgo(now - 180 * min, now))
        assertEquals("1 day ago", TimeUtils.formatAgo(now - 24 * 60 * min, now))
        assertEquals("4 days ago", TimeUtils.formatAgo(now - 4 * 24 * 60 * min, now))
    }

    @Test
    fun futureTimestampDoesNotGoNegative() {
        assertEquals("just now", TimeUtils.formatAgo(2_000L, 1_000L))
    }

    @Test
    fun detectsExpiredAnnouncements() {
        val now = manilaMillis("2026-12-02 12:00")
        assertEquals(true, TimeUtils.isExpired("2026-12-02 11:59 AM", now))
        assertEquals(false, TimeUtils.isExpired("2026-12-02 12:01 PM", now))
        assertEquals(false, TimeUtils.isExpired("2026-12-03 01:00 PM", now))
        assertEquals(true, TimeUtils.isExpired("2026-12-02 12:00 AM", now))
        assertEquals(false, TimeUtils.isExpired("", now))
    }

    @Test
    fun malformedTimestampsCountAsExpired() {
        val now = manilaMillis("2026-12-02 12:00")
        assertEquals(true, TimeUtils.isExpired("not a date", now))
        assertEquals(true, TimeUtils.isExpired("2026-12-03 12:00", now))
        assertEquals(true, TimeUtils.isExpired("2026-12-03 13:00 PM", now))
        assertEquals(true, TimeUtils.isExpired("2026-12-03 00:00 AM", now))
        assertEquals(true, TimeUtils.isExpired("2026-12-03 13:00 AM", now))
        assertEquals(true, TimeUtils.isExpired("2026-12-03 25:00 PM", now))
        assertEquals(true, TimeUtils.isExpired("2026-02-30 10:00 AM", now))
        assertEquals(true, TimeUtils.isExpired("2026-12-03 12:01 PM junk", now))
    }

    @Test
    fun formatsManilaTimestampsForDisplay() {
        assertEquals(
            "2026-12-31 11:59 PM",
            TimeUtils.formatManilaDate(Date(manilaMillis("2026-12-31 23:59")))
        )
        assertEquals(
            "2026-12-31 12:05 AM",
            TimeUtils.formatManilaDate(Date(manilaMillis("2026-12-31 00:05")))
        )
    }

    @Test
    fun expiryIsReadAsManilaLocalTime() {
        val now = manilaMillis("2026-12-03 09:00")
        assertEquals(true, TimeUtils.isExpired("2026-12-03 08:00 AM", now))
        assertEquals(false, TimeUtils.isExpired("2026-12-03 10:00 AM", now))
    }
}
