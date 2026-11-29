package com.dragonball.scouter.camera.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dragonball.scouter.camera.AuraApp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.Screen
import com.dragonball.scouter.camera.audio.Synth
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.core.GameState
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.TopBar
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.StarRed

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun SettingsScreen(state: GameState) {
    val app = LocalContext.current.applicationContext as AuraApp
    val s = state.settings
    var confirmReset by remember { mutableStateOf(false) }

    ScreenColumn {
        TopBar("Settings", onBack = { Nav.pop() })
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PanelCard {
                SectionTitle("Scouter", icon = R.drawable.gi_crystal_ball, iconTint = SaiyanGold)
                SwitchRow("Latin digits instead of scouter script", s.latinDigits) { v -> Game.updateSettings { it.copy(latinDigits = v) } }
                SwitchRow("Hide faces in shared snapshots", s.hideFacesInShares) { v -> Game.updateSettings { it.copy(hideFacesInShares = v) } }
                SwitchRow("Haptics", s.hapticsOn) { v -> Game.updateSettings { it.copy(hapticsOn = v) }; app.haptics.enabled = v }
                SwitchRow("Sound", s.soundOn) { v -> Game.updateSettings { it.copy(soundOn = v) }; Synth.enabled = v }
            }

            PanelCard {
                SectionTitle("Privacy", icon = R.drawable.gi_dragon_head)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Everything stays on this phone. No account, no server. Camera frames and microphone audio are analyzed live and thrown away. " +
                        "Only scan people who are okay with it.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { confirmReset = true },
                    colors = ButtonDefaults.buttonColors(containerColor = StarRed, contentColor = Color.White)
                ) { Text("Reset all data") }
            }

            PanelCard {
                SectionTitle("Credits", icon = R.drawable.gi_dragon_balls)
                Spacer(Modifier.height(6.dp))
                listOf(
                    "Saiyan Sans font by Ben Palmer (freeware, tboyonline.com)",
                    "DBSScouter font by Hackesta, SIL Open Font License 1.1",
                    "Bangers and Orbitron fonts, SIL Open Font License",
                    "Icons from game-icons.net by Lorc and Delapouite, CC BY 3.0",
                    "CameraX and ML Kit face detection and selfie segmentation"
                ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Dragon Ball is © Bird Studio / Shueisha / Toei Animation. Unofficial fan project, not affiliated with the rights holders.",
                    style = MaterialTheme.typography.bodyMedium, color = SaiyanGold
                )
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset all data?") },
            text = { Text("This erases your records, Dragon Balls and settings on this phone. It cannot be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    Game.reset()
                    Nav.replace(Screen.Welcome)
                }) { Text("Reset", color = StarRed) }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } }
        )
    }
}
