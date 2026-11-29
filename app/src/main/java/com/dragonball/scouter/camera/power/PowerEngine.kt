package com.dragonball.scouter.camera.power

import com.dragonball.scouter.camera.core.PowerConfig
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.random.Random

/** Latest face reading, normalized to the analyzed image (0..1), already mirrored for the front camera. */
data class FaceSignal(
    val present: Boolean = false,
    val cx: Float = 0.5f, val cy: Float = 0.45f,
    val w: Float = 0f, val h: Float = 0f,
    val eyeOpen: Float = 1f,       // 0 squinting .. 1 wide open
    val smile: Float = 0f,         // 0 .. 1
    val jawOpen: Float = 0f,       // 0 .. 1 (mouth opening relative to face height)
    val eulerY: Float = 0f, val eulerZ: Float = 0f,
    val motion: Float = 0f,        // 0 .. 1 landmark speed
    val imageAspect: Float = 3f / 4f, // analyzed width / height after rotation
    val timestamp: Long = 0L,
    /** Face oval contour, normalized (x, y) pairs, 36 points clockwise from the top of the forehead. Null if unavailable. */
    val faceOval: FloatArray? = null,
    /** Left and right eye contours, normalized (x, y) pairs, 16 points each. Null if unavailable. */
    val leftEye: FloatArray? = null,
    val rightEye: FloatArray? = null
)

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

data class AudioFrame(val db: Double = -90.0, val brightness: Double = 0.0, val sustainSeconds: Double = 0.0, val active: Boolean = false)

data class PowerReading(
    val power: Double, val base: Double, val ki: Double,
    val voice: Double, val face: Double, val motion: Double, val pose: Double
)

/**
 * Entertainment-grade power engine: P = B * 10^(D * S).
 * S is a charge value that rises fast (attack ~150 ms) and falls slowly (decay ~2 s), so screaming longer keeps pushing it up.
 */
class PowerEngine(private val cfg: PowerConfig) {
    var quietDb = -45.0
    var loudDb = -8.0
    private var charge = 0.0
    private var lastNs = 0L
    /** Accessibility fallback: holding the power number charges without screaming. */
    var manualBoost = 0.0

    fun calibrate(quiet: Double, loud: Double) {
        if (!quiet.isNaN() && !loud.isNaN() && loud > quiet + 6) { quietDb = quiet; loudDb = loud }
    }

    fun reset() { charge = 0.0; lastNs = 0L }

    fun step(nowNs: Long, audio: AudioFrame, face: FaceSignal, manualTarget: Boolean): PowerReading {
        val dt = if (lastNs == 0L) 0.016 else ((nowNs - lastNs) / 1e9).coerceIn(0.0, 0.1)
        lastNs = nowNs

        // Voice: loudness against the calibrated range, plus brightness and sustain bonuses.
        val loud = ((audio.db - quietDb) / (loudDb - quietDb)).coerceIn(0.0, 1.0)
        val sustain = (audio.sustainSeconds / 4.0).coerceIn(0.0, 1.0) * 0.25
        val voice = if (audio.active) (loud * 0.75 + audio.brightness * 0.1 + sustain).coerceIn(0.0, 1.0) else loud * 0.3

        // Face: squint, glare (no smile) and open jaw read as effort.
        val faceScore = if (face.present) {
            (0.45 * (1f - face.eyeOpen) + 0.25 * (1f - face.smile) + 0.30 * face.jawOpen).toDouble().coerceIn(0.0, 1.0)
        } else 0.0

        val motion = face.motion.toDouble().coerceIn(0.0, 1.0)
        // Pose stand-in without a pose model: head set forward/tilted into a stance.
        val pose = if (face.present) ((abs(face.eulerZ) + abs(face.eulerY)) / 40.0).coerceIn(0.0, 1.0) else 0.0

        var raw = cfg.wVoice * voice + cfg.wFace * faceScore + cfg.wMotion * motion + cfg.wPose * pose
        if (manualTarget) {
            manualBoost = (manualBoost + dt / 4.0).coerceIn(0.0, 1.0)
            raw = maxOf(raw, manualBoost)
        } else manualBoost = (manualBoost - dt / 1.5).coerceAtLeast(0.0)
        raw = raw.coerceIn(0.0, 1.0)

        // Charge integrator.
        charge = if (raw > charge) {
            charge + (raw - charge) * (1 - exp(-dt * 1000.0 / cfg.attackMs))
        } else {
            charge + (raw - charge) * (1 - exp(-dt * 1000.0 / cfg.decayMs))
        }

        val base = baseFor(face)
        val power = base * 10.0.pow(cfg.dynamicRange * charge)
        return PowerReading(power, base, charge, voice, faceScore, motion, pose)
    }

    /** Base value from silhouette size and stance. Clamped so build changes B by at most ~2x. */
    fun baseFor(face: FaceSignal): Double {
        if (!face.present) return 60.0
        // A face filling more of the frame reads as a bigger, closer silhouette.
        val size = (face.h / 0.35f).coerceIn(0.5f, 2.0f)
        val stance = 1.0 + (abs(face.eulerZ) / 90.0).coerceIn(0.0, 0.2)
        val b = 110.0 * (0.7 + 0.7 * ((size - 0.5f) / 1.5f)) * stance
        return b.coerceIn(cfg.baseMin, cfg.baseMax)
    }

    /** Others do not scream: base from stance and size, their motion and expression, plus a bounded random factor seeded by scan time. */
    fun estimateOther(face: FaceSignal, scanTime: Long, rangeHint: Double): Double {
        val rnd = Random(scanTime / 1000)
        val b = baseFor(face)
        val expr = if (face.present) 0.3 * (1 - face.eyeOpen) + 0.2 * face.jawOpen + 0.3 * face.motion else 0.2
        val s = (expr + rnd.nextDouble(0.0, 0.25)).coerceIn(0.0, 1.0) * rangeHint
        return b * 10.0.pow(cfg.dynamicRange * s)
    }
}
