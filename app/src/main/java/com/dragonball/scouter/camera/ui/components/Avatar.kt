package com.dragonball.scouter.camera.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.dragonball.scouter.camera.core.Warrior
import com.dragonball.scouter.camera.ui.theme.GiBlue
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.KaiokenRed
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SsjBlue
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Gi colors: classic orange, Piccolo purple, Vegeta blue armor, Gohan green, Trunks black, Krillin orange-red. */
val OutfitColors = listOf(GiOrange, Color(0xFF7A3FB5), Color(0xFF2F4FA3), Color(0xFF2E8B57), Color(0xFF23262E), Color(0xFFE2561B))
val AuraColors = listOf(Color(0xFFFFFFFF), KaiokenRed, SaiyanGold, SsjBlue, Color(0xFFB36BFF), Color(0xFF3AFF8A))
val HairColors = listOf(Color(0xFF14161E), Color(0xFF4A2A14), Color(0xFFB58BFF), Color(0xFF9A2B2B), Color(0xFFE6E6E6))
val FaceNames = listOf("Calm", "Fierce", "Grin", "Masked")
val HairNames = listOf("Saiyan spikes", "Wild mane", "Widow's peak", "Flame top", "Bald")

/**
 * The player's warrior drawn as vector art in a Dragon Ball style: martial-arts gi with belt and wristbands,
 * big spiky hair, ki aura. `tier` applies the transformation look (Kaioken red, Super Saiyan gold, Blue).
 */
@Composable
fun WarriorAvatar(w: Warrior, modifier: Modifier = Modifier, tier: Int = 0, phase: Float = 0f, charge: Float = 0f, silhouette: Boolean = false) {
    Canvas(modifier) { drawWarrior(w, tier, phase, charge, silhouette) }
}

fun DrawScope.drawWarrior(w: Warrior, tier: Int, phase: Float, charge: Float, silhouette: Boolean) {
    val u = size.minDimension / 100f
    val cx = size.width / 2
    val headY = size.height * 0.30f
    val headR = 12f * u
    val gi = if (silhouette) Color(0xFF151A24) else OutfitColors[w.outfitColor % OutfitColors.size]
    val under = if (silhouette) Color(0xFF1C2230) else if (w.outfitColor % OutfitColors.size == 2) Color(0xFFE9E9EF) else GiBlue
    val skin = if (silhouette) Color(0xFF1C2230) else Color(0xFFF4C79A)
    val skinShade = if (silhouette) Color(0xFF1C2230) else Color(0xFFD9A074)
    val hairBase = if (silhouette) Color(0xFF1C2230) else HairColors[w.hair % HairColors.size]
    val auraColor = when {
        silhouette -> Color(0xFF55E0FF)
        tier >= 5 -> SsjBlue
        tier >= 3 -> SaiyanGold
        tier == 2 -> KaiokenRed
        else -> AuraColors[w.auraColor % AuraColors.size]
    }
    val strength = (if (silhouette) 0.8f else maxOf(charge, tier / 5f)).coerceIn(0f, 1f)
    val bodyCx = cx; val bodyCy = size.height * 0.56f

    // ---- Aura: layered flame polygons ----
    if (strength > 0.04f) {
        for (layer in 0 until 2) {
            val path = Path()
            val n = 18
            val rx = (36f + 8f * layer) * u * (0.85f + 0.4f * strength)
            val ry = (50f + 8f * layer) * u * (0.9f + 0.35f * strength)
            for (i in 0..n) {
                val a = (i.toFloat() / n) * 2f * PI.toFloat()
                val flame = 1f + (0.22f * sin(a * 4f + phase * 6.283f * (1 + layer)) + 0.12f * sin(a * 7f - phase * 9f)) * strength
                val lift = if (sin(a) < 0) (18f * u * strength * -sin(a)) else 0f
                val x = bodyCx + cos(a) * rx * flame
                val y = bodyCy + sin(a) * ry * flame - lift
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            drawPath(path, auraColor.copy(alpha = (0.22f - 0.08f * layer) * strength))
            drawPath(path, auraColor.copy(alpha = (0.7f - 0.3f * layer) * strength), style = Stroke(width = (2.5f - layer) * u))
        }
        if (tier >= 4 && !silhouette) {
            for (k in 0 until 5) {
                val a = phase * 6.283f * 1.7f + k * 1.26f
                val sx = bodyCx + cos(a) * 40f * u; val sy = bodyCy + sin(a) * 50f * u
                val p = Path().apply {
                    moveTo(sx, sy); lineTo(sx + 5f * u, sy - 9f * u); lineTo(sx + 1f * u, sy - 10f * u); lineTo(sx + 8f * u, sy - 20f * u)
                }
                drawPath(p, Color.White.copy(alpha = 0.85f), style = Stroke(width = 1.3f * u, cap = StrokeCap.Round))
            }
        }
    }

    // ---- Legs and boots ----
    val hip = size.height * 0.64f
    drawRect(gi, Offset(cx - 15f * u, hip), Size(12f * u, 20f * u))
    drawRect(gi, Offset(cx + 3f * u, hip), Size(12f * u, 20f * u))
    drawRect(under, Offset(cx - 16f * u, hip + 20f * u), Size(14f * u, 8f * u))
    drawRect(under, Offset(cx + 2f * u, hip + 20f * u), Size(14f * u, 8f * u))
    drawRect(if (silhouette) under else Color(0xFFE2561B), Offset(cx - 16f * u, hip + 20f * u), Size(14f * u, 2f * u))
    drawRect(if (silhouette) under else Color(0xFFE2561B), Offset(cx + 2f * u, hip + 20f * u), Size(14f * u, 2f * u))

    // ---- Torso: gi over undershirt ----
    val shoulderY = headY + headR * 0.95f
    drawRect(under, Offset(cx - 20f * u, shoulderY), Size(40f * u, 10f * u))
    val torso = Path().apply {
        moveTo(cx - 24f * u, shoulderY + 2f * u)
        lineTo(cx - 8f * u, shoulderY + 2f * u)
        lineTo(cx + 8f * u, shoulderY + 16f * u)
        lineTo(cx + 24f * u, shoulderY + 2f * u)
        lineTo(cx + 18f * u, hip)
        lineTo(cx - 18f * u, hip)
        close()
    }
    drawPath(torso, gi)
    // Belt
    drawRect(if (silhouette) under else GiBlue, Offset(cx - 18f * u, hip - 5f * u), Size(36f * u, 5f * u))
    drawLine(if (silhouette) under else GiBlue, Offset(cx, hip), Offset(cx - 3f * u, hip + 9f * u), strokeWidth = 3f * u)

    // ---- Arms, fists rise when charging ----
    val lift = (charge.coerceIn(0f, 1f)) * 16f * u
    val shoulderL = Offset(cx - 22f * u, shoulderY + 5f * u)
    val shoulderR = Offset(cx + 22f * u, shoulderY + 5f * u)
    val fistL = Offset(cx - 33f * u, size.height * 0.57f - lift)
    val fistR = Offset(cx + 33f * u, size.height * 0.57f - lift)
    drawLine(skin, shoulderL, fistL, strokeWidth = 8f * u, cap = StrokeCap.Round)
    drawLine(skin, shoulderR, fistR, strokeWidth = 8f * u, cap = StrokeCap.Round)
    // Wristbands
    val wbColor = if (silhouette) under else GiBlue
    drawCircle(wbColor, 5.2f * u, Offset(fistL.x + (shoulderL.x - fistL.x) * 0.22f, fistL.y + (shoulderL.y - fistL.y) * 0.22f))
    drawCircle(wbColor, 5.2f * u, Offset(fistR.x + (shoulderR.x - fistR.x) * 0.22f, fistR.y + (shoulderR.y - fistR.y) * 0.22f))
    drawCircle(skin, 5.5f * u, fistL)
    drawCircle(skin, 5.5f * u, fistR)
    drawCircle(skinShade, 5.5f * u, fistL, style = Stroke(1f * u))
    drawCircle(skinShade, 5.5f * u, fistR, style = Stroke(1f * u))

    // ---- Head ----
    drawCircle(skin, headR, Offset(cx, headY))
    // Ears
    drawCircle(skin, 2.6f * u, Offset(cx - headR, headY + 1f * u))
    drawCircle(skin, 2.6f * u, Offset(cx + headR, headY + 1f * u))
    if (!silhouette) {
        val eyeY = headY - 0.5f * u
        val eyeColor = if (tier >= 3) Color(0xFF2EC4B6) else Color(0xFF1B1F2A)
        when (w.face % FaceNames.size) {
            0 -> {
                drawOval(Color.White, Offset(cx - 7.5f * u, eyeY - 2.5f * u), Size(5.5f * u, 5f * u))
                drawOval(Color.White, Offset(cx + 2f * u, eyeY - 2.5f * u), Size(5.5f * u, 5f * u))
                drawCircle(eyeColor, 1.6f * u, Offset(cx - 4.7f * u, eyeY))
                drawCircle(eyeColor, 1.6f * u, Offset(cx + 4.7f * u, eyeY))
                drawLine(Color(0xFF1B1F2A), Offset(cx - 8f * u, eyeY - 4f * u), Offset(cx - 2f * u, eyeY - 3.5f * u), strokeWidth = 1.4f * u)
                drawLine(Color(0xFF1B1F2A), Offset(cx + 8f * u, eyeY - 4f * u), Offset(cx + 2f * u, eyeY - 3.5f * u), strokeWidth = 1.4f * u)
            }
            1 -> {
                // Angry Saiyan brows
                drawLine(Color(0xFF1B1F2A), Offset(cx - 8.5f * u, eyeY - 5f * u), Offset(cx - 2f * u, eyeY - 2f * u), strokeWidth = 2f * u)
                drawLine(Color(0xFF1B1F2A), Offset(cx + 8.5f * u, eyeY - 5f * u), Offset(cx + 2f * u, eyeY - 2f * u), strokeWidth = 2f * u)
                drawOval(Color.White, Offset(cx - 7.5f * u, eyeY - 1.5f * u), Size(5.5f * u, 3.6f * u))
                drawOval(Color.White, Offset(cx + 2f * u, eyeY - 1.5f * u), Size(5.5f * u, 3.6f * u))
                drawCircle(eyeColor, 1.4f * u, Offset(cx - 4.7f * u, eyeY + 0.3f * u))
                drawCircle(eyeColor, 1.4f * u, Offset(cx + 4.7f * u, eyeY + 0.3f * u))
            }
            2 -> {
                drawArc(Color(0xFF1B1F2A), 190f, 160f, false, Offset(cx - 7.5f * u, eyeY - 1f * u), Size(5f * u, 4f * u), style = Stroke(1.6f * u))
                drawArc(Color(0xFF1B1F2A), 190f, 160f, false, Offset(cx + 2.5f * u, eyeY - 1f * u), Size(5f * u, 4f * u), style = Stroke(1.6f * u))
                drawArc(Color(0xFF8B2E2E), 15f, 150f, false, Offset(cx - 5f * u, headY + 1f * u), Size(10f * u, 7f * u), style = Stroke(1.6f * u))
            }
            else -> {
                drawRect(Color(0xFF1B1F2A), Offset(cx - 10f * u, eyeY - 3.5f * u), Size(20f * u, 6.5f * u))
                drawRect(Color(0xFF55E0FF), Offset(cx - 8f * u, eyeY - 2f * u), Size(16f * u, 3.5f * u))
            }
        }
        // Mouth
        if (w.face % FaceNames.size != 2) {
            drawLine(Color(0xFF8B4A3A), Offset(cx - 2.5f * u, headY + 6.5f * u), Offset(cx + 2.5f * u, headY + 6.5f * u), strokeWidth = 1.2f * u)
        }
    }

    // ---- Hair: big spikes that lift, sharpen and turn gold with each form ----
    if (w.hair % HairNames.size != 4) {
        val hairColor = when {
            silhouette -> hairBase
            tier >= 5 -> SsjBlue
            tier >= 3 -> SaiyanGold
            else -> hairBase
        }
        val lift = when {
            tier >= 4 -> 2.0f
            tier >= 3 -> 1.7f
            tier == 2 -> 1.3f
            tier == 1 -> 1.12f + 0.06f * sin(phase * 6.283f)
            else -> 1f
        }
        val style = w.hair % HairNames.size
        val spikes = when (style) { 0 -> 7; 1 -> 11; 2 -> 5; else -> 6 }
        val baseY = headY - headR * 0.5f
        val hair = Path()
        hair.moveTo(cx - headR * 1.08f, headY + headR * 0.1f)
        hair.lineTo(cx - headR * 1.08f, baseY)
        for (i in 0 until spikes) {
            val t0 = i.toFloat() / spikes
            val t1 = (i + 1).toFloat() / spikes
            val x0 = cx - headR * 1.08f + t0 * headR * 2.16f
            val x1 = cx - headR * 1.08f + t1 * headR * 2.16f
            val tipH = headR * (0.9f + 0.9f * sin(t0 * PI.toFloat() * 1.1f + 0.5f)) * lift
            // Lean spikes outward from the center, Saiyan style.
            val lean = (t0 + t1) / 2f - 0.5f
            val tipX = (x0 + x1) / 2f + lean * headR * (0.6f + 0.5f * (lift - 1f))
            hair.lineTo(tipX, baseY - tipH)
            hair.lineTo(x1, baseY - (if (style == 2 && i == spikes / 2) -headR * 0.4f else 0f))
        }
        hair.lineTo(cx + headR * 1.08f, headY + headR * 0.1f)
        hair.close()
        drawPath(hair, hairColor)
        // Fringe shading
        drawPath(hair, Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.18f)), startY = baseY - headR * 2f, endY = headY), alpha = 1f)
        if (tier >= 3 && !silhouette) {
            drawPath(hair, Color.White.copy(alpha = 0.25f + 0.2f * sin(phase * 6.283f * 2f)), style = Stroke(1.2f * u))
        }
    }
}
