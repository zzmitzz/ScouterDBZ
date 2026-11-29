package com.dragonball.scouter.camera.core

import org.json.JSONArray
import org.json.JSONObject

/** The warrior: one per player. Every scan feeds it. */
data class Warrior(
    val name: String = "Warrior",
    val face: Int = 0,
    val hair: Int = 0,
    val outfitColor: Int = 0,
    val auraColor: Int = 0,
    val bp: Double = 100.0,
    val stamina: Int = 5,
    val staminaUpdatedAt: Long = System.currentTimeMillis(),
    val healingItems: Int = 1,
    val radarLevel: Int = 1,
    val unlockedTier: Int = 0,
    val streakShields: Int = 0,
    val cosmetics: List<String> = emptyList(),
    val lensSkin: String = "classic",
    val auraSkin: String = "classic",
    val createdAt: Long = System.currentTimeMillis()
)

enum class Outcome { WIN_TOO_WEAK, WIN, CONTESTED_WIN, CONTESTED_LOSS, OVERMATCHED_LOSS, UPSET_WIN, LOSS_HEALED }

data class ScanRecord(
    val time: Long, val targetPower: Double, val ratio: Double, val multiplier: Double,
    val outcome: Outcome, val bpChange: Double, val bpAfter: Double
)

data class OrbClaim(val region: String, val cycle: String, val orbNumber: Int, val time: Long, val checkResult: String)
data class Wish(val time: Long, val cycle: String, val reward: String)
data class Friend(val name: String, val bp: Double, val lastDuel: String, val time: Long)

data class Settings(
    val latinDigits: Boolean = false,
    val hapticsOn: Boolean = true,
    val soundOn: Boolean = true,
    val notificationsOn: Boolean = true,
    val calibratedQuietDb: Double = Double.NaN,
    val calibratedLoudDb: Double = Double.NaN,
    val onboardingDone: Boolean = false,
    val ageConfirmed: Boolean = false,
    val safetyAccepted: Boolean = false,
    val firstScanNoticeShown: Boolean = false,
    val hideFacesInShares: Boolean = true
)

data class Records(
    val bestPower: Double = 0.0,
    val bestScreamSeconds: Double = 0.0,
    val bestWeeklyPower: Double = 0.0,
    val weeklyKey: String = "",
    val streakDays: Int = 0,
    val lastActiveDay: String = "",
    val lastFightDay: String = "",
    val lossToday: Double = 0.0,
    val lossDay: String = "",
    val dailyChallengeDay: String = "",
    val comebackFightsLeft: Int = 0,
    val totalScans: Int = 0,
    val totalFights: Int = 0,
    val totalCracks: Int = 0,
    val totalTransformations: Int = 0,
    val totalOrbs: Int = 0,
    val sessions: Int = 0,
    val lastNotificationDay: String = "",
    val reportedLocations: List<String> = emptyList()
)

data class GameState(
    val warrior: Warrior = Warrior(),
    val scans: List<ScanRecord> = emptyList(),
    val claims: List<OrbClaim> = emptyList(),
    val wishes: List<Wish> = emptyList(),
    val friends: List<Friend> = emptyList(),
    val settings: Settings = Settings(),
    val records: Records = Records(),
    val lastClaimTime: Long = 0L,
    val lastClaimLat: Double = Double.NaN,
    val lastClaimLon: Double = Double.NaN,
    val lastSeenClock: Long = System.currentTimeMillis()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("warrior", JSONObject().apply {
            val w = warrior
            put("name", w.name); put("face", w.face); put("hair", w.hair); put("outfitColor", w.outfitColor); put("auraColor", w.auraColor)
            put("bp", w.bp); put("stamina", w.stamina); put("staminaUpdatedAt", w.staminaUpdatedAt); put("healingItems", w.healingItems)
            put("radarLevel", w.radarLevel); put("unlockedTier", w.unlockedTier); put("streakShields", w.streakShields)
            put("cosmetics", JSONArray(w.cosmetics)); put("lensSkin", w.lensSkin); put("auraSkin", w.auraSkin); put("createdAt", w.createdAt)
        })
        put("scans", JSONArray().apply {
            scans.takeLast(500).forEach { s ->
                put(JSONObject().apply {
                    put("time", s.time); put("targetPower", s.targetPower); put("ratio", s.ratio); put("multiplier", s.multiplier)
                    put("outcome", s.outcome.name); put("bpChange", s.bpChange); put("bpAfter", s.bpAfter)
                })
            }
        })
        put("claims", JSONArray().apply {
            claims.forEach { c ->
                put(JSONObject().apply {
                    put("region", c.region); put("cycle", c.cycle); put("orbNumber", c.orbNumber); put("time", c.time); put("checkResult", c.checkResult)
                })
            }
        })
        put("wishes", JSONArray().apply { wishes.forEach { w -> put(JSONObject().apply { put("time", w.time); put("cycle", w.cycle); put("reward", w.reward) }) } })
        put("friends", JSONArray().apply { friends.forEach { f -> put(JSONObject().apply { put("name", f.name); put("bp", f.bp); put("lastDuel", f.lastDuel); put("time", f.time) }) } })
        put("settings", JSONObject().apply {
            val s = settings
            put("latinDigits", s.latinDigits); put("hapticsOn", s.hapticsOn); put("soundOn", s.soundOn); put("notificationsOn", s.notificationsOn)
            if (!s.calibratedQuietDb.isNaN()) put("calibratedQuietDb", s.calibratedQuietDb)
            if (!s.calibratedLoudDb.isNaN()) put("calibratedLoudDb", s.calibratedLoudDb)
            put("onboardingDone", s.onboardingDone); put("ageConfirmed", s.ageConfirmed); put("safetyAccepted", s.safetyAccepted)
            put("firstScanNoticeShown", s.firstScanNoticeShown); put("hideFacesInShares", s.hideFacesInShares)
        })
        put("records", JSONObject().apply {
            val r = records
            put("bestPower", r.bestPower); put("bestScreamSeconds", r.bestScreamSeconds); put("bestWeeklyPower", r.bestWeeklyPower); put("weeklyKey", r.weeklyKey)
            put("streakDays", r.streakDays); put("lastActiveDay", r.lastActiveDay); put("lastFightDay", r.lastFightDay); put("lossToday", r.lossToday); put("lossDay", r.lossDay)
            put("dailyChallengeDay", r.dailyChallengeDay); put("comebackFightsLeft", r.comebackFightsLeft); put("totalScans", r.totalScans); put("totalFights", r.totalFights)
            put("totalCracks", r.totalCracks); put("totalTransformations", r.totalTransformations); put("totalOrbs", r.totalOrbs); put("sessions", r.sessions)
            put("lastNotificationDay", r.lastNotificationDay); put("reportedLocations", JSONArray(r.reportedLocations))
        })
        put("lastClaimTime", lastClaimTime)
        if (!lastClaimLat.isNaN()) put("lastClaimLat", lastClaimLat)
        if (!lastClaimLon.isNaN()) put("lastClaimLon", lastClaimLon)
        put("lastSeenClock", lastSeenClock)
    }

    companion object {
        fun fromJson(j: JSONObject): GameState {
            fun JSONArray.strings() = (0 until length()).map { getString(it) }
            val w = j.optJSONObject("warrior") ?: JSONObject()
            val warrior = Warrior(
                name = w.optString("name", "Warrior"), face = w.optInt("face"), hair = w.optInt("hair"),
                outfitColor = w.optInt("outfitColor"), auraColor = w.optInt("auraColor"), bp = w.optDouble("bp", 100.0),
                stamina = w.optInt("stamina", 5), staminaUpdatedAt = w.optLong("staminaUpdatedAt", System.currentTimeMillis()),
                healingItems = w.optInt("healingItems", 1), radarLevel = w.optInt("radarLevel", 1), unlockedTier = w.optInt("unlockedTier"),
                streakShields = w.optInt("streakShields"), cosmetics = w.optJSONArray("cosmetics")?.strings() ?: emptyList(),
                lensSkin = w.optString("lensSkin", "classic"), auraSkin = w.optString("auraSkin", "classic"),
                createdAt = w.optLong("createdAt", System.currentTimeMillis())
            )
            val scans = j.optJSONArray("scans")?.let { a ->
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { s ->
                        ScanRecord(
                            s.getLong("time"), s.getDouble("targetPower"), s.getDouble("ratio"), s.optDouble("multiplier", 1.0),
                            runCatching { Outcome.valueOf(s.getString("outcome")) }.getOrDefault(Outcome.WIN), s.getDouble("bpChange"), s.getDouble("bpAfter")
                        )
                    }
                }
            } ?: emptyList()
            val claims = j.optJSONArray("claims")?.let { a ->
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { c -> OrbClaim(c.getString("region"), c.getString("cycle"), c.getInt("orbNumber"), c.getLong("time"), c.optString("checkResult", "ok")) }
                }
            } ?: emptyList()
            val wishes = j.optJSONArray("wishes")?.let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { Wish(it.getLong("time"), it.getString("cycle"), it.getString("reward")) } }
            } ?: emptyList()
            val friends = j.optJSONArray("friends")?.let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { Friend(it.getString("name"), it.getDouble("bp"), it.optString("lastDuel"), it.optLong("time")) } }
            } ?: emptyList()
            val s = j.optJSONObject("settings") ?: JSONObject()
            val settings = Settings(
                latinDigits = s.optBoolean("latinDigits"), hapticsOn = s.optBoolean("hapticsOn", true), soundOn = s.optBoolean("soundOn", true),
                notificationsOn = s.optBoolean("notificationsOn", true), calibratedQuietDb = s.optDouble("calibratedQuietDb", Double.NaN),
                calibratedLoudDb = s.optDouble("calibratedLoudDb", Double.NaN), onboardingDone = s.optBoolean("onboardingDone"),
                ageConfirmed = s.optBoolean("ageConfirmed"), safetyAccepted = s.optBoolean("safetyAccepted"),
                firstScanNoticeShown = s.optBoolean("firstScanNoticeShown"), hideFacesInShares = s.optBoolean("hideFacesInShares", true)
            )
            val r = j.optJSONObject("records") ?: JSONObject()
            val records = Records(
                bestPower = r.optDouble("bestPower", 0.0), bestScreamSeconds = r.optDouble("bestScreamSeconds", 0.0), bestWeeklyPower = r.optDouble("bestWeeklyPower", 0.0),
                weeklyKey = r.optString("weeklyKey"), streakDays = r.optInt("streakDays"), lastActiveDay = r.optString("lastActiveDay"),
                lastFightDay = r.optString("lastFightDay"), lossToday = r.optDouble("lossToday", 0.0), lossDay = r.optString("lossDay"),
                dailyChallengeDay = r.optString("dailyChallengeDay"), comebackFightsLeft = r.optInt("comebackFightsLeft"),
                totalScans = r.optInt("totalScans"), totalFights = r.optInt("totalFights"), totalCracks = r.optInt("totalCracks"),
                totalTransformations = r.optInt("totalTransformations"), totalOrbs = r.optInt("totalOrbs"), sessions = r.optInt("sessions"),
                lastNotificationDay = r.optString("lastNotificationDay"), reportedLocations = r.optJSONArray("reportedLocations")?.strings() ?: emptyList()
            )
            return GameState(
                warrior, scans, claims, wishes, friends, settings, records,
                j.optLong("lastClaimTime"), j.optDouble("lastClaimLat", Double.NaN), j.optDouble("lastClaimLon", Double.NaN),
                j.optLong("lastSeenClock", System.currentTimeMillis())
            )
        }
    }
}
