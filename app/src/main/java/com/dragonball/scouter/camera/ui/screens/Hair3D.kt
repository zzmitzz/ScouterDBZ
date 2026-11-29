package com.dragonball.scouter.camera.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import com.dragonball.scouter.camera.power.FaceSignal
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Super Saiyan hair as a real 3D mesh, posed on the detected head.
 *
 * Model space: 1 unit = frontal face width, origin at the skull centre, X right, Y up, Z toward the viewer.
 * The mesh is a hair cap (part of an ellipsoid down to the hairline) plus ~40 curved, flattened spikes.
 * Every frame the mesh is rotated by the head pose (yaw, pitch, roll), projected with mild perspective,
 * lit per vertex (wrapped diffuse, Kajiya-Kay strand highlight, rim light, root occlusion) and drawn with
 * Canvas.drawVertices over a procedural strand texture.
 *
 * Occlusion: triangles behind the skull centre are drawn first into a layer, the projected skull and the face
 * oval are cut out of that layer, then the front triangles are drawn depth-sorted on top.
 *
 * Needs Android 10+ (hardware drawVertices); [supported] is false below that and callers fall back to 2D hair.
 */
internal class Hair3D {
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    // ------------------------------------------------------------ static topology

    private class Spike(
        val phi: Float, val rootY: Float, val len: Float, val baseR: Float,
        val dirOut: Float, val dirUp: Float, val dirBack: Float, val liftGain: Float, val seed: Float
    )

    private val spikes = ArrayList<Spike>()
    private val rings = 7
    private val sides = 8
    private val ringVerts = sides + 1 // seam vertex duplicated for texture wrap
    private val spikeVerts = rings * ringVerts + 1
    private val capPhi = 32
    private val capRows = 7
    private val capVerts = 1 + capRows * (capPhi + 1)

    private val vertexCount: Int
    private val tris: IntArray
    private val triCount: Int
    private val texs: FloatArray
    private val isCap: BooleanArray
    private val uParam: FloatArray

    // Per-frame buffers.
    private val pos: FloatArray      // model positions
    private val nrm: FloatArray      // model normals
    private val tan: FloatArray      // model strand tangents
    private val cam: FloatArray      // camera space positions
    private val screen: FloatArray   // projected x, y
    private val colors: IntArray
    private val glowColors: IntArray
    private val keys: LongArray
    private val backIdx: ShortArray
    private val frontIdx: ShortArray
    private var backCount = 0
    private var frontCount = 0

    // Head ellipsoids (model units).
    private val skullR = floatArrayOf(0.58f, 0.70f, 0.72f)
    private val capR = floatArrayOf(0.63f, 0.77f, 0.78f)
    /** Model position of the face-oval centroid relative to the skull centre. */
    private val faceCentre = floatArrayOf(0f, -0.30f, 0.60f)

    private val strandShader: BitmapShader
    private val texW = 64f
    private val texH = 256f
    private val hairPaint: Paint
    private val glowPaint = Paint().apply { isAntiAlias = true }
    private val erasePaint = Paint().apply { isAntiAlias = true; xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }

    init {
        defineSpikes()
        vertexCount = capVerts + spikes.size * spikeVerts
        require(vertexCount < Short.MAX_VALUE)
        val triList = ArrayList<Int>(vertexCount * 6)
        // Cap: pole fan then quad rows. Wound counter-clockwise seen from outside.
        for (j in 0 until capPhi) {
            triList += 0; triList += capIndex(0, j); triList += capIndex(0, j + 1)
        }
        for (i in 0 until capRows - 1) for (j in 0 until capPhi) {
            val a = capIndex(i, j); val b = capIndex(i + 1, j); val c = capIndex(i, j + 1); val d = capIndex(i + 1, j + 1)
            triList += a; triList += b; triList += c
            triList += c; triList += b; triList += d
        }
        // Spikes.
        for (s in spikes.indices) {
            val o = capVerts + s * spikeVerts
            for (i in 0 until rings - 1) for (j in 0 until sides) {
                val a = o + i * ringVerts + j; val b = a + 1
                val c = o + (i + 1) * ringVerts + j; val d = c + 1
                triList += a; triList += b; triList += c
                triList += b; triList += d; triList += c
            }
            val tip = o + rings * ringVerts
            val last = o + (rings - 1) * ringVerts
            for (j in 0 until sides) { triList += last + j; triList += last + j + 1; triList += tip }
        }
        tris = triList.toIntArray()
        triCount = tris.size / 3

        texs = FloatArray(vertexCount * 2)
        isCap = BooleanArray(vertexCount)
        uParam = FloatArray(vertexCount)
        // Cap texture: strands run from the crown down.
        texs[0] = 0f; texs[1] = 0f; isCap[0] = true
        for (i in 0 until capRows) for (j in 0..capPhi) {
            val k = capIndex(i, j)
            texs[k * 2] = j.toFloat() / capPhi * 8f * texW
            texs[k * 2 + 1] = (i + 1f) / capRows * texH * 0.6f
            isCap[k] = true
            uParam[k] = 0.15f
        }
        for (s in spikes.indices) {
            val o = capVerts + s * spikeVerts
            for (i in 0 until rings) for (j in 0..sides) {
                val k = o + i * ringVerts + j
                texs[k * 2] = j.toFloat() / sides * 2f * texW
                texs[k * 2 + 1] = i.toFloat() / rings * texH
                uParam[k] = i.toFloat() / rings
            }
            val tip = o + rings * ringVerts
            texs[tip * 2] = texW; texs[tip * 2 + 1] = texH - 1f; uParam[tip] = 1f
        }

        pos = FloatArray(vertexCount * 3)
        nrm = FloatArray(vertexCount * 3)
        tan = FloatArray(vertexCount * 3)
        cam = FloatArray(vertexCount * 3)
        screen = FloatArray(vertexCount * 2)
        // Sized for the float count: older Canvas.drawVertices range checks use it.
        colors = IntArray(vertexCount * 2)
        glowColors = IntArray(vertexCount * 2)
        keys = LongArray(triCount)
        backIdx = ShortArray(tris.size)
        frontIdx = ShortArray(tris.size)

        strandShader = BitmapShader(buildStrandTexture(), Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
        hairPaint = Paint().apply { isAntiAlias = true; shader = strandShader }
        buildCap()
    }

    private fun capIndex(row: Int, j: Int) = 1 + row * (capPhi + 1) + j

    /** Hairline height on the cap as a function of azimuth (0 = front): forehead, temples, above the ears, nape. */
    private fun hairlineY(phi: Float): Float {
        val f = cos(phi)
        return if (f >= 0f) 0.30f * f.pow(1.5f) else 0.48f * f
    }

    private fun defineSpikes() {
        val rnd = Random(9001)
        fun j(a: Float) = (rnd.nextFloat() - 0.5f) * 2f * a
        fun deg(d: Float) = d / 180f * PI.toFloat()
        // Crown: the tallest spikes, sweeping up and back.
        for (d in floatArrayOf(180f, 145f, 215f, 115f, 245f, 165f, 195f)) {
            spikes += Spike(deg(d + j(8f)), 0.55f + j(0.08f), 1.42f + j(0.12f), 0.19f + j(0.02f), 0.35f, 0.9f, 0.35f, 0.6f, rnd.nextFloat() * 10f)
        }
        // Upper ring: up and out.
        for (k in 0 until 10) {
            val d = k * 36f + 18f
            val front = cos(deg(d)) > 0.5f
            spikes += Spike(deg(d + j(7f)), 0.46f + j(0.05f), (if (front) 1.0f else 1.2f) + j(0.1f), 0.18f + j(0.02f), 0.6f, 0.75f, 0.1f, 0.5f, rnd.nextFloat() * 10f)
        }
        // Mid ring: mostly outward, the big Goku silhouette.
        for (k in 0 until 12) {
            val d = k * 30f
            spikes += Spike(deg(d + j(6f)), 0.16f + j(0.04f), 0.95f + j(0.1f), 0.17f + j(0.02f), 0.9f, 0.42f, 0.05f, 0.75f, rnd.nextFloat() * 10f)
        }
        // Front row on the hairline: up and slightly forward.
        for (d in floatArrayOf(-70f, -45f, -22f, 0f, 22f, 45f, 70f)) {
            spikes += Spike(deg(d + j(4f)), Float.NaN, 0.62f + j(0.08f) + (1f - abs(d) / 90f) * 0.12f, 0.15f + j(0.015f), 0.45f, 0.85f, -0.15f, 0.4f, rnd.nextFloat() * 10f)
        }
        // Low sides by the ears: out and down in base form, out and up as a Super Saiyan.
        for (d in floatArrayOf(-95f, -118f, -140f, 95f, 118f, 140f)) {
            spikes += Spike(deg(d + j(5f)), Float.NaN, 0.78f + j(0.08f), 0.16f + j(0.015f), 1f, -0.3f, 0.1f, 1.1f, rnd.nextFloat() * 10f)
        }
    }

    // ------------------------------------------------------------ geometry

    private fun buildCap() {
        // Pole.
        put(pos, 0, 0f, capR[1], 0f)
        put(nrm, 0, 0f, 1f, 0f)
        put(tan, 0, 0f, 0f, -1f)
        for (i in 0 until capRows) for (j in 0..capPhi) {
            val phi = j.toFloat() / capPhi * 2f * PI.toFloat()
            val v = (i + 1f) / capRows
            val y = capR[1] + (hairlineY(phi) - capR[1]) * v
            val k = sqrt(max(0f, 1f - (y / capR[1]) * (y / capR[1])))
            val x = capR[0] * k * sin(phi)
            val z = capR[2] * k * cos(phi)
            val idx = capIndex(i, j)
            put(pos, idx, x, y, z)
            var nx = x / (capR[0] * capR[0]); var ny = y / (capR[1] * capR[1]); var nz = z / (capR[2] * capR[2])
            val l = sqrt(nx * nx + ny * ny + nz * nz); nx /= l; ny /= l; nz /= l
            put(nrm, idx, nx, ny, nz)
            // Strand direction: down the meridian.
            var tx = -nx * ny; var ty = 1f - ny * ny; var tz = -nz * ny
            val tl = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-4f); tx /= tl; ty /= tl; tz /= tl
            put(tan, idx, -tx, -ty, -tz)
        }
    }

    private fun put(a: FloatArray, i: Int, x: Float, y: Float, z: Float) { a[i * 3] = x; a[i * 3 + 1] = y; a[i * 3 + 2] = z }

    /** Point on the cap ellipsoid at azimuth phi and height y, plus its outward normal. */
    private fun capPoint(phi: Float, y: Float, out: FloatArray) {
        val yy = y.coerceIn(-capR[1] * 0.95f, capR[1] * 0.98f)
        val k = sqrt(max(0f, 1f - (yy / capR[1]) * (yy / capR[1])))
        val x = capR[0] * k * sin(phi)
        val z = capR[2] * k * cos(phi)
        out[0] = x; out[1] = yy; out[2] = z
        var nx = x / (capR[0] * capR[0]); var ny = yy / (capR[1] * capR[1]); var nz = z / (capR[2] * capR[2])
        val l = sqrt(nx * nx + ny * ny + nz * nz); nx /= l; ny /= l; nz /= l
        out[3] = nx; out[4] = ny; out[5] = nz
    }

    private val tmp = FloatArray(6)

    /** Rebuild spike vertices: lift raises them toward vertical, wind makes them flutter while charging. */
    private fun buildSpikes(t: Float, lift: Float, wind: Float, lengthScale: Float) {
        for ((s, sp) in spikes.withIndex()) {
            val rootY = if (sp.rootY.isNaN()) hairlineY(sp.phi) + 0.06f else max(sp.rootY, hairlineY(sp.phi) + 0.08f)
            capPoint(sp.phi, rootY, tmp)
            val rx = tmp[0] * 0.94f; val ry = tmp[1] * 0.94f; val rz = tmp[2] * 0.94f
            val nx = tmp[3]; val ny = tmp[4]; val nz = tmp[5]
            // Horizontal outward direction at this azimuth.
            val hx = sin(sp.phi); val hz = cos(sp.phi)
            // Final direction: out + up (+ lift) + a bit back.
            var dx = hx * sp.dirOut
            var dy = sp.dirUp + lift * sp.liftGain
            var dz = hz * sp.dirOut - sp.dirBack
            val sway = 0.05f * sin(t * 1.7f + sp.seed) + wind * 0.09f * sin(t * 11f + sp.seed * 3f)
            dx += sway * hz; dz -= sway * hx
            dy += wind * 0.06f * sin(t * 7f + sp.seed)
            var dl = sqrt(dx * dx + dy * dy + dz * dz); dx /= dl; dy /= dl; dz /= dl
            // Start direction: close to the scalp normal.
            var ax = nx * 0.7f + dx * 0.3f; var ay = ny * 0.7f + dy * 0.3f; var az = nz * 0.7f + dz * 0.3f
            dl = sqrt(ax * ax + ay * ay + az * az); ax /= dl; ay /= dl; az /= dl
            val len = sp.len * lengthScale
            val p1x = rx + ax * len * 0.45f; val p1y = ry + ay * len * 0.45f; val p1z = rz + az * len * 0.45f
            val p2x = p1x + dx * len * 0.6f; val p2y = p1y + dy * len * 0.6f; val p2z = p1z + dz * len * 0.6f

            val o = capVerts + s * spikeVerts
            for (i in 0..rings) {
                val u = if (i == rings) 1f else i.toFloat() / rings
                val iu = 1f - u
                // Quadratic Bezier spine and its tangent.
                val bx = iu * iu * rx + 2f * iu * u * p1x + u * u * p2x
                val by = iu * iu * ry + 2f * iu * u * p1y + u * u * p2y
                val bz = iu * iu * rz + 2f * iu * u * p1z + u * u * p2z
                var tx = 2f * iu * (p1x - rx) + 2f * u * (p2x - p1x)
                var ty = 2f * iu * (p1y - ry) + 2f * u * (p2y - p1y)
                var tz = 2f * iu * (p1z - rz) + 2f * u * (p2z - p1z)
                var tl = sqrt(tx * tx + ty * ty + tz * tz).coerceAtLeast(1e-5f); tx /= tl; ty /= tl; tz /= tl
                if (i == rings) {
                    val k = o + rings * ringVerts
                    put(pos, k, bx, by, bz); put(nrm, k, tx, ty, tz); put(tan, k, tx, ty, tz)
                    continue
                }
                // Side vector S = T x radial (tangential to the head), W = T x S.
                var sx = ty * nz - tz * ny; var sy = tz * nx - tx * nz; var sz = tx * ny - ty * nx
                var sl = sqrt(sx * sx + sy * sy + sz * sz)
                if (sl < 1e-3f) { sx = ty * 0f - tz * 1f; sy = tz * 0f - tx * 0f; sz = tx * 1f - ty * 0f; sl = sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-4f) }
                sx /= sl; sy /= sl; sz /= sl
                val wx = ty * sz - tz * sy; val wy = tz * sx - tx * sz; val wz = tx * sy - ty * sx
                // Leaf profile: wide belly, sharp tip.
                val r = sp.baseR * iu.pow(1.15f) * (1f + 1.3f * u)
                val a = r; val b = r * 0.55f
                for (j in 0..sides) {
                    val th = j.toFloat() / sides * 2f * PI.toFloat()
                    val c = cos(th); val sn = sin(th)
                    val k = o + i * ringVerts + j
                    put(pos, k, bx + sx * a * c + wx * b * sn, by + sy * a * c + wy * b * sn, bz + sz * a * c + wz * b * sn)
                    var mx = sx * c * b + wx * sn * a - tx * 0.3f * a
                    var my = sy * c * b + wy * sn * a - ty * 0.3f * a
                    var mz = sz * c * b + wz * sn * a - tz * 0.3f * a
                    val ml = sqrt(mx * mx + my * my + mz * mz).coerceAtLeast(1e-6f); mx /= ml; my /= ml; mz /= ml
                    put(nrm, k, mx, my, mz)
                    put(tan, k, tx, ty, tz)
                }
            }
        }
    }

    // ------------------------------------------------------------ pose tracking

    private var hx = 0f; private var hy = 0f; private var hs = 0f
    private var yaw = 0f; private var pitch = 0f; private var roll = 0f
    private var visible = 0f
    private var lastSeenNs = 0L
    private var lastFaceTs = -1L
    private var have = false
    private var curLift = 0f
    private var palette = floatArrayOf(0f, 0f, 0f) // weights for black, gold, blue

    /**
     * Update the head pose from the latest face. `map` turns normalized image coordinates into screen pixels.
     * Call once per rendered frame; it smooths the 15 fps face data to the display rate.
     */
    fun update(face: FaceSignal, map: (Float, Float) -> Offset, nowNs: Long, dt: Float, tier: Int) {
        val oval = face.faceOval
        if (face.present && oval != null && oval.size >= 72 && face.timestamp != lastFaceTs) {
            lastFaceTs = face.timestamp
            lastSeenNs = nowNs
            val n = oval.size / 2
            var cx = 0f; var cy = 0f
            for (i in 0 until n) { val p = map(oval[i * 2], oval[i * 2 + 1]); cx += p.x; cy += p.y }
            cx /= n; cy /= n
            val top = map(oval[0], oval[1]); val chin = map(oval[36], oval[37])
            val sideA = map(oval[18], oval[19]); val sideB = map(oval[54], oval[55])
            val faceH = hypot(top.x - chin.x, top.y - chin.y)
            val faceW = hypot(sideA.x - sideB.x, sideA.y - sideB.y)
            // Roll straight from the contour (screen space), so it matches the drawing exactly.
            var ux = top.x - chin.x; var uy = top.y - chin.y
            val ul = hypot(ux, uy).coerceAtLeast(1f); ux /= ul; uy /= ul
            val rollNow = -atan2(ux, -uy)
            // Yaw: magnitude from ML Kit, sign from where the eyes sit inside the oval.
            val rightX = -uy; val rightY = ux
            var yawNow = 0f
            val le = face.leftEye; val re = face.rightEye
            if (le != null && re != null && le.size >= 2 && re.size >= 2) {
                var ex = 0f; var ey = 0f; var m = 0
                for (e in arrayOf(le, re)) for (i in 0 until e.size / 2) { val p = map(e[i * 2], e[i * 2 + 1]); ex += p.x; ey += p.y; m++ }
                ex /= m; ey /= m
                val shift = ((ex - cx) * rightX + (ey - cy) * rightY) / faceW.coerceAtLeast(1f)
                yawNow = abs(face.eulerY) / 180f * PI.toFloat() * (shift / 0.04f).coerceIn(-1f, 1f)
            }
            val pitchNow = face.eulerX / 180f * PI.toFloat()
            val cy2 = cos(yawNow).coerceAtLeast(0.6f); val cp = cos(pitchNow).coerceAtLeast(0.6f)
            val scaleNow = (faceW / cy2 + faceH / (1.3f * cp)) / 2f
            // Skull centre = face centroid minus the rotated face-centre offset.
            val off = rotate(faceCentre[0], faceCentre[1], faceCentre[2], yawNow, pitchNow, rollNow)
            val sx = cx - scaleNow * off[0]
            val sy = cy + scaleNow * off[1]
            targetX = sx; targetY = sy; targetS = scaleNow; targetYaw = yawNow; targetPitch = pitchNow; targetRoll = rollNow
            if (!have || visible <= 0.01f) {
                // First sight (or back after losing the face): snap instead of sliding in.
                hx = sx; hy = sy; hs = scaleNow; yaw = yawNow; pitch = pitchNow; roll = rollNow; have = true
            }
        }
        if (have) {
            val k = 1f - exp(-dt * 16f)
            hx += (targetX - hx) * k; hy += (targetY - hy) * k; hs += (targetS - hs) * k
            yaw += (targetYaw - yaw) * k; pitch += (targetPitch - pitch) * k; roll += (targetRoll - roll) * k
        }
        val seen = have && (nowNs - lastSeenNs) < 500_000_000L
        visible = (visible + (if (seen) dt * 5f else -dt * 3f)).coerceIn(0f, 1f)

        val liftTarget = when (tier) { 0 -> 0f; 1 -> 0.08f; 2 -> 0.12f; 3 -> 0.4f; 4 -> 0.6f; else -> 0.5f }
        curLift += (liftTarget - curLift) * (1f - exp(-dt * 4f))
        val want = when { tier >= 5 -> 2; tier >= 3 -> 1; else -> 0 }
        for (i in 0..2) palette[i] += ((if (i == want) 1f else 0f) - palette[i]) * (1f - exp(-dt * 6f))
    }

    private var targetX = 0f; private var targetY = 0f; private var targetS = 0f
    private var targetYaw = 0f; private var targetPitch = 0f; private var targetRoll = 0f

    val isVisible: Boolean get() = visible > 0.01f

    private val rot = FloatArray(3)

    /** R = Rz(roll) * Ry(yaw) * Rx(pitch) applied to (x, y, z). */
    private fun rotate(x: Float, y: Float, z: Float, yw: Float, pt: Float, rl: Float): FloatArray {
        val cpt = cos(pt); val spt = sin(pt)
        val y1 = y * cpt + z * spt; val z1 = -y * spt + z * cpt
        val cyw = cos(yw); val syw = sin(yw)
        val x2 = x * cyw + z1 * syw; val z2 = -x * syw + z1 * cyw
        val crl = cos(rl); val srl = sin(rl)
        rot[0] = x2 * crl - y1 * srl; rot[1] = x2 * srl + y1 * crl; rot[2] = z2
        return rot
    }

    // ------------------------------------------------------------ shading and drawing

    private val pals = arrayOf(
        // root, mid, tip, spec, rim
        intArrayOf(0x07080C, 0x13151B, 0x22252F, 0x9AAAD8, 0x2E3B5E),
        intArrayOf(0xD08A12, 0xFFD23C, 0xFFF6C4, 0xFFFFFF, 0xFFF0A0),
        intArrayOf(0x2A6CC8, 0x5CCBFF, 0xE0F8FF, 0xFFFFFF, 0xB0EEFF)
    )

    /** Base colour along a strand (root -> mid -> tip), 33 samples x RGB per palette. */
    private val lut: Array<FloatArray> = Array(pals.size) { pi ->
        val pal = pals[pi]
        FloatArray(33 * 3) { k ->
            val i = k / 3; val chn = k % 3
            val shift = 16 - chn * 8
            val t = i / 32f
            val (p, q, f) = if (t < 0.5f) Triple(pal[0], pal[1], t * 2f) else Triple(pal[1], pal[2], (t - 0.5f) * 2f)
            val a = ((p shr shift) and 0xFF) / 255f; val b = ((q shr shift) and 0xFF) / 255f
            a + (b - a) * f
        }
    }
    private val specRgb = Array(pals.size) { pi -> FloatArray(3) { c -> ((pals[pi][3] shr (16 - c * 8)) and 0xFF) / 255f } }
    private val rimRgb = Array(pals.size) { pi -> FloatArray(3) { c -> ((pals[pi][4] shr (16 - c * 8)) and 0xFF) / 255f } }
    private val weights = FloatArray(3)

    /**
     * Pose, light and sort the mesh for this frame. `charge` (0..1) makes the hair flutter and glow.
     * Returns false when there is no head to draw on.
     */
    fun prepare(t: Float, charge: Float): Boolean {
        if (!supported || !have || visible <= 0.01f) return false
        val lengthScale = 1f + 0.08f * curLift
        buildSpikes(t, curLift, charge, lengthScale)

        val cpt = cos(pitch); val spt = sin(pitch)
        val cyw = cos(yaw); val syw = sin(yaw)
        val crl = cos(roll); val srl = sin(roll)
        fun rx(x: Float, y: Float, z: Float, out: FloatArray, o: Int) {
            val y1 = y * cpt + z * spt; val z1 = -y * spt + z * cpt
            val x2 = x * cyw + z1 * syw; val z2 = -x * syw + z1 * cyw
            out[o] = x2 * crl - y1 * srl; out[o + 1] = x2 * srl + y1 * crl; out[o + 2] = z2
        }
        val f = 6f
        // Light from the upper left, in front.
        val lx = -0.35f; val ly = 0.8f; val lz = 0.5f
        val ll = sqrt(lx * lx + ly * ly + lz * lz)
        val Lx = lx / ll; val Ly = ly / ll; val Lz = lz / ll
        var Hx = Lx; var Hy = Ly; var Hz = Lz + 1f
        val hl = sqrt(Hx * Hx + Hy * Hy + Hz * Hz); Hx /= hl; Hy /= hl; Hz /= hl
        val n3 = FloatArray(3); val t3 = FloatArray(3)
        weights[0] = palette[0]; weights[1] = palette[1]; weights[2] = palette[2]
        val w1 = palette[1]; val w2 = palette[2]
        val glowA = (w1 + w2).coerceIn(0f, 1f)
        val alpha = (visible * 255f).toInt().coerceIn(0, 255)

        for (v in 0 until vertexCount) {
            rx(pos[v * 3], pos[v * 3 + 1], pos[v * 3 + 2], cam, v * 3)
            val z = cam[v * 3 + 2]
            val persp = f / (f - z)
            screen[v * 2] = hx + hs * cam[v * 3] * persp
            screen[v * 2 + 1] = hy - hs * cam[v * 3 + 1] * persp
            rx(nrm[v * 3], nrm[v * 3 + 1], nrm[v * 3 + 2], n3, 0)
            rx(tan[v * 3], tan[v * 3 + 1], tan[v * 3 + 2], t3, 0)
            val nl = n3[0] * Lx + n3[1] * Ly + n3[2] * Lz
            val diff = ((nl + 0.35f) / 1.35f).coerceIn(0f, 1f)
            val th = t3[0] * Hx + t3[1] * Hy + t3[2] * Hz
            val sinTH = sqrt((1f - th * th).coerceAtLeast(0f))
            val spec = sinTH.pow(48f) * (if (nl > -0.2f) 1f else 0.2f)
            val ndv = n3[2].coerceIn(0f, 1f)
            val rim = (1f - ndv).pow(3f)
            val u = uParam[v]
            val ao = if (isCap[v]) 0.62f else 0.42f + 0.58f * smooth(0f, 0.45f, u)
            var r = 0f; var g = 0f; var b = 0f
            val li = ((if (isCap[v]) 0.25f else u) * 32f).toInt().coerceIn(0, 32) * 3
            val light = (0.3f + 0.85f * diff) * ao
            for (pi in 0..2) {
                val w = weights[pi]
                if (w < 0.003f) continue
                val base = lut[pi]; val sp = specRgb[pi]; val rm = rimRgb[pi]
                // Super Saiyan hair glows from within: brighter floor plus a little emission (also offsets the strand texture).
                val lit = if (pi == 0) light else ((0.62f + 0.7f * diff) * (0.35f + 0.65f * ao) + 0.12f + 0.15f * charge) * 1.15f
                val specS = (if (pi == 0) 0.32f else 0.45f) * spec
                val rimS = (if (pi == 0) 0.25f else 0.5f) * (1f + charge * 0.6f) * rim
                r += w * (base[li] * lit + sp[0] * specS + rm[0] * rimS)
                g += w * (base[li + 1] * lit + sp[1] * specS + rm[1] * rimS)
                b += w * (base[li + 2] * lit + sp[2] * specS + rm[2] * rimS)
            }
            colors[v] = (alpha shl 24) or (to8(r) shl 16) or (to8(g) shl 8) or to8(b)
            val gc = if (w2 > w1) pals[2][4] else pals[1][4]
            glowColors[v] = ((alpha * glowA * (0.55f + 0.45f * charge)).toInt().coerceIn(0, 255) shl 24) or gc
        }

        // Back-face cull, then split behind / in front of the skull centre and depth-sort each set.
        var n = 0
        for (tIdx in 0 until triCount) {
            val a = tris[tIdx * 3]; val b = tris[tIdx * 3 + 1]; val c = tris[tIdx * 3 + 2]
            val area = (screen[b * 2] - screen[a * 2]) * (screen[c * 2 + 1] - screen[a * 2 + 1]) -
                (screen[b * 2 + 1] - screen[a * 2 + 1]) * (screen[c * 2] - screen[a * 2])
            if (area >= 0f) continue
            val zc = (cam[a * 3 + 2] + cam[b * 3 + 2] + cam[c * 3 + 2]) / 3f
            val q = ((zc + 8f) * 3000f).toLong().coerceIn(0L, 0x7FFFFFFFL)
            keys[n++] = (q shl 20) or tIdx.toLong()
        }
        java.util.Arrays.sort(keys, 0, n)
        backCount = 0; frontCount = 0
        for (k in 0 until n) {
            val tIdx = (keys[k] and 0xFFFFF).toInt()
            val a = tris[tIdx * 3]; val b = tris[tIdx * 3 + 1]; val c = tris[tIdx * 3 + 2]
            val zc = (cam[a * 3 + 2] + cam[b * 3 + 2] + cam[c * 3 + 2]) / 3f
            if (zc < -0.05f) {
                backIdx[backCount++] = a.toShort(); backIdx[backCount++] = b.toShort(); backIdx[backCount++] = c.toShort()
            } else {
                frontIdx[frontCount++] = a.toShort(); frontIdx[frontCount++] = b.toShort(); frontIdx[frontCount++] = c.toShort()
            }
        }
        return true
    }

    private fun smooth(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun to8(v: Float) = (v * 255f).toInt().coerceIn(0, 255)

    /** Draw the hair. Call after [prepare] returned true. `faceOval` (screen points) is cut out of the back layer. */
    fun draw(scope: DrawScope, faceOvalScreen: List<Offset>?) {
        val canvas = scope.drawContext.canvas.nativeCanvas
        if (backCount > 0) {
            val save = canvas.saveLayer(0f, 0f, scope.size.width, scope.size.height, null)
            drawTris(canvas, backIdx, backCount, colors, hairPaint)
            // Skull silhouette: exact projection of the skull ellipsoid.
            eraseSkull(canvas)
            if (faceOvalScreen != null && faceOvalScreen.size > 3) {
                val p = android.graphics.Path()
                p.moveTo(faceOvalScreen[0].x, faceOvalScreen[0].y)
                for (i in 1 until faceOvalScreen.size) p.lineTo(faceOvalScreen[i].x, faceOvalScreen[i].y)
                p.close()
                canvas.drawPath(p, erasePaint)
            }
            canvas.restoreToCount(save)
        }
        if (frontCount > 0) drawTris(canvas, frontIdx, frontCount, colors, hairPaint)
    }

    /** Flat glow copy of the hair for the blurred light layer (Super Saiyan forms only). */
    fun drawGlow(scope: DrawScope) {
        if (palette[1] + palette[2] < 0.05f) return
        val canvas = scope.drawContext.canvas.nativeCanvas
        if (backCount > 0) drawTris(canvas, backIdx, backCount, glowColors, glowPaint)
        if (frontCount > 0) drawTris(canvas, frontIdx, frontCount, glowColors, glowPaint)
    }

    private fun drawTris(canvas: NativeCanvas, idx: ShortArray, count: Int, cols: IntArray, paint: Paint) {
        canvas.drawVertices(
            NativeCanvas.VertexMode.TRIANGLES, vertexCount * 2, screen, 0,
            if (paint === hairPaint) texs else null, 0, cols, 0, idx, 0, count, paint
        )
    }

    private fun eraseSkull(canvas: NativeCanvas) {
        // M = R diag(r^2) R^T; the orthographic outline is the ellipse given by M's top-left 2x2 block.
        val r2 = floatArrayOf(skullR[0] * skullR[0], skullR[1] * skullR[1], skullR[2] * skullR[2])
        val cols = Array(3) { FloatArray(3) }
        val basis = arrayOf(floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, 1f, 0f), floatArrayOf(0f, 0f, 1f))
        for (i in 0..2) { val v = rotate(basis[i][0], basis[i][1], basis[i][2], yaw, pitch, roll); cols[i][0] = v[0]; cols[i][1] = v[1]; cols[i][2] = v[2] }
        var a = 0f; var bxy = 0f; var c = 0f
        for (i in 0..2) { a += cols[i][0] * cols[i][0] * r2[i]; bxy += cols[i][0] * cols[i][1] * r2[i]; c += cols[i][1] * cols[i][1] * r2[i] }
        val b = -bxy // screen y points down
        val mid = (a + c) / 2f
        val dd = sqrt(((a - c) / 2f) * ((a - c) / 2f) + b * b)
        val l1 = mid + dd; val l2 = (mid - dd).coerceAtLeast(1e-4f)
        val ang = 0.5f * atan2(2f * b, a - c)
        val ax = sqrt(l1) * hs * 0.97f; val ay = sqrt(l2) * hs * 0.97f
        canvas.save()
        canvas.translate(hx, hy)
        canvas.rotate(ang * 180f / PI.toFloat())
        canvas.drawOval(RectF(-ax, -ay, ax, ay), erasePaint)
        canvas.restore()
    }

    /** Fine grey strands: bright fibres with darker gaps, repeated across the spikes. */
    private fun buildStrandTexture(): Bitmap {
        val w = texW.toInt(); val h = texH.toInt()
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val rnd = Random(77)
        val col = FloatArray(w)
        var x = 0
        while (x < w) {
            val width = 1 + rnd.nextInt(3)
            val v = 0.72f + rnd.nextFloat() * 0.28f
            for (k in 0 until width) if (x + k < w) col[x + k] = v
            x += width
            if (x < w && rnd.nextFloat() < 0.45f) { col[x] = 0.45f + rnd.nextFloat() * 0.2f; x++ }
        }
        // Wrap-safe: blend the last column into the first.
        col[w - 1] = (col[w - 1] + col[0]) / 2f
        val px = IntArray(w * h)
        for (yy in 0 until h) {
            val along = yy.toFloat() / h
            for (xx in 0 until w) {
                // Slight waviness along the strand.
                val sx = ((xx + (sin(along * 9f + xx * 0.3f) * 1.2f).toInt()) % w + w) % w
                val v = (col[sx] * (0.92f + 0.08f * sin(along * 40f + xx))).coerceIn(0f, 1f)
                val g = (v * 255f).toInt()
                px[yy * w + xx] = (0xFF shl 24) or (g shl 16) or (g shl 8) or g
            }
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h)
        return bmp
    }
}
