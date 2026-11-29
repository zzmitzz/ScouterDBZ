package com.dragonball.scouter.camera.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

data class FightResult(
    val outcome: Outcome,
    val ratio: Double,
    val multiplier: Double,
    val pWin: Double,
    val bpBefore: Double,
    val bpAfter: Double,
    val bpChange: Double,
    val label: String,
    val notes: List<String>,
    val canHeal: Boolean,
    val rankUp: Boolean,
    val tierUnlocked: Tier?
)

/**
 * All game rules in one place. Runs entirely on the phone.
 * State is exposed as a StateFlow and saved after every mutation.
 */
object Game {
    lateinit var config: Config
        internal set // tests inject a parsed config without a Context
    private lateinit var store: Store
    private val _state = MutableStateFlow(GameState())
    val state: StateFlow<GameState> get() = _state
    val current: GameState get() = _state.value
    private var initialized = false

    fun init(context: Context) {
        if (initialized) return
        initialized = true
        config = Config.load(context)
        store = Store(context)
        _state.value = store.load()
        startSession()
    }

    fun todayKey(): String = LocalDate.now().toString()
    fun weekKey(): String = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

    private fun mutate(block: (GameState) -> GameState) {
        val next = block(_state.value)
        _state.value = next
        store.save(next)
    }

    /** Session housekeeping: stamina regen, streaks, comeback bonus, weekly records, clock check. */
    fun startSession() = mutate { s ->
        val now = System.currentTimeMillis()
        val today = todayKey()
        var w = regenStamina(s.warrior, now)
        var r = s.records
        val clockJumpedBack = now < s.lastSeenClock - 60_000L
        if (r.lastActiveDay != today) {
            val last = runCatching { LocalDate.parse(r.lastActiveDay) }.getOrNull()
            val gap = if (last == null) Long.MAX_VALUE else LocalDate.now().toEpochDay() - last.toEpochDay()
            var streak = r.streakDays
            var shields = w.streakShields
            var healing = w.healingItems
            when {
                last == null -> streak = 1
                gap == 1L -> streak += 1
                gap in 2..3 && shields > 0 -> { shields -= 1; streak += 1 }
                else -> streak = 1
            }
            if (streak > 0 && streak % config.hooks.streakRewardDays == 0 && gap == 1L) healing += 1
            val comeback = if (last != null && gap >= config.hooks.comebackIdleDays) config.hooks.comebackFights else r.comebackFightsLeft
            w = w.copy(streakShields = shields, healingItems = healing)
            r = r.copy(streakDays = streak, lastActiveDay = today, comebackFightsLeft = comeback, sessions = r.sessions + 1)
        }
        if (r.weeklyKey != weekKey()) r = r.copy(weeklyKey = weekKey(), bestWeeklyPower = 0.0)
        if (r.lossDay != today) r = r.copy(lossDay = today, lossToday = 0.0)
        s.copy(warrior = w, records = r, lastSeenClock = if (clockJumpedBack) s.lastSeenClock else now)
    }

    fun touchClock() = mutate { it.copy(lastSeenClock = max(it.lastSeenClock, System.currentTimeMillis())) }

    private fun regenStamina(w: Warrior, now: Long): Warrior {
        if (w.stamina >= config.fight.staminaMax) return w.copy(staminaUpdatedAt = now)
        val regenMs = config.fight.staminaRegenHours * 3_600_000L
        val gained = ((now - w.staminaUpdatedAt) / regenMs).toInt()
        if (gained <= 0) return w
        val stamina = min(config.fight.staminaMax, w.stamina + gained)
        val consumedMs = gained * regenMs
        return w.copy(stamina = stamina, staminaUpdatedAt = if (stamina >= config.fight.staminaMax) now else w.staminaUpdatedAt + consumedMs)
    }

    fun refreshStamina() = mutate { it.copy(warrior = regenStamina(it.warrior, System.currentTimeMillis())) }

    fun msUntilNextStamina(): Long {
        val w = current.warrior
        if (w.stamina >= config.fight.staminaMax) return 0
        val regenMs = config.fight.staminaRegenHours * 3_600_000L
        return max(0L, w.staminaUpdatedAt + regenMs - System.currentTimeMillis())
    }

    // ---------- Onboarding and settings ----------

    fun updateSettings(block: (Settings) -> Settings) = mutate { it.copy(settings = block(it.settings)) }
    fun updateWarriorLook(name: String, face: Int, hair: Int, outfit: Int, aura: Int) =
        mutate { it.copy(warrior = it.warrior.copy(name = name.ifBlank { "Warrior" }, face = face, hair = hair, outfitColor = outfit, auraColor = aura)) }
    fun setCalibration(quietDb: Double, loudDb: Double) = updateSettings { it.copy(calibratedQuietDb = quietDb, calibratedLoudDb = loudDb) }
    fun completeOnboarding() = updateSettings { it.copy(onboardingDone = true) }

    // ---------- Scouter records ----------

    fun recordScan() = mutate { s -> s.copy(records = s.records.copy(totalScans = s.records.totalScans + 1)) }

    fun recordPowerPeak(power: Double, screamSeconds: Double) = mutate { s ->
        val r = s.records
        s.copy(records = r.copy(
            bestPower = max(r.bestPower, power),
            bestWeeklyPower = max(r.bestWeeklyPower, power),
            bestScreamSeconds = max(r.bestScreamSeconds, screamSeconds)
        ))
    }

    fun recordCrack() = mutate { s -> s.copy(records = s.records.copy(totalCracks = s.records.totalCracks + 1)) }
    fun recordTransformation() = mutate { s -> s.copy(records = s.records.copy(totalTransformations = s.records.totalTransformations + 1)) }

    fun dailyChallengeDone(): Boolean = current.records.dailyChallengeDay == todayKey()

    /** Daily training challenge: a sustained scream. Reward is a small BP gain and progress toward the streak healing item. */
    fun completeDailyChallenge(): Double {
        if (dailyChallengeDone()) return 0.0
        var gain = 0.0
        mutate { s ->
            gain = s.warrior.bp * 0.01
            s.copy(
                warrior = s.warrior.copy(bp = s.warrior.bp + gain),
                records = s.records.copy(dailyChallengeDay = todayKey())
            )
        }
        unlockTiers()
        return gain
    }

    // ---------- Fights ----------

    fun isNovice(): Boolean {
        val days = (System.currentTimeMillis() - current.warrior.createdAt) / 86_400_000.0
        return days < config.fight.noviceDays
    }

    fun pWin(r: Double): Double = 1.0 / (1.0 + exp(4.0 * (r - 1.0)))

    /** Chance of an upset win against a fighter `r` times your effective power (only used when r > 1.5). */
    fun pUpset(r: Double, mult: Double = 1.0): Double {
        val f = config.fight
        val gapFade = (1.5 / r).coerceIn(1.0 / 3.0, 1.0)
        val screamBonus = 1.0 + 0.5 * ((mult.coerceIn(1.0, f.screamMultiplierMax) - 1.0) / max(f.screamMultiplierMax - 1.0, 0.01))
        return (f.upsetChance * gapFade * screamBonus).coerceIn(0.0, 0.5)
    }

    /** Overall chance to walk away with a win, as shown before a fight. */
    fun winChance(r: Double, mult: Double = 1.0): Double = when {
        r <= 1.0 -> 1.0
        r <= 1.5 -> pWin(r)
        else -> pUpset(r, mult)
    }

    fun canFight(): Boolean = current.warrior.stamina > 0

    /**
     * Resolve a fight. `targetPower` is the scanned estimate, `multiplier` the scream multiplier (1x to 3x).
     * Applies BP change with all guardrails and saves a ScanRecord.
     */
    fun fight(targetPower: Double, multiplier: Double, random: Random = Random.Default): FightResult? {
        if (!canFight()) return null
        val s = current
        val w = s.warrior
        val f = config.fight
        val mult = multiplier.coerceIn(1.0, f.screamMultiplierMax)
        val effective = w.bp * mult
        val r = targetPower / max(effective, 1.0)
        val p = pWin(r)
        val notes = mutableListOf<String>()
        val rankBefore = config.rankIndex(w.bp)
        var healing = w.healingItems

        var outcome: Outcome
        var fraction: Double
        when {
            r < 0.5 -> { outcome = Outcome.WIN_TOO_WEAK; fraction = f.minGain }
            r <= 1.0 -> { outcome = Outcome.WIN; fraction = lerp(0.005, 0.015, (r - 0.5) / 0.5) }
            r <= 1.5 -> {
                val won = random.nextDouble() < p
                val t = (r - 1.0) / 0.5
                if (won) { outcome = Outcome.CONTESTED_WIN; fraction = lerp(0.03, 0.06, t) }
                else { outcome = Outcome.CONTESTED_LOSS; fraction = -lerp(0.01, 0.02, t) }
            }
            else -> {
                // Overmatched. Even a far stronger fighter can be beaten: the chance starts at
                // upsetChance at 1.5x and shrinks with the gap, but a louder scream keeps it alive.
                if (random.nextDouble() < pUpset(r, mult)) {
                    outcome = Outcome.UPSET_WIN
                    // Beating someone 1.5x stronger pays 8%; a 4.5x giant pays 15%.
                    fraction = lerp(0.08, 0.15, ((r - 1.5) / 3.0).coerceIn(0.0, 1.0))
                    notes.add("Upset! You beat a fighter ${"%.1f".format(r)}x your power")
                } else {
                outcome = Outcome.OVERMATCHED_LOSS; fraction = -0.02
                val braveCount = s.scans.count { it.outcome == Outcome.OVERMATCHED_LOSS } + 1
                if (braveCount % 3 == 0) { healing += 1; notes.add("Brave reward: +1 healing item") }
                else notes.add("Brave: ${3 - braveCount % 3} more stand(s) until a healing item")
                }
            }
        }

        var change = w.bp * fraction
        if (change > 0) {
            if (s.records.comebackFightsLeft > 0) { change *= 2; notes.add("Retreat training: gain doubled") }
            change = max(change, w.bp * f.minGain)
        } else {
            if (isNovice()) { change = 0.0; notes.add("Novice protection: no loss for your first ${f.noviceDays} days") }
            val capLeft = w.bp * f.dailyLossCap - s.records.lossToday
            if (change < 0 && -change > capLeft) { change = -max(0.0, capLeft); notes.add("Daily loss cap reached") }
            val floor = config.rankFor(w.bp).minBp
            if (w.bp + change < floor) { change = floor - w.bp; notes.add("Rank floor protects your BP") }
        }
        val bpAfter = w.bp + change
        val lossApplied = if (change < 0) -change else 0.0

        val record = ScanRecord(System.currentTimeMillis(), targetPower, r, mult, outcome, change, bpAfter)
        val comebackLeft = if (change > 0 && s.records.comebackFightsLeft > 0) s.records.comebackFightsLeft - 1 else s.records.comebackFightsLeft
        mutate { cur ->
            cur.copy(
                warrior = cur.warrior.copy(bp = bpAfter, stamina = max(0, cur.warrior.stamina - 1), healingItems = healing,
                    staminaUpdatedAt = if (cur.warrior.stamina >= f.staminaMax) System.currentTimeMillis() else cur.warrior.staminaUpdatedAt),
                scans = cur.scans + record,
                records = cur.records.copy(
                    totalFights = cur.records.totalFights + 1, totalScans = cur.records.totalScans + 1,
                    lastFightDay = todayKey(), lossToday = cur.records.lossToday + lossApplied, lossDay = todayKey(),
                    comebackFightsLeft = comebackLeft
                )
            )
        }
        val unlocked = unlockTiers()
        val rankUp = config.rankIndex(bpAfter) > rankBefore
        if (rankUp) checkRadarLevel()
        val label = when (outcome) {
            Outcome.WIN_TOO_WEAK -> "Win: too weak"
            Outcome.WIN -> "Win"
            Outcome.CONTESTED_WIN -> "Contested win"
            Outcome.CONTESTED_LOSS -> "Contested loss"
            Outcome.OVERMATCHED_LOSS -> "Overmatched"
            Outcome.UPSET_WIN -> "Upset win"
            Outcome.LOSS_HEALED -> "Healed"
        }
        return FightResult(outcome, r, mult, p, w.bp, bpAfter, change, label, notes, change < 0 && healing > 0, rankUp, unlocked)
    }

    /** A healing item cancels the most recent loss. */
    fun healLastLoss(): Boolean {
        val s = current
        val last = s.scans.lastOrNull() ?: return false
        if (last.bpChange >= 0 || s.warrior.healingItems <= 0) return false
        mutate { cur ->
            val fixed = last.copy(outcome = Outcome.LOSS_HEALED, bpChange = 0.0, bpAfter = last.bpAfter - last.bpChange)
            cur.copy(
                warrior = cur.warrior.copy(bp = cur.warrior.bp - last.bpChange, healingItems = cur.warrior.healingItems - 1),
                scans = cur.scans.dropLast(1) + fixed,
                records = cur.records.copy(lossToday = max(0.0, cur.records.lossToday + last.bpChange))
            )
        }
        return true
    }

    private fun lerp(a: Double, b: Double, t: Double) = a + (b - a) * t.coerceIn(0.0, 1.0)

    /** Tiers unlock permanently as BP grows. Returns the newly unlocked tier, if any. */
    fun unlockTiers(): Tier? {
        val w = current.warrior
        val earned = config.tiers.lastOrNull { w.bp >= it.unlockBp } ?: config.tiers.first()
        if (earned.id > w.unlockedTier) {
            mutate { it.copy(warrior = it.warrior.copy(unlockedTier = earned.id)) }
            return earned
        }
        return null
    }

    fun checkRadarLevel() {
        val s = current
        var level = s.warrior.radarLevel
        if (level < 2 && config.rankIndex(s.warrior.bp) >= 1) level = 2
        if (level < 3 && s.wishes.isNotEmpty()) level = 3
        if (level != s.warrior.radarLevel) mutate { it.copy(warrior = it.warrior.copy(radarLevel = level)) }
    }

    // ---------- Orbs ----------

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
        return true
    }

    fun wishAvailable(region: String, cycle: String): Boolean =
        claimsFor(region, cycle).size >= 7 && current.wishes.none { it.cycle == "$region/$cycle" }

    fun makeWish(region: String, cycle: String, reward: String) {
        mutate { s ->
            var w = s.warrior
            when (reward) {
                "boost" -> w = w.copy(bp = w.bp * (1 + config.hooks.wishBoost))
                "aura" -> w = w.copy(cosmetics = (w.cosmetics + "aura_wish_${s.wishes.size + 1}").distinct(), auraSkin = "wish")
                "lens" -> w = w.copy(cosmetics = (w.cosmetics + "lens_wish_${s.wishes.size + 1}").distinct(), lensSkin = "wish")
                "healing" -> w = w.copy(healingItems = w.healingItems + 3)
                "shield" -> w = w.copy(streakShields = w.streakShields + 1)
                "radar" -> w = w.copy(radarLevel = min(4, w.radarLevel + 1))
            }
            s.copy(warrior = w, wishes = s.wishes + Wish(System.currentTimeMillis(), "$region/$cycle", reward))
        }
        unlockTiers()
        checkRadarLevel()
    }

    fun reportLocation(label: String) = mutate { s -> s.copy(records = s.records.copy(reportedLocations = s.records.reportedLocations + label)) }

    // ---------- Friends (QR / code duel, no server) ----------

    /** A duel code carries the friend's name and BP plus a checksum. Both people are together in person. */
    fun myDuelCode(): String {
        val w = current.warrior
        val name = w.name.replace("|", "").take(16)
        val bp = w.bp.toLong()
        return "AURA|$name|$bp|${checksum("$name|$bp")}"
    }

    fun parseDuelCode(code: String): Friend? {
        val parts = code.trim().split("|")
        if (parts.size != 4 || parts[0] != "AURA") return null
        val bp = parts[2].toLongOrNull() ?: return null
        if (checksum("${parts[1]}|$bp") != parts[3]) return null
        return Friend(parts[1], bp.toDouble(), "", 0)
    }

    fun friendDuel(friend: Friend, multiplier: Double): FightResult? {
        val result = fight(friend.bp, multiplier) ?: return null
        mutate { s ->
            val others = s.friends.filter { it.name != friend.name }
            s.copy(friends = others + friend.copy(lastDuel = result.label, time = System.currentTimeMillis()))
        }
        return result
    }

    private fun checksum(text: String): String {
        var h = 7L
        for (c in text) h = (h * 31 + c.code) % 1_000_003L
        return abs(h).toString(36)
    }

    // ---------- Notifications ----------

    fun canNotifyToday(): Boolean = current.settings.notificationsOn && current.records.lastNotificationDay != todayKey()
    fun markNotified() = mutate { s -> s.copy(records = s.records.copy(lastNotificationDay = todayKey())) }

    // ---------- Data control ----------

    fun exportJson(): String = store.export()
    fun importJson(text: String): Boolean {
        val parsed = store.import(text) ?: return false
        mutate { parsed }
        return true
    }
    fun reset() {
        store.wipe()
        _state.value = GameState()
        store.save(_state.value)
    }
}
