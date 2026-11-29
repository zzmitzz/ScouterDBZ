package com.dragonball.scouter.camera.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.R

/** Saiyan Sans by Ben Palmer (freeware): the Dragon Ball logo lettering. Use for big titles only. */
val SaiyanSans = FontFamily(Font(R.font.saiyan_sans))
val SaiyanSansLeft = FontFamily(Font(R.font.saiyan_sans_left))
val SaiyanSansRight = FontFamily(Font(R.font.saiyan_sans_right))

/** DBSScouter by Hackesta (SIL OFL 1.1): the scouter script from Dragon Ball Super: Broly. Digits 0-9 and A-Z. */
val ScouterScript = FontFamily(Font(R.font.dbs_scouter))

/** Bangers (SIL OFL): comic display font for headings. */
val Bangers = FontFamily(Font(R.font.bangers))

/** Orbitron (SIL OFL): HUD readouts. */
val Orbitron = FontFamily(Font(R.font.orbitron, FontWeight.Medium))

val Mono = Orbitron

val Typography = Typography(
    displayLarge = TextStyle(fontFamily = Bangers, fontSize = 56.sp, letterSpacing = 2.sp),
    displayMedium = TextStyle(fontFamily = Bangers, fontSize = 40.sp, letterSpacing = 1.5.sp),
    headlineMedium = TextStyle(fontFamily = Bangers, fontSize = 30.sp, letterSpacing = 1.sp),
    titleLarge = TextStyle(fontFamily = Bangers, fontSize = 24.sp, letterSpacing = 1.sp),
    titleMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = FontFamily.SansSerif, fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontFamily = Orbitron, fontWeight = FontWeight.Medium, fontSize = 13.sp, letterSpacing = 1.sp),
    labelSmall = TextStyle(fontFamily = Orbitron, fontSize = 10.sp, letterSpacing = 1.2.sp)
)
