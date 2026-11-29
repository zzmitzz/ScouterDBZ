package com.dragonball.scouter.camera.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.core.Warrior
import com.dragonball.scouter.camera.power.AudioAnalyzer
import com.dragonball.scouter.camera.power.hasMicPermission
import com.dragonball.scouter.camera.ui.components.Bar
import com.dragonball.scouter.camera.ui.components.Label
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.WarriorAvatar
import com.dragonball.scouter.camera.ui.components.DragonBall
import com.dragonball.scouter.camera.ui.components.SaiyanTitle
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SaiyanSans
import com.dragonball.scouter.camera.ui.theme.SpaceBrush
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var underAge by rememberSaveable { mutableStateOf(false) }
    val current = Game.current.warrior
    var name by rememberSaveable { mutableStateOf(current.name) }
    var face by rememberSaveable { mutableIntStateOf(current.face) }
    var hair by rememberSaveable { mutableIntStateOf(current.hair) }
    var outfit by rememberSaveable { mutableIntStateOf(current.outfitColor) }
    var aura by rememberSaveable { mutableIntStateOf(current.auraColor) }
    val phase = rememberPhase()

    CompositionLocalProvider(LocalContentColor provides Mist) {
        Box(Modifier.fillMaxSize().background(SpaceBrush)) {
            StarField(Modifier.fillMaxSize())
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                    .verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (underAge) {
                    PanelCard(accent = SaiyanGold) {
                        StepTitle("This app is for ages 16 and up")
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Thank you for being honest. Please come back when you are 16 or older. Nothing was saved.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = { underAge = false }) { Text("Go back") }
                    }
                    return@Column
                }
                Label("Step ${step + 1} of 5")
                when (step) {
                    0 -> PanelCard(accent = GiOrange) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            for (i in 1..7) DragonBall(stars = i, size = 34.dp)
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
                            SaiyanTitle("SCOUTER", color = SaiyanGold, fontSize = 52.sp)
                            Spacer(Modifier.width(6.dp))
                            Text("DBZ", fontFamily = SaiyanSans, fontSize = 24.sp, color = GiOrange, modifier = Modifier.padding(bottom = 8.dp))
                        }
                        Box(Modifier.align(Alignment.CenterHorizontally).width(220.dp).height(2.dp).background(GiOrange))
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "A camera-first Dragon Ball fan game. Point your phone at friends, read their imaginary Power Level, scream to charge your Ki and hunt the seven Dragon Balls outside.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("The number is entertainment, not a measurement of anything real.", style = MaterialTheme.typography.bodyLarge, color = SaiyanGold)
                        Spacer(Modifier.height(12.dp))
                        Label("Privacy in short")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "No account. No server. Camera frames, audio and location stay on your phone and are analyzed live, never uploaded. " +
                                "Your save file stays on the device, but Android backup may copy it to your own cloud backup.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { step = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Next") }
                    }

                    1 -> PanelCard {
                        StepTitle("Age check")
                        Spacer(Modifier.height(8.dp))
                        Text("This app uses the camera and microphone around other people. It is for ages 16 and up.", style = MaterialTheme.typography.bodyLarge)
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = {
                            Game.updateSettings { it.copy(ageConfirmed = true) }
                            step = 2
                        }, modifier = Modifier.fillMaxWidth()) { Text("I am 16 or older") }
                        OutlinedButton(onClick = { underAge = true }, modifier = Modifier.fillMaxWidth()) { Text("I am under 16") }
                    }

                    2 -> PanelCard {
                        StepTitle("Create your warrior")
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            WarriorAvatar(
                                Warrior(name = name, face = face, hair = hair, outfitColor = outfit, auraColor = aura),
                                Modifier.size(150.dp, 190.dp), phase = phase, charge = 0.4f
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        LookEditor(name, { name = it }, face, { face = it }, hair, { hair = it }, outfit, { outfit = it }, aura, { aura = it })
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = {
                            Game.updateWarriorLook(name.trim(), face, hair, outfit, aura)
                            step = 3
                        }, modifier = Modifier.fillMaxWidth()) { Text("Save and continue") }
                    }

                    3 -> PanelCard {
                        StepTitle("Calibrate your battle cry")
                        Spacer(Modifier.height(8.dp))
                        CalibrationPanel(
                            onDone = { q, l -> Game.setCalibration(q, l); step = 4 },
                            onSkip = { step = 4 }
                        )
                    }

                    else -> PanelCard(accent = SaiyanGold) {
                        Text("YOUR SCOUTER IS READY", fontFamily = Bangers, fontSize = 34.sp, letterSpacing = 1.sp, color = SaiyanGold)
                        Text("It's over 9000!", fontFamily = Bangers, fontSize = 22.sp, letterSpacing = 1.sp, color = GiOrange)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Scan only people who agree. Scream, power up, hunt the Dragon Balls. You can change everything later in Settings.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { Game.completeOnboarding(); onDone() }, modifier = Modifier.fillMaxWidth()) { Text("Start") }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepTitle(text: String) {
    Text(text.uppercase(), fontFamily = Bangers, fontSize = 28.sp, letterSpacing = 1.sp, color = Cream)
}

/**
 * Two-part microphone calibration: a quiet breath (average) then one full yell (max).
 * Audio is only measured as a level and discarded.
 */
@Composable
internal fun CalibrationPanel(onDone: (quiet: Double, loud: Double) -> Unit, onSkip: () -> Unit) {
    val ctx = LocalContext.current
    val analyzer = remember { AudioAnalyzer(ctx) }
    var hasMic by remember { mutableStateOf(hasMicPermission(ctx)) }
    var denied by remember { mutableStateOf(false) }
    // 0 idle, 1 quiet, 2 yell, 3 finished
    var phase by remember { mutableIntStateOf(0) }
    var secondsLeft by remember { mutableIntStateOf(3) }
    var quiet by remember { mutableStateOf(-45.0) }
    var loud by remember { mutableStateOf(-8.0) }
    var defaulted by remember { mutableStateOf(false) }
    val frame by analyzer.frame.collectAsState()

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasMic = granted; denied = !granted
    }
    DisposableEffect(Unit) { onDispose { analyzer.stop() } }

    LaunchedEffect(phase) {
        if (phase != 1 && phase != 2) return@LaunchedEffect
        analyzer.start()
        var sum = 0.0
        var count = 0
        var peak = -90.0
        val total = 3000L
        var elapsed = 0L
        while (elapsed < total) {
            secondsLeft = ((total - elapsed + 999) / 1000).toInt()
            val db = analyzer.frame.value.db
            if (db > -89.0) {
                sum += db; count++
                if (db > peak) peak = db
            }
            delay(50)
            elapsed += 50
        }
        if (phase == 1) {
            quiet = if (count > 0) sum / count else -45.0
            phase = 2
        } else {
            loud = peak
            if (loud <= quiet + 6) { loud = quiet + 30; defaulted = true }
            analyzer.stop()
            phase = 3
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            !hasMic -> {
                Text(
                    "Your voice sets how loud you need to be to reach full power. The microphone is only used to measure loudness while you play. Nothing is recorded or sent anywhere.",
                    style = MaterialTheme.typography.bodyMedium
                )
                if (denied) Text("Microphone permission was denied. You can skip and use the default range, or allow it in system settings.", color = SaiyanGold, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { launcher.launch(android.Manifest.permission.RECORD_AUDIO) }, modifier = Modifier.fillMaxWidth()) { Text("Allow microphone") }
            }
            phase == 0 -> {
                Text("Two quick steps: a quiet breath, then one full yell. Each takes 3 seconds.", style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { phase = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Begin") }
            }
            phase == 1 || phase == 2 -> {
                Text(if (phase == 1) "Take a quiet breath" else "Give one full battle cry", fontFamily = Bangers, fontSize = 22.sp, color = GiOrange)
                Text("$secondsLeft s", style = MaterialTheme.typography.headlineMedium, color = SaiyanGold)
                Label("Ki level")
                Bar(((frame.db + 80.0) / 80.0).toFloat(), if (phase == 1) GiOrange else SaiyanGold, height = 14)
            }
            else -> {
                Text("Quiet %.0f dB, loud %.0f dB".format(quiet, loud), style = MaterialTheme.typography.titleMedium)
                if (defaulted) Text("Your yell was close to your quiet level, so the range was defaulted to quiet + 30 dB.", color = SaiyanGold, style = MaterialTheme.typography.bodyMedium)
                Button(onClick = { onDone(quiet, loud) }, modifier = Modifier.fillMaxWidth()) { Text("Use these values") }
                OutlinedButton(onClick = { phase = 0; defaulted = false }, modifier = Modifier.fillMaxWidth()) { Text("Try again") }
            }
        }
        if (phase != 1 && phase != 2) {
            TextButton(onClick = onSkip, modifier = Modifier.align(Alignment.End)) { Text("Skip calibration", color = Mist) }
        }
    }
}
