package com.dragonball.scouter.camera.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// ---- Dragon Ball palette ----
val GiOrange = Color(0xFFF47C20)
val GiOrangeDeep = Color(0xFFD9541A)
val GiBlue = Color(0xFF2F4FA3)
val Navy = Color(0xFF0B1026)
val NavyPanel = Color(0xFF151B3A)
val NavyLine = Color(0xFF2B3566)
val StarRed = Color(0xFFD7263D)
val BallOrange = Color(0xFFFF9E1B)
val BallOrangeLight = Color(0xFFFFD36B)
val SaiyanGold = Color(0xFFFFD23F)
val KaiokenRed = Color(0xFFFF3B3B)
val SsjBlue = Color(0xFF55C8FF)
val Cream = Color(0xFFFFF4E3)
val Mist = Color(0xFFD8DCEC)
val Sky = Color(0xFF7FC8FF)

// ---- Scouter lens ----
val ScouterGreen = Color(0xFF39FF6A)
val ScouterGreenDim = Color(0xFF1E8F3E)
val ScouterTint = Color(0x5520C040)
val ReticleRed = Color(0xFFFF3B3B)

// ---- Radar ----
val RadarGreen = Color(0xFF2BD66A)
val RadarGreenDark = Color(0xFF0B3A1E)
val RadarGrid = Color(0xFF127A3B)
val BlipYellow = Color(0xFFFFD23A)

// Legacy names still used by screens; mapped onto the new palette.
val Ink = Navy
val Panel = NavyPanel
val PanelLine = NavyLine
val Gold = SaiyanGold
val Ember = GiOrange
val Ascend = SsjBlue

/** Warm sky gradient like the series' daytime skies. */
val SkyBrush = Brush.verticalGradient(listOf(Color(0xFF5FB4FF), Color(0xFF9ED8FF), Color(0xFFFFE9C2)))
/** Dark space gradient for the app background. */
val SpaceBrush = Brush.verticalGradient(listOf(Color(0xFF0B1026), Color(0xFF151B3A), Color(0xFF0B1026)))
/** Super Saiyan gold flare. */
val GoldBrush = Brush.radialGradient(listOf(Color(0xFFFFF2B0), SaiyanGold, GiOrange))

private val DarkColorScheme = darkColorScheme(
    primary = GiOrange,
    onPrimary = Navy,
    primaryContainer = GiOrangeDeep,
    onPrimaryContainer = Cream,
    secondary = SaiyanGold,
    onSecondary = Navy,
    tertiary = GiBlue,
    onTertiary = Cream,
    background = Navy,
    onBackground = Mist,
    surface = NavyPanel,
    onSurface = Mist,
    surfaceVariant = Color(0xFF1C2450),
    onSurfaceVariant = Color(0xFFA7AEC9),
    outline = NavyLine,
    error = StarRed
)

@Composable
fun ScouterDBZTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = DarkColorScheme, typography = Typography, content = content)
}
