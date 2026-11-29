package com.dragonball.scouter.camera.power

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.RectF
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceContour
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.SegmentationMask
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.abs
import kotlin.math.hypot

/**
 * On-device face detection and selfie segmentation (ML Kit, bundled models). Frames are analyzed and dropped;
 * no image is stored or uploaded. Runs at most ~15 fps to leave the GPU free for rendering at 60 fps.
 *
 * Face contours give the real hairline and eye shapes for Mirror mode; the segmentation mask gives the
 * body silhouette so the aura wraps the person instead of a guessed ellipse.
 */
class FaceAnalyzer(private val mirrored: Boolean, private val wantBody: Boolean = true) : ImageAnalysis.Analyzer {
    private val _signal = MutableStateFlow(FaceSignal())
    val signal: StateFlow<FaceSignal> get() = _signal
    private val _body = MutableStateFlow<BodyMask?>(null)
    val body: StateFlow<BodyMask?> get() = _body

    private val detector = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setMinFaceSize(0.12f)
            .build()
    )
    private val segmenter = if (wantBody) Segmentation.getClient(
        SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.STREAM_MODE)
            .enableRawSizeMask()
            .build()
    ) else null

    private var lastFrameNs = 0L
    private var lastCx = 0.5f; private var lastCy = 0.5f; private var lastW = 0f
    private var lastEulerY = 0f; private var lastEulerZ = 0f
    private var motionSmooth = 0f
    private var missed = 0

    // Double-buffered mask bitmaps so the UI can draw one while the next is written.
    private val maskBitmaps = arrayOfNulls<Bitmap>(2)
    private var maskIndex = 0
    private var pixels = IntArray(0)
    private var smooth = FloatArray(0)
    private var haveSmooth = false

    @SuppressLint("UnsafeOptInUsageError")
    override fun analyze(image: ImageProxy) {
        val now = System.nanoTime()
        if (now - lastFrameNs < 66_000_000L) { image.close(); return } // ~15 fps
        val media = image.image
        if (media == null) { image.close(); return }
        val rotation = image.imageInfo.rotationDegrees
        val rotated = rotation == 90 || rotation == 270
        val iw = (if (rotated) image.height else image.width).toFloat()
        val ih = (if (rotated) image.width else image.height).toFloat()
        val dtSec = if (lastFrameNs == 0L) 0.066f else ((now - lastFrameNs) / 1e9f).coerceIn(0.03f, 0.3f)
        lastFrameNs = now
        val input = InputImage.fromMediaImage(media, rotation)
        val faceTask = detector.process(input)
            .addOnSuccessListener { faces -> onFaces(faces, iw, ih, dtSec, now) }
        val segTask: Task<SegmentationMask>? = segmenter?.process(input)?.addOnSuccessListener { m -> onMask(m, now) }
        val all: Task<*> = if (segTask != null) Tasks.whenAllComplete(faceTask, segTask) else faceTask
        all.addOnCompleteListener { image.close() }
    }

    private fun onFaces(faces: List<Face>, iw: Float, ih: Float, dtSec: Float, now: Long) {
        val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
        if (face == null) {
            missed++
            if (missed > 3) {
                motionSmooth *= 0.7f
                _signal.value = _signal.value.copy(present = false, motion = motionSmooth, imageAspect = iw / ih, timestamp = now)
            }
            return
        }
        missed = 0
        val bb = face.boundingBox
        var cx = bb.exactCenterX() / iw
        val cy = bb.exactCenterY() / ih
        val w = bb.width() / iw
        val h = bb.height() / ih
        if (mirrored) cx = 1f - cx
        val eyeOpen = listOfNotNull(face.leftEyeOpenProbability, face.rightEyeOpenProbability).let { if (it.isEmpty()) 1f else it.average().toFloat() }
        val smile = face.smilingProbability ?: 0f
        val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
        val mouthBottom = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position
        val jaw = if (nose != null && mouthBottom != null && bb.height() > 0) {
            // Relaxed mouth: nose-to-chin-lip distance is about 0.28 of face height. Wide open: about 0.42.
            (((mouthBottom.y - nose.y) / bb.height() - 0.28f) / 0.14f).coerceIn(0f, 1f)
        } else 0f
        val speed = hypot(cx - lastCx, cy - lastCy) / dtSec           // normalized units per second
        val headSpin = (abs(face.headEulerAngleY - lastEulerY) + abs(face.headEulerAngleZ - lastEulerZ)) / dtSec / 180f
        val sizeChange = abs(w - lastW) / dtSec
        val raw = (speed * 2.5f + headSpin * 1.5f + sizeChange * 3f).coerceIn(0f, 1f)
        motionSmooth = motionSmooth * 0.6f + raw * 0.4f
        lastCx = cx; lastCy = cy; lastW = w; lastEulerY = face.headEulerAngleY; lastEulerZ = face.headEulerAngleZ
        _signal.value = FaceSignal(
            present = true, cx = cx, cy = cy, w = w, h = h, eyeOpen = eyeOpen, smile = smile, jawOpen = jaw,
            eulerX = face.headEulerAngleX, eulerY = face.headEulerAngleY, eulerZ = face.headEulerAngleZ, motion = motionSmooth,
            imageAspect = iw / ih, timestamp = now, mirrored = mirrored,
            signature = signature(face),
            faceOval = contour(face, FaceContour.FACE, iw, ih),
            leftEye = contour(face, FaceContour.LEFT_EYE, iw, ih),
            rightEye = contour(face, FaceContour.RIGHT_EYE, iw, ih)
        )
    }

    /** Face proportions in pixel space, only from near-frontal frames so head turns do not skew them. */
    private fun signature(face: Face): FaceSignature? {
        if (abs(face.headEulerAngleY) > 18f || abs(face.headEulerAngleX) > 18f) return null
        val oval = face.getContour(FaceContour.FACE)?.points ?: return null
        if (oval.size < 36) return null
        val le = face.getContour(FaceContour.LEFT_EYE)?.points ?: return null
        val re = face.getContour(FaceContour.RIGHT_EYE)?.points ?: return null
        val mouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position ?: return null
        fun d(ax: Float, ay: Float, bx: Float, by: Float) = hypot(ax - bx, ay - by)
        val faceH = d(oval[0].x, oval[0].y, oval[18].x, oval[18].y)
        val faceW = d(oval[9].x, oval[9].y, oval[27].x, oval[27].y)
        if (faceW < 40f || faceH < 40f) return null
        val lx = le.map { it.x }.average().toFloat(); val ly = le.map { it.y }.average().toFloat()
        val rx = re.map { it.x }.average().toFloat(); val ry = re.map { it.y }.average().toFloat()
        val eyeSpan = d(lx, ly, rx, ry) / faceW
        val eyeMouth = d((lx + rx) / 2f, (ly + ry) / 2f, mouth.x, mouth.y) / faceH
        return FaceSignature(faceH / faceW, eyeSpan, eyeMouth)
    }

    private fun contour(face: Face, type: Int, iw: Float, ih: Float): FloatArray? {
        val pts = face.getContour(type)?.points ?: return null
        if (pts.isEmpty()) return null
        val out = FloatArray(pts.size * 2)
        for (i in pts.indices) {
            val x = pts[i].x / iw
            out[i * 2] = if (mirrored) 1f - x else x
            out[i * 2 + 1] = pts[i].y / ih
        }
        return out
    }

    private fun onMask(m: SegmentationMask, now: Long) {
        val mw = m.width; val mh = m.height
        if (mw <= 0 || mh <= 0) return
        val buf = m.buffer
        buf.rewind()
        val n = mw * mh
        if (pixels.size != n) { pixels = IntArray(n); smooth = FloatArray(n); haveSmooth = false }
        // Temporal smoothing kills the shimmer at the silhouette edge between frames.
        val keep = if (haveSmooth) 0.45f else 0f
        haveSmooth = true
        var minX = mw; var minY = mh; var maxX = -1; var maxY = -1
        for (i in 0 until n) {
            val c = buf.float
            val v = smooth[i] * keep + c * (1f - keep)
            smooth[i] = v
            // Harden the edge a little so the rim light sits on the body, not on a blurry halo.
            val a = ((v - 0.35f) / 0.3f).coerceIn(0f, 1f)
            pixels[i] = ((a * 255f).toInt() shl 24) or 0x00FFFFFF
            if (a > 0.5f) {
                val x = i % mw; val y = i / mw
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
            }
        }
        if (maxX < 0) { _body.value = null; return }
        val idx = maskIndex; maskIndex = 1 - maskIndex
        var bmp = maskBitmaps[idx]
        if (bmp == null || bmp.width != mw || bmp.height != mh) {
            bmp = Bitmap.createBitmap(mw, mh, Bitmap.Config.ARGB_8888)
            maskBitmaps[idx] = bmp
        }
        bmp.setPixels(pixels, 0, mw, 0, 0, mw, mh)

        // Outline samples on a coarse grid: cells where the body meets the background.
        val step = (mw / 48).coerceAtLeast(2)
        val edge = ArrayList<Float>(512)
        var y = step
        while (y < mh - step && edge.size < 480) {
            var x = step
            while (x < mw - step) {
                val i = y * mw + x
                val here = smooth[i] > 0.5f
                if (here != (smooth[i - step] > 0.5f) || here != (smooth[i + step] > 0.5f) ||
                    here != (smooth[i - step * mw] > 0.5f) || here != (smooth[i + step * mw] > 0.5f)) {
                    val nx = (x + 0.5f) / mw
                    edge.add(if (mirrored) 1f - nx else nx)
                    edge.add((y + 0.5f) / mh)
                }
                x += step
            }
            y += step
        }
        // Top profile: the first body row per column, used to grow flames from the real shoulder and head line.
        val cols = 48
        val top = FloatArray(cols) { 1f }
        for (c in 0 until cols) {
            val x = ((c + 0.5f) / cols * mw).toInt().coerceIn(0, mw - 1)
            var yy = 0
            while (yy < mh && smooth[yy * mw + x] <= 0.5f) yy++
            val col = if (mirrored) cols - 1 - c else c
            top[col] = if (yy >= mh) 1f else yy.toFloat() / mh
        }
        val bounds = RectF(minX.toFloat() / mw, minY.toFloat() / mh, (maxX + 1f) / mw, (maxY + 1f) / mh)
        if (mirrored) bounds.set(1f - bounds.right, bounds.top, 1f - bounds.left, bounds.bottom)
        _body.value = BodyMask(bmp, edge.toFloatArray(), top, bounds, mirrored, now)
    }

    fun close() {
        runCatching { detector.close() }
        runCatching { segmenter?.close() }
    }
}
