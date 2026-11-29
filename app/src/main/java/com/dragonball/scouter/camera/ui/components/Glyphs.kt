package com.dragonball.scouter.camera.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.ScouterScript
import kotlin.random.Random

/**
 * Scouter numerals rendered in the DBSScouter font (the scouter script seen in Dragon Ball Super: Broly, SIL OFL).
 * `glitch` in 0..1 scrambles digits and jitters them for the "over 9000" lens-crack moment.
 * Settings offers a Latin fallback.
 */
@Composable
fun GlyphNumber(
    value: Long,
    digitHeight: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    glitch: Float = 0f,
    glow: Boolean = true,
    latin: Boolean = false
) {
    var text = value.coerceAtLeast(0).toString()
    if (glitch > 0f) {
        val rnd = Random((System.nanoTime() / 50_000_000L).toInt())
        text = text.map { if (rnd.nextFloat() < glitch) ('0' + rnd.nextInt(10)) else it }.joinToString("")
    }
    val fontSize = (digitHeight.value * 0.95f).sp
    val style = TextStyle(fontFamily = if (latin) Orbitron else ScouterScript, fontSize = fontSize, textAlign = TextAlign.Center)
    val jitter = if (glitch > 0f) (Random((System.nanoTime() / 40_000_000L).toInt()).nextFloat() - 0.5f) * 10f * glitch else 0f
    Box(modifier) {
        if (glow) {
            Text(text, Modifier.blur(digitHeight * 0.12f), color = color.copy(alpha = 0.7f), style = style)
        }
        Text(text, Modifier.offset(x = jitter.dp), color = color, style = style)
    }
}

fun formatPower(p: Double): String {
    val v = p.toLong()
    return when {
        v >= 1_000_000_000 -> "%.2fB".format(v / 1e9)
        v >= 1_000_000 -> "%.2fM".format(v / 1e6)
        v >= 10_000 -> "%,d".format(v)
        else -> v.toString()
    }
}

fun formatBp(bp: Double): String = "%,d".format(bp.toLong())
