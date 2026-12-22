package com.example.andamdavao

import com.example.andamdavao.utils.VerifiedAtFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

class VerifiedAtFormatterTest {

    private val manila = TimeZone.getTimeZone("Asia/Manila")

    @Test
    fun isoWithMillisecondsIsShownInManila() {
        assertEquals(
            "Dec 10, 2026, 9:14 AM",
            VerifiedAtFormatter.formatVerifiedAt("2026-12-10T01:14:40.061Z", manila)
        )
    }

    @Test
    fun isoWithoutMillisecondsIsShownInManila() {
        assertEquals(
            "Dec 10, 2026, 9:14 AM",
            VerifiedAtFormatter.formatVerifiedAt("2026-12-10T01:14:40Z", manila)
        )
    }

    @Test
    fun nonIsoTextIsReturnedUnchanged() {
        assertEquals(
            "Yesterday at 04:00 PM",
            VerifiedAtFormatter.formatVerifiedAt("Yesterday at 04:00 PM", manila)
        )
        assertEquals(
            "Pending Verification",
            VerifiedAtFormatter.formatVerifiedAt("Pending Verification", manila)
        )
        assertEquals(
            "Recently",
            VerifiedAtFormatter.formatVerifiedAt("Recently", manila)
        )
    }
}
