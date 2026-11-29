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
 * Microphone DSP on the phone: loudness (dBFS), spectral brightness (zero-crossing rate) and sustain.
 * Simple voice-activity gate: a frame counts as voice only when it is clearly above the quiet baseline.
 * Audio is analyzed frame by frame and discarded. Nothing is recorded or stored.
 */
class AudioAnalyzer(private val context: Context) {
    private val _frame = MutableStateFlow(AudioFrame())
    val frame: StateFlow<AudioFrame> get() = _frame
    private var thread: Thread? = null
    @Volatile private var running = false
    var quietDb = -45.0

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
            var sustainStart = 0L
            var smoothDb = -90.0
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
                smoothDb = if (db > smoothDb) db else smoothDb * 0.85 + db * 0.15
                val brightness = (crossings.toDouble() / n * 4.0).coerceIn(0.0, 1.0)
                val active = smoothDb > quietDb + 8
                val now = System.currentTimeMillis()
                if (active) { if (sustainStart == 0L) sustainStart = now } else sustainStart = 0L
                val sustain = if (sustainStart == 0L) 0.0 else (now - sustainStart) / 1000.0
                _frame.value = AudioFrame(smoothDb, brightness, sustain, active)
            }
            runCatching { record.stop() }
            record.release()
            _frame.value = AudioFrame()
        }.apply { isDaemon = true; name = "aura-audio"; start() }
    }

    fun stop() {
        running = false
        thread = null
    }
}
