package com.example.andamdavao.data.repository

import com.example.andamdavao.data.model.EarthquakeEvent
import com.example.andamdavao.utils.EarthquakeParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * Recent earthquakes from the USGS public GeoJSON feed (free, no API key).
 * Not an official PHIVOLCS or NDRRMC bulletin; the UI says so.
 */
class EarthquakeRepository {

    suspend fun fetchNearDavao(): Result<List<EarthquakeEvent>> = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(FEED_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return@withContext Result.failure(IllegalStateException("USGS HTTP ${connection.responseCode}"))
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val events = EarthquakeParser.parse(body)
                ?: return@withContext Result.failure(IllegalStateException("Unreadable USGS data"))
            Result.success(events)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private companion object {
        const val FEED_URL = "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/2.5_day.geojson"
    }
}
