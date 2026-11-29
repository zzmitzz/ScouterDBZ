package com.dragonball.scouter.camera.radar

import android.content.Context
import com.dragonball.scouter.camera.core.Config
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class Candidate(val name: String, val lat: Double, val lon: Double)
data class OrbPack(val city: String, val country: String, val centerLat: Double, val centerLon: Double, val points: List<Candidate>)
data class Orb(val number: Int, val name: String, val lat: Double, val lon: Double) {
    val stars: Int get() = number
}

data class RadarOrb(val orb: Orb, val distanceMeters: Double, val bearingDeg: Double, val claimed: Boolean)

object Geo {
    private const val EARTH_R = 6_371_000.0

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_R * atan2(sqrt(a), sqrt(1 - a))
    }

    fun bearingDeg(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val p1 = Math.toRadians(lat1); val p2 = Math.toRadians(lat2)
        val dLon = Math.toRadians(lon2 - lon1)
        val y = sin(dLon) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }
}

/**
 * Deterministic orb placement with no server.
 * Regions are lat/lon grid cells (a stand-in for H3 resolution-5 cells), each with a 7-day cycle starting Monday.
 * seed = hash(app_secret + region_id + cycle_id); the same seven spots appear on every phone running this version.
 */
class OrbEngine(private val context: Context, private val config: Config) {
    private val appSecret = "aura-scanner-v1-orbs"
    val packs: List<OrbPack> by lazy { loadPacks() }
    private val cache = HashMap<String, List<Orb>>()

    private fun loadPacks(): List<OrbPack> {
        val names = context.assets.list("orbs")?.filter { it.endsWith(".json") } ?: emptyList()
        return names.mapNotNull { file ->
            runCatching {
                val j = JSONObject(context.assets.open("orbs/$file").bufferedReader().use { it.readText() })
                val c = j.getJSONObject("center")
                val pts = j.getJSONArray("points").let { a ->
                    (0 until a.length()).map { i -> a.getJSONObject(i).let { Candidate(it.getString("name"), it.getDouble("lat"), it.getDouble("lon")) } }
                }
                OrbPack(j.getString("city"), j.getString("country"), c.getDouble("lat"), c.getDouble("lon"), pts)
            }.getOrNull()
        }
    }

    fun cycleId(date: LocalDate = LocalDate.now()): String = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

    fun regionId(lat: Double, lon: Double): String {
        val cell = config.radar.regionCellDegrees
        val row = floor(lat / cell).toInt()
        val col = floor(lon / cell).toInt()
        return "r${row}_c$col"
    }

    /** The pack covering this position, if any (within ~60 km of a pack center). */
    fun packFor(lat: Double, lon: Double): OrbPack? =
        packs.minByOrNull { Geo.distanceMeters(lat, lon, it.centerLat, it.centerLon) }
            ?.takeIf { Geo.distanceMeters(lat, lon, it.centerLat, it.centerLon) < 60_000 }

    fun hasCoverage(lat: Double, lon: Double) = packFor(lat, lon) != null

    private fun seed(region: String, cycle: String): Long {
        var h = 1125899906842597L
        for (c in "$appSecret|$region|$cycle") h = 31 * h + c.code
        return h
    }

    /** Seven orbs for the region containing this position. Falls back to training mode outside pack coverage. */
    fun orbsFor(lat: Double, lon: Double): List<Orb> {
        val region = regionId(lat, lon)
        val cycle = cycleId()
        val key = "$region|$cycle"
        cache[key]?.let { return it }
        loadSaved(key)?.let { cache[key] = it; return it }
        val pack = packFor(lat, lon)
        val rnd = Random(seed(region, cycle))
        val result = if (pack != null) pickFromPack(pack, lat, lon, rnd) else trainingOrbs(lat, lon, rnd)
        cache[key] = result
        save(key, result)
        return result
    }

    // The phone saves each computed set so the spots never move mid-cycle, even for training orbs.
    private val savedFile get() = java.io.File(context.filesDir, "orbs_cache.json")

    private fun loadSaved(key: String): List<Orb>? = runCatching {
        if (!savedFile.exists()) return null
        val root = JSONObject(savedFile.readText())
        val arr = root.optJSONArray(key) ?: return null
        (0 until arr.length()).map { i -> arr.getJSONObject(i).let { Orb(it.getInt("n"), it.getString("name"), it.getDouble("lat"), it.getDouble("lon")) } }
    }.getOrNull()

    private fun save(key: String, orbs: List<Orb>) = runCatching {
        val root = if (savedFile.exists()) JSONObject(savedFile.readText()) else JSONObject()
        // Keep only the current cycle so the file stays small.
        val cycle = key.substringAfter('|')
        root.keys().asSequence().toList().filter { !it.endsWith(cycle) }.forEach { root.remove(it) }
        root.put(key, org.json.JSONArray().apply {
            orbs.forEach { o -> put(JSONObject().apply { put("n", o.number); put("name", o.name); put("lat", o.lat); put("lon", o.lon) }) }
        })
        savedFile.writeText(root.toString())
    }

    private fun pickFromPack(pack: OrbPack, lat: Double, lon: Double, rnd: Random): List<Orb> {
        val s = config.radar.spread
        // Anchor the spread on the region cell center so every phone in the region agrees, not on the user's position.
        val cell = config.radar.regionCellDegrees
        val anchorLat = (floor(lat / cell) + 0.5) * cell
        val anchorLon = (floor(lon / cell) + 0.5) * cell
        val busiest = pack.points.minByOrNull { Geo.distanceMeters(anchorLat, anchorLon, it.lat, it.lon) } ?: pack.points.first()
        val sorted = pack.points.shuffled(rnd)
        val chosen = ArrayList<Candidate>()
        fun farEnough(c: Candidate) = chosen.all { Geo.distanceMeters(c.lat, c.lon, it.lat, it.lon) >= s.minSeparationMeters }
        fun take(count: Int, maxKm: Double) {
            var n = 0
            for (c in sorted) {
                if (n >= count) break
                if (c in chosen) continue
                val d = Geo.distanceMeters(busiest.lat, busiest.lon, c.lat, c.lon)
                if (d <= maxKm * 1000 && farEnough(c)) { chosen.add(c); n++ }
            }
        }
        take(s.nearCount, s.nearKm)
        take(s.midCount, s.midKm)
        take(s.farCount, s.farKm)
        // Sparse regions fall back to a larger area.
        var relax = s.farKm * 2
        while (chosen.size < 7 && relax < 10_000) { take(7 - chosen.size, relax); relax *= 2 }
        if (chosen.size < 7) {
            for (c in sorted) { if (chosen.size >= 7) break; if (c !in chosen) chosen.add(c) }
        }
        val list = chosen.take(7)
        if (list.size < 7) return trainingOrbs(lat, lon, rnd)
        return list.mapIndexed { i, c -> Orb(i + 1, c.name, c.lat, c.lon) }
    }

    /** Training mode: seven deterministic practice orbs around the user's position when no pack covers the area. */
    private fun trainingOrbs(lat: Double, lon: Double, rnd: Random): List<Orb> {
        // Placed around the user's first position so the first orb is always inside the starting radar range.
        val distances = listOf(120.0, 350.0, 900.0, 1800.0, 4000.0, 8000.0, 20000.0)
        return distances.mapIndexed { i, d ->
            val ang = rnd.nextDouble() * 2 * Math.PI
            val dLat = d * cos(ang) / 111_320.0
            val dLon = d * sin(ang) / (111_320.0 * cos(Math.toRadians(lat)))
            Orb(i + 1, "Training orb ${i + 1}", lat + dLat, lon + dLon)
        }
    }

    fun radarView(lat: Double, lon: Double, heading: Double, rangeMeters: Double, claimed: Set<Int>): List<RadarOrb> =
        orbsFor(lat, lon).map { o ->
            val d = Geo.distanceMeters(lat, lon, o.lat, o.lon)
            val b = (Geo.bearingDeg(lat, lon, o.lat, o.lon) - heading + 360.0) % 360.0
            RadarOrb(o, d, b, o.number in claimed)
        }.filter { it.distanceMeters <= rangeMeters }
}
