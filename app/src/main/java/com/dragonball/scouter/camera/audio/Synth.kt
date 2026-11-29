package com.dragonball.scouter.camera.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** Tiny original sound synth: beeps, lock-on ticks, glitch bursts, roars. No sampled audio, nothing from the franchise. */
object Synth {
    private const val RATE = 22050
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile var enabled = true

    private fun play(samples: ShortArray) {
        if (!enabled) return
        scope.launch {
            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            }.getOrNull() ?: return@launch
            runCatching {
                track.write(samples, 0, samples.size)
                track.play()
                val ms = samples.size * 1000L / RATE
                Thread.sleep(ms + 40)
                track.stop(); track.release()
            }
        }
    }

    fun beep(freqHz: Double, ms: Int, volume: Double = 0.5) {
        val n = RATE * ms / 1000
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val env = minOf(1.0, i / (RATE * 0.004)) * minOf(1.0, (n - i) / (RATE * 0.02))
            out[i] = (sin(2 * PI * freqHz * t) * env * volume * Short.MAX_VALUE).toInt().toShort()
        }
        play(out)
    }

    /** Three quick ticks for lock-on. */
    fun lockOn() {
        val n = RATE * 450 / 1000
        val out = ShortArray(n)
        for (k in 0 until 3) {
            val start = k * RATE * 140 / 1000
            for (i in 0 until RATE * 70 / 1000) {
                val idx = start + i
                if (idx >= n) break
                val t = i.toDouble() / RATE
                val env = exp(-t * 40)
                out[idx] = (sin(2 * PI * (1400.0 + k * 200) * t) * env * 0.6 * Short.MAX_VALUE).toInt().toShort()
            }
        }
        play(out)
    }

    /** Lens crack: noise burst with falling pitch. */
    fun glitch() {
        val n = RATE * 500 / 1000
        val out = ShortArray(n)
        val rnd = Random(7)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val env = exp(-t * 6)
            val tone = sin(2 * PI * (900.0 - 700.0 * t) * t)
            val noise = rnd.nextDouble(-1.0, 1.0)
            out[i] = ((tone * 0.4 + noise * 0.6) * env * 0.7 * Short.MAX_VALUE).toInt().toShort()
        }
        play(out)
    }

    /** Transformation roar: low rumble sweeping up with a bright flash tone. */
    fun roar() {
        val n = RATE * 1000 / 1000
        val out = ShortArray(n)
        val rnd = Random(3)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val env = minOf(1.0, t * 10) * exp(-t * 2.2)
            val f = 60.0 + 220.0 * t
            val rumble = sin(2 * PI * f * t) + 0.5 * sin(2 * PI * f * 2.01 * t)
            val noise = rnd.nextDouble(-1.0, 1.0) * 0.35
            out[i] = ((rumble * 0.6 + noise) * env * 0.8 * Short.MAX_VALUE).toInt().toShort()
        }
        play(out)
    }

    /** Charging hum, pitch tied to charge 0..1. */
    fun chargeTick(charge: Double) = beep(300.0 + 900.0 * charge, 60, 0.25)

    /** Radar sweep ping; closer orbs produce a higher pitch. */
    fun radarPing(closeness: Double) = beep(600.0 + 900.0 * closeness.coerceIn(0.0, 1.0), 90, 0.35)

    fun collect() {
        val n = RATE * 700 / 1000
        val out = ShortArray(n)
        for (i in 0 until n) {
            val t = i.toDouble() / RATE
            val env = exp(-t * 3)
            val arp = listOf(523.25, 659.25, 783.99, 1046.5)[(t * 8).toInt().coerceIn(0, 3)]
            out[i] = (sin(2 * PI * arp * t) * env * 0.6 * Short.MAX_VALUE).toInt().toShort()
        }
        play(out)
    }
}
