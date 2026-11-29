package com.dragonball.scouter.camera

import com.dragonball.scouter.camera.core.Config
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.radar.Geo
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.exp

class RulesTest {
    private val config: Config by lazy {
        val file = File("src/main/assets/config.json")
        Config.parse(JSONObject(file.readText()))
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
    fun statusWordsAndRanks() {
        assertEquals("Weakling", config.statusFor(10.0))
        assertEquals("Legend", config.statusFor(1e7))
        assertEquals("Earthling", config.rankFor(100.0).name)
        assertEquals("Z Fighter", config.rankFor(500.0).name)
        assertEquals(3, config.rankIndex(1e6))
    }

    @Test
    fun winProbabilityMatchesPlan() {
        fun p(r: Double) = 1.0 / (1.0 + exp(4.0 * (r - 1.0)))
        assertEquals(0.5, p(1.0), 1e-9)
        assertEquals(0.27, p(1.25), 0.01)
        assertEquals(0.12, p(1.5), 0.01)
    }

    @Test
    fun geoDistanceAndBearing() {
        // Lumphini Park to Benjakitti Park is roughly 1.8 km east-south-east.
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

    @Test
    fun upsetChanceShrinksWithTheGapButNeverVanishes() {
        Game.config = config
        val base = config.fight.upsetChance
        assertEquals(base, Game.pUpset(1.5), 1e-9)
        assertTrue(Game.pUpset(3.0) < Game.pUpset(1.5))
        assertEquals(base / 3.0, Game.pUpset(100.0), 1e-9)          // floor at a third of the base chance
        assertTrue(Game.pUpset(2.0, config.fight.screamMultiplierMax) > Game.pUpset(2.0, 1.0)) // scream helps
        assertEquals(1.0, Game.winChance(0.8), 1e-9)
        assertEquals(Game.pWin(1.25), Game.winChance(1.25), 1e-9)
        assertEquals(Game.pUpset(2.0), Game.winChance(2.0), 1e-9)
    }
}
