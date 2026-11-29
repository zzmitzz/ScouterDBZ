package com.dragonball.scouter.camera.core

import android.content.Context
import org.json.JSONObject

/** All tunable numbers live in assets/config.json so they can be re-tuned through app updates. */
data class Tier(val id: Int, val name: String, val threshold: Double, val unlockBp: Double)
data class StatusWord(val name: String, val min: Double)
data class Rank(val name: String, val minBp: Double)

data class PowerConfig(
    val dynamicRange: Double, val baseMin: Double, val baseMax: Double,
    val attackMs: Double, val decayMs: Double, val lensLimit: Double,
    val wVoice: Double, val wFace: Double, val wMotion: Double, val wPose: Double
)

data class SpreadRules(
    val minSeparationMeters: Double, val nearKm: Double, val midKm: Double, val farKm: Double,
    val nearCount: Int, val midCount: Int, val farCount: Int
)

data class RadarConfig(
    val rangesMeters: List<Double>, val sweepMs: Long, val collectRadiusMeters: Double,
    val collectHoldMs: Long, val collectSamples: Int, val maxAccuracyMeters: Float,
    val maxSpeedMps: Double, val walkingPaceLockMps: Double, val spread: SpreadRules,
    val regionCellDegrees: Double
)

data class FightConfig(
    val staminaMax: Int, val staminaRegenHours: Int, val dailyLossCap: Double, val noviceDays: Int,
    val minGain: Double, val screamMultiplierMax: Double, val chargeSeconds: Int,
    /** Chance to beat a fighter at 1.5x your power. Falls off as the gap grows, never below a third of this. */
    val upsetChance: Double = 0.15
)

data class HooksConfig(
    val streakRewardDays: Int, val comebackIdleDays: Int, val comebackFights: Int,
    val dailyChallengeSeconds: Int, val wishBoost: Double
)

class Config(
    val power: PowerConfig,
    val tiers: List<Tier>,
    val tierHoldMs: Long,
    val tierDropFraction: Double,
    val statusWords: List<StatusWord>,
    val ranks: List<Rank>,
    val radar: RadarConfig,
    val fight: FightConfig,
    val hooks: HooksConfig
) {
    fun tierFor(power: Double): Tier = tiers.lastOrNull { power >= it.threshold } ?: tiers.first()
    fun statusFor(power: Double): String = statusWords.lastOrNull { power >= it.min }?.name ?: statusWords.first().name
    fun rankFor(bp: Double): Rank = ranks.lastOrNull { bp >= it.minBp } ?: ranks.first()
    fun rankIndex(bp: Double): Int = ranks.indexOf(rankFor(bp))

    companion object {
        fun load(context: Context): Config {
            val text = context.assets.open("config.json").bufferedReader().use { it.readText() }
            return parse(JSONObject(text))
        }

        fun parse(j: JSONObject): Config {
            val p = j.getJSONObject("power")
            val w = p.getJSONObject("weights")
            val power = PowerConfig(
                p.getDouble("dynamicRange"), p.getDouble("baseMin"), p.getDouble("baseMax"),
                p.getDouble("attackMs"), p.getDouble("decayMs"), p.getDouble("lensLimit"),
                w.getDouble("voice"), w.getDouble("face"), w.getDouble("motion"), w.getDouble("pose")
            )
            val tiers = j.getJSONArray("tiers").let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { Tier(it.getInt("id"), it.getString("name"), it.getDouble("threshold"), it.optDouble("unlockBp", 0.0)) } }
            }
            val deb = j.getJSONObject("tierDebounce")
            val status = j.getJSONArray("statusWords").let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { StatusWord(it.getString("name"), it.getDouble("min")) } }
            }
            val ranks = j.getJSONArray("ranks").let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { Rank(it.getString("name"), it.getDouble("minBp")) } }
            }
            val r = j.getJSONObject("radar")
            val s = r.getJSONObject("spread")
            val radar = RadarConfig(
                rangesMeters = r.getJSONArray("rangesMeters").let { a -> (0 until a.length()).map { a.getDouble(it) } },
                sweepMs = r.getLong("sweepMs"),
                collectRadiusMeters = r.getDouble("collectRadiusMeters"),
                collectHoldMs = r.getLong("collectHoldMs"),
                collectSamples = r.getInt("collectSamples"),
                maxAccuracyMeters = r.getDouble("maxAccuracyMeters").toFloat(),
                maxSpeedMps = r.getDouble("maxSpeedMps"),
                walkingPaceLockMps = r.getDouble("walkingPaceLockMps"),
                spread = SpreadRules(
                    s.getDouble("minSeparationMeters"), s.getDouble("nearKm"), s.getDouble("midKm"), s.getDouble("farKm"),
                    s.getInt("nearCount"), s.getInt("midCount"), s.getInt("farCount")
                ),
                regionCellDegrees = r.getDouble("regionCellDegrees")
            )
            val f = j.getJSONObject("fight")
            val fight = FightConfig(
                f.getInt("staminaMax"), f.getInt("staminaRegenHours"), f.getDouble("dailyLossCap"), f.getInt("noviceDays"),
                f.getDouble("minGain"), f.getDouble("screamMultiplierMax"), f.getInt("chargeSeconds"),
                f.optDouble("upsetChance", 0.15)
            )
            val h = j.getJSONObject("hooks")
            val hooks = HooksConfig(
                h.getInt("streakRewardDays"), h.getInt("comebackIdleDays"), h.getInt("comebackFights"),
                h.getInt("dailyChallengeSeconds"), h.getDouble("wishBoost")
            )
            return Config(power, tiers, deb.getLong("holdMs"), deb.getDouble("dropFraction"), status, ranks, radar, fight, hooks)
        }
    }
}
