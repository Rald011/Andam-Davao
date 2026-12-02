package com.example.andamdavao.data.model

data class EarthquakeEvent(
    val id: String,
    val magnitude: Double,
    val place: String,
    val timeMillis: Long,
    val depthKm: Double,
    val latitude: Double,
    val longitude: Double,
    val distanceKm: Double,
    val url: String
)

data class EarthquakeState(
    val events: List<EarthquakeEvent> = emptyList(),
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
    val lastUpdatedMillis: Long = 0L
)
