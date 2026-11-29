package com.dragonball.scouter.camera.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.Screen
import com.dragonball.scouter.camera.core.GameState
import com.dragonball.scouter.camera.ui.components.DragonBallRow
import com.dragonball.scouter.camera.ui.components.SaiyanTitle
import com.dragonball.scouter.camera.ui.components.formatPower
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.NavyLine
import com.dragonball.scouter.camera.ui.theme.NavyPanel
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.RadarGreen
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.ScouterGreen
import com.dragonball.scouter.camera.ui.theme.SpaceBrush
import com.dragonball.scouter.camera.ui.theme.StarRed

/** Home: two things to do, nothing else. */
@Composable
fun HomeScreen(state: GameState) {
    // Balls of the most recent hunt (region + cycle of the last claim).
    val last = state.claims.maxByOrNull { it.time }
    val collected = remember(state.claims) {
        if (last == null) emptySet() else state.claims.filter { it.region == last.region && it.cycle == last.cycle }.map { it.orbNumber }.toSet()
    }
    val best = state.records.bestPower

    Box(Modifier.fillMaxSize().background(SpaceBrush)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().widthIn(max = 560.dp), verticalAlignment = Alignment.CenterVertically) {
                SaiyanTitle("SCOUTER", fontSize = 40.sp)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(NavyPanel).border(1.dp, NavyLine, CircleShape)
                        .clickable { Nav.push(Screen.Settings) }.semantics { contentDescription = "Settings" },
                    contentAlignment = Alignment.Center
                ) { Text("⚙", color = Mist, fontSize = 20.sp) }
            }
            Spacer(Modifier.height(16.dp))

            BoxWithConstraints(Modifier.fillMaxWidth().widthIn(max = 560.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ScouterCard()
                    RadarCard(collected)
                }
            }

            Spacer(Modifier.height(18.dp))
            Text(
                if (best > 0) "BEST POWER LEVEL  ${formatPower(best)}" else "SCREAM TO FIND YOUR POWER LEVEL",
                color = Mist.copy(alpha = 0.7f), fontFamily = Orbitron, fontSize = 11.sp, letterSpacing = 1.5.sp
            )
        }
    }
}

private val CardShape = RoundedCornerShape(22.dp)

@Composable
private fun ScouterCard() {
    Column(
        Modifier.fillMaxWidth().clip(CardShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF14302A), NavyPanel)))
            .border(1.5.dp, ScouterGreen.copy(alpha = 0.45f), CardShape)
            .padding(18.dp)
    ) {
        Canvas(Modifier.fillMaxWidth().aspectRatio(2.4f)) { drawScouterIllustration() }
        Spacer(Modifier.height(12.dp))
        Text("SCOUTER", color = Cream, fontFamily = Bangers, fontSize = 30.sp, letterSpacing = 1.5.sp)
        Text("Read anyone's power level, or scream your way to Super Saiyan.", color = Mist, fontSize = 14.sp)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BigButton("SCAN", ScouterGreen, Navy, Modifier.weight(1f)) { Nav.push(Screen.Scouter(powerUp = false)) }
            BigButton("POWER UP", SaiyanGold, Navy, Modifier.weight(1f)) { Nav.push(Screen.Scouter(powerUp = true)) }
        }
    }
}

@Composable
private fun RadarCard(collected: Set<Int>) {
    Column(
        Modifier.fillMaxWidth().clip(CardShape)
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1A0C), NavyPanel)))
            .border(1.5.dp, GiOrange.copy(alpha = 0.55f), CardShape)
            .clickable { Nav.push(Screen.Radar) }
            .padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("DRAGON RADAR", color = Cream, fontFamily = Bangers, fontSize = 30.sp, letterSpacing = 1.5.sp)
                Text("Walk to the blips. Find all seven.", color = Mist, fontSize = 14.sp)
            }
            Canvas(Modifier.size(64.dp)) { drawMiniRadar() }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            DragonBallRow(collected, size = 30.dp)
            Spacer(Modifier.width(10.dp))
            Text("${collected.size}/7", color = SaiyanGold, fontFamily = Bangers, fontSize = 22.sp)
        }
    }
}

@Composable
private fun BigButton(text: String, color: Color, content: Color, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier.height(54.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.78f))))
            .border(2.dp, Color.White.copy(alpha = 0.25f), shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = content, fontFamily = Bangers, fontSize = 24.sp, letterSpacing = 1.5.sp)
    }
}

/** A small hand-held radar face for the radar card. */
private fun DrawScope.drawMiniRadar() {
    val c = center
    val r = size.minDimension / 2f
    drawCircle(Brush.radialGradient(listOf(Color(0xFFDDE3EA), Color(0xFF8C96A3)), c, r), r, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF1F7A45), Color(0xFF0B3A1E)), c, r * 0.8f), r * 0.8f, c)
    val grid = RadarGreen.copy(alpha = 0.5f)
    for (k in 1..3) drawCircle(grid, r * 0.8f * k / 3f, c, style = Stroke(1.dp.toPx()))
    drawLine(grid, Offset(c.x - r * 0.8f, c.y), Offset(c.x + r * 0.8f, c.y), 1.dp.toPx())
    drawLine(grid, Offset(c.x, c.y - r * 0.8f), Offset(c.x, c.y + r * 0.8f), 1.dp.toPx())
    drawCircle(SaiyanGold, r * 0.1f, Offset(c.x + r * 0.32f, c.y - r * 0.22f))
    drawCircle(SaiyanGold, r * 0.08f, Offset(c.x - r * 0.4f, c.y + r * 0.3f))
    drawCircle(StarRed, r * 0.08f, c)
}

/**
 * The classic scouter, drawn with shaded volumes: cream earpiece housing on the left, a slim arm,
 * and an angled green glass lens with thickness, rim light and a glare streak.
 */
internal fun DrawScope.drawScouterIllustration(lensTint: Color = ScouterGreen) {
    val w = size.width
    val h = size.height
    val u = h / 100f
    // Housing (rounded box shaded like a cylinder).
    val hx = w * 0.06f
    val hw = 26f * u
    val hy = h * 0.22f
    val hh = h * 0.62f
    drawRoundRect(
        Brush.horizontalGradient(listOf(Color(0xFF9C8E74), Color(0xFFF3EAD8), Color.White, Color(0xFFD8CCB4), Color(0xFF8E826A)), startX = hx, endX = hx + hw),
        Offset(hx, hy), Size(hw, hh), CornerRadius(10f * u)
    )
    drawRoundRect(Color(0xFF6C6150), Offset(hx, hy), Size(hw, hh), CornerRadius(10f * u), style = Stroke(1.2f * u))
    // Red sensor light.
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF8A8A), StarRed, Color(0xFF7A0E18)), Offset(hx + hw / 2f, hy + 10f * u), 5f * u), 4.5f * u, Offset(hx + hw / 2f, hy + 10f * u))
    // Grill.
    for (k in 0 until 4) {
        val y = hy + hh * 0.4f + k * 6f * u
        drawLine(Color(0xFF8E826A), Offset(hx + 6f * u, y), Offset(hx + hw - 6f * u, y), 1.6f * u)
    }
    // Gold plate.
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFFFF2B0), SaiyanGold, GiOrange)),
        Offset(hx + 6f * u, hy + hh - 20f * u), Size(hw - 12f * u, 12f * u), CornerRadius(2f * u)
    )
    // Arm from the housing to the lens.
    val armY = hy + hh * 0.18f
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White, Color(0xFFD8CCB4), Color(0xFF8E826A)), startY = armY, endY = armY + 9f * u),
        Offset(hx + hw - 2f * u, armY), Size(w * 0.2f, 9f * u), CornerRadius(4f * u)
    )
    // Lens: an angled quad, near edge taller than the far edge (perspective).
    val lx0 = hx + hw + w * 0.16f
    val lx1 = w * 0.96f
    val near = Pair(h * 0.06f, h * 0.94f)
    val far = Pair(h * 0.2f, h * 0.8f)
    val lens = Path().apply {
        moveTo(lx0, near.first + 6f * u)
        quadraticTo(lx0, near.first, lx0 + 8f * u, near.first)
        lineTo(lx1 - 10f * u, far.first)
        quadraticTo(lx1, far.first, lx1, far.first + 8f * u)
        lineTo(lx1, far.second - 8f * u)
        quadraticTo(lx1, far.second, lx1 - 10f * u, far.second)
        lineTo(lx0 + 8f * u, near.second)
        quadraticTo(lx0, near.second, lx0, near.second - 6f * u)
        close()
    }
    // Glass thickness: a darker copy offset down-right.
    drawContext.canvas.save()
    drawContext.canvas.translate(3f * u, 3f * u)
    drawPath(lens, Color(0xFF0B3A1E).copy(alpha = 0.8f))
    drawContext.canvas.restore()
    drawPath(lens, Brush.linearGradient(listOf(lensTint.copy(alpha = 0.75f), lensTint.copy(alpha = 0.35f), lensTint.copy(alpha = 0.6f)), Offset(lx0, 0f), Offset(lx1, h)))
    clipPath(lens) {
        // Scan lines and a glare streak.
        var y = 0f
        while (y < h) { drawLine(Color.Black.copy(alpha = 0.12f), Offset(lx0, y), Offset(lx1, y), 1f); y += 3f * u }
        val g = Path().apply {
            moveTo(lx0 + (lx1 - lx0) * 0.18f, 0f); lineTo(lx0 + (lx1 - lx0) * 0.32f, 0f)
            lineTo(lx0 + (lx1 - lx0) * 0.12f, h); lineTo(lx0, h); close()
        }
        drawPath(g, Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.45f), Color.Transparent), lx0, lx0 + (lx1 - lx0) * 0.35f))
        // HUD hint: reticle and a number bar.
        val rc = Offset(lx0 + (lx1 - lx0) * 0.58f, h * 0.48f)
        drawCircle(Color(0xFFCCFFDA).copy(alpha = 0.85f), 13f * u, rc, style = Stroke(1.6f * u))
        drawCircle(StarRed, 2.5f * u, rc)
        for (k in 0 until 5) drawRect(Color(0xFFCCFFDA).copy(alpha = 0.8f), Offset(lx0 + (lx1 - lx0) * 0.2f + k * 9f * u, h * 0.76f), Size(6f * u, 9f * u))
    }
    drawPath(lens, Color(0xFF0B0F0C), style = Stroke(3.2f * u))
    drawPath(lens, Color.White.copy(alpha = 0.35f), style = Stroke(1f * u))
}
