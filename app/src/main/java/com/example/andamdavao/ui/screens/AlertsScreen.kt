package com.example.andamdavao.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andamdavao.data.model.PublicAnnouncement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.ui.components.DataStatusBanner
import com.example.andamdavao.ui.theme.*
import com.example.andamdavao.utils.TimeUtils

@Composable
fun AlertsScreen(
    onAnnouncementSelected: (PublicAnnouncement) -> Unit,
    viewModel: AppViewModel = viewModel()
) {
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    val tabs = remember { listOf("Latest", "History") }

    val state by viewModel.announcements.collectAsStateWithLifecycle()
    val quakes by viewModel.earthquakes.collectAsStateWithLifecycle()
    val latestAlerts = remember(state.items) {
        state.items.filter { !it.isHistory && !TimeUtils.isExpired(it.expiresAt) }
    }
    val historyAlerts = remember(state.items) { state.items.filter { it.isHistory } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LightGrayBackground)
    ) {
        Surface(
            color = SurfaceWhite,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(top = 16.dp, start = 16.dp, end = 16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Campaign,
                        contentDescription = "Alerts",
                        tint = PrimaryNavy,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Emergency Alerts",
                        color = PrimaryNavy,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                TabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = SurfaceWhite,
                    contentColor = CrimsonRed,
                    indicator = { tabPositions ->
                        TabRowDefaults.SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(tabPositions[selectedTab]),
                            color = CrimsonRed
                        )
                    }
                ) {
                    tabs.forEachIndexed { index, title ->
                        Tab(
                            selected = selectedTab == index,
                            onClick = { selectedTab = index },
                            text = {
                                Text(
                                    text = title,
                                    fontSize = 14.sp,
                                    fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selectedTab == index) CrimsonRed else TextSecondary
                                )
                            }
                        )
                    }
                }
            }
        }

        val currentList = remember(selectedTab, latestAlerts, historyAlerts) {
            if (selectedTab == 0) latestAlerts else historyAlerts
        }

        DataStatusBanner(
            state = state,
            onRetry = { viewModel.refresh() },
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (selectedTab == 0) {
                item(key = "quake_header") {
                    Column {
                        Text(
                            text = "Earthquakes near Davao",
                            color = PrimaryNavy,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Automatic \u2022 USGS \u2022 M4.0+ within 500 km \u2022 last 24 hours",
                            color = TextSecondary,
                            fontSize = 11.sp
                        )
                    }
                }
                if (quakes.events.isEmpty()) {
                    item(key = "quake_empty") {
                        Text(
                            text = when {
                                quakes.hasError -> "Earthquake data is unavailable right now."
                                quakes.isLoading -> "Checking USGS\u2026"
                                else -> "No M4.0+ earthquakes within 500 km in the last 24 hours."
                            },
                            color = TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                } else if (quakes.hasError) {
                    item(key = "quake_stale") {
                        Text(
                            text = "Could not reach USGS. Showing the last data received.",
                            color = TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }
                items(quakes.events, key = { "quake_" + it.id }) { quake ->
                    val quakeColor = when {
                        quake.magnitude >= 6.0 -> CrimsonRed
                        quake.magnitude >= 5.0 -> StatusCautionAmber
                        else -> RoyalBlue
                    }
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Surface(
                                color = quakeColor.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = "M" + String.format(java.util.Locale.US, "%.1f", quake.magnitude),
                                        color = quakeColor,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = quake.place,
                                    color = PrimaryNavy,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${quake.distanceKm} km from Davao \u2022 depth ${quake.depthKm.toInt()} km \u2022 " +
                                        TimeUtils.formatAgo(quake.timeMillis),
                                    color = TextPrimaryNavy,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Source: USGS (automatic). Not an official PHIVOLCS or NDRRMC bulletin.",
                                    color = TextSecondary,
                                    fontSize = 11.sp
                                )
                            }
                        }
                    }
                }
                item(key = "announcements_header") {
                    Text(
                        text = "Official announcements",
                        color = PrimaryNavy,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (currentList.isEmpty() && !state.isLoading) {
                item {
                    Text(
                        text = if (selectedTab == 0) "No active announcements right now." else "No past announcements.",
                        color = TextSecondary,
                        fontSize = 13.sp
                    )
                }
            }

            items(currentList, key = { it.id }) { alert ->
                val severityColor = severityColorFor(alert.severity)

                Card(
                    onClick = { onAnnouncementSelected(alert) },
                    colors = CardDefaults.cardColors(containerColor = SurfaceWhite),
                    shape = RoundedCornerShape(16.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Surface(
                            color = severityColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Alert",
                                    tint = severityColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = alert.title,
                                color = PrimaryNavy,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = alert.body,
                                color = TextPrimaryNavy,
                                fontSize = 13.sp,
                                maxLines = 2
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${alert.issuingAgency} • ${alert.publishedAt}",
                                color = TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
