package com.dragonball.scouter.camera.ui.screens

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.view.PixelCopy
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.power.AudioFrame
import com.dragonball.scouter.camera.power.BodyMask
import com.dragonball.scouter.camera.power.FaceSignal
import com.dragonball.scouter.camera.power.PowerEngine
import com.dragonball.scouter.camera.power.PowerReading
import com.dragonball.scouter.camera.ui.theme.KaiokenRed
import com.dragonball.scouter.camera.ui.theme.NavyPanel
import com.dragonball.scouter.camera.ui.theme.ReticleRed
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.ScouterGreen
import com.dragonball.scouter.camera.ui.theme.ScouterGreenDim
import com.dragonball.scouter.camera.ui.theme.ScouterTint
import com.dragonball.scouter.camera.ui.theme.SsjBlue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Lens = rounded rectangle inset 6% left/right and 8% top/bottom. */
internal fun lensRectFor(w: Float, h: Float) = Rect(w * 0.06f, h * 0.08f, w * 0.94f, h * 0.92f)

internal enum class LockPhase { Hunting, Contracting, Locked }

// ---- Lens skins ----
/** Red lens tint unlocked by a wish (warrior.lensSkin == "wish"). */
internal val RedLensTint = Color(0x55FF4040)
internal val RedHud = Color(0xFFFF6A5A)
internal val RedHudDim = Color(0xFF9A2A22)
private val KaiokenDeep = Color(0xFFB0101C)
private val EyeTeal = Color(0xFF2EC4B6)

/** True when the classic red scouter lens is equipped. Cheap: reads the current state value. */
internal fun redLensOn(): Boolean = Game.current.warrior.lensSkin == "wish"

internal fun hudColorFor(red: Boolean) = if (red) RedHud else ScouterGreen

/** Cached geometry for the lens layer, rebuilt only when the size changes. */
internal class LensCache(
    val lensPath: Path,
    val scanLines: Path,
    val glare: Brush,
    val hexGrid: Path,
    val innerRing: Path,
    val ringCenter: Offset,
    val ringRadius: Float
)

internal fun buildLensCache(size: Size, cornerPx: Float, lineGapPx: Float, u: Float = 1f): LensCache {
    val lens = lensRectFor(size.width, size.height)
    val lensPath = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(lens, CornerRadius(cornerPx))) }
    val scan = Path()
    var y = lens.top
    while (y < lens.bottom) {
        scan.moveTo(lens.left, y); scan.lineTo(lens.right, y)
        y += lineGapPx
    }
    // Subtle hex grid (pointy-top hexagons).
    val hex = Path()
    val s = 22f * u
    val hw = sqrt(3f) * s
    val rowH = 1.5f * s
    if (lens.width > 0f && lens.height > 0f) {
        var row = 0
        var cy = lens.top
        while (cy < lens.bottom + s) {
            var cx = lens.left + if (row % 2 == 1) hw / 2f else 0f
            while (cx < lens.right + hw) {
                for (k in 0..6) {
                    val a = (PI / 3.0 * k - PI / 2.0).toFloat()
                    val px = cx + cos(a) * s
                    val py = cy + sin(a) * s
                    if (k == 0) hex.moveTo(px, py) else hex.lineTo(px, py)
                }
                cx += hw
            }
            cy += rowH
            row++
        }
    }
    // Thin inner reticle ring with tick marks, fixed at the lens centre.
    val rc = lens.center
    val rr = min(lens.width, lens.height) * 0.40f
    val ring = Path()
    val ticks = 72
    for (i in 0 until ticks) {
        val a = (i.toFloat() / ticks * 2f * PI).toFloat()
        val len = when {
            i % 18 == 0 -> 14f * u
            i % 6 == 0 -> 8f * u
            else -> 4f * u
        }
        ring.moveTo(rc.x + cos(a) * rr, rc.y + sin(a) * rr)
        ring.lineTo(rc.x + cos(a) * (rr - len), rc.y + sin(a) * (rr - len))
    }
    val glare = Brush.linearGradient(
        0f to Color.Transparent,
        0.22f to Color.Transparent,
        0.30f to Color.White.copy(alpha = 0.16f),
        0.34f to Color.White.copy(alpha = 0.05f),
        0.40f to Color.Transparent,
        1f to Color.Transparent,
        start = lens.topLeft, end = lens.bottomRight
    )
    return LensCache(lensPath, scan, glare, hex, ring, rc, rr)
}

/**
 * All per-frame state of the lens: power engine output, lock-on sequence, crack, tiers.
 * Driven by `step()` from a withFrameNanos loop on the main thread. Per-frame fields are plain vars;
 * readers subscribe through [tick] (every frame) or [slowTick] (10 Hz). Rarely changing UI flags are Compose state.
 */
internal class ScouterSim(private val engine: PowerEngine, private val density: Float) {
    val tick = mutableLongStateOf(0L)
    val slowTick = mutableIntStateOf(0)

    var locked by mutableStateOf(false); private set
    var manualLocked by mutableStateOf(false); private set
    var crackedUi by mutableStateOf(false); private set
    var tierUi by mutableIntStateOf(0); private set
    var showManualHint by mutableStateOf(false); private set
    var estimateUi by mutableDoubleStateOf(0.0); private set

    // Inputs written by the UI.
    @Volatile var hold = false
    var scouterOn = true
    var targetMode = false
    var capturing = false
    var hideFace = true

    var w = 0f
    var h = 0f
    var t = 0f; private set
    private var startNs = 0L
    private var lastNs = 0L
    var fps = 60f; private set
    var reading = PowerReading(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0); private set
    var face = FaceSignal(); private set
    var audio = AudioFrame(); private set
    /** Latest person silhouette from the analyzer, written by the frame loop. */
    var body: BodyMask? = null

    // Lock-on.
    var phase = LockPhase.Hunting; private set
    private var phaseStart = 0f
    private var manualPoint: Offset? = null
    var reticle = Offset.Zero; private set
    var reticleR = 0f; private set
    var reticleAngle = 0f; private set
    private var fromPos = Offset.Zero
    private var fromR = 0f
    private var destR = 0f
    private var fromAngle = 0f
    private var noFaceTime = 0f
    var lastFaceRect: Rect? = null; private set
    var faceSeenT = -10f; private set
    var displayed = 0.0; private set
    private var estimate = 0.0

    // Crack and effects.
    var crackPath: Path? = null; private set
    var glitchUntil = -10f; private set
    var flashT = -10f; private set
    var shockT = -10f; private set
    var shakeX = 0f; private set
    var shakeY = 0f; private set
    private val shakeRnd = Random(11)
    var shownTier = 0; private set
    private var riseSince = -1f
    private var lastRumble = 0f
    private var groundCracks: Path? = null
    private var groundSize = Size.Zero

    // Session records.
    var peak = 0.0; private set
    var bestSustain = 0.0; private set
    var dailyFired = false

    var onLock: () -> Unit = {}
    var onCrack: () -> Unit = {}
    var onTierRise: (Int) -> Unit = {}
    var onDaily: () -> Unit = {}
    var onRumble: () -> Unit = {}
    /** "It's over 9000!": fires once per lock when the readout first enters that status. */
    var onOver9000: () -> Unit = {}

    // Over-9000 moment.
    private val over9000Min: Double =
        Game.config.statusWords.firstOrNull { it.name.contains("9000") }?.min ?: 9001.0
    private var over9000Fired = false
    var over9000T = -10f; private set

    private fun dp(v: Float) = v * density

    fun lensRect() = lensRectFor(w, h)

    /** FILL_CENTER mapping from normalized analyzed-image coordinates to view pixels. */
    fun faceToScreen(f: FaceSignal): Rect {
        val aspect = f.imageAspect.coerceAtLeast(0.1f)
        val iw = aspect; val ih = 1f
        val scale = max(w / iw, h / ih)
        val dw = iw * scale; val dh = ih * scale
        val ox = (w - dw) / 2f; val oy = (h - dh) / 2f
        val cx = ox + f.cx * dw; val cy = oy + f.cy * dh
        val hw = f.w * dw / 2f; val hh = f.h * dh / 2f
        return Rect(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    /** Face box if seen recently, otherwise a default head box near the upper middle of the screen. */
    fun anchorRect(): Rect {
        val r = lastFaceRect
        if (r != null && t - faceSeenT < 0.6f) return r
        val cx = w / 2f; val cy = h * 0.36f
        val hw = w * 0.16f; val hh = w * 0.2f
        return Rect(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    fun recentFace(): Rect? = lastFaceRect?.takeIf { t - faceSeenT < 0.6f }

    /** Silhouette if it is fresher than half a second. */
    fun recentBody(): BodyMask? = body?.takeIf { lastNs - it.timestamp < 500_000_000L }

    /** Screen rectangle the analyzed image fills (FILL_CENTER), for mapping normalized image coordinates. */
    fun imageDest(): Rect {
        val aspect = face.imageAspect.coerceAtLeast(0.1f)
        val scale = max(w / aspect, h)
        val dw = aspect * scale
        val ox = (w - dw) / 2f; val oy = (h - scale) / 2f
        return Rect(ox, oy, ox + dw, oy + scale)
    }

    fun imageToScreen(nx: Float, ny: Float): Offset {
        val d = imageDest()
        return Offset(d.left + nx * d.width, d.top + ny * d.height)
    }

    fun resetLock() {
        phase = LockPhase.Hunting
        manualPoint = null
        noFaceTime = 0f
        displayed = 0.0
        estimate = 0.0
        estimateUi = 0.0
        locked = false
        manualLocked = false
        showManualHint = false
        over9000Fired = false
    }

    fun clearCrack() {
        crackPath = null
        crackedUi = false
        glitchUntil = -10f
    }

    fun requestManual(p: Offset) {
        manualPoint = p
        if (phase == LockPhase.Locked) manualLocked = true
    }

    fun step(now: Long, f: FaceSignal, a: AudioFrame) {
        if (startNs == 0L) { startNs = now; lastNs = now }
        val dt = ((now - lastNs) / 1e9f).coerceIn(0f, 0.1f)
        lastNs = now
        t = (now - startNs) / 1e9f
        if (dt > 0.0005f) fps = fps * 0.92f + (1f / dt) * 0.08f
        face = f
        audio = a
        reading = engine.step(now, a, f, hold)
        val live = reading.power
        if (!targetMode) peak = max(peak, live)
        bestSustain = max(bestSustain, a.sustainSeconds)
        if (!dailyFired && a.sustainSeconds >= Game.config.hooks.dailyChallengeSeconds) {
            dailyFired = true
            onDaily()
        }

        if (w > 0f && h > 0f) {
            val fr = if (f.present) faceToScreen(f) else null
            if (fr != null) { lastFaceRect = fr; faceSeenT = t }
            if (scouterOn) stepLock(dt, fr, live) else stepMirror(dt, live)
        }

        val amp = when {
            t < glitchUntil -> dp(6f)
            !scouterOn && shownTier >= 4 -> dp(3.5f)
            !scouterOn && shownTier >= 2 -> dp(2f)
            else -> 0f
        }
        if (amp > 0f) {
            shakeX = (shakeRnd.nextFloat() - 0.5f) * 2f * amp
            shakeY = (shakeRnd.nextFloat() - 0.5f) * 2f * amp
        } else { shakeX = 0f; shakeY = 0f }

        tick.longValue = now
        val s = (t * 10f).toInt()
        if (s != slowTick.intValue) slowTick.intValue = s
    }

    private fun faceRadius(fr: Rect) = (max(fr.width, fr.height) * 0.62f).coerceAtLeast(dp(40f))

    private fun beginContract(radius: Float) {
        phase = LockPhase.Contracting
        phaseStart = t
        fromPos = reticle
        fromR = reticleR
        destR = radius
        fromAngle = reticleAngle % 90f
    }

    /** Log-space chase: ticks up quickly through the digits, then settles on the live value. */
    private fun chase(dt: Float, target: Double) {
        val cur = log10(displayed.coerceAtLeast(0.0) + 1.0)
        val tgt = log10(target.coerceAtLeast(0.0) + 1.0)
        val rate = if (tgt > cur) 5.0 else 3.0
        val k = 1.0 - exp(-dt * rate)
        val next = cur + (tgt - cur) * k
        displayed = if (abs(tgt - next) < 0.0005) target else 10.0.pow(next) - 1.0
    }

    private fun stepLock(dt: Float, fr: Rect?, live: Double) {
        val lens = lensRect()
        when (phase) {
            LockPhase.Hunting -> {
                displayed = 0.0
                val c = lens.center
                reticle = Offset(c.x + sin(t * 0.6f) * lens.width * 0.18f, c.y + cos(t * 0.43f) * lens.height * 0.12f)
                reticleR = dp(64f) + dp(8f) * sin(t * 2.2f)
                reticleAngle = (reticleAngle + dt * 30f) % 360f
                when {
                    manualPoint != null -> beginContract(dp(56f))
                    fr != null -> beginContract(faceRadius(fr))
                    else -> noFaceTime += dt
                }
            }
            LockPhase.Contracting -> {
                val p = ((t - phaseStart) / 0.6f).coerceIn(0f, 1f)
                val e = 1f - (1f - p) * (1f - p) * (1f - p)
                val mp = manualPoint
                val dest = mp ?: fr?.center ?: lastFaceRect?.center ?: reticle
                if (mp == null && fr != null) destR = faceRadius(fr)
                reticle = Offset(fromPos.x + (dest.x - fromPos.x) * e, fromPos.y + (dest.y - fromPos.y) * e)
                reticleR = fromR + (destR - fromR) * e
                reticleAngle = fromAngle * (1f - e)
                if (p >= 1f) {
                    phase = LockPhase.Locked
                    displayed = 0.0
                    if (targetMode) {
                        estimate = engine.estimateOther(face, System.currentTimeMillis(), 0.55)
                        estimateUi = estimate
                    }
                    onLock()
                }
            }
            LockPhase.Locked -> {
                val mp = manualPoint
                val k = 1f - exp(-dt * 12f)
                val dest = mp ?: fr?.center
                if (dest != null) reticle = Offset(reticle.x + (dest.x - reticle.x) * k, reticle.y + (dest.y - reticle.y) * k)
                if (mp == null && fr != null) reticleR += (faceRadius(fr) - reticleR) * k
                if (mp == null && t - faceSeenT > 1.5f) {
                    resetLock()
                    return
                }
                chase(dt, if (targetMode) estimate else live)
                if (!over9000Fired && displayed >= over9000Min) {
                    over9000Fired = true
                    over9000T = t
                    onOver9000()
                }
                if (!targetMode && crackPath == null && live > Game.config.power.lensLimit) triggerCrack(lens)
            }
        }
        locked = phase == LockPhase.Locked
        manualLocked = phase == LockPhase.Locked && manualPoint != null
        showManualHint = phase == LockPhase.Hunting && noFaceTime > 3f
    }

    private fun triggerCrack(lens: Rect) {
        crackPath = buildCracks(lens, Random(System.nanoTime()), density)
        crackedUi = true
        glitchUntil = t + 1.2f
        flashT = t
        onCrack()
    }

    private fun stepMirror(dt: Float, live: Double) {
        chase(dt, live)
        val cfg = Game.config
        val cand = cfg.tierFor(live).id
        if (cand > shownTier) {
            if (riseSince < 0f) riseSince = t
            if ((t - riseSince) * 1000f >= cfg.tierHoldMs) {
                shownTier = cand
                riseSince = -1f
                flashT = t
                shockT = t
                onTierRise(cand)
            }
        } else riseSince = -1f
        if (shownTier > 0) {
            val thr = cfg.tiers.firstOrNull { it.id == shownTier }?.threshold ?: 0.0
            if (live < thr * (1.0 - cfg.tierDropFraction)) shownTier = cand
        }
        tierUi = shownTier
        if (shownTier >= 5 && t - lastRumble > 0.45f) {
            lastRumble = t
            onRumble()
        }
    }

    fun groundCracksFor(size: Size): Path {
        val cached = groundCracks
        if (cached != null && groundSize == size) return cached
        val rnd = Random(42)
        val p = Path()
        for (o in 0 until 4) {
            val ox = size.width * (0.15f + 0.23f * o + rnd.nextFloat() * 0.08f)
            val oy = size.height * (0.88f + rnd.nextFloat() * 0.08f)
            for (k in 0 until 3) {
                var ang = -PI.toFloat() / 2f + (rnd.nextFloat() - 0.5f) * 2.6f
                var x = ox; var y = oy
                p.moveTo(x, y)
                val segs = 5 + rnd.nextInt(3)
                val len = size.width * (0.08f + rnd.nextFloat() * 0.12f)
                for (s in 0 until segs) {
                    ang += (rnd.nextFloat() - 0.5f) * 0.8f
                    x += cos(ang) * len / segs; y += sin(ang) * len / segs * 0.5f
                    p.lineTo(x, y)
                }
            }
        }
        groundCracks = p
        groundSize = size
        return p
    }
}

private fun buildCracks(lens: Rect, rnd: Random, density: Float): Path {
    val path = Path()
    val origin = Offset(
        lens.left + lens.width * (0.55f + rnd.nextFloat() * 0.25f),
        lens.top + lens.height * (0.18f + rnd.nextFloat() * 0.2f)
    )
    val maxLen = hypot(lens.width, lens.height) * 0.5f
    val lines = 8
    val twoPi = 2f * PI.toFloat()
    for (k in 0 until lines) {
        var ang = k.toFloat() / lines * twoPi + (rnd.nextFloat() - 0.5f) * 0.5f
        val len = maxLen * (0.3f + rnd.nextFloat() * 0.5f)
        val segs = 6 + rnd.nextInt(4)
        var x = origin.x; var y = origin.y
        path.moveTo(x, y)
        for (s in 0 until segs) {
            ang += (rnd.nextFloat() - 0.5f) * 0.7f
            val step = len / segs * (0.6f + rnd.nextFloat() * 0.8f)
            x += cos(ang) * step; y += sin(ang) * step
            path.lineTo(x, y)
            if (rnd.nextFloat() < 0.25f) {
                val ba = ang + if (rnd.nextBoolean()) 0.8f else -0.8f
                val bl = step * 1.5f
                path.lineTo(x + cos(ba) * bl, y + sin(ba) * bl)
                path.moveTo(x, y)
            }
        }
    }
    // Jagged impact ring around the origin.
    val ringR = 16f * density
    for (i in 0..9) {
        val a = i / 9f * twoPi
        val r = ringR * (0.7f + rnd.nextFloat() * 0.6f)
        val x = origin.x + cos(a) * r; val y = origin.y + sin(a) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

// ---------------------------------------------------------------- Drawing

internal fun DrawScope.drawScouterLayer(sim: ScouterSim, lensOffset: Offset, cache: LensCache) {
    val u = 1.dp.toPx()
    val lens = sim.lensRect()
    val red = redLensOn()
    val hud = hudColorFor(red)
    translate(lensOffset.x, lensOffset.y) {
        clipPath(cache.lensPath) {
            drawRect(if (red) RedLensTint else ScouterTint, lens.topLeft, lens.size)
            drawPath(cache.hexGrid, hud.copy(alpha = 0.07f), style = Stroke(width = 1f))
            drawPath(cache.scanLines, Color.Black.copy(alpha = 0.10f), style = Stroke(width = 1f))
            val barY = lens.top + ((sim.t * 0.25f) % 1f) * lens.height
            drawRect(hud.copy(alpha = 0.06f), Offset(lens.left, barY), Size(lens.width, 18f * u))
            // Inner reticle ring with ticks; a slow rotation keeps it alive without rebuilding the path.
            drawCircle(hud.copy(alpha = 0.28f), cache.ringRadius, cache.ringCenter, style = Stroke(1f * u))
            rotate((sim.t * 4f) % 360f, pivot = cache.ringCenter) {
                drawPath(cache.innerRing, hud.copy(alpha = 0.38f), style = Stroke(1f * u))
            }
            drawRect(cache.glare, lens.topLeft, lens.size)
            sim.crackPath?.let {
                drawPath(it, Color.Black.copy(alpha = 0.35f), style = Stroke(4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(it, Color.White.copy(alpha = 0.92f), style = Stroke(1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        drawPath(cache.lensPath, Color(0xFF0B0F0C), style = Stroke(9f * u))
        drawPath(cache.lensPath, (if (red) RedHudDim else ScouterGreenDim).copy(alpha = 0.8f), style = Stroke(1.5f * u))
    }
    drawFaceMask(sim, hud)
    if (sim.w > 0f) {
        drawReticle(
            sim.reticle, sim.reticleR, sim.reticleAngle, sim.phase == LockPhase.Locked, sim.t, u,
            ring = hud, arrows = if (red) SaiyanGold else ReticleRed
        )
    }
}

private fun DrawScope.drawReticle(c: Offset, r: Float, angle: Float, locked: Boolean, t: Float, u: Float, ring: Color, arrows: Color) {
    val ringAlpha = if (locked) 0.75f + 0.25f * sin(t * 6f) else 0.8f
    drawCircle(ring.copy(alpha = ringAlpha), r, c, style = Stroke(2f * u))
    drawCircle(ring.copy(alpha = 0.3f), r * 0.5f, c, style = Stroke(1f * u))
    drawLine(ring.copy(alpha = 0.5f), Offset(c.x - r * 0.2f, c.y), Offset(c.x + r * 0.2f, c.y), 1f * u)
    drawLine(ring.copy(alpha = 0.5f), Offset(c.x, c.y - r * 0.2f), Offset(c.x, c.y + r * 0.2f), 1f * u)
    rotate(angle, pivot = c) {
        val path = Path()
        val half = 8f * u
        for (k in 0 until 4) {
            val a = k * PI.toFloat() / 2f
            val dx = cos(a); val dy = sin(a)
            val tipX = c.x + dx * (r + 3f * u); val tipY = c.y + dy * (r + 3f * u)
            val bx = c.x + dx * (r + 19f * u); val by = c.y + dy * (r + 19f * u)
            path.moveTo(tipX, tipY)
            path.lineTo(bx - dy * half, by + dx * half)
            path.lineTo(bx + dy * half, by - dx * half)
            path.close()
        }
        drawPath(path, arrows)
    }
}

/** Covers the face during a snapshot when "hide faces in shares" is on. */
private fun DrawScope.drawFaceMask(sim: ScouterSim, edge: Color = ScouterGreen) {
    if (!sim.capturing || !sim.hideFace) return
    val r = sim.recentFace() ?: return
    val pad = r.width * 0.15f
    drawOval(NavyPanel, Offset(r.left - pad, r.top - pad), Size(r.width + pad * 2, r.height + pad * 2))
    drawOval(edge.copy(alpha = 0.6f), Offset(r.left - pad, r.top - pad), Size(r.width + pad * 2, r.height + pad * 2), style = Stroke(2.dp.toPx()))
}

internal fun DrawScope.drawFlashAndShock(sim: ScouterSim) {
    val ft = sim.t - sim.flashT
    if (ft in 0f..0.35f) drawRect(Color.White.copy(alpha = 0.85f * (1f - ft / 0.35f)))
    val st = sim.t - sim.shockT
    if (st in 0f..0.9f && !sim.scouterOn) {
        val p = st / 0.9f
        val c = sim.anchorRect().center
        val r = p * hypot(size.width, size.height) * 0.75f
        drawCircle(Color.White.copy(alpha = (1f - p) * 0.8f), r, c, style = Stroke((1f - p) * 14.dp.toPx() + 1f))
        drawCircle(auraColorFor(sim.shownTier.coerceAtLeast(3)).copy(alpha = (1f - p) * 0.4f), r * 0.8f, c, style = Stroke((1f - p) * 6.dp.toPx() + 1f))
    }
}

/** Tier 1 Power Up: white. Tier 2 Kaioken: red. Tier 3-4 Super Saiyan (2): gold. Tier 5 Super Saiyan Blue: blue. */
private fun auraColorFor(tier: Int) = when {
    tier >= 5 -> SsjBlue
    tier >= 3 -> SaiyanGold
    tier >= 2 -> KaiokenRed
    else -> Color.White
}

private fun fract(x: Float) = x - floor(x)

internal fun DrawScope.drawMirrorLayer(sim: ScouterSim, unlockedTier: Int) {
    val tier = sim.shownTier
    if (tier > 0 && sim.w > 0f) {
        val unlocked = tier <= unlockedTier
        val a = if (unlocked) 1f else if (sin(sim.t * 22f) > 0f) 0.8f else 0.18f
        drawTierFx(sim, tier, a)
    }
    drawFaceMask(sim, SaiyanGold)
}

private fun DrawScope.drawTierFx(sim: ScouterSim, tier: Int, a: Float) {
    val u = 1.dp.toPx()
    val fr = sim.anchorRect()
    val fw = max(fr.width, 70f * u)
    val fh = max(fr.height, 85f * u)
    val fx = fr.center.x
    val fy = fr.center.y
    val t = sim.t
    val auraC = auraColorFor(tier)

    // Kaioken: red wash over the whole frame.
    if (tier == 2) drawRect(KaiokenRed.copy(alpha = 0.12f * a))

    // Tier 4+: shockwave pulses.
    if (tier >= 4) {
        val period = 1.4f
        val p = (t % period) / period
        drawCircle(auraC.copy(alpha = (1f - p) * 0.45f * a), fw * 1.2f + p * size.minDimension * 0.7f, Offset(fx, fy + fh * 0.9f), style = Stroke(4f * u * (1f - p) + u))
    }

    // Realistic path: aura on the segmentation silhouette, hair on the detected hairline.
    val bodyDone = drawMirrorBodyFx(sim, tier, a, u)
    val hairDone = drawContourHair(sim, sim.face, tier, a, u)
    val eyesDone = drawContourEyes(sim, sim.face, tier, a)

    // Tier 2+: flame aura (fallback when no silhouette is available).
    if (tier >= 2 && !bodyDone) {
        val big = if (tier >= 4) 1.3f else 1f
        drawFlame(Offset(fx, fy + fh * 1.05f), fw * 1.75f * big, fh * 2.7f * big, t, auraC, a, tier >= 4, u)
        val inner = if (tier == 2) KaiokenDeep else Color.White
        val innerA = if (tier == 2) a * 0.7f else a * 0.45f
        drawFlame(Offset(fx, fy + fh * 1.1f), fw * 1.4f * big, fh * 2.3f * big, t * 1.3f + 2f, inner, innerA, tier >= 4, u)
    }

    // Tier 1+: rim glow around an estimated body outline and the head (fallback).
    if (!bodyDone) drawFallbackRim(fx, fy, fw, fh, t, tier, a, u)

    if (!hairDone) drawHair(fx, fy, fw, fh, t, tier, a, u)

    // Tier 3-4: teal Super Saiyan eyes. Tier 5: blue (fallback boxes when no eye contour).
    if (tier >= 3 && !eyesDone) {
        val teal = (if (tier >= 5) SsjBlue else EyeTeal).copy(alpha = 0.38f * a)
        for (s in intArrayOf(-1, 1)) {
            drawRoundRect(
                teal, Offset(fx + s * fw * 0.2f - fw * 0.1f, fy - fh * 0.14f), Size(fw * 0.2f, fh * 0.08f),
                cornerRadius = CornerRadius(fh * 0.04f)
            )
        }
    }

    // Tier 2+: dust specks rising from the ground.
    if (tier >= 2) {
        val dust = Color(0xFFD8C9A3)
        for (i in 0 until 28) {
            val hx = fract(sin(i * 12.9898f) * 43758.547f)
            val hy = fract(sin(i * 78.233f) * 12345.678f)
            val hz = fract(sin(i * 39.425f) * 24634.635f)
            val prog = (t * (0.06f + 0.12f * hy) + hz) % 1f
            val x = hx * size.width + sin(t * 1.5f + i) * 6f * u
            val y = size.height * (1f - prog * 0.5f)
            drawCircle(dust.copy(alpha = 0.55f * a * (1f - prog)), (1.2f + hy * 2.2f) * u, Offset(x, y))
        }
    }

    // Tier 3: lightning bursts. Tier 4+: constant lightning (fallback when the silhouette version did not draw).
    if (!bodyDone && (tier >= 4 || (tier == 3 && (t * 5f).toInt() % 3 == 0))) {
        val rnd = Random((t * 15f).toInt())
        val count = if (tier >= 4) 5 else 2
        val boltColor = (if (tier >= 5) Color(0xFFE6F6FF) else Color.White).copy(alpha = 0.9f * a)
        val twoPi = 2f * PI.toFloat()
        for (k in 0 until count) {
            val ang = rnd.nextFloat() * twoPi
            val start = Offset(fx + cos(ang) * fw * 1.4f, fy + fh + sin(ang) * fh * 2.1f)
            drawBolt(rnd, start, rnd.nextFloat() * twoPi, fh * (0.6f + rnd.nextFloat() * 0.5f), boltColor, 1.6f * u)
        }
    }

    // Tier 5: cracked ground.
    if (tier >= 5) {
        val p = sim.groundCracksFor(size)
        drawPath(p, Color.Black.copy(alpha = 0.4f * a), style = Stroke(4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, SsjBlue.copy(alpha = 0.7f * a), style = Stroke(1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

private fun DrawScope.drawFallbackRim(fx: Float, fy: Float, fw: Float, fh: Float, t: Float, tier: Int, a: Float, u: Float) {
    val bodyC = Offset(fx, fy + fh * 1.9f)
    val bodyRx = fw * 1.25f
    val bodyRy = fh * 1.55f
    val rim = when {
        tier >= 5 -> SsjBlue
        tier == 2 -> KaiokenRed
        else -> Color.White
    }
    val pulse = 0.75f + 0.25f * sin(t * 4f)
    val bodyTl = Offset(bodyC.x - bodyRx, bodyC.y - bodyRy)
    val bodySz = Size(bodyRx * 2f, bodyRy * 2f)
    drawOval(rim.copy(alpha = 0.14f * a * pulse), bodyTl, bodySz, style = Stroke(10f * u))
    drawOval(rim.copy(alpha = 0.55f * a * pulse), bodyTl, bodySz, style = Stroke(2f * u))
    drawOval(rim.copy(alpha = 0.45f * a * pulse), Offset(fx - fw * 0.56f, fy - fh * 0.58f), Size(fw * 1.12f, fh * 1.16f), style = Stroke(2f * u))
}

private fun DrawScope.drawFlame(c: Offset, rx: Float, ry: Float, t: Float, color: Color, a: Float, sharp: Boolean, u: Float) {
    val n = if (sharp) 44 else 30
    val p = Path()
    val twoPi = 2f * PI.toFloat()
    for (i in 0..n) {
        val ang = i.toFloat() / n * twoPi
        var r = 1f + 0.10f * sin(ang * 5f + t * 7f) + 0.07f * sin(ang * 9f - t * 11f) + 0.04f * sin(ang * 14f + t * 17f)
        if (sharp && i % 2 == 1) r *= 0.84f
        val s = sin(ang)
        val x = c.x + cos(ang) * rx * r
        var y = c.y + s * ry * r
        if (s < 0f) y += s * ry * 0.28f * (0.6f + 0.4f * sin(t * 9f + ang * 3f)) // flames lick upward
        if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close()
    drawPath(
        p,
        Brush.radialGradient(
            listOf(color.copy(alpha = 0f), color.copy(alpha = 0.12f * a), color.copy(alpha = 0.34f * a)),
            center = c, radius = max(rx, ry) * 1.1f
        )
    )
    drawPath(p, color.copy(alpha = 0.75f * a), style = Stroke(2.5f * u, join = StrokeJoin.Round))
}

private fun DrawScope.drawHair(fx: Float, fy: Float, fw: Float, fh: Float, t: Float, tier: Int, a: Float, u: Float) {
    val color = when {
        tier >= 5 -> SsjBlue
        tier >= 3 -> SaiyanGold
        else -> Color(0xFF16181D)
    }
    val lift = when (tier) { 1 -> 1f; 2 -> 1.2f; 3 -> 1.5f; 4 -> 1.8f; else -> 2f }
    val spikes = if (tier >= 4) 9 else 7
    val left = fx - fw * 0.6f
    val right = fx + fw * 0.6f
    val baseY = fy - fh * 0.3f
    val p = Path()
    p.moveTo(left, baseY + fh * 0.12f)
    for (i in 0 until spikes) {
        val x1 = left + (right - left) * (i + 1) / spikes
        val mid = left + (right - left) * (i + 0.5f) / spikes
        val centered = 1f - abs((i + 0.5f) / spikes - 0.5f) * 1.3f
        val tipH = fh * (0.28f + 0.38f * centered) * lift
        val sway = sin(t * 3.2f + i * 0.9f) * fw * 0.035f * lift
        val fan = (mid - fx) * 0.35f * lift
        p.lineTo(mid + fan + sway, baseY - tipH)
        p.lineTo(x1, baseY - fh * 0.06f)
    }
    p.lineTo(right, baseY + fh * 0.12f)
    p.lineTo(fx, baseY - fh * 0.02f)
    p.close()
    drawPath(p, color.copy(alpha = 0.82f * a))
    drawPath(p, (if (tier >= 3) Color.White else Color(0xFF4A505A)).copy(alpha = 0.5f * a), style = Stroke(1.5f * u, join = StrokeJoin.Round))
}

private fun DrawScope.drawBolt(rnd: Random, start: Offset, angle: Float, len: Float, color: Color, width: Float) {
    val p = Path()
    p.moveTo(start.x, start.y)
    val dx = cos(angle); val dy = sin(angle)
    val segs = 6
    for (i in 1..segs) {
        val along = len * i / segs
        val j = (rnd.nextFloat() - 0.5f) * len * 0.25f
        p.lineTo(start.x + dx * along - dy * j, start.y + dy * along + dx * j)
    }
    drawPath(p, color.copy(alpha = color.alpha * 0.35f), style = Stroke(width * 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ---------------------------------------------------------------- Snapshot

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Copies the activity window (PixelCopy) and saves it as a PNG in Pictures. `done` runs on the main thread. */
internal fun captureWindowToPictures(activity: Activity, done: (Uri?) -> Unit) {
    val window = activity.window
    val view = window.decorView
    if (view.width <= 0 || view.height <= 0) { done(null); return }
    val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    val main = Handler(Looper.getMainLooper())
    try {
        PixelCopy.request(window, bmp, { result ->
            if (result != PixelCopy.SUCCESS) {
                bmp.recycle()
                done(null)
            } else {
                val appCtx = activity.applicationContext
                Thread {
                    val uri = runCatching { savePng(appCtx, bmp) }.getOrNull()
                    bmp.recycle()
                    main.post { done(uri) }
                }.start()
            }
        }, main)
    } catch (e: IllegalArgumentException) {
        bmp.recycle()
        done(null)
    }
}

private fun savePng(ctx: Context, bmp: Bitmap): Uri? {
    val resolver = ctx.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, "aura_scan_${System.currentTimeMillis()}.png")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/AuraScanner")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    val ok = runCatching {
        resolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
    }.getOrDefault(false)
    if (!ok) {
        runCatching { resolver.delete(uri, null, null) }
        return null
    }
    if (Build.VERSION.SDK_INT >= 29) {
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    }
    return uri
}
