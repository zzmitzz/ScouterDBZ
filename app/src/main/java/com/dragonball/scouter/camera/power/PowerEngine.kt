package com.dragonball.scouter.camera.power

import com.dragonball.scouter.camera.core.PowerConfig
import kotlin.math.exp
import kotlin.math.pow

/** Latest face reading, normalized to the analyzed image (0..1), already mirrored for the front camera. */
data class FaceSignal(
    val present: Boolean = false,
    val cx: Float = 0.5f, val cy: Float = 0.45f,
    val w: Float = 0f, val h: Float = 0f,
    val eyeOpen: Float = 1f,       // 0 squinting .. 1 wide open
    val smile: Float = 0f,         // 0 .. 1
    val jawOpen: Float = 0f,       // 0 .. 1 (mouth opening relative to face height)
    /** Raw ML Kit head angles in degrees: X pitch (up +), Y yaw, Z roll, in the analyzed (unmirrored) image. */
    val eulerX: Float = 0f, val eulerY: Float = 0f, val eulerZ: Float = 0f,
    val motion: Float = 0f,        // 0 .. 1 landmark speed
    val imageAspect: Float = 3f / 4f, // analyzed width / height after rotation
    val timestamp: Long = 0L,
    /** True for the front camera: x is already flipped, but the euler angles are not. */
    val mirrored: Boolean = false,
    /** Face oval contour, normalized (x, y) pairs, 36 points clockwise from the top of the forehead. Null if unavailable. */
    val faceOval: FloatArray? = null,
    /** Left and right eye contours, normalized (x, y) pairs, 16 points each. Null if unavailable. */
    val leftEye: FloatArray? = null,
    val rightEye: FloatArray? = null,
    /** Face proportions that stay the same for a person: see [FaceSignature]. Null when the head is turned too far. */
    val signature: FaceSignature? = null
)

/**
 * Proportions of a face that do not change with distance or expression much, used to give each person
 * a stable base power: the same face reads about the same number every time.
 */
data class FaceSignature(val aspect: Float, val eyeSpan: Float, val eyeMouth: Float) {
    /** Combined z-score against typical adult proportions, clamped to +-2.5. */
    fun z(): Double {
        val z1 = (aspect - 1.32) / 0.07
        val z2 = (eyeSpan - 0.40) / 0.025
        val z3 = (eyeMouth - 0.42) / 0.03
        return ((0.5 * z1 + 0.6 * z2 - 0.45 * z3) / 0.9).coerceIn(-2.5, 2.5)
    }
}

/** Running mean of signatures; only frontal frames are fed in. */
class SignatureAverager {
    private var n = 0
    private var a = 0.0; private var e = 0.0; private var m = 0.0
    val count: Int get() = n
    fun reset() { n = 0; a = 0.0; e = 0.0; m = 0.0 }
    fun add(s: FaceSignature) {
        n++
        a += (s.aspect - a) / n; e += (s.eyeSpan - e) / n; m += (s.eyeMouth - m) / n
    }
    fun mean(): FaceSignature? = if (n == 0) null else FaceSignature(a.toFloat(), e.toFloat(), m.toFloat())
}

/**
 * Person silhouette from on-device selfie segmentation. `mask` is an ARGB bitmap (white, alpha = confidence)
 * in upright image orientation; `edge` holds normalized (x, y) pairs sampled along the silhouette outline.
 * `top` is the topmost normalized y per column (1 when the column is empty).
 */
class BodyMask(
    val mask: android.graphics.Bitmap,
    val edge: FloatArray,
    val top: FloatArray,
    val bounds: android.graphics.RectF,
    /** True when the preview is mirrored (front camera); `mask` pixels are in sensor orientation, everything else is already flipped. */
    val mirrored: Boolean,
    val timestamp: Long
)

/**
 * One microphone frame. `active` is true only during a scream (well above the room's noise floor),
 * `strength` is 0..1 above the scream threshold, `sustainSeconds` is how long the current scream has lasted.
 */
data class AudioFrame(
    val db: Double = -90.0, val brightness: Double = 0.0, val sustainSeconds: Double = 0.0, val active: Boolean = false,
    val floorDb: Double = -60.0, val strength: Double = 0.0
)

data class PowerReading(
    val power: Double,
    val base: Double,
    /** 0..1 charge from screaming. */
    val ki: Double,
    /** 0..1 strength of the scream right now (0 when not screaming). */
    val voice: Double,
    /** 0..1 visible effort: open jaw, narrowed eyes, movement. */
    val face: Double,
    /** True while the scream has passed the gate and is charging. */
    val charging: Boolean
)

/**
 * Power level: P = base * 10^(dynamicRange * ki).
 *
 * - base: from the face's proportions ([FaceSignature]), so the same person reads the same number.
 *   Without a usable face it falls back to the typical value (10^baseLog10).
 * - ki: rises only while a scream has lasted longer than the gate, at a rate set by its strength.
 *   A louder scream also reaches a higher ceiling, so the top forms need a real effort.
 *   It holds for a moment after the scream ends, then fades slowly. No random noise anywhere.
 * - Visible effort (open jaw, narrowed eyes, movement) adds a small, smoothed bonus on top.
 */
class PowerEngine(private val cfg: PowerConfig) {
    private var ki = 0.0
    private var effort = 0.0
    private var lastNs = 0L
    private var lastDriveNs = 0L
    private var manual = 0.0
    var base = 10.0.pow(cfg.baseLog10); private set
    private val signatures = SignatureAverager()
    /** Highest power the engine may report (forms above the unlocked one are not reachable). */
    var powerCap = Double.MAX_VALUE

    /** New target: forget the previous person's base and charge. */
    fun resetTarget() {
        ki = 0.0
        effort = 0.0
        manual = 0.0
        signatures.reset()
        base = 10.0.pow(cfg.baseLog10)
    }

    fun baseFor(sig: FaceSignature?): Double {
        if (sig == null) return 10.0.pow(cfg.baseLog10)
        return 10.0.pow(cfg.baseLog10 + cfg.baseSpread * sig.z()).coerceIn(cfg.baseMin, cfg.baseMax)
    }

    fun step(nowNs: Long, audio: AudioFrame, face: FaceSignal, manualHold: Boolean): PowerReading {
        val dt = if (lastNs == 0L) 0.016 else ((nowNs - lastNs) / 1e9).coerceIn(0.0, 0.1)
        lastNs = nowNs

        // Base from the averaged face signature. Converges in about a second, then barely moves.
        face.signature?.let { if (face.present) signatures.add(it) }
        val target = baseFor(signatures.mean())
        base += (target - base) * (1 - exp(-dt * 3.0))

        // Scream drive: must pass the gate first.
        val gated = audio.active && audio.sustainSeconds * 1000.0 >= cfg.screamGateMs
        var drive = if (gated) 0.35 + 0.65 * audio.strength else 0.0
        // Ceiling grows faster than linearly: a weak scream tops out around Power Up, the top forms need a full-lung effort.
        var ceiling = if (gated) 0.15 + 0.85 * audio.strength.pow(1.3) else 0.0
        // Holding the power number charges steadily (no mic, emulator, accessibility).
        manual = if (manualHold) (manual + dt).coerceAtMost(10.0) else 0.0
        if (manualHold && manual > 0.2) { drive = maxOf(drive, 0.8); ceiling = 1.0 }
        if (face.present && drive > 0) drive *= 1.0 + 0.25 * face.jawOpen

        if (drive > 0) {
            lastDriveNs = nowNs
            if (ki < ceiling) ki = minOf(ceiling, ki + cfg.chargePerSecond * drive * dt)
        } else if ((nowNs - lastDriveNs) / 1e6 > cfg.decayDelayMs) {
            ki = (ki - cfg.decayPerSecond * dt).coerceAtLeast(0.0)
        }
        ki = ki.coerceIn(0.0, 1.0)

        // Visible effort, smoothed over ~0.8 s.
        val effortNow = if (face.present) {
            (0.55 * face.jawOpen + 0.25 * (1f - face.eyeOpen) + 0.2 * face.motion).toDouble().coerceIn(0.0, 1.0)
        } else 0.0
        effort += (effortNow - effort) * (1 - exp(-dt / 0.8))

        val k = ki + 0.06 * effort
        val power = (base * 10.0.pow(cfg.dynamicRange * k)).coerceAtMost(powerCap)
        return PowerReading(power, base, ki, if (gated) audio.strength else 0.0, effort, drive > 0)
    }

    /** True once enough frontal frames have been seen to trust the base. */
    fun baseSettled(): Boolean = signatures.count >= 8
}
