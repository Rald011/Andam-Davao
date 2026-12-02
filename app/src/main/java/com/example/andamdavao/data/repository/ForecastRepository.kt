package com.example.andamdavao.data.repository

import com.example.andamdavao.data.model.DailyForecast
import com.example.andamdavao.utils.ForecastParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/** 7-day Davao forecast from Open-Meteo (free, no API key), the same service as the current weather. */
class ForecastRepository {

    suspend fun fetchDavaoForecast(): Result<List<DailyForecast>> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(IllegalStateException("Forecast HTTP ${connection.responseCode}"))
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val days = ForecastParser.parse(body)
                ?: return@withContext Result.failure(IllegalStateException("Unreadable forecast data"))
            Result.success(days)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val API_URL = "https://api.open-meteo.com/v1/forecast" +
                "?latitude=7.0722&longitude=125.6131" +
                "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max" +
                "&forecast_days=7&timezone=Asia%2FManila"
    }
}
