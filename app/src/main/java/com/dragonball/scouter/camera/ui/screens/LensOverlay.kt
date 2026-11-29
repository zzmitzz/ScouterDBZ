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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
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

internal enum class LockPhase { Hunting, Contracting, Locked }

/** SCAN: read someone's power level through the big lens. POWER_UP: selfie, Saiyan hair and aura, small lens. */
internal enum class ScouterMode { SCAN, POWER_UP }

// ---- Lens colours ----
internal val RedHud = Color(0xFFFF6A5A)
internal val RedHudDim = Color(0xFF9A2A22)
private val GreenGlassDeep = Color(0xFF0A3D1C)
private val RedGlassDeep = Color(0xFF4A0C0C)

internal fun hudColorFor(red: Boolean) = if (red) RedHud else ScouterGreen

/**
 * Where the lens and the housing sit. Landscape: housing on the left edge (the wearer's ear), lens across
 * the left two thirds. Portrait: lens across the top, housing on the right. Power Up shrinks the lens into a
 * corner so the face, hair and aura stay clear.
 */
internal fun lensTargetFor(w: Float, h: Float, mode: ScouterMode): Rect {
    val landscape = w > h
    return when {
        landscape && mode == ScouterMode.SCAN -> Rect(w * 0.13f, h * 0.08f, w * 0.71f, h * 0.92f)
        landscape -> Rect(w * 0.10f, h * 0.06f, w * 0.38f, h * 0.44f)
        mode == ScouterMode.SCAN -> Rect(w * 0.05f, h * 0.12f, w * 0.84f, h * 0.60f)
        else -> Rect(w * 0.05f, h * 0.115f, w * 0.60f, h * 0.245f)
    }
}

/** The housing sits against the lens edge nearest the wearer's ear. */
internal fun housingFor(lens: Rect, landscape: Boolean, u: Float): Rect {
    val hw = (min(lens.width, lens.height) * 0.16f).coerceIn(22f * u, 46f * u)
    val hh = lens.height * 0.78f
    return if (landscape) Rect(lens.left - hw - 6f * u, lens.center.y - hh / 2f, lens.left - 6f * u, lens.center.y + hh / 2f)
    else Rect(lens.right + 6f * u, lens.center.y - hh / 2f, lens.right + 6f * u + hw, lens.center.y + hh / 2f)
}

/** Lens outline: rounded rectangle with the far top corner chamfered, like the classic scouter glass. */
internal fun lensPath(r: Rect, landscape: Boolean, u: Float): Path {
    val c = 10f * u
    val ch = min(r.width, r.height) * 0.22f
    return Path().apply {
        if (landscape) {
            // Housing on the left; chamfer the top-right corner.
            moveTo(r.left + c, r.top)
            lineTo(r.right - ch, r.top)
            lineTo(r.right, r.top + ch)
            lineTo(r.right, r.bottom - c)
            quadraticTo(r.right, r.bottom, r.right - c, r.bottom)
            lineTo(r.left + c, r.bottom)
            quadraticTo(r.left, r.bottom, r.left, r.bottom - c)
            lineTo(r.left, r.top + c)
            quadraticTo(r.left, r.top, r.left + c, r.top)
        } else {
            // Housing on the right; chamfer the top-left corner.
            moveTo(r.left + ch, r.top)
            lineTo(r.right - c, r.top)
            quadraticTo(r.right, r.top, r.right, r.top + c)
            lineTo(r.right, r.bottom - c)
            quadraticTo(r.right, r.bottom, r.right - c, r.bottom)
            lineTo(r.left + c, r.bottom)
            quadraticTo(r.left, r.bottom, r.left, r.bottom - c)
            lineTo(r.left, r.top + ch)
        }
        close()
    }
}

/**
 * All per-frame state of the scouter: power engine output, lock-on, lens geometry, crack, forms.
 * Driven by [step] from a withFrameNanos loop on the main thread. Readers subscribe through [tick] (every frame)
 * or [slowTick] (10 Hz). Rarely changing UI flags are Compose state.
 */
internal class ScouterSim(private val engine: PowerEngine, private val density: Float) {
    val tick = mutableLongStateOf(0L)
    val slowTick = mutableIntStateOf(0)

    var locked by mutableStateOf(false); private set
    var manualLocked by mutableStateOf(false); private set
    var crackedUi by mutableStateOf(false); private set
    var tierUi by mutableIntStateOf(0); private set
    var showManualHint by mutableStateOf(false); private set

    // Inputs written by the UI.
    @Volatile var hold = false
    var mode = ScouterMode.SCAN
        set(v) { if (field != v) { field = v; resetLock(); clearCrack(); engine.resetTarget(); shownTier = 0; tierUi = 0 } }
    var capturing = false
    var hideFace = true

    var w = 0f
    var h = 0f
    val landscape: Boolean get() = w > h
    var t = 0f; private set
    private var startNs = 0L
    private var lastNs = 0L
    var fps = 60f; private set
    var reading = PowerReading(0.0, 0.0, 0.0, 0.0, 0.0, false); private set
    var face = FaceSignal(); private set
    var audio = AudioFrame(); private set
    /** Latest person silhouette from the analyzer, written by the frame loop. */
    var body: BodyMask? = null
    val hair = Hair3D()

    /** Current (animated) lens rectangle in pixels. */
    var lens = Rect.Zero; private set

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

    var onLock: () -> Unit = {}
    var onCrack: () -> Unit = {}
    var onTierRise: (Int) -> Unit = {}
    var onRumble: () -> Unit = {}
    /** "It's over 9000!": fires once per lock when the readout first enters that status. */
    var onOver9000: () -> Unit = {}

    private val over9000Min: Double =
        Game.config.statusWords.firstOrNull { it.name.contains("9000") }?.min ?: 9001.0
    private var over9000Fired = false
    var over9000T = -10f; private set

    private fun dp(v: Float) = v * density

    /** FILL_CENTER mapping from normalized analyzed-image coordinates to view pixels. */
    fun faceToScreen(f: FaceSignal): Rect {
        val d = imageDest()
        val cx = d.left + f.cx * d.width; val cy = d.top + f.cy * d.height
        val hw = f.w * d.width / 2f; val hh = f.h * d.height / 2f
        return Rect(cx - hw, cy - hh, cx + hw, cy + hh)
    }

    /** Face box if seen recently, otherwise a default head box near the upper middle of the screen. */
    fun anchorRect(): Rect {
        val r = lastFaceRect
        if (r != null && t - faceSeenT < 0.6f) return r
        val cx = w / 2f; val cy = h * 0.36f
        val hw = min(w, h) * 0.16f; val hh = min(w, h) * 0.2f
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

    fun faceOvalScreen(): List<Offset>? {
        val o = face.faceOval ?: return null
        if (!face.present) return null
        return List(o.size / 2) { imageToScreen(o[it * 2], o[it * 2 + 1]) }
    }

    fun resetLock() {
        phase = LockPhase.Hunting
        manualPoint = null
        noFaceTime = 0f
        displayed = 0.0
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

        // Forms above the unlocked one are out of reach: cap the power just under the next threshold.
        val maxTier = Game.maxTier()
        engine.powerCap = Game.config.tiers.firstOrNull { it.id == maxTier + 1 }?.threshold?.times(0.92) ?: Double.MAX_VALUE
        reading = engine.step(now, a, f, hold)
        val live = reading.power
        if (mode == ScouterMode.POWER_UP) peak = max(peak, live)
        bestSustain = max(bestSustain, a.sustainSeconds)

        if (w > 0f && h > 0f) {
            // Lens glides between its Scan and Power Up positions.
            val target = lensTargetFor(w, h, mode)
            lens = if (lens == Rect.Zero) target else {
                val k = 1f - exp(-dt * 9f)
                Rect(
                    lens.left + (target.left - lens.left) * k, lens.top + (target.top - lens.top) * k,
                    lens.right + (target.right - lens.right) * k, lens.bottom + (target.bottom - lens.bottom) * k
                )
            }
            val fr = if (f.present) faceToScreen(f) else null
            if (fr != null) { lastFaceRect = fr; faceSeenT = t }
            if (mode == ScouterMode.SCAN) stepLock(dt, fr, live) else stepPowerUp(dt, live)
            if (mode == ScouterMode.POWER_UP) hair.update(f, ::imageToScreen, now, dt, shownTier)
        }

        val amp = when {
            t < glitchUntil -> dp(6f)
            mode == ScouterMode.POWER_UP && shownTier >= 4 -> dp(3f)
            mode == ScouterMode.POWER_UP && shownTier >= 2 -> dp(1.5f)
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
        engine.resetTarget()
    }

    /** Log-space chase: counts up through the digits, then settles exactly on the target. */
    private fun chase(dt: Float, target: Double, rate: Double) {
        val cur = log10(displayed.coerceAtLeast(0.0) + 1.0)
        val tgt = log10(target.coerceAtLeast(0.0) + 1.0)
        val k = 1.0 - exp(-dt * rate)
        val next = cur + (tgt - cur) * k
        displayed = if (abs(tgt - next) < 0.0005) target else 10.0.pow(next) - 1.0
    }

    private fun stepLock(dt: Float, fr: Rect?, live: Double) {
        val area = lens
        when (phase) {
            LockPhase.Hunting -> {
                displayed = 0.0
                val c = area.center
                reticle = Offset(c.x + sin(t * 0.6f) * area.width * 0.18f, c.y + cos(t * 0.43f) * area.height * 0.12f)
                reticleR = dp(64f) + dp(8f) * sin(t * 2.2f)
                reticleAngle = (reticleAngle + dt * 30f) % 360f
                when {
                    manualPoint != null -> beginContract(dp(56f))
                    fr != null -> beginContract(faceRadius(fr))
                    else -> noFaceTime += dt
                }
            }
            LockPhase.Contracting -> {
                val p = ((t - phaseStart) / 0.7f).coerceIn(0f, 1f)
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
                chase(dt, live, 3.0)
                if (!over9000Fired && displayed >= over9000Min) {
                    over9000Fired = true
                    over9000T = t
                    onOver9000()
                }
                if (crackPath == null && displayed > Game.config.power.lensLimit) triggerCrack(lens)
            }
        }
        locked = phase == LockPhase.Locked
        manualLocked = phase == LockPhase.Locked && manualPoint != null
        showManualHint = phase == LockPhase.Hunting && noFaceTime > 3f
    }

    private fun triggerCrack(r: Rect) {
        crackPath = buildCracks(r, Random(System.nanoTime()), density)
        crackedUi = true
        glitchUntil = t + 1.2f
        flashT = t
        onCrack()
    }

    private fun stepPowerUp(dt: Float, live: Double) {
        chase(dt, live, 4.0)
        locked = true
        val cfg = Game.config
        val cand = min(cfg.tierFor(live).id, Game.maxTier())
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
        if (!over9000Fired && displayed >= over9000Min) { over9000Fired = true; over9000T = t; onOver9000() }
        if (crackPath == null && displayed > cfg.power.lensLimit) triggerCrack(lens)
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

private fun buildCracks(r: Rect, rnd: Random, density: Float): Path {
    val path = Path()
    val origin = Offset(r.left + r.width * (0.55f + rnd.nextFloat() * 0.25f), r.top + r.height * (0.18f + rnd.nextFloat() * 0.2f))
    val maxLen = hypot(r.width, r.height) * 0.5f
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
    val ringR = 16f * density
    for (i in 0..9) {
        val a = i / 9f * twoPi
        val rr = ringR * (0.7f + rnd.nextFloat() * 0.6f)
        val x = origin.x + cos(a) * rr; val y = origin.y + sin(a) * rr
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    return path
}

// ---------------------------------------------------------------- Lens (drawn inside the 3D-rotated layer)

/**
 * The scouter as a physical object: cream housing with sensor light and grill, an arm, and a green glass lens
 * with thickness, bevel highlights, a tilt-driven specular glare, scan lines, hex grid and tick ring.
 * `glare` (-1..1) slides the reflection as the phone moves.
 */
internal fun DrawScope.drawScouterDevice(sim: ScouterSim, glare: Offset, red: Boolean) {
    val r = sim.lens
    if (r.width <= 1f) return
    val u = 1.dp.toPx()
    val landscape = sim.landscape
    val hud = hudColorFor(red)
    val path = lensPath(r, landscape, u)
    val housing = housingFor(r, landscape, u)

    // Arm joining housing and lens (behind the glass).
    val armH = 10f * u
    val armY = r.top + r.height * 0.2f
    val armRect = if (landscape) Rect(housing.right - 4f * u, armY, r.left + 18f * u, armY + armH)
    else Rect(r.right - 18f * u, armY, housing.left + 4f * u, armY + armH)
    drawRoundRect(
        Brush.verticalGradient(listOf(Color.White, Color(0xFFDCD0B8), Color(0xFF8E826A)), startY = armRect.top, endY = armRect.bottom),
        armRect.topLeft, armRect.size, CornerRadius(4f * u)
    )

    drawHousing(housing, u, sim.t, sim.crackPath != null)

    // Glass thickness: a darker copy pushed away from the light.
    translate(4f * u, 5f * u) { drawPath(path, (if (red) RedGlassDeep else GreenGlassDeep).copy(alpha = 0.75f)) }

    clipPath(path) {
        // Tint: thin in the middle, thicker (darker, more saturated) at the edges.
        val tint = if (red) Color(0xFFFF4A3A) else Color(0xFF2BD660)
        drawRect(
            Brush.radialGradient(
                listOf(tint.copy(alpha = 0.08f), tint.copy(alpha = 0.16f), tint.copy(alpha = 0.34f)),
                center = r.center, radius = max(r.width, r.height) * 0.62f
            ),
            r.topLeft, r.size
        )
        // Hex grid and scan lines.
        drawHexGrid(r, hud.copy(alpha = 0.07f), 20f * u)
        var y = r.top
        while (y < r.bottom) { drawLine(Color.Black.copy(alpha = 0.10f), Offset(r.left, y), Offset(r.right, y), 1f); y += 4f * u }
        // Sweep bar.
        val barY = r.top + ((sim.t * 0.25f) % 1f) * r.height
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, hud.copy(alpha = 0.10f), Color.Transparent), barY, barY + 26f * u), Offset(r.left, barY), Size(r.width, 26f * u))
        // Tick ring at the lens centre, slowly turning.
        val rc = r.center
        val rr = min(r.width, r.height) * 0.36f
        drawCircle(hud.copy(alpha = 0.22f), rr, rc, style = Stroke(1f * u))
        rotate((sim.t * 4f) % 360f, pivot = rc) {
            for (i in 0 until 72) {
                val a = i / 72f * 2f * PI.toFloat()
                val len = when { i % 18 == 0 -> 14f * u; i % 6 == 0 -> 8f * u; else -> 4f * u }
                drawLine(hud.copy(alpha = 0.32f), Offset(rc.x + cos(a) * rr, rc.y + sin(a) * rr), Offset(rc.x + cos(a) * (rr - len), rc.y + sin(a) * (rr - len)), 1f * u)
            }
        }
        // Specular glare: a soft diagonal band that slides as the phone tilts.
        val gx = r.left + r.width * (0.28f + 0.25f * glare.x)
        val band = Path().apply {
            moveTo(gx, r.top); lineTo(gx + r.width * 0.16f, r.top)
            lineTo(gx - r.width * 0.12f, r.bottom); lineTo(gx - r.width * 0.28f, r.bottom); close()
        }
        drawPath(band, Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.16f), Color.White.copy(alpha = 0.05f), Color.Transparent), gx - r.width * 0.28f, gx + r.width * 0.16f))
        drawCircle(Color.White.copy(alpha = 0.10f), min(r.width, r.height) * 0.05f, Offset(r.left + r.width * 0.12f, r.top + r.height * 0.14f))
        // Inner bevel: light on the top-left inner edge, shadow on the bottom-right.
        translate(1.5f * u, 1.5f * u) { drawPath(path, Color.White.copy(alpha = 0.28f), style = Stroke(2.5f * u)) }
        translate(-2f * u, -2f * u) { drawPath(path, Color.Black.copy(alpha = 0.35f), style = Stroke(3f * u)) }
        sim.crackPath?.let {
            drawPath(it, Color.Black.copy(alpha = 0.35f), style = Stroke(4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(it, Color.White.copy(alpha = 0.92f), style = Stroke(1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    // Frame: dark plastic rim with a thin highlight.
    drawPath(path, Brush.linearGradient(listOf(Color(0xFF2A2F2A), Color(0xFF0B0F0C), Color(0xFF1E231F)), r.topLeft, r.bottomRight), style = Stroke(7f * u, join = StrokeJoin.Round))
    drawPath(path, (if (red) RedHudDim else Color(0xFF6CF59A)).copy(alpha = 0.55f), style = Stroke(1.2f * u, join = StrokeJoin.Round))
}

private fun DrawScope.drawHousing(r: Rect, u: Float, t: Float, alarm: Boolean) {
    // Cylinder-like shading across the width.
    drawRoundRect(
        Brush.horizontalGradient(
            listOf(Color(0xFF8E826A), Color(0xFFEDE3CF), Color.White, Color(0xFFD8CCB4), Color(0xFF7E735E)),
            startX = r.left, endX = r.right
        ),
        r.topLeft, r.size, CornerRadius(r.width * 0.42f)
    )
    drawRoundRect(Color(0xFF5E5544), r.topLeft, r.size, CornerRadius(r.width * 0.42f), style = Stroke(1.2f * u))
    // Sensor light (blinks fast when the lens is cracked).
    val lc = Offset(r.center.x, r.top + r.width * 0.55f)
    val on = if (alarm) (t * 8f).toInt() % 2 == 0 else (t * 1.5f).toInt() % 2 == 0
    val lr = r.width * 0.2f
    if (on) drawCircle(Brush.radialGradient(listOf(Color(0xFFFF4A4A).copy(alpha = 0.5f), Color.Transparent), lc, lr * 2.6f), lr * 2.6f, lc)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB0B0), if (on) Color(0xFFFF2A2A) else Color(0xFF8A1A22), Color(0xFF4A0A10)), lc, lr), lr, lc)
    // Grill.
    for (k in 0 until 5) {
        val y = r.top + r.height * 0.38f + k * r.height * 0.06f
        drawLine(Color(0xFF6E6452), Offset(r.left + r.width * 0.25f, y), Offset(r.right - r.width * 0.25f, y), 1.6f * u)
        drawLine(Color.White.copy(alpha = 0.7f), Offset(r.left + r.width * 0.25f, y + 1.2f * u), Offset(r.right - r.width * 0.25f, y + 1.2f * u), 0.8f * u)
    }
    // Gold plate.
    val ph = r.height * 0.09f
    drawRoundRect(
        Brush.verticalGradient(listOf(Color(0xFFFFF2B0), SaiyanGold, Color(0xFFD9541A))),
        Offset(r.left + r.width * 0.2f, r.bottom - ph - r.width * 0.45f), Size(r.width * 0.6f, ph), CornerRadius(2f * u)
    )
}

private fun DrawScope.drawHexGrid(r: Rect, color: Color, s: Float) {
    val hw = sqrt(3f) * s
    val rowH = 1.5f * s
    val p = Path()
    var row = 0
    var cy = r.top
    while (cy < r.bottom + s) {
        var cx = r.left + if (row % 2 == 1) hw / 2f else 0f
        while (cx < r.right + hw) {
            for (k in 0..6) {
                val a = (PI / 3.0 * k - PI / 2.0).toFloat()
                val px = cx + cos(a) * s; val py = cy + sin(a) * s
                if (k == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            cx += hw
        }
        cy += rowH; row++
    }
    drawPath(p, color, style = Stroke(1f))
}

// ---------------------------------------------------------------- World layer (screen space)

/** Scan mode: the reticle that hunts and locks onto a face. */
internal fun DrawScope.drawReticleLayer(sim: ScouterSim, red: Boolean) {
    val u = 1.dp.toPx()
    drawFaceMask(sim, hudColorFor(red))
    if (sim.w <= 0f) return
    val c = sim.reticle; val r = sim.reticleR
    val locked = sim.phase == LockPhase.Locked
    val ring = hudColorFor(red)
    val arrows = if (red) SaiyanGold else ReticleRed
    val ringAlpha = if (locked) 0.75f + 0.25f * sin(sim.t * 6f) else 0.8f
    drawCircle(ring.copy(alpha = 0.25f), r, c, style = Stroke(6f * u))
    drawCircle(ring.copy(alpha = ringAlpha), r, c, style = Stroke(2f * u))
    drawCircle(ring.copy(alpha = 0.3f), r * 0.5f, c, style = Stroke(1f * u))
    drawLine(ring.copy(alpha = 0.5f), Offset(c.x - r * 0.2f, c.y), Offset(c.x + r * 0.2f, c.y), 1f * u)
    drawLine(ring.copy(alpha = 0.5f), Offset(c.x, c.y - r * 0.2f), Offset(c.x, c.y + r * 0.2f), 1f * u)
    rotate(sim.reticleAngle, pivot = c) {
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
    if (locked) {
        // Leader line from the target to the lens readout, like the anime overlay.
        val lens = sim.lens
        val anchor = Offset(if (sim.landscape) lens.right - 24f * u else lens.left + lens.width * 0.5f, if (sim.landscape) lens.top + lens.height * 0.62f else lens.bottom - 24f * u)
        val dir = Offset(anchor.x - c.x, anchor.y - c.y)
        val dl = hypot(dir.x, dir.y)
        if (dl > r * 1.4f) {
            val start = Offset(c.x + dir.x / dl * (r + 22f * u), c.y + dir.y / dl * (r + 22f * u))
            drawLine(ring.copy(alpha = 0.55f), start, anchor, 1.2f * u)
            drawCircle(ring, 3f * u, anchor)
        }
    }
}

/** Covers the face during a snapshot when "hide faces in shares" is on. */
private fun DrawScope.drawFaceMask(sim: ScouterSim, edge: Color) {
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
    if (st in 0f..0.9f && sim.mode == ScouterMode.POWER_UP) {
        val p = st / 0.9f
        val c = sim.anchorRect().center
        val r = p * hypot(size.width, size.height) * 0.75f
        drawCircle(Color.White.copy(alpha = (1f - p) * 0.8f), r, c, style = Stroke((1f - p) * 14.dp.toPx() + 1f))
        drawCircle(auraColorFor(sim.shownTier.coerceAtLeast(3)).copy(alpha = (1f - p) * 0.4f), r * 0.8f, c, style = Stroke((1f - p) * 6.dp.toPx() + 1f))
    }
}

/** Tier 1 Power Up: white. Tier 2 Kaioken: red. Tier 3-4 Super Saiyan (2): gold. Tier 5 Super Saiyan Blue: blue. */
internal fun auraColorFor(tier: Int) = when {
    tier >= 5 -> SsjBlue
    tier >= 3 -> SaiyanGold
    tier >= 2 -> KaiokenRed
    else -> Color.White
}

private fun fract(x: Float) = x - floor(x)

/** Power Up: aura on the body silhouette, 3D hair on the head, Saiyan eyes, dust, lightning and ground cracks. */
internal fun DrawScope.drawPowerUpLayer(sim: ScouterSim) {
    val tier = sim.shownTier
    val u = 1.dp.toPx()
    val t = sim.t
    if (tier == 2) drawRect(KaiokenRed.copy(alpha = 0.10f))
    if (tier >= 4) {
        val fr = sim.anchorRect()
        val period = 1.4f
        val p = (t % period) / period
        drawCircle(auraColorFor(tier).copy(alpha = (1f - p) * 0.4f), fr.width * 1.2f + p * size.minDimension * 0.7f, Offset(fr.center.x, fr.center.y + fr.height * 0.9f), style = Stroke(4f * u * (1f - p) + u))
    }
    if (tier >= 1) drawMirrorBodyFx(sim, tier, 1f, u)

    // Hair: real 3D mesh when supported, the 2D contour hair otherwise.
    val charge = if (sim.reading.charging) (0.4 + 0.6 * sim.reading.voice).toFloat() else 0f
    val drew3d = sim.hair.supported && sim.hair.prepare(t, charge).also { if (it) sim.hair.draw(this, sim.faceOvalScreen()) }
    if (!drew3d) drawContourHair(sim, sim.face, tier, 1f, u)
    drawContourEyes(sim, sim.face, tier, 1f)

    if (tier >= 2) {
        val dust = Color(0xFFD8C9A3)
        for (i in 0 until 28) {
            val hx = fract(sin(i * 12.9898f) * 43758.547f)
            val hy = fract(sin(i * 78.233f) * 12345.678f)
            val hz = fract(sin(i * 39.425f) * 24634.635f)
            val prog = (t * (0.06f + 0.12f * hy) + hz) % 1f
            val x = hx * size.width + sin(t * 1.5f + i) * 6f * u
            val y = size.height * (1f - prog * 0.5f)
            drawCircle(dust.copy(alpha = 0.55f * (1f - prog)), (1.2f + hy * 2.2f) * u, Offset(x, y))
        }
    }
    if (tier >= 5) {
        val p = sim.groundCracksFor(size)
        drawPath(p, Color.Black.copy(alpha = 0.4f), style = Stroke(4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(p, SsjBlue.copy(alpha = 0.7f), style = Stroke(1.6f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

/** Blurred light layer for Power Up: body aura glow plus the hair glow. */
internal fun DrawScope.drawPowerUpGlow(sim: ScouterSim) {
    drawMirrorGlowLayer(sim)
    if (sim.hair.isVisible && sim.shownTier >= 3) sim.hair.drawGlow(this)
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
        put(MediaStore.MediaColumns.DISPLAY_NAME, "scouter_${System.currentTimeMillis()}.png")
        put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Scouter")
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

@Suppress("unused")
private val keepRoundRect = RoundRect.Zero
