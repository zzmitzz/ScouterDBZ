package com.dragonball.scouter.camera.power

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.log10
import kotlin.math.sqrt

fun hasMicPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/**
 * Microphone DSP on the phone. Audio is analyzed in 20 ms frames and discarded; nothing is recorded or stored.
 *
 * Scream detection is deliberately strict so talking, music or a cough does not charge the scouter:
 * - an adaptive noise floor follows the room (drops fast, rises over ~15 s, frozen while a scream is on),
 * - a frame is a scream only when it is [aboveFloorDb] louder than that floor,
 * - once on, it stays on until the level falls 5 dB below the threshold (hysteresis),
 * - [AudioFrame.strength] maps the next [rangeDb] above the threshold to 0..1.
 */
class AudioAnalyzer(
    private val context: Context,
    private val aboveFloorDb: Double = 16.0,
    private val rangeDb: Double = 18.0
) {
    private val _frame = MutableStateFlow(AudioFrame())
    val frame: StateFlow<AudioFrame> get() = _frame
    private var thread: Thread? = null
    @Volatile private var running = false

    @SuppressLint("MissingPermission")
    fun start() {
        if (running || !hasMicPermission(context)) return
        running = true
        thread = Thread {
            val rate = 16000
            val minBuf = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val record = runCatching {
                AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(minBuf, rate / 5))
            }.getOrNull()
            if (record == null || record.state != AudioRecord.STATE_INITIALIZED) { running = false; return@Thread }
            val buf = ShortArray(rate / 50) // 20 ms frames
            runCatching { record.startRecording() }.onFailure { running = false }
            var smoothDb = -90.0
            var floor = Double.NaN
            var on = false
            var onSince = 0L
            var lastOn = 0L
            var frames = 0
            while (running) {
                val n = record.read(buf, 0, buf.size)
                if (n <= 0) continue
                var sum = 0.0
                var crossings = 0
                var prev = buf[0].toInt()
                for (i in 0 until n) {
                    val v = buf[i].toInt()
                    sum += v.toDouble() * v
                    if ((v >= 0) != (prev >= 0)) crossings++
                    prev = v
                }
                val rms = sqrt(sum / n)
                val db = if (rms < 1) -90.0 else 20 * log10(rms / 32768.0)
                // Fast attack, ~120 ms release.
                smoothDb = if (db > smoothDb) db else smoothDb * 0.85 + db * 0.15
                frames++

                // The first ~200 ms after startRecording are often digital silence: skip them entirely.
                if (frames <= 10 || db <= -89.0) {
                    _frame.value = AudioFrame(smoothDb, 0.0, 0.0, false, if (floor.isNaN()) -60.0 else floor, 0.0)
                    continue
                }
                // Noise floor: seeded from the next 300 ms, then drops quickly and rises slowly.
                if (floor.isNaN()) floor = smoothDb
                if (frames < 26) floor = minOf(floor, smoothDb)
                else if (smoothDb < floor) floor = floor * 0.8 + smoothDb * 0.2
                else if (!on) floor += (smoothDb - floor) * 0.0013
                // A "scream" longer than 6 s is the room getting louder (fan, music, traffic), not a person:
                // let the floor catch up within a couple of seconds so it switches off.
                else if (System.currentTimeMillis() - onSince > 6000) floor += (smoothDb - floor) * 0.02
                floor = floor.coerceIn(-80.0, -28.0)

                val threshold = floor + aboveFloorDb
                val now = System.currentTimeMillis()
                val wasOn = on
                on = if (on) smoothDb > threshold - 5.0 else smoothDb > threshold
                if (on) {
                    if (!wasOn && now - lastOn > 200) onSince = now // short dips (< 200 ms) keep the same scream going
                    lastOn = now
                }
                val sustain = if (on) (now - onSince) / 1000.0 else 0.0
                val strength = if (on) ((smoothDb - threshold) / rangeDb).coerceIn(0.0, 1.0) else 0.0
                val brightness = (crossings.toDouble() / n * 4.0).coerceIn(0.0, 1.0)
                _frame.value = AudioFrame(smoothDb, brightness, sustain, on, floor, strength)
            }
            runCatching { record.stop() }
            record.release()
            _frame.value = AudioFrame()
        }.apply { isDaemon = true; name = "scouter-audio"; start() }
    }

    fun stop() {
        running = false
        thread = null
    }
}
