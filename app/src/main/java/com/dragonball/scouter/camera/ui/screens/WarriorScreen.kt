package com.dragonball.scouter.camera.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.R
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.Screen
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.core.GameState
import com.dragonball.scouter.camera.core.Outcome
import com.dragonball.scouter.camera.ui.components.AuraColors
import com.dragonball.scouter.camera.ui.components.FaceNames
import com.dragonball.scouter.camera.ui.components.HairNames
import com.dragonball.scouter.camera.ui.components.Label
import com.dragonball.scouter.camera.ui.components.OutfitColors
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.Pill
import com.dragonball.scouter.camera.ui.components.Swatch
import com.dragonball.scouter.camera.ui.components.StatChip
import com.dragonball.scouter.camera.ui.components.formatBp
import com.dragonball.scouter.camera.ui.components.formatPower
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.GoldBrush
import com.dragonball.scouter.camera.ui.theme.KaiokenRed
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SsjBlue
import com.dragonball.scouter.camera.ui.theme.StarRed
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal fun formatWhen(time: Long): String =
    if (time <= 0L) "-" else SimpleDateFormat("MMM d HH:mm", Locale.getDefault()).format(Date(time))

internal fun outcomeText(o: Outcome): String = when (o) {
    Outcome.WIN_TOO_WEAK -> "Too weak to count"
    Outcome.WIN -> "Win"
    Outcome.CONTESTED_WIN -> "Hard-fought win"
    Outcome.CONTESTED_LOSS -> "Narrow loss"
    Outcome.OVERMATCHED_LOSS -> "Overmatched"
    Outcome.UPSET_WIN -> "Upset win"
    Outcome.LOSS_HEALED -> "Loss (Senzu bean)"
}

/** Name, face, hair, outfit and aura controls shared by Warrior and Onboarding. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LookEditor(
    name: String, onName: (String) -> Unit,
    face: Int, onFace: (Int) -> Unit,
    hair: Int, onHair: (Int) -> Unit,
    outfit: Int, onOutfit: (Int) -> Unit,
    aura: Int, onAura: (Int) -> Unit
) {
    OutlinedTextField(
        value = name,
        onValueChange = { if (it.length <= 16) onName(it) },
        label = { Text("Name (max 16)") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
    Spacer(Modifier.height(10.dp))
    Label("Face")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FaceNames.forEachIndexed { i, n -> Pill(n, face == i) { onFace(i) } }
    }
    Spacer(Modifier.height(10.dp))
    Label("Hair")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HairNames.forEachIndexed { i, n -> Pill(n, hair == i) { onHair(i) } }
    }
    Spacer(Modifier.height(10.dp))
    Label("Outfit")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutfitColors.forEachIndexed { i, c -> Swatch(c, outfit == i) { onOutfit(i) } }
    }
    Spacer(Modifier.height(10.dp))
    Label("Aura")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        AuraColors.forEachIndexed { i, c -> Swatch(c, aura == i) { onAura(i) } }
    }
}

private fun qrBitmap(text: String): Bitmap {
    val size = 512
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size)
    for (y in 0 until size) for (x in 0 until size) pixels[y * size + x] = if (m.get(x, y)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
    return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
}

@DrawableRes
private fun tierIcon(id: Int): Int = when (id) {
    0 -> R.drawable.gi_muscle_up
    1 -> R.drawable.gi_aura
    2 -> R.drawable.gi_fire_ring
    3 -> R.drawable.gi_spiky_explosion
    4 -> R.drawable.gi_lightning_storm
    else -> R.drawable.gi_beams_aura
}

private fun tierTint(id: Int): Color = when (id) {
    0 -> Mist
    1 -> Cream
    2 -> KaiokenRed
    3, 4 -> SaiyanGold
    else -> SsjBlue
}

@Composable
fun WarriorScreen(state: GameState) {
    val w = state.warrior
    val rec = state.records
    val ctx = LocalContext.current
    val phase = rememberPhase()
    val cfg = Game.config

    var name by remember { mutableStateOf(w.name) }
    var face by remember { mutableIntStateOf(w.face) }
    var hair by remember { mutableIntStateOf(w.hair) }
    var outfit by remember { mutableIntStateOf(w.outfitColor) }
    var aura by remember { mutableIntStateOf(w.auraColor) }
    var saved by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    var friendCode by remember { mutableStateOf("") }
    var codeError by remember { mutableStateOf(false) }

    val myCode = Game.myDuelCode()
    val rank = cfg.rankFor(w.bp)

    ScreenColumn {
        SaiyanHeader("WARRIOR", onBack = { Nav.pop() })
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.size(220.dp, 240.dp), contentAlignment = Alignment.Center) {
                    if (w.unlockedTier >= 3) {
                        Box(Modifier.size(210.dp).clip(CircleShape).background(GoldBrush, CircleShape, alpha = 0.35f))
                    } else {
                        val glow = AuraColors[w.auraColor % AuraColors.size]
                        Box(
                            Modifier.size(210.dp).clip(CircleShape).background(
                                Brush.radialGradient(listOf(glow.copy(alpha = 0.35f), glow.copy(alpha = 0.08f), Color.Transparent))
                            )
                        )
                    }
                    Image(
                        painter = painterResource(R.drawable.goku_hero),
                        contentDescription = "Goku",
                        modifier = Modifier.size(180.dp, 240.dp),
                        contentScale = ContentScale.Fit
                    )
                }
                Text(w.name, fontFamily = Bangers, fontSize = 30.sp, color = Cream)
                Text(rank.name.uppercase(), fontFamily = Orbitron, fontSize = 12.sp, letterSpacing = 1.2.sp, color = GiOrange)
            }

            PanelCard {
                SectionTitle("Stats", icon = R.drawable.gi_muscle_up)
                Spacer(Modifier.height(8.dp))
                val stats = listOf(
                    "Battle Power (BP)" to formatBp(w.bp),
                    "Rank" to rank.name,
                    "Stamina" to "${w.stamina}/${cfg.fight.staminaMax}",
                    "Senzu beans" to w.healingItems.toString(),
                    "Dragon Radar level" to w.radarLevel.toString(),
                    "Streak" to "${rec.streakDays} d",
                    "Streak shields" to w.streakShields.toString(),
                    "Dragon Balls found" to rec.totalOrbs.toString(),
                    "Wishes to Shenron" to state.wishes.size.toString()
                )
                stats.chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { (label, value) -> StatChip(label, value, modifier = Modifier.weight(1f)) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            PanelCard(accent = SaiyanGold) {
                SectionTitle("Transformations", icon = R.drawable.gi_spiky_explosion, iconTint = SaiyanGold)
                Spacer(Modifier.height(6.dp))
                cfg.tiers.forEach { t ->
                    val earned = t.id <= w.unlockedTier
                    val tint = tierTint(t.id)
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(tierIcon(t.id)), contentDescription = null,
                            tint = if (earned) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(30.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                t.name, fontFamily = Bangers, fontSize = 20.sp, letterSpacing = 0.5.sp,
                                color = if (earned) tint else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Live Power Level to transform: ${formatPower(t.threshold)}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (earned) {
                            Text("EARNED", fontFamily = Bangers, fontSize = 18.sp, letterSpacing = 1.sp, color = SenzuGreen)
                        } else {
                            Text("earn at ${formatBp(t.unlockBp)} BP", fontFamily = Orbitron, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            PanelCard {
                SectionTitle("Customize", icon = R.drawable.gi_aura)
                Spacer(Modifier.height(8.dp))
                LookEditor(
                    name, { name = it; saved = false }, face, { face = it; saved = false }, hair, { hair = it; saved = false },
                    outfit, { outfit = it; saved = false }, aura, { aura = it; saved = false }
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { Game.updateWarriorLook(name.trim(), face, hair, outfit, aura); saved = true }) { Text("Save look") }
                    if (saved) { Spacer(Modifier.width(12.dp)); Text("Saved", color = SenzuGreen) }
                }
            }

            PanelCard(accent = GiOrange) {
                SectionTitle("Friend duel", icon = R.drawable.gi_fist)
                Text("No server. Meet in person and swap codes.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Label("My duel code")
                Text(myCode, fontFamily = Orbitron, fontSize = 15.sp, color = SaiyanGold)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { showQr = !showQr }) { Text(if (showQr) "Hide QR" else "Show QR") }
                    OutlinedButton(onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, myCode) }
                        ctx.startActivity(Intent.createChooser(send, "Share code").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }) { Text("Share code") }
                }
                if (showQr) {
                    val bmp = remember(myCode) { qrBitmap(myCode).asImageBitmap() }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        Image(bmp, contentDescription = "My duel code as a QR code", modifier = Modifier.size(220.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = friendCode,
                    onValueChange = { friendCode = it; codeError = false },
                    label = { Text("Enter a friend's code") },
                    singleLine = true,
                    isError = codeError,
                    modifier = Modifier.fillMaxWidth()
                )
                if (codeError) Text("Invalid code", color = StarRed, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Button(onClick = {
                    val f = Game.parseDuelCode(friendCode)
                    if (f == null) codeError = true
                    else Nav.push(Screen.Fight(targetPower = f.bp, friendName = f.name, friendBp = f.bp))
                }) { Text("Duel!") }
            }

            PanelCard {
                SectionTitle("Rivals", icon = R.drawable.gi_punch_blast)
                Spacer(Modifier.height(4.dp))
                if (state.friends.isEmpty()) Text("No duels yet.", style = MaterialTheme.typography.bodyMedium)
                state.friends.sortedByDescending { it.time }.forEach { f ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(f.name, fontFamily = Bangers, fontSize = 18.sp, color = Cream)
                            Text(f.lastDuel.ifBlank { "-" } + "  " + formatWhen(f.time), style = MaterialTheme.typography.labelSmall)
                        }
                        Text(formatBp(f.bp) + " BP", fontFamily = Orbitron, fontSize = 13.sp, color = SaiyanGold)
                    }
                }
            }

            PanelCard {
                SectionTitle("Recent scans", icon = R.drawable.gi_crystal_ball)
                Spacer(Modifier.height(4.dp))
                if (state.scans.isEmpty()) Text("No scans yet.", style = MaterialTheme.typography.bodyMedium)
                state.scans.takeLast(10).reversed().forEach { s ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text("${formatWhen(s.time)}  Power Level ${formatPower(s.targetPower)}", style = MaterialTheme.typography.bodyMedium)
                            Text(outcomeText(s.outcome), style = MaterialTheme.typography.labelSmall)
                        }
                        val ch = s.bpChange
                        Text(
                            (if (ch >= 0) "+" else "-") + formatBp(kotlin.math.abs(ch)),
                            fontFamily = Orbitron, fontSize = 13.sp,
                            color = if (ch >= 0) SenzuGreen else StarRed
                        )
                    }
                }
            }
        }
    }
}
