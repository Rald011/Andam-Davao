package com.example.andamdavao.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andamdavao.R
import com.example.andamdavao.data.model.PublicAnnouncement
import com.example.andamdavao.ui.components.LauncherLogoIcon
import com.example.andamdavao.utils.TimeUtils
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.ui.components.DataStatusBanner
import com.example.andamdavao.ui.components.WeatherCard
import com.example.andamdavao.ui.components.pressScale
import com.example.andamdavao.ui.theme.*

@Composable
fun HomeScreen(
    onNavigateToMap: () -> Unit,
    onNavigateToCenters: (String) -> Unit,
    onNavigateToHotlines: () -> Unit,
    onNavigateToGuides: () -> Unit,
    onNavigateToAlerts: () -> Unit,
    onAnnouncementSelected: (PublicAnnouncement) -> Unit,
    viewModel: AppViewModel = viewModel()
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }

    val announcementsState by viewModel.announcements.collectAsStateWithLifecycle()
    val weatherState by viewModel.weather.collectAsStateWithLifecycle()
    val forecastState by viewModel.forecast.collectAsStateWithLifecycle()

    val activeAnnouncements = remember(announcementsState.items) {
        announcementsState.items.filter {
            !it.isHistory && !TimeUtils.isExpired(it.expiresAt)
        }
    }
    // The feed is ordered newest first, so the first urgent alert is the latest one.
    val primaryAlert = remember(activeAnnouncements) {
        activeAnnouncements.firstOrNull { it.severity.trim().let { s -> s.equals("Urgent", ignoreCase = true) || s.equals("Emergency", ignoreCase = true) } }
    }
    val urgentAlerts = remember(activeAnnouncements) {
        activeAnnouncements.filter {
            it.severity.trim().let { s -> s.equals("Urgent", ignoreCase = true) || s.equals("Emergency", ignoreCase = true) }
        }
    }
    // Alerts beyond the primary one shown on the urgent card.
    val moreAlertsCount = urgentAlerts.size - 1

    val unreadAlertsDescription = stringResource(R.string.home_unread_alerts_description)

    // One blue for the map, centers and guides icons (text keeps the default tint).
    val quickActionIconColor = RoyalBlue

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LauncherLogoIcon(
                            modifier = Modifier.size(36.dp),
                            contentDescription = stringResource(R.string.logo_content_description)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.brand_full_name),
                                color = CrimsonRed,
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.Black
                            )
                            Text(
                                text = stringResource(R.string.brand_tagline),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Box(contentAlignment = Alignment.TopEnd) {
                        IconButton(
                            onClick = onNavigateToAlerts,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = stringResource(R.string.home_notifications_description),
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        if (activeAnnouncements.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 8.dp, end = 8.dp)
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(CrimsonRed)
                                    .semantics { contentDescription = unreadAlertsDescription }
                            )
                        }
                    }
                }
            }
        }

        item {
            DataStatusBanner(
                state = announcementsState,
                onRetry = { viewModel.refresh() },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
            )
        }

        primaryAlert?.let { alert ->
            val alertColor = severityColorFor(alert.severity)
            item {
                Box(modifier = Modifier.padding(16.dp)) {
                    Card(
                        onClick = { onAnnouncementSelected(alert) },
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.12f)
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = alertColor,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Warning,
                                        contentDescription = stringResource(R.string.alerts_icon_warning),
                                        tint = SurfaceWhite,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alert.title,
                                    color = alertColor,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = alert.body,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2
                                )
                                if (moreAlertsCount > 0) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = pluralStringResource(
                                            R.plurals.home_more_alerts,
                                            moreAlertsCount,
                                            moreAlertsCount
                                        ),
                                        color = CrimsonRed,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable { onNavigateToAlerts() }
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = stringResource(R.string.action_view_details),
                                        color = alertColor,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = null,
                                        tint = alertColor,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionCard(
                        title = stringResource(R.string.home_quick_action_hotlines),
                        icon = Icons.Default.Phone,
                        tint = SurfaceWhite,
                        iconTint = SurfaceWhite,
                        containerColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onNavigateToHotlines
                    )
                    QuickActionCard(
                        title = stringResource(R.string.home_quick_action_map),
                        icon = Icons.Default.LocationOn,
                        iconTint = quickActionIconColor,
                        iconBackground = quickActionIconColor.copy(alpha = 0.12f),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onNavigateToMap
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    QuickActionCard(
                        title = stringResource(R.string.home_quick_action_centers),
                        icon = Icons.Default.Apartment,
                        iconTint = quickActionIconColor,
                        iconBackground = quickActionIconColor.copy(alpha = 0.12f),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = { onNavigateToCenters("") }
                    )
                    QuickActionCard(
                        title = stringResource(R.string.home_quick_action_guides),
                        icon = Icons.Default.VerifiedUser,
                        iconTint = quickActionIconColor,
                        iconBackground = quickActionIconColor.copy(alpha = 0.12f),
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        onClick = onNavigateToGuides
                    )
                }
            }
        }

        item {
            Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.home_search_placeholder), fontSize = 14.sp, lineHeight = 19.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = stringResource(R.string.action_search),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNavigateToCenters(searchQuery) }),
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = RoyalBlue,
                        unfocusedBorderColor = Color.Transparent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        item {
            WeatherCard(
                state = weatherState,
                forecastState = forecastState,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)
            )
        }

        item {
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_latest_updates),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 18.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = stringResource(R.string.home_see_all),
                    color = CrimsonRed,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable { onNavigateToAlerts() }
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }

        if (activeAnnouncements.isEmpty() && !announcementsState.isLoading) {
            item {
                Text(
                    text = stringResource(R.string.alerts_no_active),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        activeAnnouncements.take(2).forEach { announcement ->
            item(key = announcement.id) {
                Card(
                    onClick = { onAnnouncementSelected(announcement) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.size(50.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Shield,
                                    contentDescription = stringResource(R.string.home_davao_icon_description),
                                    tint = RoyalBlue,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = announcement.title,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.alerts_meta, announcement.issuingAgency, announcement.publishedAt),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = stringResource(R.string.home_details_description),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun QuickActionCard(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    iconTint: Color = tint,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    iconBackground: Color = Color.Transparent
) {
    val interactionSource = remember { MutableInteractionSource() }
    Card(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.pressScale(interactionSource)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .padding(vertical = 18.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconBackground)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                color = tint,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}
