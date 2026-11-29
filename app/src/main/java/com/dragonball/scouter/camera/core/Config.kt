package com.dragonball.scouter.camera.core

import android.content.Context
import org.json.JSONObject

/** All tunable numbers live in assets/config.json so they can be re-tuned through app updates. */
data class Tier(val id: Int, val name: String, val threshold: Double, val unlockBp: Double)
data class StatusWord(val name: String, val min: Double)

/**
 * Power model. P = base * 10^(dynamicRange * ki).
 * base comes from the face's proportions (stable per person); ki only rises during a sustained scream
 * that is clearly louder than the room.
 */
data class PowerConfig(
    val dynamicRange: Double,
    val baseLog10: Double, val baseSpread: Double, val baseMin: Double, val baseMax: Double,
    val screamAboveFloorDb: Double, val screamRangeDb: Double, val screamGateMs: Double,
    val chargePerSecond: Double, val decayPerSecond: Double, val decayDelayMs: Double,
    val lensLimit: Double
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

class Config(
    val power: PowerConfig,
    val tiers: List<Tier>,
    val tierHoldMs: Long,
    val tierDropFraction: Double,
    val statusWords: List<StatusWord>,
    val radar: RadarConfig
) {
    fun tierFor(power: Double): Tier = tiers.lastOrNull { power >= it.threshold } ?: tiers.first()
    fun statusFor(power: Double): String = statusWords.lastOrNull { power >= it.min }?.name ?: statusWords.first().name

    companion object {
        fun load(context: Context): Config {
            val text = context.assets.open("config.json").bufferedReader().use { it.readText() }
            return parse(JSONObject(text))
        }

        fun parse(j: JSONObject): Config {
            val p = j.getJSONObject("power")
            val power = PowerConfig(
                p.getDouble("dynamicRange"),
                p.getDouble("baseLog10"), p.getDouble("baseSpread"), p.getDouble("baseMin"), p.getDouble("baseMax"),
                p.getDouble("screamAboveFloorDb"), p.getDouble("screamRangeDb"), p.getDouble("screamGateMs"),
                p.getDouble("chargePerSecond"), p.getDouble("decayPerSecond"), p.getDouble("decayDelayMs"),
                p.getDouble("lensLimit")
            )
            val tiers = j.getJSONArray("tiers").let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { Tier(it.getInt("id"), it.getString("name"), it.getDouble("threshold"), it.optDouble("unlockBp", 0.0)) } }
            }
            val deb = j.getJSONObject("tierDebounce")
            val status = j.getJSONArray("statusWords").let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { StatusWord(it.getString("name"), it.getDouble("min")) } }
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
            return Config(power, tiers, deb.getLong("holdMs"), deb.getDouble("dropFraction"), status, radar)
        }
    }
}
