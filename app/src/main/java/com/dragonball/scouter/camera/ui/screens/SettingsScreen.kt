package com.dragonball.scouter.camera.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.dragonball.scouter.camera.AuraApp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.Screen
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.core.GameState
import com.dragonball.scouter.camera.ui.components.KeyValue
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.TopBar
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.StarRed

@Composable
private fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SettingsScreen(state: GameState) {
    val ctx = LocalContext.current
    val app = ctx.applicationContext as AuraApp
    val s = state.settings
    val r = state.records

    var recalibrating by remember { mutableStateOf(false) }
    var showDebug by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var dataMessage by remember { mutableStateOf<String?>(null) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        Game.updateSettings { it.copy(notificationsOn = granted) }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val ok = runCatching {
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(Game.exportJson().toByteArray(Charsets.UTF_8)) } != null
            }.getOrDefault(false)
            dataMessage = if (ok) "Progress exported." else "Export failed."
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val text = runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull()
            val ok = text != null && runCatching { Game.importJson(text) }.getOrDefault(false)
            dataMessage = if (ok) "Progress imported." else "That file could not be imported."
        }
    }

    ScreenColumn {
        TopBar("Settings", onBack = { Nav.pop() })
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PanelCard {
                SectionTitle("Preferences", icon = R.drawable.gi_sun, iconTint = SaiyanGold)
                SwitchRow("Latin digits instead of scouter script", null, s.latinDigits) { v -> Game.updateSettings { it.copy(latinDigits = v) } }
                SwitchRow("Haptics", null, s.hapticsOn) { v ->
                    Game.updateSettings { it.copy(hapticsOn = v) }
                    app.haptics.enabled = v
                }
                SwitchRow("Sound", null, s.soundOn) { v ->
                    Game.updateSettings { it.copy(soundOn = v) }
                    Synth.enabled = v
                }
                SwitchRow("Reminders", "At most one a day", s.notificationsOn) { v ->
                    if (!v) {
                        Game.updateSettings { it.copy(notificationsOn = false) }
                    } else if (Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        Game.updateSettings { it.copy(notificationsOn = true) }
                    }
                }
                SwitchRow("Hide faces in shared snapshots", null, s.hideFacesInShares) { v -> Game.updateSettings { it.copy(hideFacesInShares = v) } }
            }

            PanelCard {
                SectionTitle("Microphone", icon = R.drawable.gi_aura)
                Spacer(Modifier.height(4.dp))
                if (!recalibrating) {
                    val q = s.calibratedQuietDb
                    val l = s.calibratedLoudDb
                    Text(
                        if (q.isNaN() || l.isNaN()) "Using default range." else "Quiet %.0f dB, loud %.0f dB".format(q, l),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = { recalibrating = true }) { Text("Recalibrate microphone") }
                } else {
                    CalibrationPanel(
                        onDone = { q, l -> Game.setCalibration(q, l); recalibrating = false },
                        onSkip = { recalibrating = false }
                    )
                }
            }

            PanelCard {
                SectionTitle("Your data", icon = R.drawable.gi_crystal_ball)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { exportLauncher.launch("scouter-dbz-progress.json") }) { Text("Export progress") }
                    OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) { Text("Import progress") }
                }
                dataMessage?.let { Text(it, color = SenzuGreen, style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { confirmReset = true }, colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = StarRed, contentColor = androidx.compose.ui.graphics.Color.White)) {
                    Text("Reset all data")
                }
            }

            PanelCard {
                SectionTitle("Privacy", icon = R.drawable.gi_dragon_head)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Everything stays on this phone. There is no account and no server. Camera frames and microphone audio are analyzed live and discarded. " +
                        "Camera, microphone and location are only requested at the moment a feature needs them.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Scanning other people is still processing personal data, so only scan people who agree. Android backup may copy the save file to your own cloud backup.",
                    style = MaterialTheme.typography.bodyMedium, color = SaiyanGold
                )
            }

            PanelCard {
                SectionTitle("Credits", icon = R.drawable.gi_dragon_balls)
                Spacer(Modifier.height(6.dp))
                listOf(
                    "Saiyan Sans font by Ben Palmer (freeware, tboyonline.com)",
                    "DBSScouter font by Hackesta, SIL Open Font License 1.1",
                    "Bangers and Orbitron fonts, SIL Open Font License",
                    "Icons from game-icons.net by Lorc and Delapouite, CC BY 3.0",
                    "CameraX, ML Kit Face Detection, ZXing, Kotlin coroutines"
                ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Dragon Ball is © Bird Studio / Shueisha / Toei Animation. This is an unofficial fan project, not affiliated with or endorsed by the rights holders.",
                    style = MaterialTheme.typography.bodyMedium, color = SaiyanGold
                )
            }

            PanelCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Debug counters (testers)")
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { showDebug = !showDebug }) { Text(if (showDebug) "Hide" else "Show", color = GiOrange) }
                }
                if (showDebug) {
                    KeyValue("Sessions", r.sessions.toString())
                    KeyValue("Total scans", r.totalScans.toString())
                    KeyValue("Fights", r.totalFights.toString())
                    KeyValue("Cracks", r.totalCracks.toString())
                    KeyValue("Transformations", r.totalTransformations.toString())
                    KeyValue("Dragon Balls", r.totalOrbs.toString())
                    KeyValue("Calibration quiet dB", if (s.calibratedQuietDb.isNaN()) "default" else "%.1f".format(s.calibratedQuietDb))
                    KeyValue("Calibration loud dB", if (s.calibratedLoudDb.isNaN()) "default" else "%.1f".format(s.calibratedLoudDb))
                    KeyValue("Last seen clock", formatWhen(state.lastSeenClock))
                    Spacer(Modifier.height(4.dp))
                    Text("Reported locations (${r.reportedLocations.size})", style = MaterialTheme.typography.labelSmall)
                    r.reportedLocations.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all data?") },
            text = { Text("This erases your warrior, records, Dragon Balls and settings on this phone. It cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    Game.reset()
                    Nav.replace(Screen.Onboarding)
                }) { Text("Reset", color = StarRed) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }
}
