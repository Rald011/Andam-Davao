package com.example.andamdavao

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import com.example.andamdavao.ui.AppViewModel
import com.example.andamdavao.ui.AuthState
import com.example.andamdavao.ui.screens.MainScreen
import com.example.andamdavao.ui.screens.SignInScreen
import com.example.andamdavao.ui.screens.SplashScreen
import com.example.andamdavao.ui.theme.AndamDavaoTheme
import com.google.firebase.messaging.FirebaseMessaging

enum class Screen { Splash, Main, SignIn }

class MainActivity : ComponentActivity() {

    private lateinit var appViewModel: AppViewModel
    private var announcementToOpen by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG_LIFECYCLE, "onCreate: restoring the session and building the UI")
        enableEdgeToEdge()

        appViewModel = ViewModelProvider(this)[AppViewModel::class.java]
        announcementToOpen = intent.getStringExtra(EXTRA_ANNOUNCEMENT_ID)

        subscribeToPublicAlerts()
        requestNotificationPermissionIfNeeded()

        setContent {
            val themeMode by appViewModel.themeMode.collectAsState()
            AndamDavaoTheme(themeMode = themeMode) {
                // rememberSaveable so rotation does not send the user back to the splash screen.
                var currentScreen by rememberSaveable { mutableStateOf(Screen.Splash) }
                var splashComplete by rememberSaveable { mutableStateOf(false) }
                val authState by appViewModel.authState.collectAsState()

                // One transition decides the screen, so the splash callback and authState cannot race.
                LaunchedEffect(splashComplete, authState) {
                    if (!splashComplete) return@LaunchedEffect
                    currentScreen = when (authState) {
                        is AuthState.SignedIn -> Screen.Main
                        AuthState.Working -> if (appViewModel.hasSignedInUser()) {
                            Screen.Main
                        } else {
                            return@LaunchedEffect
                        }
                        else -> Screen.SignIn
                    }
                }

                when (currentScreen) {
                    Screen.Splash -> {
                        SplashScreen(onSplashComplete = { splashComplete = true })
                    }

                    Screen.SignIn -> {
                        SignInScreen(
                            onBackClicked = { finish() },
                            onSignedIn = { currentScreen = Screen.Main },
                            viewModel = appViewModel
                        )
                    }

                    Screen.Main -> {
                        MainScreen(
                            viewModel = appViewModel,
                            announcementId = announcementToOpen,
                            onAnnouncementOpened = {
                                announcementToOpen = null
                                intent.removeExtra(EXTRA_ANNOUNCEMENT_ID)
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        announcementToOpen = intent.getStringExtra(EXTRA_ANNOUNCEMENT_ID)
    }

    override fun onStart() {
        super.onStart()
        Log.d(TAG_LIFECYCLE, "onStart: visible")
    }

    override fun onResume() {
        super.onResume()
        Log.d(TAG_LIFECYCLE, "onResume: foreground and interactive")
    }

    override fun onPause() {
        super.onPause()
        Log.d(TAG_LIFECYCLE, "onPause: leaving the foreground")
    }

    override fun onStop() {
        super.onStop()
        Log.d(TAG_LIFECYCLE, "onStop: no longer visible")
    }

    override fun onRestart() {
        super.onRestart()
        Log.d(TAG_LIFECYCLE, "onRestart: returning after being stopped")
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG_LIFECYCLE, "onDestroy: releasing the activity")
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
                .addOnFailureListener { error ->
                    // The next launch subscribes again. Alerts still show in the app meanwhile.
                    Log.w(TAG, "Could not subscribe to $TOPIC_PUBLIC_ALERTS", error)
                }
        } catch (e: Exception) {
            // Firebase not initialised (missing google-services.json). The app still works.
        }
    }

    companion object {
        const val EXTRA_ANNOUNCEMENT_ID = "com.example.andamdavao.extra.ANNOUNCEMENT_ID"
        const val TOPIC_PUBLIC_ALERTS = "public_alerts"
        const val TAG = "MainActivity"
        const val TAG_LIFECYCLE = "AndamLifecycle"
    }
}
