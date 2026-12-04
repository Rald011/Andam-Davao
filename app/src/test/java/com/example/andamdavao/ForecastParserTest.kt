package com.example.andamdavao

import com.example.andamdavao.utils.ForecastParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class ForecastParserTest {

    private val json = """
        {"daily":{
          "time":["2026-12-02","2026-12-03","2026-12-04"],
          "weather_code":[63,2,95],
          "temperature_2m_max":[31.4,32.0,29.6],
          "temperature_2m_min":[24.2,24.5,23.9],
          "precipitation_probability_max":[80,null,90]
        }}
    """.trimIndent()

    @Test
    fun parsesEveryDay() {
        val days = ForecastParser.parse(json)
        assertNotNull(days)
        assertEquals(3, days!!.size)
        assertEquals(31.4, days[0].high, 0.0)
        assertEquals(24.2, days[0].low, 0.0)
        assertEquals(80, days[0].rainChance)
    }

    @Test
    fun missingRainChanceStaysNullNotZero() {
        assertNull(ForecastParser.parse(json)!![1].rainChance)
    }

    @Test
    fun stormAndHeavyRainAreFlaggedAsAlertLevel() {
        val days = ForecastParser.parse(json)!!
        assertTrue(days[0].isAlertLevel)
        assertTrue(!days[1].isAlertLevel)
        assertTrue(days[2].isAlertLevel)
    }

    @Test
    fun todayIsLabelledByDateNotPosition() {
        assertEquals("Today", ForecastParser.dayLabel("2026-12-02", today = "2026-12-02"))
        assertEquals("Thu", ForecastParser.dayLabel("2026-12-03", today = "2026-12-02"))
        assertEquals("Wed", ForecastParser.dayLabel("2026-12-02", today = "2026-12-03"))
    }

    @Test
    fun currentDateIsLabelledToday() {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Manila")
        }.format(Date())
        assertEquals("Today", ForecastParser.dayLabel(today))
    }

    @Test
    fun garbageOrEmptyReturnsNull() {
        assertNull(ForecastParser.parse("not json"))
        assertNull(ForecastParser.parse("""{"daily":{"time":[],"weather_code":[],"temperature_2m_max":[],"temperature_2m_min":[]}}"""))
    }
}
