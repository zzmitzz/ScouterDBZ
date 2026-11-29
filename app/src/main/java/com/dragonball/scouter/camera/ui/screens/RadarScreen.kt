package com.dragonball.scouter.camera.ui.screens

import android.Manifest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.AuraApp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.Screen
import com.dragonball.scouter.camera.audio.Haptics
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.core.GameState
import com.dragonball.scouter.camera.core.RadarConfig
import com.dragonball.scouter.camera.radar.Geo
import com.dragonball.scouter.camera.radar.Orb
import com.dragonball.scouter.camera.radar.RadarOrb
import com.dragonball.scouter.camera.sensors.Fix
import com.dragonball.scouter.camera.sensors.LocationSource
import com.dragonball.scouter.camera.sensors.hasLocationPermission
import com.dragonball.scouter.camera.sensors.rememberHeading
import com.dragonball.scouter.camera.ui.components.DragonBall
import com.dragonball.scouter.camera.ui.components.DragonBallRow
import com.dragonball.scouter.camera.ui.components.Label
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.SaiyanTitle
import com.dragonball.scouter.camera.ui.components.drawDragonBall
import com.dragonball.scouter.camera.ui.components.drawStar
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiBlue
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.NavyLine
import com.dragonball.scouter.camera.ui.theme.NavyPanel
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.RadarGreen
import com.dragonball.scouter.camera.ui.theme.RadarGreenDark
import com.dragonball.scouter.camera.ui.theme.RadarGrid
import com.dragonball.scouter.camera.ui.theme.ReticleRed
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SkyBrush
import com.dragonball.scouter.camera.ui.theme.SpaceBrush
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** "I am in a safe place" is asked once per app process (one play session). */
private val safePlaceConfirmed = mutableStateOf(false)

private const val HISTORY_SIZE = 8
private const val HOT_METERS = 100.0

// Device and hand art.
private val Skin = Color(0xFFF7CDA4)
private val SkinShade = Color(0xFFE2A57A)
private val InkLine = Color(0xFF2A1C16)
private val CaseShade = Color(0xFFD6D1C8)
private val CaseLine = Color(0xFF2B2B35)
private val Bezel = Color(0xFFB9BEC7)
private val ButtonRed = Color(0xFFE0302F)
private val ButtonRedDark = Color(0xFF9E1B1B)
private val Silver = Color(0xFFC9CED6)
private val ScreenLight = Color(0xFF4BE48A)
private val ScreenMid = Color(0xFF1FA855)
private val SweepLight = Color(0xFFD4FFE2)

private val LOCK_HINTS = listOf("", "Level 2 at rank Fighter", "Level 3 after 7 Dragon Balls", "Level 4 wish reward")

@Composable
fun RadarScreen() {
    val gs by Game.state.collectAsState()
    Column(Modifier.fillMaxSize().background(SpaceBrush)) {
        RadarTopBar()
        if (!gs.settings.safetyAccepted) SafetyNotice() else RadarGate()
    }
}

@Composable
private fun RadarTopBar() {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = { Nav.pop() }) { Text("‹", color = GiOrange, style = MaterialTheme.typography.headlineMedium) }
        SaiyanTitle("DRAGON RADAR", fontSize = 30.sp)
    }
}

// ---------------------------------------------------------------- gates

@Composable
private fun SafetyNotice() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelCard(accent = SaiyanGold) {
            Text("Before you hunt", style = MaterialTheme.typography.titleLarge, color = SaiyanGold)
            Spacer(Modifier.height(8.dp))
            Text("Dragon Balls hide at real places near you. Stay safe while you look for them:", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(10.dp))
            listOf(
                "Only go to public places.",
                "Never use the radar while driving or riding.",
                "Do not enter private property or closed areas.",
                "Look up from the phone. Watch for traffic and people."
            ).forEach { Text("▸ $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { Game.updateSettings { it.copy(safetyAccepted = true) } },
                colors = ButtonDefaults.buttonColors(containerColor = GiOrange, contentColor = Navy),
                modifier = Modifier.fillMaxWidth()
            ) { Text("I understand", fontFamily = Bangers, fontSize = 20.sp) }
        }
    }
}

@Composable
private fun RadarGate() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(hasLocationPermission(context)) }
    var asked by remember { mutableStateOf(false) }
    // Android 12+ ignores a request for precise location unless approximate is requested with it.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = hasLocationPermission(context)
        asked = true
    }
    if (granted) {
        RadarLive()
    } else {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            PanelCard(accent = GiOrange) {
                Text("Location needed", style = MaterialTheme.typography.titleLarge, color = GiOrange)
                Spacer(Modifier.height(8.dp))
                Text(
                    "The radar uses your precise location to show how far the Dragon Balls are and to check that you are really standing next to one when you collect it. " +
                        "GPS runs only while this screen is open, and your position never leaves the phone.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (asked) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Precise location was not granted. Approximate location is not enough to collect Dragon Balls. You can allow it in the system app settings.",
                        style = MaterialTheme.typography.bodyMedium, color = ReticleRed
                    )
                }
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) },
                    colors = ButtonDefaults.buttonColors(containerColor = GiOrange, contentColor = Navy),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Turn on the radar", fontFamily = Bangers, fontSize = 20.sp) }
            }
        }
    }
}

// ---------------------------------------------------------------- live radar

@Composable
private fun RadarLive() {
    val context = LocalContext.current
    val app = context.applicationContext as AuraApp
    val orbs = app.orbs
    val haptics = app.haptics
    val cfg = Game.config.radar
    val gs by Game.state.collectAsState()
    val heading = rememberHeading()
    val scope = rememberCoroutineScope()

    // Location: 1 Hz GPS only while this screen is composed.
    var fix by remember { mutableStateOf<Fix?>(null) }
    val history = remember { mutableStateListOf<Fix>() }
    DisposableEffect(Unit) {
        val src = LocationSource(context) { f ->
            val cur = fix
            // Several providers report; prefer the sharper one unless the current fix is getting old.
            val take = cur == null || f.accuracy <= cur.accuracy * 1.5f || f.time - cur.time > 3_000L
            if (take) {
                fix = f
                history.add(f)
                while (history.size > HISTORY_SIZE) history.removeAt(0)
            }
        }
        src.start()
        onDispose { src.stop() }
    }
    LaunchedEffect(Unit) { Game.checkRadarLevel() }

    // Range / zoom.
    val ranges = cfg.rangesMeters
    val unlocked = gs.warrior.radarLevel.coerceIn(1, ranges.size)
    var rangeIdx by remember { mutableIntStateOf(0) }
    val idx = rangeIdx.coerceIn(0, unlocked - 1)
    val range = ranges[idx]

    // Region, cycle, claims, orbs.
    val f = fix
    val region: String? = f?.let { orbs.regionId(it.lat, it.lon) }
    val cycle = remember { orbs.cycleId() }
    val claimed = remember(gs.claims, region, cycle) { if (region == null) emptySet() else Game.claimsFor(region, cycle) }
    // Heading 0 here: bearings stay absolute (for the N/NE list); the canvas subtracts the live heading each frame.
    val all: List<RadarOrb> = remember(f, claimed) {
        if (f == null) emptyList() else orbs.radarView(f.lat, f.lon, 0.0, Double.MAX_VALUE, claimed).sortedBy { it.distanceMeters }
    }
    val inRange = remember(all, range) { all.filter { it.distanceMeters <= range } }
    val pack = remember(f?.lat, f?.lon) { f?.let { orbs.packFor(it.lat, it.lon) } }
    val nearestUnclaimed = all.firstOrNull { !it.claimed }
    val locked = f != null && f.speed > cfg.walkingPaceLockMps
    val target = nearestUnclaimed?.takeIf { it.distanceMeters <= cfg.collectRadiusMeters }

    // Sweep clock, pings and hot/cold haptics.
    val sweep = remember { mutableFloatStateOf(0f) }
    val nearestD = rememberUpdatedState(nearestUnclaimed?.distanceMeters)
    val rangeState = rememberUpdatedState(range)
    LaunchedEffect(Unit) {
        val t0 = withFrameMillis { it }
        var lastCycle = -1L
        var halfDone = false
        while (true) {
            val t = withFrameMillis { it } - t0
            val c = t / cfg.sweepMs
            val p = (t % cfg.sweepMs).toFloat() / cfg.sweepMs
            sweep.floatValue = p
            if (c != lastCycle) {
                lastCycle = c
                halfDone = false
                val d = nearestD.value
                val closeness = if (d == null) 0.0 else (1.0 - d / rangeState.value).coerceIn(0.0, 1.0)
                Synth.radarPing(closeness)
                haptics.tick()
            } else if (!halfDone && p >= 0.5f) {
                halfDone = true
                val d = nearestD.value
                if (d != null && d < HOT_METERS) haptics.tick()
            }
        }
    }

    // Collect state.
    val charge = remember { mutableFloatStateOf(0f) }
    val burst = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var messageGood by remember { mutableStateOf(false) }
    val fixState = rememberUpdatedState(fix)
    val targetState = rememberUpdatedState(target)
    val regionState = rememberUpdatedState(region)
    val canHold = target != null && !locked && safePlaceConfirmed.value
    val canHoldState = rememberUpdatedState(canHold)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)
    ) {
        // Status chip.
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                f == null -> Chip("Searching for signal…", Mist)
                pack == null -> Chip("No signal here yet", SaiyanGold)
                else -> Chip("◉ ${pack.city}", RadarGreen)
            }
        }

        // The hand-held device.
        DeviceStage(
            rangeLabel = fmtRange(range),
            onRange = {
                haptics.click()
                if (unlocked <= 1) {
                    message = "Range locked: ${LOCK_HINTS[1]}"; messageGood = false
                } else rangeIdx = (idx + 1) % unlocked
            }
        ) { mod ->
            RadarDisplay(
                modifier = mod,
                blips = inRange,
                range = range,
                heading = heading,
                sweep = sweep,
                burst = { burst.value },
                overlay = when {
                    f == null -> "SEARCHING…"
                    locked -> "LOCKED: slow to walking pace"
                    else -> null
                }
            )
        }

        // Progress: the seven balls for this cycle.
        Column(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            DragonBallRow(collected = claimed, size = 32.dp)
            Spacer(Modifier.height(4.dp))
            Text(
                "${claimed.size} / 7 DRAGON BALLS  ·  SCATTER AGAIN ${cycleEndLabel(cycle).uppercase()}",
                fontFamily = Orbitron, fontSize = 10.sp, letterSpacing = 1.sp, color = Mist,
                textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        // Tiny position readout (useful when moving the emulator location).
        if (f != null) {
            Text(
                "%.5f, %.5f  ±%d m  %s".format(Locale.US, f.lat, f.lon, f.accuracy.roundToInt(), if (f.mock) "MOCK" else f.provider),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
        // Lock hints for zoom levels above the current radar level.
        if (unlocked < ranges.size) {
            Text(
                (unlocked until ranges.size).joinToString("  ·  ") { "${fmtRange(ranges[it])}: ${LOCK_HINTS.getOrElse(it) { "locked" }}" },
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp)
            )
        }

        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Wish.
            if (region != null && Game.wishAvailable(region, cycle)) {
                val glow by rememberInfiniteTransition(label = "wish").animateFloat(
                    0.45f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "wishGlow"
                )
                Button(
                    onClick = { Nav.push(Screen.Wish(region, cycle)) },
                    colors = ButtonDefaults.buttonColors(containerColor = SaiyanGold, contentColor = Navy),
                    modifier = Modifier.fillMaxWidth().height(58.dp)
                        .border(3.dp, GiOrange.copy(alpha = glow), RoundedCornerShape(29.dp))
                ) { Text("Shenron awaits: make your wish", fontFamily = Bangers, fontSize = 21.sp, letterSpacing = 1.sp) }
            }

            // Collect.
            if (target != null) {
                PanelCard(accent = SaiyanGold) {
                    Label("Dragon Ball ${target.orb.number} is here", SaiyanGold)
                    Text(target.orb.name, fontFamily = Bangers, fontSize = 22.sp, color = Cream)
                    Spacer(Modifier.height(8.dp))
                    if (!safePlaceConfirmed.value) {
                        Row(
                            Modifier.fillMaxWidth().clickable { safePlaceConfirmed.value = true },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = safePlaceConfirmed.value,
                                onCheckedChange = { safePlaceConfirmed.value = it },
                                colors = CheckboxDefaults.colors(checkedColor = GiOrange, checkmarkColor = Navy)
                            )
                            Text("I am in a safe place", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (locked) {
                        Text("Slow down to walking pace to collect.", color = ReticleRed, style = MaterialTheme.typography.bodyMedium)
                    }
                    Box(Modifier.fillMaxWidth().padding(top = 6.dp), contentAlignment = Alignment.Center) {
                        HoldButton(
                            enabled = canHold,
                            stars = target.orb.stars,
                            charge = charge,
                            holding = holding,
                            modifier = Modifier.pointerInput(Unit) {
                                detectTapGestures(onPress = press@{
                                    val t = targetState.value
                                    val r = regionState.value
                                    if (!canHoldState.value || t == null || r == null || holding) return@press
                                    holding = true
                                    message = null
                                    val job = scope.launch {
                                        val samples = chargeAndSample(cfg, charge, haptics) { fixState.value }
                                        val reason = checkClaim(samples, history.toList(), t.orb, cfg, Game.current, System.currentTimeMillis())
                                        charge.floatValue = 0f
                                        if (reason == null) {
                                            val last = samples.last()!!
                                            val ok = Game.claimOrb(r, cycle, t.orb.number, "ok", last.lat, last.lon)
                                            if (ok) {
                                                Synth.collect()
                                                haptics.thud()
                                                val count = Game.claimsFor(r, cycle).size
                                                message = "Dragon Ball ${t.orb.number} collected! $count / 7"
                                                messageGood = true
                                                scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(1100)); burst.snapTo(0f) }
                                            } else {
                                                message = "You already have this Dragon Ball for this cycle."
                                                messageGood = false
                                            }
                                        } else {
                                            haptics.click()
                                            message = reason
                                            messageGood = false
                                        }
                                    }
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        if (job.isActive) {
                                            job.cancel()
                                            charge.floatValue = 0f
                                            message = "Keep holding for the full ${cfg.collectHoldMs / 1000} seconds."
                                            messageGood = false
                                        }
                                        holding = false
                                    }
                                })
                            }
                        )
                    }
                }
            } else if (nearestUnclaimed != null) {
                Text(
                    "Get within ${cfg.collectRadiusMeters.roundToInt()} m of a Dragon Ball to collect it. Nearest: ${fmtDist(nearestUnclaimed.distanceMeters)} ${compass(nearestUnclaimed.bearingDeg)}.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (f != null && claimed.size >= 7) {
                Text("All seven Dragon Balls collected this cycle.", fontFamily = Bangers, fontSize = 20.sp, color = SaiyanGold)
            }

            message?.let {
                Text(
                    it,
                    color = if (messageGood) SaiyanGold else ReticleRed,
                    fontFamily = if (messageGood) Bangers else null,
                    fontSize = if (messageGood) 22.sp else 14.sp,
                    fontWeight = if (messageGood) FontWeight.Normal else FontWeight.SemiBold
                )
            }

            // Training mode explanation.
            if (f != null && pack == null) {
                PanelCard(accent = GiOrange) {
                    Text("Training mode", style = MaterialTheme.typography.titleLarge, color = GiOrange)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "No Dragon Ball pack covers this area yet, so the radar runs in training mode: seven practice Dragon Balls placed around where you first opened the radar this week. They work exactly like real ones, so you can still collect all seven and summon Shenron.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            // Dragon Ball list.
            if (f != null) {
                PanelCard(accent = GiOrange) {
                    Text("Dragon Balls within ${fmtRange(range)}", style = MaterialTheme.typography.titleLarge, color = GiOrange)
                    Spacer(Modifier.height(6.dp))
                    if (inRange.isEmpty()) {
                        val n = all.firstOrNull()
                        Text(
                            if (n == null) "No Dragon Balls found." else "None in range. Nearest is ${fmtDist(n.distanceMeters)} away. Widen the range with the red button on the radar.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    inRange.forEach { ro -> OrbRow(ro) }
                }
                all.firstOrNull()?.let { nearest ->
                    TextButton(onClick = {
                        Game.reportLocation("${nearest.orb.name} @ ${nearest.orb.lat},${nearest.orb.lon}")
                        Toast.makeText(context, "Thanks. We will review this spot.", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("Report this location (${nearest.orb.name})", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- collect logic

/** Charges the hold ring over collectHoldMs and samples the latest fix collectSamples times. Cancelled if the finger lifts. */
private suspend fun chargeAndSample(cfg: RadarConfig, charge: MutableFloatState, haptics: Haptics, latest: () -> Fix?): List<Fix?> {
    val hold = cfg.collectHoldMs.coerceAtLeast(1L)
    val n = cfg.collectSamples.coerceAtLeast(1)
    val samples = ArrayList<Fix?>(n)
    val t0 = withFrameMillis { it }
    var next = 1
    while (true) {
        val el = withFrameMillis { it } - t0
        charge.floatValue = (el.toFloat() / hold).coerceIn(0f, 1f)
        while (next <= n && el >= hold * next / n) {
            samples.add(latest())
            Synth.chargeTick(next.toDouble() / n)
            haptics.tick()
            next++
        }
        if (el >= hold) break
    }
    return samples
}

/** Returns null when every check passes, otherwise a plain-language reason. */
private fun checkClaim(samples: List<Fix?>, recent: List<Fix>, orb: Orb, cfg: RadarConfig, s: GameState, now: Long): String? {
    if (samples.isEmpty() || samples.any { it == null }) return "Lost the GPS signal while holding. Try again in the open."
    val fixes = samples.filterNotNull()
    if (fixes.any { it.mock } || recent.any { it.mock }) return "A simulated location app is active. Turn it off to collect Dragon Balls."
    val worst = fixes.maxOf { it.accuracy }
    if (worst > cfg.maxAccuracyMeters) return "GPS is too fuzzy (±${worst.roundToInt()} m, needs ±${cfg.maxAccuracyMeters.roundToInt()} m). Step away from buildings and try again."
    val far = fixes.maxOf { Geo.distanceMeters(it.lat, it.lon, orb.lat, orb.lon) }
    if (far > cfg.collectRadiusMeters) return "You drifted ${far.roundToInt()} m from the Dragon Ball. Stay within ${cfg.collectRadiusMeters.roundToInt()} m while holding."
    if (now < s.lastSeenClock - 60_000L) return "The phone clock moved backwards. Turn on automatic date and time."
    if (s.lastClaimTime > 0L && !s.lastClaimLat.isNaN() && !s.lastClaimLon.isNaN()) {
        val last = fixes.last()
        val dist = Geo.distanceMeters(s.lastClaimLat, s.lastClaimLon, last.lat, last.lon)
        val secs = ((now - s.lastClaimTime) / 1000.0).coerceAtLeast(1.0)
        val speed = dist / secs
        if (speed >= cfg.maxSpeedMps) {
            return "You covered ${fmtDist(dist)} since your last Dragon Ball, faster than travelling on foot allows. Wait a while and try again."
        }
    }
    return null
}

// ---------------------------------------------------------------- UI pieces

@Composable
private fun Chip(text: String, color: Color) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(20.dp)).background(NavyPanel).border(1.5.dp, color.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        color = color, style = MaterialTheme.typography.labelSmall
    )
}

@Composable
private fun OrbRow(ro: RadarOrb) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        DragonBall(ro.orb.stars, 28.dp, dim = ro.claimed)
        Spacer(Modifier.width(10.dp))
        Text(
            ro.orb.name, fontFamily = Bangers, fontSize = 18.sp, letterSpacing = 0.5.sp, maxLines = 1,
            color = if (ro.claimed) MaterialTheme.colorScheme.onSurfaceVariant else Cream,
            modifier = Modifier.weight(1f)
        )
        Text(
            if (ro.claimed) "✓ COLLECTED" else "${fmtDist(ro.distanceMeters)} ${compass(ro.bearingDeg)}",
            fontFamily = Orbitron, fontSize = 11.sp, letterSpacing = 1.sp,
            color = if (ro.claimed) RadarGreen else SaiyanGold
        )
    }
}

/** A big dragon ball to press and hold; its golden glow grows with the charge ring. */
@Composable
private fun HoldButton(enabled: Boolean, stars: Int, charge: State<Float>, holding: Boolean, modifier: Modifier) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier.size(170.dp).scale(if (holding) 0.95f else 1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val c = charge.value
                val ballR = size.minDimension * 0.25f
                val ringR = size.minDimension * 0.36f
                val stroke = 7.dp.toPx()
                drawCircle(NavyLine, ringR, center, style = Stroke(stroke))
                if (c > 0f) {
                    drawArc(
                        SaiyanGold, -90f, 360f * c, useCenter = false,
                        topLeft = Offset(center.x - ringR, center.y - ringR), size = Size(ringR * 2, ringR * 2),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                drawDragonBall(center, ballR * (1f + 0.08f * c), stars, dim = !enabled, glow = if (enabled) 0.3f + 0.7f * c else 0f)
            }
        }
        Text(
            "HOLD TO COLLECT", fontFamily = Bangers, fontSize = 22.sp, letterSpacing = 1.5.sp,
            color = if (enabled) SaiyanGold else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Sky backdrop plus a cartoon hand holding the classic Dragon Radar. `screen` renders the round display. */
@Composable
private fun DeviceStage(rangeLabel: String, onRange: () -> Unit, screen: @Composable (Modifier) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().height(440.dp)) {
        val w = maxWidth
        val h = maxHeight
        val bodyW = minOf(w * 0.72f, 300.dp)
        val bodyH = bodyW * 1.04f
        val cx = w / 2
        val cy = h * 0.52f
        val screenD = bodyW * 0.8f
        val screenCy = cy - bodyH * 0.03f
        val top = cy - bodyH / 2
        val btnD = bodyW * 0.2f
        Canvas(Modifier.fillMaxSize()) {
            drawStage(cx.toPx(), cy.toPx(), bodyW.toPx(), bodyH.toPx(), screenCy.toPx(), screenD.toPx() / 2f, btnD.toPx() / 2f)
        }
        screen(Modifier.offset(x = cx - screenD / 2, y = screenCy - screenD / 2).size(screenD).clip(CircleShape))
        // Range button: the red button on top of the radar.
        val btnCy = top - btnD * 0.175f
        Box(
            Modifier.offset(x = cx - btnD / 2 - 10.dp, y = btnCy - btnD / 2 - 10.dp).size(btnD + 20.dp)
                .clip(CircleShape).clickable { onRange() }
        )
        Text(
            "RANGE", fontFamily = Orbitron, fontSize = 10.sp, letterSpacing = 1.5.sp, color = Navy, textAlign = TextAlign.Center,
            modifier = Modifier.offset(x = cx - 40.dp, y = btnCy - btnD / 2 - 16.dp).width(80.dp)
        )
        Text(
            rangeLabel, fontFamily = Orbitron, fontSize = 13.sp, letterSpacing = 1.sp, color = CaseLine, textAlign = TextAlign.Center,
            modifier = Modifier.offset(x = cx - 60.dp, y = screenCy + screenD / 2 + 7.dp).width(120.dp)
        )
    }
}

private fun DrawScope.drawCloud(c: Offset, s: Float) {
    val col = Color(0xFFFDFEFF)
    drawCircle(col, s * 0.55f, Offset(c.x - s * 0.6f, c.y + s * 0.1f))
    drawCircle(col, s * 0.78f, Offset(c.x, c.y - s * 0.12f))
    drawCircle(col, s * 0.5f, Offset(c.x + s * 0.68f, c.y + s * 0.15f))
    drawRoundRect(col, Offset(c.x - s * 1.15f, c.y + s * 0.05f), Size(s * 2.3f, s * 0.6f), CornerRadius(s * 0.3f, s * 0.3f))
}

/** Filled shape with a dark cartoon outline. */
private fun DrawScope.inkRoundRect(fill: Color, tl: Offset, sz: Size, r: Float, line: Float) {
    drawRoundRect(fill, tl, sz, CornerRadius(r, r))
    drawRoundRect(InkLine, tl, sz, CornerRadius(r, r), style = Stroke(line))
}

private fun DrawScope.drawStage(cx: Float, cy: Float, bodyW: Float, bodyH: Float, screenCy: Float, screenR: Float, btnR: Float) {
    val w = size.width
    val h = size.height
    val line = 2.5.dp.toPx()

    // Daytime sky with a couple of soft clouds, fading into the page at the bottom.
    drawRect(SkyBrush)
    drawCloud(Offset(w * 0.17f, h * 0.13f), w * 0.08f)
    drawCloud(Offset(w * 0.84f, h * 0.27f), w * 0.065f)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Navy), h * 0.8f, h), Offset(0f, h * 0.8f), Size(w, h * 0.2f))

    val left = cx - bodyW / 2
    val top = cy - bodyH / 2
    val right = cx + bodyW / 2
    val bottom = cy + bodyH / 2

    // Wrist with a blue wristband, and the palm behind the device.
    val wristW = bodyW * 0.4f
    val wristTop = bottom - bodyH * 0.1f
    drawRect(Skin, Offset(cx - wristW / 2, wristTop), Size(wristW, h - wristTop))
    drawRect(SkinShade, Offset(cx + wristW / 2 - wristW * 0.18f, wristTop), Size(wristW * 0.18f, h - wristTop))
    drawLine(InkLine, Offset(cx - wristW / 2, wristTop), Offset(cx - wristW / 2, h), line)
    drawLine(InkLine, Offset(cx + wristW / 2, wristTop), Offset(cx + wristW / 2, h), line)
    val bandTop = h - 30.dp.toPx()
    inkRoundRect(GiBlue, Offset(cx - wristW / 2 - 6.dp.toPx(), bandTop), Size(wristW + 12.dp.toPx(), 40.dp.toPx()), 6.dp.toPx(), line)
    val palmTl = Offset(cx - bodyW * 0.44f, bottom - bodyH * 0.36f)
    val palmSz = Size(bodyW * 0.88f, bodyH * 0.5f)
    drawOval(Skin, palmTl, palmSz)
    drawOval(InkLine, palmTl, palmSz, style = Stroke(line))

    // Antenna nub and the red range button (drawn first so the casing overlaps their base).
    val nx = cx + bodyW * 0.2f
    inkRoundRect(Silver, Offset(nx - 3.5.dp.toPx(), top - 13.dp.toPx()), Size(7.dp.toPx(), 18.dp.toPx()), 3.dp.toPx(), 2.dp.toPx())
    drawCircle(Silver, 5.dp.toPx(), Offset(nx, top - 14.dp.toPx()))
    drawCircle(CaseLine, 5.dp.toPx(), Offset(nx, top - 14.dp.toPx()), style = Stroke(2.dp.toPx()))
    val bc = Offset(cx, top - btnR * 0.35f)
    inkRoundRect(Silver, Offset(cx - btnR * 0.6f, top - btnR * 0.5f), Size(btnR * 1.2f, btnR * 0.9f), btnR * 0.15f, 2.dp.toPx())
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFFF8A80), ButtonRed, ButtonRedDark), Offset(bc.x - btnR * 0.3f, bc.y - btnR * 0.35f), btnR * 1.4f),
        btnR, bc
    )
    drawCircle(CaseLine, btnR, bc, style = Stroke(line))
    drawCircle(Color.White.copy(alpha = 0.75f), btnR * 0.22f, Offset(bc.x - btnR * 0.35f, bc.y - btnR * 0.4f))

    // Casing: cream with light grey shading toward the lower right and a dark outline.
    val corner = CornerRadius(bodyW * 0.3f, bodyW * 0.3f)
    drawRoundRect(Color.Black.copy(alpha = 0.22f), Offset(left + 5.dp.toPx(), top + 8.dp.toPx()), Size(bodyW, bodyH), corner)
    drawRoundRect(
        Brush.linearGradient(listOf(Cream, Color(0xFFF3EDE3), CaseShade), start = Offset(left, top), end = Offset(right, bottom)),
        Offset(left, top), Size(bodyW, bodyH), corner
    )
    drawRoundRect(
        Color.White.copy(alpha = 0.7f), Offset(left + bodyW * 0.14f, top + bodyH * 0.035f), Size(bodyW * 0.34f, bodyH * 0.045f),
        CornerRadius(bodyH * 0.03f, bodyH * 0.03f)
    )
    drawRoundRect(CaseLine, Offset(left, top), Size(bodyW, bodyH), corner, style = Stroke(3.dp.toPx()))

    // Bezel ring around the screen.
    val sc = Offset(cx, screenCy)
    drawCircle(Bezel, screenR * 1.09f, sc)
    drawCircle(CaseLine, screenR * 1.09f, sc, style = Stroke(line))
    drawCircle(Color(0xFF0F2A18), screenR * 1.02f, sc)

    // Thumb over the left edge.
    val thumbPivot = Offset(left, cy + bodyH * 0.22f)
    rotate(18f, pivot = thumbPivot) {
        val tw = bodyW * 0.15f
        val th = bodyH * 0.34f
        val tl = Offset(left - bodyW * 0.08f, cy + bodyH * 0.02f)
        inkRoundRect(Skin, tl, Size(tw, th), tw / 2, line)
        // Nail.
        val nail = Offset(tl.x + tw * 0.28f, tl.y + tw * 0.18f)
        drawRoundRect(Color(0xFFFFE3CF), nail, Size(tw * 0.48f, tw * 0.42f), CornerRadius(tw * 0.2f, tw * 0.2f))
        drawRoundRect(SkinShade, nail, Size(tw * 0.48f, tw * 0.42f), CornerRadius(tw * 0.2f, tw * 0.2f), style = Stroke(1.dp.toPx()))
    }
    // Four fingers curling over the right edge.
    for (i in 0 until 4) {
        val fy = cy - bodyH * 0.12f + i * bodyH * 0.13f
        val fw = bodyW * (0.17f - i * 0.01f)
        val fh = bodyH * 0.12f
        inkRoundRect(Skin, Offset(right - bodyW * 0.07f, fy), Size(fw, fh), fh / 2, line)
    }
}

/** The round green glass screen: rotating grid, sweep ring, dragon ball blips, the user's triangle and the collect burst. */
@Composable
private fun RadarDisplay(
    modifier: Modifier,
    blips: List<RadarOrb>,
    range: Double,
    heading: State<Float>,
    sweep: State<Float>,
    burst: () -> Float,
    overlay: String?
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val d = size.minDimension
            val r = d / 2
            val c = center
            val hdg = heading.value
            val p = sweep.value
            drawCircle(Brush.radialGradient(listOf(ScreenLight, ScreenMid, RadarGreenDark), c, r), r, c)

            // Grid turns with the compass so "up" is where the phone points.
            val gridW = 1.2.dp.toPx()
            rotate(-hdg, pivot = c) {
                for (i in 1..5) {
                    val o = d * i / 6f
                    drawLine(RadarGrid, Offset(c.x - r, c.y - r + o), Offset(c.x + r, c.y - r + o), gridW)
                    drawLine(RadarGrid, Offset(c.x - r + o, c.y - r), Offset(c.x - r + o, c.y + r), gridW)
                }
                // North notch.
                drawLine(ReticleRed.copy(alpha = 0.85f), Offset(c.x, c.y - r), Offset(c.x, c.y - r + 10.dp.toPx()), 3.dp.toPx())
            }

            // Sweep ring.
            val ringR = p * r
            drawCircle(SweepLight.copy(alpha = 0.14f * (1f - p)), ringR, c)
            drawCircle(SweepLight.copy(alpha = 0.9f * (1f - p)), ringR, c, style = Stroke(2.dp.toPx()))

            // Blips: tiny dragon balls that glow as the sweep passes.
            val blipR = 8.dp.toPx()
            for (b in blips) {
                val theta = Math.toRadians(b.bearingDeg - hdg)
                val rr = (min(b.distanceMeters / range, 1.0) * (r - blipR * 1.4f)).toFloat()
                val bc = Offset(c.x + rr * sin(theta).toFloat(), c.y - rr * cos(theta).toFloat())
                if (b.claimed) {
                    drawDragonBall(bc, blipR * 0.85f, b.orb.stars, dim = true)
                } else {
                    val pulse = (1f - abs(ringR - rr) / (r * 0.15f)).coerceIn(0f, 1f)
                    drawDragonBall(bc, blipR * (1f + 0.25f * pulse), b.orb.stars, glow = pulse)
                }
            }

            // The user: red triangle pointing up.
            val tri = Path().apply {
                val s = 9.dp.toPx()
                moveTo(c.x, c.y - s)
                lineTo(c.x + s * 0.75f, c.y + s * 0.7f)
                lineTo(c.x - s * 0.75f, c.y + s * 0.7f)
                close()
            }
            drawPath(tri, ReticleRed)
            drawPath(tri, Color(0xFF5A0D0D), style = Stroke(1.dp.toPx()))

            // Collect burst: a gold ring and sparkles flying out.
            val bv = burst()
            if (bv > 0f && bv < 1f) {
                val a = 1f - bv
                drawCircle(SaiyanGold.copy(alpha = 0.5f * a), r * bv, c, style = Stroke(6.dp.toPx() * a + 1f))
                val spark = 7.dp.toPx() * (0.5f + a)
                for (k in 0 until 14) {
                    val ang = k * (2 * PI / 14).toFloat() + (k % 2) * 0.2f
                    val dist = r * bv * (0.55f + 0.45f * ((k * 5) % 3) / 2f)
                    val sp = Offset(c.x + dist * cos(ang), c.y + dist * sin(ang))
                    drawStar(sp, spark * (if (k % 3 == 0) 1.2f else 0.8f), (if (k % 2 == 0) SaiyanGold else Color.White).copy(alpha = a))
                }
            }
            // Glass: soft inner edge shadow and a glossy highlight.
            drawCircle(Color.Black.copy(alpha = 0.22f), r * 0.97f, c, style = Stroke(r * 0.06f))
            rotate(-28f, pivot = Offset(c.x - r * 0.35f, c.y - r * 0.55f)) {
                drawOval(
                    Color.White.copy(alpha = 0.28f),
                    Offset(c.x - r * 0.8f, c.y - r * 0.72f), Size(r * 0.9f, r * 0.32f)
                )
            }
            drawCircle(Color.White.copy(alpha = 0.5f), r * 0.05f, Offset(c.x + r * 0.42f, c.y - r * 0.6f))
        }
        Text(
            "GOT IT!",
            fontFamily = Bangers, fontSize = 44.sp, color = SaiyanGold,
            style = TextStyle(shadow = Shadow(Color(0xFF7A2E00), Offset(4f, 4f), 0f)),
            modifier = Modifier.graphicsLayer {
                val b = burst()
                val on = b > 0f && b < 1f
                alpha = if (on) min(1f, b * 6f) * (1f - b * b) else 0f
                val s = 0.6f + 0.7f * min(1f, b * 3f)
                scaleX = s
                scaleY = s
            }
        )
        if (overlay != null) {
            Text(
                overlay,
                Modifier.clip(RoundedCornerShape(8.dp)).background(Navy.copy(alpha = 0.78f)).padding(horizontal = 10.dp, vertical = 6.dp),
                color = if (overlay.startsWith("LOCKED")) ReticleRed else RadarGreen,
                style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center
            )
        }
    }
}

// ---------------------------------------------------------------- formatting

private fun fmtDist(m: Double): String = when {
    m < 1000 -> "${m.roundToInt()} m"
    m < 10_000 -> "%.1f km".format(Locale.US, m / 1000)
    else -> "${(m / 1000).roundToInt()} km"
}

private fun fmtRange(m: Double): String =
    if (m < 1000) "${m.roundToInt()} m" else if (m % 1000.0 == 0.0) "${(m / 1000).toInt()} km" else "%.1f km".format(Locale.US, m / 1000)

private fun compass(bearing: Double): String {
    val dirs = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val b = ((bearing % 360.0) + 360.0) % 360.0
    return dirs[((b / 45.0) + 0.5).toInt() % 8]
}

private fun cycleEndLabel(cycle: String): String =
    runCatching { LocalDate.parse(cycle).plusDays(7).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())) }
        .getOrDefault("next Monday")
