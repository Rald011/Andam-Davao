package com.example.andamdavao

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.google.firebase.messaging.FirebaseMessaging
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import com.example.andamdavao.ui.screens.MainScreen
import com.example.andamdavao.ui.screens.SplashScreen
import com.example.andamdavao.ui.screens.WelcomeScreen
import com.example.andamdavao.ui.theme.AndamDavaoTheme

enum class Screen { Splash, Welcome, Main }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val prefs = getSharedPreferences("andam_prefs", Context.MODE_PRIVATE)

        com.example.andamdavao.service.NotificationChannels.ensure(this)
        subscribeToPublicAlerts()
        requestNotificationPermissionIfNeeded()

        setContent {
            AndamDavaoTheme {
                // rememberSaveable so rotation does not send the user back to the splash screen.
                var currentScreen by rememberSaveable { mutableStateOf(Screen.Splash) }

                when (currentScreen) {
                    Screen.Splash -> {
                        SplashScreen(
                            onSplashComplete = {
                                // Returning users go straight to the app. In an emergency
                                // nobody wants to tap through a welcome screen.
                                currentScreen = if (prefs.getBoolean(KEY_SEEN_WELCOME, false)) {
                                    Screen.Main
                                } else {
                                    Screen.Welcome
                                }
                            }
                        )
                    }

                    Screen.Welcome -> {
                        WelcomeScreen(
                            onContinueAsGuest = {
                                prefs.edit().putBoolean(KEY_SEEN_WELCOME, true).apply()
                                currentScreen = Screen.Main
                            },
                            onSignInClicked = {
                                Toast.makeText(
                                    this,
                                    "Sign in is coming soon. Continuing as guest.",
                                    Toast.LENGTH_LONG
                                ).show()
                                prefs.edit().putBoolean(KEY_SEEN_WELCOME, true).apply()
                                currentScreen = Screen.Main
                            }
                        )
                    }

                    Screen.Main -> {
                        MainScreen(
                            onSignInClicked = {
                                Toast.makeText(
                                    this,
                                    "Sign in is coming soon.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        )
                    }
                }
            }
        }
    }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* alerts still show in-app if denied */ }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Anyone with the app gets citywide alerts. Safe no-op if Firebase is not configured yet. */
    private fun subscribeToPublicAlerts() {
        try {
            FirebaseMessaging.getInstance().subscribeToTopic(TOPIC_PUBLIC_ALERTS)
        } catch (e: Exception) {
            // Firebase not initialised (missing google-services.json). The app still works.
        }
    }

    private companion object {
        const val KEY_SEEN_WELCOME = "seen_welcome"
        const val TOPIC_PUBLIC_ALERTS = "public_alerts"
    }
}
