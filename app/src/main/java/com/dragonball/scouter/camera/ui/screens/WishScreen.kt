package com.dragonball.scouter.camera.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.AuraApp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.TopBar
import com.dragonball.scouter.camera.ui.components.drawDragonBall
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.KaiokenRed
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SkyBrush
import com.dragonball.scouter.camera.ui.theme.SpaceBrush
import com.dragonball.scouter.camera.ui.theme.SsjBlue
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Cinematic timeline (seconds).
private const val NIGHT_S = 1.0f
private const val BEAM_S = 1.6f
private const val SHENRON_S = 2.2f
private const val RISE_S = 2.5f
private const val CINEMATIC_S = 5.0f
private const val SCATTER_S = 1.3f

private const val SEGMENTS = 36
private const val SEG_STEP = 0.026f
private const val STAR_COUNT = 40
private const val BALL_SEED = STAR_COUNT * 3

private val BodyGreen = Color(0xFF1F6B3A)
private val BodyDark = Color(0xFF0E3A1E)
private val Belly = Color(0xFFC9D98A)
private val SpikeGreen = Color(0xFF4FA866)
private val HeadGreen = Color(0xFF2E8B57)
private val EyeRed = Color(0xFFFF2A2A)
private val TwoPi = (2 * PI).toFloat()

private data class WishReward(val key: String, val icon: Int, val tint: Color, val title: String, val detail: String)

private fun wishRewards(): List<WishReward> {
    val boostPct = (Game.config.hooks.wishBoost * 100).roundToInt()
    val radarMaxed = Game.current.warrior.radarLevel >= 4
    return listOf(
        WishReward("boost", R.drawable.gi_spiky_explosion, GiOrange, "Zenkai boost (+$boostPct% power forever)", "Your battle power rises for good."),
        WishReward("aura", R.drawable.gi_aura, SaiyanGold, "Golden aura skin", "A Super Saiyan glow around you."),
        WishReward("lens", R.drawable.gi_crystal_ball, KaiokenRed, "Red scouter lens", "A new tint for your scouter lens."),
        WishReward("healing", R.drawable.gi_sun, Color(0xFF8BD45B), "Senzu beans ×3", "Undo three tough losses."),
        WishReward("shield", R.drawable.gi_fire_ring, SsjBlue, "Streak shield", "Saves your daily streak once if you miss a day."),
        WishReward("radar", R.drawable.gi_dragon_balls, SaiyanGold, "Radar upgrade", if (radarMaxed) "+1 radar level (your radar is already at max)." else "+1 radar level for a wider sweep.")
    )
}

@Composable
fun WishScreen(region: String, cycle: String) {
    // Decided once when the screen opens; after the wish is made this stays true so the confirmation shows.
    val available = remember(region, cycle) { Game.wishAvailable(region, cycle) }
    if (!available) {
        AlreadyWished()
        return
    }

    val app = LocalContext.current.applicationContext as AuraApp
    val time = remember { mutableFloatStateOf(0f) }
    val scatterAt = remember { mutableFloatStateOf(-1f) }
    var revealed by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<WishReward?>(null) }
    var showBack by remember { mutableStateOf(false) }
    val seeds = remember {
        val rnd = Random(7)
        FloatArray(BALL_SEED + 14) { rnd.nextFloat() }
    }
    val head = painterResource(R.drawable.gi_dragon_head)
    val headTint = remember { ColorFilter.tint(HeadGreen) }
    val shadeTint = remember { ColorFilter.tint(BodyDark) }
    val spikes = remember { Path() }
    val whiskers = remember { Path() }

    LaunchedEffect(Unit) {
        val t0 = withFrameNanos { it }
        var shift = 0f
        var roared = false
        while (true) {
            val raw = (withFrameNanos { it } - t0) / 1_000_000_000f
            // Skip jumps the clock to the end of the cinematic.
            if (revealed && raw + shift < CINEMATIC_S) shift = CINEMATIC_S - raw
            val t = raw + shift
            time.floatValue = t
            if (!roared && t >= SHENRON_S) {
                roared = true
                Synth.roar()
                app.haptics.thud()
            }
            if (!revealed && t >= CINEMATIC_S) revealed = true
        }
    }
    LaunchedEffect(picked) {
        if (picked != null) {
            delay((SCATTER_S * 1000).toLong() + 300L)
            showBack = true
        }
    }

    val pickerAlpha by animateFloatAsState(if (revealed) 1f else 0f, tween(700), label = "picker")
    val textShadow = TextStyle(shadow = Shadow(Color(0xFF7A2E00), Offset(3f, 3f), 0f))

    Box(Modifier.fillMaxSize().background(Navy)) {
        Canvas(Modifier.fillMaxSize()) {
            drawWishScene(time.floatValue, scatterAt.floatValue, seeds, head, headTint, shadeTint, spikes, whiskers)
        }

        Column(Modifier.fillMaxSize()) {
            TopBar("Shenron", onBack = { Nav.pop() }) {
                if (!revealed) TextButton(onClick = { revealed = true }) { Text("Skip", color = SaiyanGold, fontFamily = Bangers, fontSize = 18.sp) }
            }
            Text(
                "The seven Dragon Balls awaken…",
                fontFamily = Bangers, fontSize = 26.sp, letterSpacing = 1.sp, color = SaiyanGold, textAlign = TextAlign.Center,
                style = textShadow,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).graphicsLayer {
                    val t = time.floatValue
                    alpha = if (revealed) 0f else ((t - 0.3f) / 0.6f).coerceIn(0f, 1f) * (1f - ((t - 2.0f) / 0.5f).coerceIn(0f, 1f))
                }
            )
            Spacer(Modifier.weight(1f))

            if (revealed || pickerAlpha > 0f) {
                Column(
                    Modifier.fillMaxWidth().graphicsLayer { alpha = pickerAlpha }
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Navy.copy(alpha = 0.92f), Navy)))
                        .verticalScroll(rememberScrollState())
                        .navigationBarsPadding()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val choice = picked
                    if (choice == null) {
                        Text(
                            "I AM SHENRON. SPEAK YOUR WISH.",
                            fontFamily = Bangers, fontSize = 30.sp, letterSpacing = 1.5.sp, color = SaiyanGold, style = textShadow,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            "Choose one gift. Shenron grants a single wish each time the seven Dragon Balls are gathered.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                        wishRewards().forEach { r ->
                            PanelCard(accent = SaiyanGold, onClick = {
                                if (picked == null && revealed) {
                                    Game.makeWish(region, cycle, r.key)
                                    picked = r
                                    scatterAt.floatValue = time.floatValue
                                    Synth.collect()
                                    app.haptics.thud()
                                }
                            }) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    RewardIcon(r)
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(r.title, fontFamily = Bangers, fontSize = 20.sp, letterSpacing = 0.5.sp, color = Cream)
                                        Text(r.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            "YOUR WISH HAS BEEN GRANTED. FAREWELL.",
                            fontFamily = Bangers, fontSize = 30.sp, letterSpacing = 1.5.sp, color = SaiyanGold, style = textShadow,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                        PanelCard(accent = SaiyanGold) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RewardIcon(choice)
                                Spacer(Modifier.width(12.dp))
                                Text(choice.title, fontFamily = Bangers, fontSize = 22.sp, letterSpacing = 0.5.sp, color = Cream, modifier = Modifier.weight(1f))
                            }
                            Spacer(Modifier.height(10.dp))
                            Text("The Dragon Balls scatter across the world until next Monday.", style = MaterialTheme.typography.bodyLarge)
                            if (showBack) {
                                Spacer(Modifier.height(14.dp))
                                Button(
                                    onClick = { Nav.pop() },
                                    colors = ButtonDefaults.buttonColors(containerColor = GiOrange, contentColor = Navy),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Back to radar", fontFamily = Bangers, fontSize = 20.sp) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RewardIcon(r: WishReward) {
    Box(
        Modifier.size(50.dp).clip(CircleShape).background(Navy).border(2.dp, r.tint.copy(alpha = 0.8f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(r.icon), contentDescription = null,
            colorFilter = ColorFilter.tint(r.tint), modifier = Modifier.size(30.dp)
        )
    }
}

@Composable
private fun AlreadyWished() {
    Column(Modifier.fillMaxSize().background(SpaceBrush)) {
        TopBar("Shenron", onBack = { Nav.pop() })
        Column(Modifier.padding(16.dp)) {
            PanelCard(accent = SaiyanGold) {
                Text("Already wished this cycle", fontFamily = Bangers, fontSize = 24.sp, letterSpacing = 1.sp, color = SaiyanGold)
                Spacer(Modifier.height(8.dp))
                Text(
                    "Shenron has already granted a wish for these Dragon Balls. They scatter again next Monday, then you can hunt all seven once more.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { Nav.pop() },
                    colors = ButtonDefaults.buttonColors(containerColor = GiOrange, contentColor = Navy),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Back to radar", fontFamily = Bangers, fontSize = 20.sp) }
            }
        }
    }
}

// ---------------------------------------------------------------- cinematic drawing

private fun smooth(x: Float): Float { val c = x.coerceIn(0f, 1f); return c * c * (3f - 2f * c) }

/**
 * Shenron's body follows a fixed winding curve, s = 1 at the head (top center) and s < 0 below the screen.
 * The head travels along it as he rises, with a gentle sway over time.
 */
private fun bodyX(s: Float, w: Float, t: Float): Float {
    val a = ((1f - s) * 2f).coerceIn(0f, 1f)
    return w / 2f + w * 0.34f * a * sin((1f - s) * 2.6f * PI.toFloat()) + w * 0.02f * a * sin(t * 1.8f + s * 9f)
}

private fun bodyY(s: Float, h: Float): Float = h * 0.32f + h * 0.85f * (1f - s)

private fun DrawScope.drawWishScene(
    t: Float, scatterAt: Float, seeds: FloatArray,
    head: Painter, headTint: ColorFilter, shadeTint: ColorFilter, spikes: Path, whiskers: Path
) {
    val w = size.width
    val h = size.height
    val dark = smooth(t / NIGHT_S)

    // Day sky turns to deep night.
    drawRect(Brush.verticalGradient(listOf(Color(0xFF02030A), Color(0xFF0A1030), Color(0xFF1A1F45)), 0f, h))
    if (dark < 1f) drawRect(SkyBrush, alpha = 1f - dark)

    // Stars (40 ops).
    val starR = 1.3.dp.toPx()
    for (i in 0 until STAR_COUNT) {
        val sx = seeds[i * 3] * w
        val sy = seeds[i * 3 + 1] * h * 0.85f
        val tw = 0.5f + 0.5f * sin(t * 2.2f + seeds[i * 3 + 2] * 6.28f)
        drawCircle(Color.White.copy(alpha = dark * (0.25f + 0.65f * tw)), starR * (0.6f + seeds[i * 3 + 2]), Offset(sx, sy))
    }

    val sc = if (scatterAt < 0f) 0f else ((t - scatterAt) / SCATTER_S).coerceIn(0f, 1f)
    val cx = w / 2f
    val cy = h * 0.7f
    val ringR = min(w, h) * 0.2f

    // Column of golden light shooting up from the gathered balls.
    val beamUp = smooth((t - BEAM_S) / 0.6f)
    val beamA = beamUp * (1f - 0.75f * smooth((t - 3.4f) / 1.2f)) * (1f - sc)
    if (beamA > 0f) {
        val bw = w * 0.13f * (0.88f + 0.12f * sin(t * 9f))
        val topY = cy - beamUp * cy
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, SaiyanGold.copy(alpha = 0.5f * beamA), Color.White.copy(alpha = 0.9f * beamA), SaiyanGold.copy(alpha = 0.5f * beamA), Color.Transparent),
                cx - bw, cx + bw
            ),
            Offset(cx - bw, topY), Size(bw * 2f, cy - topY)
        )
        drawCircle(
            Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.55f * beamA), SaiyanGold.copy(alpha = 0.25f * beamA), SaiyanGold.copy(alpha = 0f)),
                center = Offset(cx, cy), radius = ringR * 1.5f
            ),
            ringR * 1.5f, Offset(cx, cy)
        )
    }

    // Shenron rises along the light and settles near the top.
    val shenA = smooth((t - SHENRON_S) / 0.4f) * (1f - sc)
    if (shenA > 0f) {
        val u = -0.15f + 1.15f * smooth((t - SHENRON_S) / RISE_S)
        drawShenron(t, u, shenA, head, headTint, shadeTint, spikes, whiskers)
    }

    // The seven balls gather in a circle and pulse gold, then scatter as streaks after the wish.
    val gather = smooth((t - 0.2f) / 1.4f)
    val ballR = 13.dp.toPx()
    if (sc < 1f) {
        for (i in 0 until 7) {
            val ang = t * 0.35f + i * TwoPi / 7f - PI.toFloat() / 2f
            val tx = cx + ringR * cos(ang)
            val ty = cy + ringR * 0.45f * sin(ang)
            val sx0 = seeds[BALL_SEED + i * 2] * w
            val sy0 = h * (0.75f + 0.35f * seeds[BALL_SEED + i * 2 + 1])
            val x = sx0 + (tx - sx0) * gather
            val y = sy0 + (ty - sy0) * gather
            if (scatterAt >= 0f) {
                val dx = cos(ang)
                val dy = sin(ang) * 0.7f - 0.3f
                val len = sqrt(dx * dx + dy * dy)
                val ux = dx / len
                val uy = dy / len
                val travel = sc * sc * max(w, h) * 1.1f
                val px = x + ux * travel
                val py = y + uy * travel
                val tail = ballR * 7f * (0.3f + sc)
                val a = 1f - sc
                drawLine(
                    SaiyanGold.copy(alpha = 0.8f * a), Offset(px - ux * tail, py - uy * tail), Offset(px, py),
                    ballR * (1f - 0.5f * sc), cap = StrokeCap.Round
                )
                drawCircle(Color.White.copy(alpha = a), ballR * 0.45f, Offset(px, py))
                if (sc < 0.25f) drawDragonBall(Offset(px, py), ballR * (1f - sc * 3f), i + 1, glow = 1f)
            } else {
                val pulse = 0.55f + 0.45f * sin(t * 5f + i)
                drawDragonBall(Offset(x, y), ballR, i + 1, glow = gather * pulse)
            }
        }
    }

    // White flashes when Shenron appears and when the wish is granted.
    val flash = 1f - (abs(t - SHENRON_S - 0.1f) / 0.35f).coerceIn(0f, 1f)
    if (flash > 0f) drawRect(Color.White.copy(alpha = 0.5f * flash))
    if (scatterAt >= 0f) {
        val f2 = 1f - ((t - scatterAt) / 0.4f).coerceIn(0f, 1f)
        if (f2 > 0f) drawRect(SaiyanGold.copy(alpha = 0.35f * f2))
    }
}

/** Serpentine body (circle segments with a lighter belly and back spikes) ending in the dragon head icon. */
private fun DrawScope.drawShenron(
    t: Float, u: Float, a: Float,
    head: Painter, headTint: ColorFilter, shadeTint: ColorFilter, spikes: Path, whiskers: Path
) {
    val w = size.width
    val h = size.height
    val base = 15.dp.toPx()
    val outline = 1.5.dp.toPx()

    // Pass 1: spikes along the back, collected into one path so they sit behind the body.
    spikes.reset()
    for (k in SEGMENTS - 1 downTo 0 step 2) {
        val s = u - k * SEG_STEP
        val x = bodyX(s, w, t)
        val y = bodyY(s, h)
        val r = base * (0.4f + 0.6f * (1f - k.toFloat() / SEGMENTS))
        if (y - r * 2f > h) continue
        val dx = x - bodyX(s - 0.01f, w, t)
        val dy = y - bodyY(s - 0.01f, h)
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
        val tx = dx / len
        val ty = dy / len
        val nx = -ty
        val ny = tx
        val bx = x - nx * r * 0.7f
        val by = y - ny * r * 0.7f
        spikes.moveTo(bx + tx * r * 0.5f, by + ty * r * 0.5f)
        spikes.lineTo(x - nx * r * 1.65f - tx * r * 0.35f, y - ny * r * 1.65f - ty * r * 0.35f)
        spikes.lineTo(bx - tx * r * 0.5f, by - ty * r * 0.5f)
        spikes.close()
    }
    drawPath(spikes, SpikeGreen.copy(alpha = a))
    drawPath(spikes, BodyDark.copy(alpha = a), style = Stroke(1.dp.toPx()))

    // Pass 2: body segments, tail first so the head end overlaps.
    for (k in SEGMENTS - 1 downTo 0) {
        val s = u - k * SEG_STEP
        val x = bodyX(s, w, t)
        val y = bodyY(s, h)
        val r = base * (0.4f + 0.6f * (1f - k.toFloat() / SEGMENTS))
        if (y - r > h) continue
        val dx = x - bodyX(s - 0.01f, w, t)
        val dy = y - bodyY(s - 0.01f, h)
        val len = sqrt(dx * dx + dy * dy).coerceAtLeast(0.001f)
        val nx = -dy / len
        val ny = dx / len
        val c = Offset(x, y)
        drawCircle(BodyDark.copy(alpha = a), r + outline, c)
        drawCircle(BodyGreen.copy(alpha = a), r, c)
        drawCircle(Belly.copy(alpha = a), r * 0.5f, Offset(x + nx * r * 0.4f, y + ny * r * 0.4f))
    }

    // Head: the icon's neck sits at its lower left, so anchor that on the front of the body.
    val hx = bodyX(u, w, t)
    val hy = bodyY(u, h) + sin(t * 1.5f) * 3.dp.toPx()
    val hs = min(w * 0.42f, 150.dp.toPx())
    val left = hx - hs * 0.3f
    val top = hy - hs * 0.82f
    val headSize = Size(hs, hs)
    translate(left + 3.dp.toPx(), top + 3.dp.toPx()) { with(head) { draw(headSize, alpha = a * 0.6f, colorFilter = shadeTint) } }
    translate(left, top) { with(head) { draw(headSize, alpha = a, colorFilter = headTint) } }

    // Glowing red eyes.
    val eyeGlow = 0.6f + 0.4f * sin(t * 4f)
    val e1 = Offset(left + hs * 0.60f, top + hs * 0.40f)
    val e2 = Offset(left + hs * 0.70f, top + hs * 0.42f)
    drawCircle(EyeRed.copy(alpha = 0.35f * a * eyeGlow), hs * 0.05f, e1)
    drawCircle(EyeRed.copy(alpha = 0.35f * a * eyeGlow), hs * 0.05f, e2)
    drawCircle(EyeRed.copy(alpha = a), hs * 0.022f, e1)
    drawCircle(EyeRed.copy(alpha = a), hs * 0.022f, e2)

    // Two long whiskers curling from the snout.
    val sx = left + hs * 0.86f
    val sy = top + hs * 0.55f
    val wave = sin(t * 3f) * hs * 0.06f
    whiskers.reset()
    whiskers.moveTo(sx, sy)
    whiskers.cubicTo(sx + hs * 0.2f, sy - hs * 0.1f + wave, sx + hs * 0.35f, sy - hs * 0.45f - wave, sx + hs * 0.15f, sy - hs * 0.7f + wave)
    whiskers.moveTo(sx, sy + hs * 0.05f)
    whiskers.cubicTo(sx + hs * 0.25f, sy + hs * 0.1f - wave, sx + hs * 0.45f, sy - hs * 0.05f + wave, sx + hs * 0.55f, sy + hs * 0.2f - wave)
    drawPath(whiskers, Belly.copy(alpha = 0.9f * a), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
}
