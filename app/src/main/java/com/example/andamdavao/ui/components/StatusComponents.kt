package com.example.andamdavao.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andamdavao.R
import com.example.andamdavao.data.model.DataState
import com.example.andamdavao.data.model.WeatherState
import com.example.andamdavao.ui.theme.*
import com.example.andamdavao.utils.TimeUtils

/** Tells the user when they are looking at saved, sample or missing data. Hidden when all is well. */
@Composable
fun DataStatusBanner(
    state: DataState<*>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    emptyText: String? = null
) {
    val message: String? = when {
        state.isSample ->
            stringResource(R.string.status_banner_sample_data)
        state.isFromCache && !state.isLoading -> {
            val ago = state.lastUpdatedMillis?.takeIf { it > 0L }
                ?.let { TimeUtils.formatAgo(it) }
            if (ago != null) {
                stringResource(R.string.status_banner_cached_time, ago)
            } else {
                stringResource(R.string.status_banner_cached)
            }
        }
        state.hasError && state.isEmpty && !state.isLoading ->
            state.errorMessage ?: stringResource(R.string.status_banner_load_error)
        state.isEmpty && !state.isLoading && emptyText != null -> emptyText
        else -> null
    }
    if (message == null) return

    val showRetry = state.hasError && !state.isLoading

    Surface(
        color = StatusCautionAmber.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CloudOff,
                contentDescription = null,
                tint = StatusCautionAmber,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = message,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                modifier = Modifier.weight(1f)
            )
            if (showRetry) {
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.action_retry), color = CrimsonRed, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun WeatherCard(
    state: WeatherState,
    modifier: Modifier = Modifier
) {
    val alert = state is WeatherState.Available && state.data.isAlertLevel
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (alert) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Cloud,
                contentDescription = null,
                tint = if (alert) CrimsonRed else RoyalBlue,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))

            when (state) {
                WeatherState.Loading -> Text(
                    text = stringResource(R.string.weather_loading),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )

                WeatherState.Unavailable -> Text(
                    text = stringResource(R.string.weather_unavailable),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 18.sp
                )

                is WeatherState.Available -> {
                    val w = state.data
                    Column {
                        Text(
                            text = stringResource(R.string.weather_summary, w.temperature.toInt(), w.condition),
                            color = if (alert) CrimsonRed else MaterialTheme.colorScheme.onSurface,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val details = buildList {
                            add(stringResource(R.string.weather_wind, w.windSpeed.toInt()))
                            w.humidity?.let { add(stringResource(R.string.weather_humidity, it)) }
                            w.rainProbability?.let { add(stringResource(R.string.weather_rain_chance, it)) }
                        }.joinToString("  |  ")
                        Text(text = details, color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, lineHeight = 16.sp)
                        val ago = TimeUtils.formatAgo(w.fetchedAtMillis)
                        Text(
                            text = if (state.isStale) {
                                stringResource(R.string.weather_saved_stale, ago)
                            } else {
                                stringResource(R.string.weather_updated, ago)
                            },
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    }
}
