package com.example.andamdavao.utils

import com.example.andamdavao.data.model.DailyForecast
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale

object ForecastParser {

    /**
     * Parses an Open-Meteo daily forecast. Returns null when the payload is unusable,
     * so the UI says "unavailable" and never shows made-up numbers.
     */
    fun parse(json: String): List<DailyForecast>? {
        return try {
            val daily = JSONObject(json).getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val highs = daily.getJSONArray("temperature_2m_max")
            val lows = daily.getJSONArray("temperature_2m_min")
            val rain = daily.optJSONArray("precipitation_probability_max")

            val days = mutableListOf<DailyForecast>()
            for (i in 0 until dates.length()) {
                if (codes.isNull(i) || highs.isNull(i) || lows.isNull(i)) continue
                val (condition, alert) = WeatherParser.decodeWeatherCode(codes.getInt(i))
                days += DailyForecast(
                    date = dates.getString(i),
                    weatherCode = codes.getInt(i),
                    condition = condition,
                    high = highs.getDouble(i),
                    low = lows.getDouble(i),
                    rainChance = if (rain == null || rain.isNull(i)) null else rain.getInt(i),
                    isAlertLevel = alert
                )
            }
            days.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            null
        }
    }

    /** "Today" for the first day, otherwise a short weekday like "Thu". */
    fun dayLabel(date: String, isFirst: Boolean): String {
        if (isFirst) return "Today"
        return try {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)
            if (parsed == null) date else SimpleDateFormat("EEE", Locale.US).format(parsed)
        } catch (e: Exception) {
            date
        }
    }

    fun symbolFor(code: Int): String = when (code) {
        0 -> "\u2600\uFE0F"
        1, 2, 3 -> "\u26C5"
        45, 48 -> "\uD83C\uDF2B\uFE0F"
        51, 53, 55, 61 -> "\uD83C\uDF26\uFE0F"
        63, 65, 80, 81, 82 -> "\uD83C\uDF27\uFE0F"
        95, 96, 99 -> "\u26C8\uFE0F"
        else -> "\u2601\uFE0F"
    }
}
