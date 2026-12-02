package com.example.andamdavao.data.model

data class DailyForecast(
    val date: String,          // yyyy-MM-dd, Davao local date
    val weatherCode: Int,
    val condition: String,
    val high: Double,
    val low: Double,
    val rainChance: Int?,      // percent, null when the source has no value
    val isAlertLevel: Boolean
)

data class ForecastState(
    val days: List<DailyForecast> = emptyList(),
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    val lastUpdatedMillis: Long = 0L
)
