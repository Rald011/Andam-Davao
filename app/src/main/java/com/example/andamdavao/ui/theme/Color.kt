package com.example.andamdavao.ui.theme

import androidx.compose.ui.graphics.Color

val PrimaryNavy = Color(0xFF102D69)
val CrimsonRed = Color(0xFFD92535)
val EmergencyRed = Color(0xFFC62828)
val SurfaceWhite = Color(0xFFFFFFFF)
val RoyalBlue = Color(0xFF2469C8)
val IceBlue = Color(0xFFEAF1FC)
val LightGrayBackground = Color(0xFFF3F5F9)

val StatusVerifiedGreen = Color(0xFF2E7D32)
val StatusCautionAmber = Color(0xFFF57C00)
val HazardFloodRed = Color(0xFFD92535)
val HazardLandslideOrange = Color(0xFFE65100)

val TextPrimaryNavy = Color(0xFF102D69)
val TextSecondary = Color(0xFF5A6981)
val DividerGray = Color(0xFFE0E5EC)

val DarkBackground = Color(0xFF0E1420)
val DarkSurface = Color(0xFF171F2E)
val DarkSurfaceVariant = Color(0xFF222D42)
val DarkTextSecondary = Color(0xFFB4C0D6)
val DarkDivider = Color(0xFF34415A)

/**
 * One table for evacuation center status colors so the map legend and the map pins
 * always paint the same status in the same color.
 */
object StatusColors {
    val Open = StatusVerifiedGreen
    val Full = StatusCautionAmber
    val Closed = CrimsonRed
    val Unknown = Color(0xFF8E24AA)

    fun forStatus(status: String): Color = when (status.trim().lowercase()) {
        "open" -> Open
        "full" -> Full
        "closed" -> Closed
        else -> Unknown
    }
}

/** One severity to color rule for announcements, trimmed and case-insensitive. */
fun severityColorFor(severity: String): Color = when (severity.trim().lowercase()) {
    "urgent" -> CrimsonRed
    "emergency" -> EmergencyRed
    "advisory" -> RoyalBlue
    else -> StatusCautionAmber
}
