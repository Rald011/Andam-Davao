package com.example.andamdavao.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.andamdavao.R
import com.example.andamdavao.ui.theme.*

@Composable
fun LauncherLogoIcon(
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    Box(
        modifier = modifier.clip(RoundedCornerShape(24))
    ) {
        Image(
            painter = painterResource(
                if (isDark) R.drawable.ic_logo_background_dark else R.drawable.ic_launcher_background
            ),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .scale(1.5f)
        )
        Image(
            painter = painterResource(
                if (isDark) R.drawable.ic_logo_foreground_dark else R.drawable.ic_launcher_foreground
            ),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .scale(1.5f)
        )
    }
}

@Composable
fun AndamShieldLogo(
    modifier: Modifier = Modifier,
    showTagline: Boolean = true
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LauncherLogoIcon(
            modifier = Modifier.size(120.dp),
            contentDescription = stringResource(R.string.logo_content_description)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = stringResource(R.string.brand_andam),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )
        Text(
            text = stringResource(R.string.brand_davao),
            color = CrimsonRed,
            fontSize = 28.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 2.sp
        )

        if (showTagline) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.brand_tagline),
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
fun TopWaveAccent(
    modifier: Modifier = Modifier,
    height: Float = 140f
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height.dp)
    ) {
        val width = size.width
        val h = size.height

        val redPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(width, 0f)
            lineTo(width, h * 0.5f)
            cubicTo(width * 0.7f, h * 0.8f, width * 0.3f, h * 0.2f, 0f, h * 0.6f)
            close()
        }
        drawPath(redPath, color = CrimsonRed)

        val navyPath = Path().apply {
            moveTo(0f, 0f)
            lineTo(width, 0f)
            lineTo(width, h * 0.35f)
            cubicTo(width * 0.6f, h * 0.7f, width * 0.4f, h * 0.15f, 0f, h * 0.45f)
            close()
        }
        drawPath(navyPath, color = PrimaryNavy)
    }
}

@Composable
fun EvacuationStatusBadge(
    statusText: String,
    modifier: Modifier = Modifier
) {
    val (bgColor, textColor) = when (statusText.lowercase()) {
        "open" -> StatusVerifiedGreen to SurfaceWhite
        "full" -> StatusCautionAmber to TextPrimaryNavy
        "closed" -> CrimsonRed to SurfaceWhite
        else -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        color = bgColor,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Text(
            text = statusText,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
        )
    }
}

// Scales content to pressedScale while the interaction source reports pressed.
// Pass the same source to the clickable component so scale and ripple stay in sync.
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.97f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) pressedScale else 1f,
        animationSpec = tween(durationMillis = 100)
    )
    this.graphicsLayer { scaleX = scale; scaleY = scale }
}

sealed class NavTab(val route: String, val titleRes: Int, val icon: ImageVector, val badgeCount: Int = 0) {
    object Home : NavTab("home", R.string.nav_home, Icons.Default.Home)
    object Map : NavTab("map", R.string.nav_map, Icons.Default.LocationOn)
    object Alerts : NavTab("alerts", R.string.nav_alerts, Icons.Default.Notifications)
    object More : NavTab("more", R.string.nav_more, Icons.Default.Menu)

    companion object {
        fun fromRoute(route: String): NavTab = when (route) {
            "map" -> Map
            "alerts" -> Alerts
            "more" -> More
            else -> Home
        }
    }
}

@Composable
fun AndamBottomNavigation(
    currentRoute: String,
    onTabSelected: (NavTab) -> Unit,
    alertBadgeCount: Int = 0
) {
    val tabs = listOf(NavTab.Home, NavTab.Map, NavTab.Alerts, NavTab.More)

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 8.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
                .selectableGroup(),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEach { tab ->
                val isSelected = currentRoute == tab.route
                val badge = if (tab.route == NavTab.Alerts.route) alertBadgeCount else tab.badgeCount
                val tabTitle = stringResource(tab.titleRes)
                val tabDescription = if (tab.route == NavTab.Alerts.route && badge > 0) {
                    stringResource(R.string.nav_alerts_unread_description, tabTitle, badge)
                } else {
                    tabTitle
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .semantics(mergeDescendants = true) {
                            contentDescription = tabDescription
                        }
                        .selectable(
                            selected = isSelected,
                            onClick = { onTabSelected(tab) },
                            role = Role.Tab
                        )
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = if (isSelected) CrimsonRed else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(24.dp)
                        )

                        if (badge > 0) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(CrimsonRed),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (badge > 9) stringResource(R.string.nav_badge_more) else badge.toString(),
                                    color = SurfaceWhite,
                                    fontSize = 9.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    Text(
                        text = tabTitle,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) CrimsonRed else MaterialTheme.colorScheme.onSurface
                    )

                    if (isSelected) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(CrimsonRed)
                        )
                    }
                }
            }
        }
    }
}
