package com.example.andamdavao.utils

import com.example.andamdavao.data.model.EarthquakeEvent
import org.json.JSONObject

object EarthquakeParser {
    const val DAVAO_LAT = 7.0722
    const val DAVAO_LON = 125.6131

    /**
     * Parses a USGS GeoJSON earthquake feed and keeps real earthquakes at or above
     * [minMagnitude] within [maxDistanceKm] of Davao City, newest first.
     * Returns null when the payload cannot be read, so the UI can say "unavailable"
     * instead of showing an empty "all clear".
     */
    fun parse(
        json: String,
        minMagnitude: Double = 4.0,
        maxDistanceKm: Double = 500.0,
        limit: Int = 10
    ): List<EarthquakeEvent>? {
        return try {
            val features = JSONObject(json).getJSONArray("features")
            val out = mutableListOf<EarthquakeEvent>()
            for (i in 0 until features.length()) {
                val feature = features.getJSONObject(i)
                val props = feature.getJSONObject("properties")
                if (props.isNull("mag")) continue
                if (props.optString("type", "earthquake") != "earthquake") continue
                val magnitude = props.getDouble("mag")
                if (magnitude < minMagnitude) continue

                val coords = feature.getJSONObject("geometry").getJSONArray("coordinates")
                val lon = coords.getDouble(0)
                val lat = coords.getDouble(1)
                val depth = if (coords.length() > 2) coords.getDouble(2) else 0.0
                val distance = LocationUtils.calculateDistanceKm(DAVAO_LAT, DAVAO_LON, lat, lon)
                if (distance > maxDistanceKm) continue

                out += EarthquakeEvent(
                    id = feature.optString("id", "quake_$i"),
                    magnitude = magnitude,
                    place = props.optString("place", "Unknown location"),
                    timeMillis = props.getLong("time"),
                    depthKm = depth,
                    latitude = lat,
                    longitude = lon,
                    distanceKm = distance,
                    url = props.optString("url", "")
                )
            }
            out.sortedByDescending { it.timeMillis }.take(limit)
        } catch (e: Exception) {
            null
        }
    }
}
