package com.dragonball.scouter.camera

import com.dragonball.scouter.camera.core.Config
import com.dragonball.scouter.camera.power.AudioFrame
import com.dragonball.scouter.camera.power.FaceSignal
import com.dragonball.scouter.camera.power.FaceSignature
import com.dragonball.scouter.camera.power.PowerEngine
import com.dragonball.scouter.camera.radar.Geo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class RulesTest {
    private val config: Config by lazy {
        val file = File("src/main/assets/config.json")
        Config.parse(JSONObject(file.readText()))
    }

    private val sig = FaceSignature(1.36f, 0.41f, 0.41f)
    private val face = FaceSignal(present = true, w = 0.3f, h = 0.4f, signature = sig)
    private val quiet = AudioFrame(db = -55.0, floorDb = -60.0)
    private fun scream(strength: Double, sustain: Double) =
        AudioFrame(db = -30.0, sustainSeconds = sustain, active = true, floorDb = -60.0, strength = strength)

    /** Runs the engine at 60 fps for `seconds`, feeding `audio(t)`. Returns the last power. */
    private fun run(engine: PowerEngine, seconds: Double, startNs: Long = 1L, audio: (Double) -> AudioFrame): Pair<Double, Long> {
        var now = startNs
        var p = 0.0
        val frames = (seconds * 60).toInt()
        for (i in 0 until frames) {
            now += 16_666_667L
            p = engine.step(now, audio(i / 60.0), face, false).power
        }
        return p to now
    }

    @Test
    fun tiersAreOrderedAndNamed() {
        assertEquals(6, config.tiers.size)
        assertEquals("Base", config.tierFor(0.0).name)
        assertEquals("Power Up", config.tierFor(10_000.0).name)
        assertEquals("Super Saiyan", config.tierFor(5_000_000.0).name)
        assertEquals("Super Saiyan Blue", config.tierFor(2e9).name)
    }

    @Test
    fun statusWords() {
        assertEquals("Weakling", config.statusFor(10.0))
        assertEquals("OVER 9000!", config.statusFor(9001.0))
        assertEquals("Legend", config.statusFor(1e7))
    }

    @Test
    fun samePersonReadsTheSameNumberWhenQuiet() {
        val a = run(PowerEngine(config.power), 3.0) { quiet }.first
        val b = run(PowerEngine(config.power), 3.0) { quiet }.first
        assertEquals(a, b, 1e-6)
        // Stays put over time: no random wobble.
        val e = PowerEngine(config.power)
        val (p1, t1) = run(e, 3.0) { quiet }
        val (p2, _) = run(e, 3.0, t1) { quiet }
        assertTrue("drift ${p1} -> ${p2}", abs(p2 - p1) / p1 < 0.01)
        assertTrue(p1 in config.power.baseMin..config.power.baseMax)
    }

    @Test
    fun differentFacesReadDifferentBases() {
        val e = PowerEngine(config.power)
        val wide = e.baseFor(FaceSignature(1.25f, 0.44f, 0.38f))
        val narrow = e.baseFor(FaceSignature(1.40f, 0.37f, 0.46f))
        assertTrue(wide > narrow * 1.5)
    }

    @Test
    fun shortNoiseDoesNotCharge() {
        val e = PowerEngine(config.power)
        val (base, t) = run(e, 2.0) { quiet }
        // 200 ms bursts (a cough, a door) never pass the 300 ms gate.
        val (after, _) = run(e, 4.0, t) { s -> if (s % 1.0 < 0.2) scream(1.0, s % 1.0) else quiet }
        assertEquals(base, after, base * 0.02)
    }

    @Test
    fun aLongLoudScreamReachesSuperSaiyanAndAWeakOneDoesNot() {
        val weak = PowerEngine(config.power)
        val (weakP, _) = run(weak, 20.0) { s -> scream(0.1, s) }
        assertTrue("weak $weakP", weakP < 1e6)

        val strong = PowerEngine(config.power)
        val (strongP, _) = run(strong, 20.0) { s -> scream(1.0, s) }
        assertTrue("strong $strongP", strongP >= 1e6)
    }

    @Test
    fun powerCapHoldsLockedForms() {
        val e = PowerEngine(config.power)
        e.powerCap = 1e9 * 0.92
        val (p, _) = run(e, 30.0) { s -> scream(1.0, s) }
        assertTrue(p <= 1e9 * 0.92)
    }

    @Test
    fun geoDistanceAndBearing() {
        val d = Geo.distanceMeters(13.7310, 100.5415, 13.7246, 100.5571)
        assertTrue("distance $d", d in 1600.0..2000.0)
        val b = Geo.bearingDeg(13.7310, 100.5415, 13.7246, 100.5571)
        assertTrue("bearing $b", b in 100.0..125.0)
        assertEquals(0.0, Geo.distanceMeters(0.0, 0.0, 0.0, 0.0), 1e-9)
    }

    @Test
    fun radarRangesComeFromConfig() {
        assertEquals(listOf(500.0, 2000.0, 10000.0, 30000.0), config.radar.rangesMeters)
        assertEquals(30.0, config.radar.collectRadiusMeters, 0.0)
    }
}
