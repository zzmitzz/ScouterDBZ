package com.dragonball.scouter.camera.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.AuraApp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.FightResult
import com.dragonball.scouter.camera.core.Friend
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.core.Outcome
import com.dragonball.scouter.camera.core.Warrior
import com.dragonball.scouter.camera.power.AudioAnalyzer
import com.dragonball.scouter.camera.power.FaceSignal
import com.dragonball.scouter.camera.power.PowerEngine
import com.dragonball.scouter.camera.power.hasMicPermission
import com.dragonball.scouter.camera.ui.components.Label
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.SaiyanWord
import com.dragonball.scouter.camera.ui.components.WarriorAvatar
import com.dragonball.scouter.camera.ui.components.formatBp
import com.dragonball.scouter.camera.ui.components.formatPower
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.GiOrangeDeep
import com.dragonball.scouter.camera.ui.theme.GoldBrush
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.NavyLine
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SkyBrush
import com.dragonball.scouter.camera.ui.theme.SpaceBrush
import com.dragonball.scouter.camera.ui.theme.StarRed
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val STAGE_WARN = 0
private const val STAGE_CHARGE = 1
private const val STAGE_DUEL = 2
private const val STAGE_RESULT = 3

/** Re-words the rule engine's notes with Dragon Ball terms. */
private fun dbNote(note: String): String = note
    .replace("Retreat training: gain doubled", "Zenkai: gain doubled")
    .replace("healing items", "Senzu beans")
    .replace("healing item", "Senzu bean")

@Composable
private fun Banner(text: String, @DrawableRes icon: Int, color: Color) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = color, modifier = Modifier.size(30.dp))
        Spacer(Modifier.width(10.dp))
        Text(text, fontFamily = Bangers, fontSize = 22.sp, letterSpacing = 1.sp, color = color)
    }
}

@Composable
fun FightScreen(targetPower: Double, friendName: String?, friendBp: Double) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as AuraApp
    val haptics = app.haptics
    val state by Game.state.collectAsState()
    val warrior = state.warrior
    val cfg = Game.config
    val chargeSeconds = cfg.fight.chargeSeconds
    val maxMult = cfg.fight.screamMultiplierMax

    val startBp = remember { Game.current.warrior.bp }
    val ratio = targetPower / startBp.coerceAtLeast(1.0)
    val winChance = Game.winChance(targetPower / (startBp * 1.0))

    var stage by remember { mutableIntStateOf(if (ratio > 1.5) STAGE_WARN else STAGE_CHARGE) }
    var started by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    var hasMic by remember { mutableStateOf(hasMicPermission(ctx)) }
    var micDenied by remember { mutableStateOf(false) }
    var ki by remember { mutableDoubleStateOf(0.0) }
    var peakKi by remember { mutableDoubleStateOf(0.0) }
    var secondsLeft by remember { mutableDoubleStateOf(chargeSeconds.toDouble()) }
    var lockedMultiplier by remember { mutableDoubleStateOf(1.0) }
    var result by remember { mutableStateOf<FightResult?>(null) }
    var noStamina by remember { mutableStateOf(false) }
    var healed by remember { mutableStateOf(false) }

    val analyzer = remember { AudioAnalyzer(ctx) }
    val engine = remember {
        PowerEngine(cfg.power).also {
            val q = Game.current.settings.calibratedQuietDb
            val l = Game.current.settings.calibratedLoudDb
            it.calibrate(q, l)
            if (!q.isNaN()) analyzer.quietDb = q
        }
    }
    DisposableEffect(Unit) { onDispose { analyzer.stop() } }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted; micDenied = !granted
    }

    val multiplier = 1.0 + (if (stage == STAGE_CHARGE) peakKi else 0.0) * (maxMult - 1.0)

    // Charge loop.
    LaunchedEffect(started) {
        if (!started) return@LaunchedEffect
        engine.reset()
        if (hasMic) analyzer.start()
        val startNs = withFrameNanosCompat()
        var lastTickNs = startNs
        while (true) {
            val now = withFrameNanosCompat()
            val reading = engine.step(now, analyzer.frame.value, FaceSignal(), holding)
            ki = reading.ki
            if (ki > peakKi) peakKi = ki
            val elapsed = (now - startNs) / 1e9
            secondsLeft = (chargeSeconds - elapsed).coerceAtLeast(0.0)
            if (now - lastTickNs >= 250_000_000L) {
                lastTickNs = now
                Synth.chargeTick(ki)
                haptics.tick()
            }
            if (elapsed >= chargeSeconds) break
        }
        analyzer.stop()
        lockedMultiplier = 1.0 + peakKi * (maxMult - 1.0)
        stage = STAGE_DUEL
    }

    // Duel animation.
    val leftX = remember { Animatable(0f) }
    val rightX = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    val flare = remember { Animatable(0f) }
    val loserAlpha = remember { Animatable(1f) }
    val loserShake = remember { Animatable(0f) }
    var playerLost by remember { mutableStateOf(false) }
    var hitCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(stage) {
        if (stage != STAGE_DUEL) return@LaunchedEffect
        val res = if (friendName != null) Game.friendDuel(Friend(friendName, friendBp, "", 0), lockedMultiplier)
        else Game.fight(targetPower, lockedMultiplier)
        if (res == null) { noStamina = true; return@LaunchedEffect }
        result = res
        playerLost = res.outcome == Outcome.CONTESTED_LOSS || res.outcome == Outcome.OVERMATCHED_LOSS
        delay(400)
        repeat(3) {
            coroutineScope {
                launch { leftX.animateTo(0.35f, tween(450)) }
                launch { rightX.animateTo(-0.35f, tween(450)) }
            }
            Synth.beep(220.0, 80)
            haptics.click()
            hitCount += 1
            flash.snapTo(1f)
            launch { flash.animateTo(0f, tween(300)) }
            launch {
                burst.snapTo(0f)
                burst.animateTo(1f, tween(650))
            }
            coroutineScope {
                launch { leftX.animateTo(0f, tween(450)) }
                launch { rightX.animateTo(0f, tween(450)) }
            }
            delay(250)
        }
        haptics.thud()
        coroutineScope {
            launch { loserAlpha.animateTo(0.25f, tween(1400)) }
            launch { flare.animateTo(1f, tween(900)) }
            launch {
                repeat(8) {
                    loserShake.animateTo(0.04f, tween(70))
                    loserShake.animateTo(-0.04f, tween(70))
                }
                loserShake.animateTo(0f, tween(70))
            }
        }
        delay(300)
        stage = STAGE_RESULT
    }

    val phase = rememberPhase(1500)

    CompositionLocalProvider(LocalContentColor provides Mist) {
        Column(
            Modifier.fillMaxSize().background(SpaceBrush).statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            PanelCard(accent = GiOrange) {
                if (friendName != null) {
                    Label("Friend duel")
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (friendName != null) friendName.uppercase() else "TARGET",
                            fontFamily = Orbitron, fontSize = 11.sp, letterSpacing = 1.2.sp, color = GiOrange, maxLines = 1
                        )
                        Text(
                            if (friendName != null) formatBp(friendBp) else formatPower(targetPower),
                            fontFamily = Bangers, fontSize = 34.sp, color = Cream, maxLines = 1
                        )
                        Text(
                            if (friendName != null) "Battle Power (BP)" else "Estimated Power Level",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    SaiyanWord("VS", color = SaiyanGold, fontSize = 34.sp, modifier = Modifier.padding(horizontal = 10.dp))
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("YOU", fontFamily = Orbitron, fontSize = 11.sp, letterSpacing = 1.2.sp, color = GiOrange)
                        Text(formatBp(startBp), fontFamily = Bangers, fontSize = 34.sp, color = SaiyanGold, maxLines = 1)
                        Text("Battle Power (BP)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "WIN CHANCE %.0f%%".format(winChance * 100),
                    fontFamily = Orbitron, fontSize = 13.sp, letterSpacing = 1.sp, color = SaiyanGold
                )
            }

            if (stage == STAGE_WARN) {
                PanelCard(accent = StarRed) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.gi_lightning_storm), contentDescription = null, tint = StarRed, modifier = Modifier.size(34.dp))
                        Spacer(Modifier.width(10.dp))
                        Text("OVERMATCHED!", fontFamily = Bangers, fontSize = 30.sp, letterSpacing = 1.sp, color = StarRed)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Their Power Level is way above yours. Losing costs Battle Power (-2%), but a scream can still pull off an upset: about %.0f%% at full charge, worth a huge gain. Fight anyway?".format(Game.winChance(ratio, maxMult) * 100),
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { stage = STAGE_CHARGE }) { Text("Fight anyway") }
                        OutlinedButton(onClick = { Nav.pop() }) { Text("Retreat") }
                    }
                }
            }

            if (stage == STAGE_CHARGE) {
                PanelCard(accent = SaiyanGold) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.gi_aura), contentDescription = null, tint = SaiyanGold, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("POWER UP", fontFamily = Bangers, fontSize = 24.sp, letterSpacing = 1.sp, color = Cream)
                    }
                    Spacer(Modifier.height(6.dp))
                    if (!started) {
                        Text(
                            "Charge your Ki: scream, roar or hold the button for $chargeSeconds seconds. The louder you go, the bigger your multiplier (up to x%.2f).".format(maxMult),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!hasMic) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                if (micDenied) "Microphone not allowed. Use the hold-to-charge button instead."
                                else "The microphone measures loudness only. Nothing is recorded.",
                                style = MaterialTheme.typography.bodyMedium, color = SaiyanGold
                            )
                            if (!micDenied) {
                                OutlinedButton(onClick = { micLauncher.launch(android.Manifest.permission.RECORD_AUDIO) }) { Text("Allow microphone") }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { started = true }, modifier = Modifier.fillMaxWidth()) { Text("START CHARGE") }
                    } else {
                        Text(
                            "x%.2f".format(multiplier),
                            fontFamily = Bangers, fontSize = 64.sp, color = SaiyanGold,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                        Label("Ki")
                        Spacer(Modifier.height(4.dp))
                        Box(
                            Modifier.fillMaxWidth().height(24.dp).clip(RoundedCornerShape(12.dp)).background(Navy)
                                .border(1.dp, NavyLine, RoundedCornerShape(12.dp))
                        ) {
                            Box(
                                Modifier.fillMaxWidth(ki.toFloat().coerceIn(0f, 1f)).fillMaxHeight()
                                    .clip(RoundedCornerShape(12.dp)).background(GoldBrush)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "%.1f s".format(secondsLeft), fontFamily = Orbitron, fontSize = 20.sp,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        Box(
                            Modifier.fillMaxWidth().height(68.dp).clip(RoundedCornerShape(16.dp))
                                .background(if (holding) SaiyanGold else GiOrange)
                                .border(2.dp, if (holding) Color.White else GiOrangeDeep, RoundedCornerShape(16.dp))
                                .pointerInput(Unit) {
                                    detectTapGestures(onPress = { holding = true; tryAwaitRelease(); holding = false })
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("HOLD TO CHARGE", fontFamily = Bangers, fontSize = 28.sp, letterSpacing = 1.5.sp, color = Navy)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Scream or hold. Louder = bigger multiplier.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (stage == STAGE_DUEL || stage == STAGE_RESULT) {
                PanelCard {
                    Text(
                        "KI MULTIPLIER LOCKED: x%.2f".format(lockedMultiplier),
                        fontFamily = Orbitron, fontSize = 12.sp, letterSpacing = 1.sp, color = SaiyanGold
                    )
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(14.dp)).background(Navy)) {
                        // Arena: dusk sky, rocky ground and a horizon line.
                        Canvas(Modifier.fillMaxSize()) {
                            val horizon = size.height * 0.68f
                            drawRect(SkyBrush, size = Size(size.width, horizon))
                            drawRect(Navy.copy(alpha = 0.55f), size = Size(size.width, horizon))
                            drawRect(
                                Brush.verticalGradient(listOf(Color(0xFF4A3424), Color(0xFF241812)), startY = horizon, endY = size.height),
                                topLeft = Offset(0f, horizon), size = Size(size.width, size.height - horizon)
                            )
                            drawLine(GiOrangeDeep, Offset(0f, horizon), Offset(size.width, horizon), strokeWidth = 3.dp.toPx())
                        }
                        Row(Modifier.fillMaxSize()) {
                            val showFlare = result != null && flare.value > 0f
                            Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (showFlare && !playerLost) WinnerFlare(flare.value)
                                WarriorAvatar(
                                    warrior,
                                    Modifier.fillMaxSize().graphicsLayer {
                                        translationX = leftX.value * size.width + (if (playerLost) loserShake.value * size.width else 0f)
                                        alpha = if (playerLost) loserAlpha.value else 1f
                                    },
                                    tier = warrior.unlockedTier, phase = phase, charge = ki.toFloat().coerceAtLeast(0.3f)
                                )
                            }
                            Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
                                if (showFlare && playerLost) WinnerFlare(flare.value)
                                WarriorAvatar(
                                    Warrior(), // the target's face is never shown
                                    Modifier.fillMaxSize().graphicsLayer {
                                        translationX = rightX.value * size.width + (if (!playerLost) loserShake.value * size.width else 0f)
                                        alpha = if (!playerLost && result != null) loserAlpha.value else 1f
                                    },
                                    phase = phase, silhouette = true
                                )
                            }
                        }
                        // Impact flash and comic burst text.
                        Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash.value * 0.45f)))
                        if (flash.value > 0f) {
                            Icon(
                                painterResource(R.drawable.gi_punch_blast), contentDescription = null, tint = Color.White,
                                modifier = Modifier.align(Alignment.Center).size(110.dp).graphicsLayer {
                                    alpha = flash.value
                                    val sc = 0.7f + 0.5f * (1f - flash.value)
                                    scaleX = sc; scaleY = sc
                                }
                            )
                        }
                        if (hitCount > 0 && burst.value < 1f) {
                            val b = burst.value
                            Text(
                                if (hitCount >= 3) "KA-POW!" else "POW!",
                                fontFamily = Bangers, fontSize = 52.sp, color = SaiyanGold,
                                modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp).graphicsLayer {
                                    val sc = 0.4f + 0.9f * (if (b < 0.3f) b / 0.3f else 1f)
                                    scaleX = sc; scaleY = sc
                                    rotationZ = if (hitCount % 2 == 0) 8f else -8f
                                    alpha = if (b < 0.5f) 1f else (1f - (b - 0.5f) / 0.5f)
                                }
                            )
                        }
                    }
                    if (noStamina) {
                        Spacer(Modifier.height(8.dp))
                        Text("No stamina left. Rest and come back when it recharges.", color = SaiyanGold, style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { Nav.pop() }) { Text("Back") }
                    }
                }
            }

            val res = result
            if (stage == STAGE_RESULT && res != null) {
                val after = if (healed) res.bpAfter - res.bpChange else res.bpAfter
                val change = after - res.bpBefore
                val lostColor = playerLost && !healed
                val labelColor = if (lostColor) StarRed else SenzuGreen
                PanelCard(accent = labelColor) {
                    Label("Result")
                    Text(
                        (if (healed) "Healed" else res.label).uppercase() + if (!playerLost) "!" else "",
                        fontFamily = Bangers, fontSize = 36.sp, letterSpacing = 1.sp, color = labelColor
                    )
                    Spacer(Modifier.height(6.dp))
                    Text("BATTLE POWER (BP)", fontFamily = Orbitron, fontSize = 10.sp, letterSpacing = 1.2.sp, color = GiOrange)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${formatBp(res.bpBefore)} → ${formatBp(after)}", fontFamily = Orbitron, fontSize = 18.sp, color = Cream)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            (if (change >= 0) "+" else "-") + formatBp(kotlin.math.abs(change)),
                            fontFamily = Bangers, fontSize = 24.sp,
                            color = if (change >= 0) SenzuGreen else StarRed
                        )
                    }
                    if (res.rankUp) {
                        Spacer(Modifier.height(10.dp))
                        Banner("RANK UP! ${cfg.rankFor(after).name.uppercase()}", R.drawable.gi_beams_aura, SaiyanGold)
                    }
                    res.tierUnlocked?.let {
                        Spacer(Modifier.height(10.dp))
                        Banner("NEW FORM UNLOCKED: ${it.name.uppercase()}", R.drawable.gi_spiky_explosion, SaiyanGold)
                    }
                    if (res.notes.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        res.notes.forEach { Text("• ${dbNote(it)}", style = MaterialTheme.typography.bodyMedium) }
                    }
                    if (res.canHeal && !healed) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(onClick = { if (Game.healLastLoss()) healed = true }, enabled = warrior.healingItems > 0) {
                            SenzuDot(10)
                            Spacer(Modifier.width(8.dp))
                            Text("Use Senzu bean (${warrior.healingItems} left)")
                        }
                    }
                    if (healed) {
                        Spacer(Modifier.height(6.dp))
                        Text("Senzu bean eaten. The loss was cancelled.", color = SenzuGreen, style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { Nav.pop() }) { Text("Scan next") }
                        OutlinedButton(onClick = { Nav.home() }) { Text("Home") }
                    }
                }
            }
        }
    }
}

/** Gold aura flare behind the winner of the duel. */
@Composable
private fun WinnerFlare(progress: Float) {
    Canvas(Modifier.fillMaxSize()) {
        val c = Offset(size.width / 2, size.height * 0.55f)
        val r = size.minDimension * (0.35f + 0.25f * progress)
        drawCircle(
            Brush.radialGradient(
                listOf(Color(0xFFFFF2B0).copy(alpha = 0.85f * progress), SaiyanGold.copy(alpha = 0.55f * progress), GiOrange.copy(alpha = 0.15f * progress), Color.Transparent),
                center = c, radius = r
            ),
            radius = r, center = c
        )
    }
}

private suspend fun withFrameNanosCompat(): Long = androidx.compose.runtime.withFrameNanos { it }
