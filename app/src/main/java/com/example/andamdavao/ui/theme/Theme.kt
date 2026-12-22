package com.example.andamdavao.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.example.andamdavao.data.local.ThemeMode

val LocalIsDarkTheme = staticCompositionLocalOf { false }

private val LightColorScheme = lightColorScheme(
    primary = PrimaryNavy,
    secondary = CrimsonRed,
    tertiary = RoyalBlue,
    background = LightGrayBackground,
    surface = SurfaceWhite,
    onPrimary = SurfaceWhite,
    onSecondary = SurfaceWhite,
    onBackground = TextPrimaryNavy,
    onSurface = TextPrimaryNavy,
    onSurfaceVariant = TextSecondary,
    surfaceVariant = IceBlue,
    outline = DividerGray
)

private val DarkColorScheme = darkColorScheme(
    primary = RoyalBlue,
    secondary = CrimsonRed,
    tertiary = IceBlue,
    background = DarkBackground,
    surface = DarkSurface,
    onPrimary = SurfaceWhite,
    onSecondary = SurfaceWhite,
    onBackground = SurfaceWhite,
    onSurface = SurfaceWhite,
    onSurfaceVariant = DarkTextSecondary,
    surfaceVariant = DarkSurfaceVariant,
    outline = DarkDivider
)

@Composable
fun AndamDavaoTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val darkTheme = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = PrimaryNavy.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}