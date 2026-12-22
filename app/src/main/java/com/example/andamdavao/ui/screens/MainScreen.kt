package com.example.andamdavao.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.utils.TimeUtils
import com.example.andamdavao.ui.components.AndamBottomNavigation
import com.example.andamdavao.ui.components.NavTab

private const val SUB_DIRECTORY = "directory"
private const val SUB_HOTLINES = "hotlines"
private const val SUB_GUIDES = "guides"
private const val SUB_FAVORITES = "favorites"
private const val SUB_EMERGENCY_CONTACTS = "emergency_contacts"
private const val SUB_NOTIFICATION_SETTINGS = "notification_settings"
private const val SUB_SETTINGS = "settings"
private const val SUB_PRIVACY = "privacy"
private const val SUB_ABOUT = "about"
private const val SUB_HELP = "help"

// What the content Box currently shows. AnimatedContent fades between values of
// this key, so the outgoing screen is rendered from a snapshot that cannot change mid-fade.
private data class ScreenKey(
    val centerId: String?,
    val announcementId: String?,
    val subScreen: String?,
    val tab: NavTab
)

@Composable
fun MainScreen(
    viewModel: AppViewModel = viewModel(),
    announcementId: String? = null,
    onAnnouncementOpened: () -> Unit = {}
) {
    // Only ids and strings are saved, so state survives rotation and process death.
    var currentTabRoute by rememberSaveable { mutableStateOf(NavTab.Home.route) }
    var selectedCenterId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedAnnouncementId by rememberSaveable { mutableStateOf<String?>(null) }
    var subScreen by rememberSaveable { mutableStateOf<String?>(null) }
    var directoryQuery by rememberSaveable { mutableStateOf("") }

    val centersState by viewModel.centers.collectAsStateWithLifecycle()
    val announcementsState by viewModel.announcements.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val favoritesMessage by viewModel.favoritesMessage.collectAsStateWithLifecycle()

    // A push notification may arrive before the alert list has loaded, so wait for the id.
    LaunchedEffect(announcementId, announcementsState.items) {
        val id = announcementId ?: return@LaunchedEffect
        if (announcementsState.items.none { it.id == id }) return@LaunchedEffect
        currentTabRoute = NavTab.Alerts.route
        selectedAnnouncementId = id
        subScreen = null
        onAnnouncementOpened()
    }

    // The favorites cap and sync failures are reported wherever the heart was tapped.
    val context = LocalContext.current
    LaunchedEffect(favoritesMessage) {
        val message = favoritesMessage
        if (message != null) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            viewModel.clearFavoritesMessage()
        }
    }

    val currentTab = NavTab.fromRoute(currentTabRoute)
    val selectedCenter = selectedCenterId?.let { id -> centersState.items.firstOrNull { it.id == id } }
    val selectedAnnouncement = selectedAnnouncementId?.let { id ->
        announcementsState.items.firstOrNull { it.id == id }
    }
    val screenKey = ScreenKey(
        centerId = selectedCenter?.id,
        announcementId = selectedAnnouncement?.id,
        subScreen = subScreen,
        tab = currentTab
    )
    val activeAlertCount = announcementsState.items.count {
        !it.isHistory && !TimeUtils.isExpired(it.expiresAt)
    }

    // System back button: close detail, then sub screen, then go back to Home.
    BackHandler(
        enabled = selectedCenter != null || selectedAnnouncement != null ||
                subScreen != null || currentTab != NavTab.Home
    ) {
        when {
            selectedCenter != null -> selectedCenterId = null
            selectedAnnouncement != null -> selectedAnnouncementId = null
            subScreen == SUB_PRIVACY -> subScreen = SUB_SETTINGS
            subScreen != null -> subScreen = null
            else -> currentTabRoute = NavTab.Home.route
        }
    }

    Scaffold(
        bottomBar = {
            AndamBottomNavigation(
                currentRoute = currentTab.route,
                alertBadgeCount = activeAlertCount,
                onTabSelected = { tab ->
                    currentTabRoute = tab.route
                    selectedCenterId = null
                    selectedAnnouncementId = null
                    subScreen = null
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedContent(
                targetState = screenKey,
                transitionSpec = {
                    fadeIn(tween(200)) togetherWith fadeOut(tween(200))
                },
                modifier = Modifier.fillMaxSize(),
                label = "screen"
            ) { key ->
                val selectedCenter = key.centerId?.let { id -> centersState.items.firstOrNull { it.id == id } }
                val selectedAnnouncement = key.announcementId?.let { id ->
                    announcementsState.items.firstOrNull { it.id == id }
                }
                when {
                    selectedCenter != null -> {
                        EvacuationCenterDetailScreen(
                            center = selectedCenter,
                            isFavorite = selectedCenter.id in favorites,
                            onToggleFavorite = { viewModel.toggleFavorite(selectedCenter.id) },
                            onBackClicked = { selectedCenterId = null }
                        )
                    }

                    selectedAnnouncement != null -> {
                        AlertDetailScreen(
                            announcement = selectedAnnouncement,
                            onBackClicked = { selectedAnnouncementId = null }
                        )
                    }

                    key.subScreen == SUB_DIRECTORY -> {
                        EvacuationDirectoryScreen(
                            initialQuery = directoryQuery,
                            onCenterSelected = { center -> selectedCenterId = center.id },
                            onBackClicked = { subScreen = null },
                            viewModel = viewModel
                        )
                    }

                    key.subScreen == SUB_FAVORITES -> {
                        FavoritesScreen(
                            onCenterSelected = { center -> selectedCenterId = center.id },
                            onBackClicked = { subScreen = null },
                            viewModel = viewModel
                        )
                    }

                    key.subScreen == SUB_EMERGENCY_CONTACTS -> {
                        EmergencyContactsScreen(onBackClicked = { subScreen = null })
                    }

                    key.subScreen == SUB_NOTIFICATION_SETTINGS -> {
                        NotificationSettingsScreen(
                            onBackClicked = { subScreen = null }
                        )
                    }

                    key.subScreen == SUB_ABOUT -> {
                        AboutScreen(
                            onBackClicked = { subScreen = null },
                            onPrivacyClicked = { subScreen = SUB_PRIVACY }
                        )
                    }

                    key.subScreen == SUB_HELP -> {
                        HelpSupportScreen(onBackClicked = { subScreen = null })
                    }

                    key.subScreen == SUB_SETTINGS -> {
                        SettingsScreen(
                            onBackClicked = { subScreen = null },
                            onPrivacyClicked = { subScreen = SUB_PRIVACY },
                            viewModel = viewModel
                        )
                    }

                    key.subScreen == SUB_PRIVACY -> {
                        PrivacyScreen(onBackClicked = { subScreen = SUB_SETTINGS })
                    }

                    key.subScreen == SUB_HOTLINES -> HotlinesScreen(onBackClicked = { subScreen = null })

                    key.subScreen == SUB_GUIDES -> GuidesScreen(onBackClicked = { subScreen = null })

                    else -> {
                        when (key.tab) {
                            NavTab.Home -> HomeScreen(
                                onNavigateToMap = { currentTabRoute = NavTab.Map.route },
                                onNavigateToCenters = { query ->
                                    directoryQuery = query
                                    subScreen = SUB_DIRECTORY
                                },
                                onNavigateToHotlines = { subScreen = SUB_HOTLINES },
                                onNavigateToGuides = { subScreen = SUB_GUIDES },
                                onNavigateToAlerts = { currentTabRoute = NavTab.Alerts.route },
                                onAnnouncementSelected = { selectedAnnouncementId = it.id },
                                viewModel = viewModel
                            )

                            NavTab.Map -> MapScreen(viewModel = viewModel)

                            NavTab.Alerts -> AlertsScreen(
                                onAnnouncementSelected = { selectedAnnouncementId = it.id },
                                viewModel = viewModel
                            )

                            NavTab.More -> MoreScreen(
                                onHotlinesClicked = { subScreen = SUB_HOTLINES },
                                onGuidesClicked = { subScreen = SUB_GUIDES },
                                onFavoritesClicked = { subScreen = SUB_FAVORITES },
                                onEmergencyContactsClicked = { subScreen = SUB_EMERGENCY_CONTACTS },
                                onNotificationSettingsClicked = { subScreen = SUB_NOTIFICATION_SETTINGS },
                                onSettingsClicked = { subScreen = SUB_SETTINGS },
                                onAboutClicked = { subScreen = SUB_ABOUT },
                                onHelpClicked = { subScreen = SUB_HELP },
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }
        }
    }
}
