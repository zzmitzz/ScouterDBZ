package com.dragonball.scouter.camera.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.dragonball.scouter.camera.power.BodyMask
import com.dragonball.scouter.camera.power.FaceSignal
import com.dragonball.scouter.camera.ui.theme.KaiokenRed
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SsjBlue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * Mirror mode effects that follow the real person: the aura wraps the segmentation silhouette, the hair grows
 * from the detected hairline, and the eyes are coloured inside their own contour.
 *
 * Two layers: [drawMirrorGlowLayer] is meant to be blurred (soft light), [drawMirrorBodyFx] is drawn sharp on top.
 */

internal val EyeTealIris = Color(0xFF2EC4B6)
private val SsjCore = Color(0xFFFFF6C8)
private val KaiokenCore = Color(0xFFFFB3A0)
private val BlueCore = Color(0xFFE6F8FF)

internal fun mirrorAuraColor(tier: Int): Color = when {
    tier >= 5 -> SsjBlue
    tier >= 3 -> SaiyanGold
    tier >= 2 -> KaiokenRed
    else -> Color(0xFFDDE6FF)
}

internal fun mirrorCoreColor(tier: Int): Color = when {
    tier >= 5 -> BlueCore
    tier >= 3 -> SsjCore
    tier >= 2 -> KaiokenCore
    else -> Color.White
}

private class HairStyle(val root: Color, val mid: Color, val tip: Color, val highlight: Color, val glow: Color?)

private fun hairStyle(tier: Int) = when {
    tier >= 5 -> HairStyle(Color(0xFF1B5F9E), SsjBlue, Color(0xFFCDEFFF), Color.White, SsjBlue)
    tier >= 3 -> HairStyle(Color(0xFFB87A00), SaiyanGold, Color(0xFFFFF3B0), Color.White, SaiyanGold)
    else -> HairStyle(Color(0xFF0C0D11), Color(0xFF1A1C23), Color(0xFF2B2F3A), Color(0xFF6A7080), null)
}

private fun fract(x: Float) = x - floor(x)
private fun hash(i: Int, salt: Float) = fract(sin(i * 12.9898f + salt) * 43758.547f)
private fun Offset.norm(): Offset { val l = hypot(x, y); return if (l < 1e-4f) Offset(0f, -1f) else Offset(x / l, y / l) }
private fun Offset.perp() = Offset(-y, x)

/** Blink the whole effect when the tier is not unlocked yet. */
internal fun mirrorTierAlpha(sim: ScouterSim, tier: Int, unlockedTier: Int): Float =
    if (tier <= unlockedTier) 1f else if (sin(sim.t * 22f) > 0f) 0.8f else 0.18f

// ---------------------------------------------------------------- glow layer (blurred)

internal fun DrawScope.drawMirrorGlowLayer(sim: ScouterSim, unlockedTier: Int) {
    val tier = sim.shownTier
    if (tier < 1 || sim.w <= 0f) return
    val a = mirrorTierAlpha(sim, tier, unlockedTier)
    val body = sim.recentBody()
    if (body != null) drawBodyGlow(sim, body, tier, a)
    val f = sim.face
    val style = hairStyle(tier)
    if (style.glow != null && f.present && f.faceOval != null) {
        for (p in hairPaths(sim, f, tier)) drawPath(p, style.glow.copy(alpha = 0.55f * a))
    }
}

/** Additive silhouette copies, scaled about the feet so the light rises, then the person carved back out. */
private fun DrawScope.drawBodyGlow(sim: ScouterSim, body: BodyMask, tier: Int, a: Float) {
    val dest = sim.imageDest()
    val img = body.mask.asImageBitmap()
    val br = body.screenBounds(dest)
    val pivot = Offset(br.center.x, br.bottom.coerceAtMost(size.height))
    val color = mirrorAuraColor(tier)
    val core = mirrorCoreColor(tier)
    val t = sim.t
    val ki = sim.reading.ki.toFloat().coerceIn(0f, 1f)
    val flare = 0.85f + 0.15f * sin(t * 9f) + 0.08f * sin(t * 23f) + 0.4f * ki
    val passes = when { tier >= 4 -> 7; tier >= 2 -> 5; else -> 3 }
    val spread = when (tier) { 1 -> 0.05f; 2 -> 0.10f; 3 -> 0.14f; 4 -> 0.19f; else -> 0.24f }
    val strength = when (tier) { 1 -> 0.14f; 2 -> 0.2f; else -> 0.26f } * a

    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint())
    for (k in passes downTo 1) {
        val f = k.toFloat() / passes
        val wob = sin(t * 7f + k * 1.7f) * 0.012f + sin(t * 13f - k) * 0.006f
        val sx = 1f + spread * f * flare + wob
        val sy = 1f + spread * f * flare * 1.7f - wob
        val c = if (f > 0.5f) color else lerp(core, color, f * 2f)
        val alpha = strength * (1f - f * 0.7f)
        withTransform({ scale(sx, sy, pivot) }) { drawMask(img, dest, body.mirrored, c, alpha, BlendMode.Plus) }
    }
    drawMask(img, dest, body.mirrored, Color.Black, 1f, BlendMode.DstOut)
    drawContext.canvas.restore()
}

private fun DrawScope.drawMask(img: ImageBitmap, dest: Rect, mirrored: Boolean, color: Color, alpha: Float, blend: BlendMode) {
    withTransform({ if (mirrored) scale(-1f, 1f, dest.center) }) {
        drawImage(
            img,
            dstOffset = IntOffset(dest.left.roundToInt(), dest.top.roundToInt()),
            dstSize = IntSize(dest.width.roundToInt().coerceAtLeast(1), dest.height.roundToInt().coerceAtLeast(1)),
            alpha = alpha.coerceIn(0f, 1f),
            colorFilter = ColorFilter.tint(color),
            blendMode = blend,
            filterQuality = FilterQuality.Low
        )
    }
}

private fun BodyMask.screenBounds(dest: Rect) = Rect(
    dest.left + bounds.left * dest.width, dest.top + bounds.top * dest.height,
    dest.left + bounds.right * dest.width, dest.top + bounds.bottom * dest.height
)

// ---------------------------------------------------------------- sharp layer

/** Rim light, flames from the shoulder line, sparks and lightning on the silhouette. Returns false if no mask. */
internal fun DrawScope.drawMirrorBodyFx(sim: ScouterSim, tier: Int, a: Float, u: Float): Boolean {
    val body = sim.recentBody() ?: return false
    val dest = sim.imageDest()
    val img = body.mask.asImageBitmap()
    val br = body.screenBounds(dest)
    val pivot = Offset(br.center.x, br.bottom.coerceAtMost(size.height))
    val color = mirrorAuraColor(tier)
    val core = mirrorCoreColor(tier)
    val t = sim.t
    val ki = sim.reading.ki.toFloat().coerceIn(0f, 1f)

    // Flames licking up from the real head and shoulder line.
    if (tier >= 2) {
        val bodyH = br.height.coerceAtLeast(120f * u)
        val hScale = when (tier) { 2 -> 0.2f; 3 -> 0.28f; 4 -> 0.38f; else -> 0.48f } * (1f + 0.5f * ki)
        drawTopFlames(body, dest, t, bodyH * hScale, color, 0.5f * a, 0f)
        drawTopFlames(body, dest, t * 1.35f + 3f, bodyH * hScale * 0.62f, core, 0.55f * a, 0.3f)
    }

    // Rim light: slightly inflated silhouette with the body carved out leaves a glowing edge.
    val pulse = 0.8f + 0.2f * sin(t * 5f) + 0.3f * ki
    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint())
    val rimW = (if (tier >= 3) 0.05f else 0.03f) * pulse
    withTransform({ scale(1f + rimW * 1.8f, 1f + rimW * 1.8f, pivot) }) { drawMask(img, dest, body.mirrored, color, 0.35f * a, BlendMode.Plus) }
    withTransform({ scale(1f + rimW, 1f + rimW, pivot) }) { drawMask(img, dest, body.mirrored, if (tier >= 3) core else color, 0.9f * a, BlendMode.Plus) }
    drawMask(img, dest, body.mirrored, Color.Black, 1f, BlendMode.DstOut)
    drawContext.canvas.restore()

    // Ki sparks lifting off the silhouette.
    val edges = body.edge.size / 2
    if (edges > 0 && tier >= 1) {
        val n = when (tier) { 1 -> 10; 2 -> 18; 3 -> 26; 4 -> 36; else -> 48 }
        val rise = br.height * 0.35f
        for (i in 0 until n) {
            val h1 = hash(i, 1.3f); val h2 = hash(i, 7.1f); val h3 = hash(i, 19.7f)
            val prog = fract(t * (0.35f + 0.5f * h2) + h3)
            val ei = ((h1 + floor(t * (0.35f + 0.5f * h2) + h3) * 0.173f) % 1f * edges).toInt().coerceIn(0, edges - 1)
            val p = sim.imageToScreen(body.edge[ei * 2], body.edge[ei * 2 + 1])
            val x = p.x + sin(t * 3f + i) * 6f * u * prog
            val y = p.y - prog * rise * (0.6f + 0.4f * h1)
            val fade = (1f - prog) * (if (prog < 0.1f) prog / 0.1f else 1f)
            drawCircle(core.copy(alpha = 0.85f * a * fade), (1f + 1.6f * h2) * u, Offset(x, y))
        }
    }

    // Lightning crawling on the body outline.
    if (edges > 0 && (tier >= 4 || (tier == 3 && (t * 5f).toInt() % 3 == 0))) {
        val rnd = Random((t * 15f).toInt())
        val count = if (tier >= 4) 6 else 3
        val boltColor = (if (tier >= 5) Color(0xFFE6F6FF) else Color.White).copy(alpha = 0.9f * a)
        val twoPi = 2f * PI.toFloat()
        for (k in 0 until count) {
            val ei = rnd.nextInt(edges)
            val start = sim.imageToScreen(body.edge[ei * 2], body.edge[ei * 2 + 1])
            drawBoltFx(rnd, start, rnd.nextFloat() * twoPi, br.height * (0.12f + rnd.nextFloat() * 0.2f), boltColor, 1.6f * u)
        }
    }
    return true
}

/** A band of flame tongues sitting on the silhouette's top profile. */
private fun DrawScope.drawTopFlames(body: BodyMask, dest: Rect, t: Float, height: Float, color: Color, alpha: Float, phase: Float) {
    val cols = body.top.size
    val colW = dest.width / cols
    // Collect valid columns (those with body in them).
    var first = -1; var last = -1
    for (c in 0 until cols) if (body.top[c] < 0.98f) { if (first < 0) first = c; last = c }
    if (first < 0 || last - first < 1) return
    fun baseY(c: Int): Float {
        val cc = c.coerceIn(first, last)
        // Light smoothing across neighbours so a noisy mask does not produce jagged flames.
        val y0 = body.top[cc]
        val ym = body.top[(cc - 1).coerceIn(first, last)]
        val yp = body.top[(cc + 1).coerceIn(first, last)]
        return dest.top + (y0 * 0.5f + ym * 0.25f + yp * 0.25f) * dest.height
    }
    fun x(c: Float) = dest.left + c * colW
    val p = Path()
    var minTip = Float.MAX_VALUE; var maxBase = 0f
    // Each tongue spans a few columns so a wide body gets a handful of broad flames, not a comb.
    val tw = ((last - first + 1) / 7).coerceIn(2, 6)
    p.moveTo(x(first.toFloat()), baseY(first) + height * 0.15f)
    var c = first
    var k = 0
    while (c <= last) {
        val cEnd = min(c + tw, last + 1)
        val cm = (c + cEnd) / 2f
        val n = 0.5f + 0.25f * sin(k * 1.9f + t * 6f + phase) + 0.2f * sin(k * 0.9f - t * 9.5f + phase * 2f) + 0.05f * sin(k * 3.1f + t * 15f)
        val lean = sin(t * 4f + k * 1.3f) * colW * tw * 0.3f
        val bY = baseY(cm.toInt())
        val tipY = bY - height * (0.35f + 0.65f * n)
        val tipX = x(cm) + lean
        val valleyY = baseY(min(cEnd, last)) - height * 0.18f * (0.5f + 0.5f * sin(k * 2.1f + t * 7f))
        val w = colW * tw
        p.cubicTo(x(c.toFloat()) + w * 0.1f, bY - height * 0.25f, tipX - w * 0.4f, tipY + height * 0.1f, tipX, tipY)
        p.cubicTo(tipX + w * 0.4f, tipY + height * 0.1f, x(cEnd.toFloat()) - w * 0.1f, valleyY - height * 0.05f, x(cEnd.toFloat()), valleyY)
        minTip = min(minTip, tipY); maxBase = max(maxBase, bY)
        c = cEnd; k++
    }
    p.lineTo(x(last + 1f), baseY(last) + height * 0.15f)
    for (c in last downTo first) p.lineTo(x(c + 0.5f), baseY(c) + height * 0.15f)
    p.close()
    drawPath(
        p,
        Brush.verticalGradient(
            0f to color.copy(alpha = 0f), 0.35f to color.copy(alpha = alpha * 0.9f), 1f to color.copy(alpha = alpha),
            startY = minTip, endY = maxBase + height * 0.15f
        )
    )
}

private fun DrawScope.drawBoltFx(rnd: Random, start: Offset, angle: Float, len: Float, color: Color, width: Float) {
    val p = Path()
    p.moveTo(start.x, start.y)
    val dx = cos(angle); val dy = sin(angle)
    val segs = 6
    for (i in 1..segs) {
        val along = len * i / segs
        val j = (rnd.nextFloat() - 0.5f) * len * 0.3f
        p.lineTo(start.x + dx * along - dy * j, start.y + dy * along + dx * j)
    }
    drawPath(p, color.copy(alpha = color.alpha * 0.35f), style = Stroke(width * 3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(p, color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ---------------------------------------------------------------- hair on the real hairline

private class HairGeom(val arc: List<Offset>, val center: Offset, val faceH: Float)

private fun hairGeom(sim: ScouterSim, f: FaceSignal): HairGeom? {
    val oval = f.faceOval ?: return null
    val n = oval.size / 2
    if (n < 12) return null
    fun pt(i: Int): Offset { val j = ((i % n) + n) % n; return sim.imageToScreen(oval[j * 2], oval[j * 2 + 1]) }
    var sx = 0f; var sy = 0f
    for (i in 0 until n) { val p = pt(i); sx += p.x; sy += p.y }
    val center = Offset(sx / n, sy / n)
    val top = pt(0); val chin = pt(n / 2)
    val faceH = hypot(chin.x - top.x, chin.y - top.y).coerceAtLeast(40f)
    // Upper arc: a fifth of the oval either side of the top point (indices -7..7 for 36 points).
    val span = (n * 0.2f).roundToInt()
    val arc = (-span..span).map { pt(it) }
    return HairGeom(arc, center, faceH)
}

private fun arcPoint(arc: List<Offset>, s: Float): Offset {
    val f = s.coerceIn(0f, 1f) * (arc.size - 1)
    val i = floor(f).toInt().coerceIn(0, arc.size - 2)
    val k = f - i
    val a = arc[i]; val b = arc[i + 1]
    return Offset(a.x + (b.x - a.x) * k, a.y + (b.y - a.y) * k)
}

private class Spike(val path: Path, val base: Offset, val tip: Offset, val dir: Offset, val len: Float)

private fun hairSpikes(sim: ScouterSim, f: FaceSignal, tier: Int): List<Spike> {
    val g = hairGeom(sim, f) ?: return emptyList()
    val t = sim.t
    val spikes = if (tier >= 4) 7 else 6
    val lift = when (tier) { 1 -> 1f; 2 -> 1.12f; 3 -> 1.3f; 4 -> 1.5f; else -> 1.65f }
    val upMix = when { tier >= 3 -> 0.6f; else -> 0.3f }
    // Length pattern across the hairline: short at the temples, tallest just off centre, like Goku's bangs.
    val pattern7 = floatArrayOf(0.55f, 0.85f, 1f, 0.8f, 1f, 0.85f, 0.55f)
    val pattern6 = floatArrayOf(0.6f, 0.95f, 0.8f, 0.8f, 0.95f, 0.6f)
    val pattern = if (spikes == 7) pattern7 else pattern6
    val up = Offset(0f, -1f)
    val out = ArrayList<Spike>(spikes)
    for (k in 0 until spikes) {
        val s = (k + 0.5f) / spikes
        val half = 0.5f / spikes * 0.98f
        val base = arcPoint(g.arc, s)
        val bl = arcPoint(g.arc, s - half)
        val brr = arcPoint(g.arc, s + half)
        val outward = (base - g.center).norm()
        val dir = Offset(outward.x * (1f - upMix) + up.x * upMix, outward.y * (1f - upMix) + up.y * upMix).norm()
        val len = g.faceH * 0.78f * pattern[k] * lift
        val perp = dir.perp()
        val sway = perp * (sin(t * 3.2f + k * 0.9f) * g.faceH * 0.03f * lift)
        val flare = perp * ((s - 0.5f) * len * 0.45f) // tips fan outward like Goku's
        val tip = base + dir * len + sway + flare
        val mid = base + dir * (len * 0.5f) + (sway + flare) * 0.45f
        val bulge = perp * (len * 0.09f)
        val p = Path()
        p.moveTo(bl.x, bl.y)
        p.quadraticTo(mid.x - bulge.x, mid.y - bulge.y, tip.x, tip.y)
        p.quadraticTo(mid.x + bulge.x, mid.y + bulge.y, brr.x, brr.y)
        // Root follows the hairline inward a little so the spike merges with the real hair.
        val inL = bl + (g.center - bl).norm() * (g.faceH * 0.07f)
        val inR = brr + (g.center - brr).norm() * (g.faceH * 0.07f)
        p.lineTo(inR.x, inR.y)
        p.lineTo(inL.x, inL.y)
        p.close()
        out.add(Spike(p, base, tip, dir, len))
    }
    return out
}

internal fun hairPaths(sim: ScouterSim, f: FaceSignal, tier: Int): List<Path> = hairSpikes(sim, f, tier).map { it.path }

/** Returns false if there is no face contour to build on. */
internal fun DrawScope.drawContourHair(sim: ScouterSim, f: FaceSignal, tier: Int, a: Float, u: Float): Boolean {
    if (!f.present || f.faceOval == null) return false
    val spikes = hairSpikes(sim, f, tier)
    if (spikes.isEmpty()) return false
    val st = hairStyle(tier)
    val g = hairGeom(sim, f) ?: return false

    // Root band along the hairline, fading inward, so the painted hair blends into the real hair.
    val band = Path()
    val arc = g.arc
    band.moveTo(arc.first().x, arc.first().y)
    for (p in arc) band.lineTo(p.x, p.y)
    for (p in arc.asReversed()) { val q = p + (g.center - p).norm() * (g.faceH * 0.07f); band.lineTo(q.x, q.y) }
    band.close()
    val topY = arc.minOf { it.y }
    val bandA = if (st.glow != null) 0.2f else 0.6f
    drawPath(band, Brush.verticalGradient(0f to st.root.copy(alpha = bandA * a), 1f to st.root.copy(alpha = 0f), startY = topY, endY = topY + g.faceH * 0.1f))

    for (sp in spikes) {
        drawPath(
            sp.path,
            Brush.linearGradient(
                0f to st.root.copy(alpha = 0.2f * a), 0.12f to st.root.copy(alpha = 0.7f * a), 0.4f to st.mid.copy(alpha = 0.96f * a), 1f to st.tip.copy(alpha = 0.92f * a),
                start = sp.base, end = sp.tip
            )
        )
        // A single highlight stroke on the lit side.
        val perp = sp.dir.perp()
        val h0 = sp.base + sp.dir * (sp.len * 0.18f) + perp * (sp.len * 0.05f)
        val h1 = sp.tip - sp.dir * (sp.len * 0.12f) + perp * (sp.len * 0.012f)
        drawLine(st.highlight.copy(alpha = 0.45f * a), h0, h1, strokeWidth = 1.4f * u, cap = StrokeCap.Round)
        // Soft shadow line on the other side gives the spike volume.
        val s0 = sp.base + sp.dir * (sp.len * 0.1f) - perp * (sp.len * 0.06f)
        val s1 = sp.tip - sp.dir * (sp.len * 0.2f) - perp * (sp.len * 0.015f)
        drawLine(Color.Black.copy(alpha = 0.25f * a), s0, s1, strokeWidth = 1.2f * u, cap = StrokeCap.Round)
    }
    return true
}

/** Super Saiyan eyes: iris tint inside the detected eye contour. Returns false without contours. */
internal fun DrawScope.drawContourEyes(sim: ScouterSim, f: FaceSignal, tier: Int, a: Float): Boolean {
    if (tier < 3 || !f.present) return false
    val eyes = listOfNotNull(f.leftEye, f.rightEye)
    if (eyes.isEmpty()) return false
    if (f.eyeOpen < 0.2f) return true
    val iris = if (tier >= 5) SsjBlue else EyeTealIris
    for (e in eyes) {
        val n = e.size / 2
        if (n < 4) continue
        val path = Path()
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in 0 until n) {
            val p = sim.imageToScreen(e[i * 2], e[i * 2 + 1])
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            minX = min(minX, p.x); maxX = max(maxX, p.x); minY = min(minY, p.y); maxY = max(maxY, p.y)
        }
        path.close()
        val c = Offset((minX + maxX) / 2f, (minY + maxY) / 2f)
        val eyeH = (maxY - minY).coerceAtLeast(2f)
        val r = eyeH * 0.62f
        clipPath(path) {
            drawCircle(iris.copy(alpha = 0.7f * a), r, c)
            drawCircle(Color.Black.copy(alpha = 0.55f * a), r * 0.42f, c)
            drawCircle(Color.White.copy(alpha = 0.5f * a), r * 0.22f, Offset(c.x - r * 0.35f, c.y - r * 0.35f))
        }
        // Faint glow leaking out of the eye.
        drawCircle(Brush.radialGradient(listOf(iris.copy(alpha = 0.35f * a), iris.copy(alpha = 0f)), c, r * 2.2f), r * 2.2f, c)
    }
    return true
}
