package com.dragonball.scouter.camera.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.max
import kotlin.math.min

/**
 * All game rules in one place. Runs entirely on the phone.
 * State is exposed as a StateFlow and saved after every mutation.
 *
 * The app has two loops: the Scouter (read power levels, scream to transform) and the Dragon Radar
 * (collect seven balls, make a wish). Wishes unlock scouter cosmetics and the Super Saiyan Blue form.
 */
object Game {
    lateinit var config: Config
        internal set // tests inject a parsed config without a Context
    private lateinit var store: Store
    private val _state = MutableStateFlow(GameState())
    val state: StateFlow<GameState> get() = _state
    val current: GameState get() = _state.value
    private var initialized = false

    /** Cosmetic key a wish adds when the player picks the Super Saiyan Blue form. */
    const val BLUE_FORM = "form_ssj_blue"

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        config = Config.load(context)
        store = Store(context)
        _state.value = store.load()
        mutate { s -> s.copy(records = s.records.copy(sessions = s.records.sessions + 1)) }
    }

    private fun mutate(block: (GameState) -> GameState) {
        val next = block(_state.value)
        _state.value = next
        store.save(next)
    }

    // ---------- Settings ----------

    fun updateSettings(block: (Settings) -> Settings) = mutate { it.copy(settings = block(it.settings)) }
    fun completeOnboarding() = updateSettings { it.copy(onboardingDone = true, ageConfirmed = true, safetyAccepted = true) }

    // ---------- Scouter ----------

    fun recordScan() = mutate { s -> s.copy(records = s.records.copy(totalScans = s.records.totalScans + 1)) }

    fun recordPowerPeak(power: Double, screamSeconds: Double) = mutate { s ->
        val r = s.records
        s.copy(records = r.copy(
            bestPower = max(r.bestPower, power),
            bestScreamSeconds = max(r.bestScreamSeconds, screamSeconds)
        ))
    }

    fun recordCrack() = mutate { s -> s.copy(records = s.records.copy(totalCracks = s.records.totalCracks + 1)) }
    fun recordTransformation() = mutate { s -> s.copy(records = s.records.copy(totalTransformations = s.records.totalTransformations + 1)) }

    /** Highest form the scream can reach: Super Saiyan 2 until a wish unlocks Super Saiyan Blue. */
    fun maxTier(): Int {
        val top = config.tiers.maxOf { it.id }
        return if (BLUE_FORM in current.warrior.cosmetics) top else top - 1
    }

    fun redLens(): Boolean = current.warrior.lensSkin == "wish"

    // ---------- Radar ----------

    /** Radar range grows with play: level 2 after the first ball, level 3 after the first wish. Wishes can add more. */
    fun checkRadarLevel() {
        val s = current
        var level = s.warrior.radarLevel
        if (level < 2 && s.records.totalOrbs >= 1) level = 2
        if (level < 3 && s.wishes.isNotEmpty()) level = 3
        if (level != s.warrior.radarLevel) mutate { it.copy(warrior = it.warrior.copy(radarLevel = level)) }
    }

    fun claimsFor(region: String, cycle: String): Set<Int> =
        current.claims.filter { it.region == region && it.cycle == cycle }.map { it.orbNumber }.toSet()

    fun claimOrb(region: String, cycle: String, orb: Int, checkResult: String, lat: Double, lon: Double): Boolean {
        if (orb in claimsFor(region, cycle)) return false
        mutate { s ->
            s.copy(
                claims = s.claims + OrbClaim(region, cycle, orb, System.currentTimeMillis(), checkResult),
                records = s.records.copy(totalOrbs = s.records.totalOrbs + 1),
                lastClaimTime = System.currentTimeMillis(), lastClaimLat = lat, lastClaimLon = lon
            )
        }
        checkRadarLevel()
        return true
    }

    fun wishAvailable(region: String, cycle: String): Boolean =
        claimsFor(region, cycle).size >= 7 && current.wishes.none { it.cycle == "$region/$cycle" }

    fun makeWish(region: String, cycle: String, reward: String) {
        mutate { s ->
            var w = s.warrior
            when (reward) {
                "blue" -> w = w.copy(cosmetics = (w.cosmetics + BLUE_FORM).distinct())
                "lens" -> w = w.copy(cosmetics = (w.cosmetics + "lens_red").distinct(), lensSkin = "wish")
                "radar" -> w = w.copy(radarLevel = min(4, w.radarLevel + 1))
            }
            s.copy(warrior = w, wishes = s.wishes + Wish(System.currentTimeMillis(), "$region/$cycle", reward))
        }
        checkRadarLevel()
    }

    fun reportLocation(label: String) = mutate { s -> s.copy(records = s.records.copy(reportedLocations = s.records.reportedLocations + label)) }

    // ---------- Data control ----------

    fun reset() {
        store.wipe()
        _state.value = GameState()
        store.save(_state.value)
    }
}
