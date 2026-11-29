package com.dragonball.scouter.camera.ui.screens

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.Nav
import com.dragonball.scouter.camera.R
import com.dragonball.scouter.camera.Screen
import com.dragonball.scouter.camera.core.Game
import com.dragonball.scouter.camera.core.GameState
import com.dragonball.scouter.camera.ui.components.Bar
import com.dragonball.scouter.camera.ui.components.DragonBall
import com.dragonball.scouter.camera.ui.components.DragonBallRow
import com.dragonball.scouter.camera.ui.components.KeyValue
import com.dragonball.scouter.camera.ui.components.Label
import com.dragonball.scouter.camera.ui.components.PanelCard
import com.dragonball.scouter.camera.ui.components.SaiyanTitle
import com.dragonball.scouter.camera.ui.components.formatBp
import com.dragonball.scouter.camera.ui.components.formatPower
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.GoldBrush
import com.dragonball.scouter.camera.ui.theme.Mist
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SaiyanSans
import com.dragonball.scouter.camera.ui.theme.SpaceBrush
import com.dragonball.scouter.camera.ui.theme.SsjBlue
import kotlinx.coroutines.delay
import kotlin.random.Random

/** Senzu bean green. */
internal val SenzuGreen = Color(0xFF5BD46A)

/** Looping 0..1 value for avatar animation. */
@Composable
internal fun rememberPhase(durationMs: Int = 3000): Float {
    val t = rememberInfiniteTransition(label = "phase")
    val p by t.animateFloat(0f, 1f, infiniteRepeatable(tween(durationMs, easing = LinearEasing), RepeatMode.Restart), label = "p")
    return p
}

/** Faint star field over the space background. Positions are generated once. */
@Composable
internal fun StarField(modifier: Modifier = Modifier, count: Int = 60) {
    val stars = remember(count) {
        val rnd = Random(9001)
        List(count) { Triple(Offset(rnd.nextFloat(), rnd.nextFloat()), 0.6f + rnd.nextFloat() * 1.4f, 0.15f + rnd.nextFloat() * 0.45f) }
    }
    Canvas(modifier) {
        for ((p, r, a) in stars) {
            drawCircle(Color.White.copy(alpha = a), r * density, Offset(p.x * size.width, p.y * size.height))
        }
    }
}

/** Dark space scrolling screen root with readable default content color. `stars` adds the faint star field. */
@Composable
internal fun ScreenColumn(stars: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides Mist) {
        Box(Modifier.fillMaxSize().background(SpaceBrush)) {
            if (stars) StarField(Modifier.fillMaxSize())
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding(),
                content = content
            )
        }
    }
}

/** Section heading in Bangers with an optional tinted game-icon. */
@Composable
internal fun SectionTitle(text: String, color: Color = Cream, @DrawableRes icon: Int? = null, iconTint: Color = GiOrange) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text.uppercase(), fontFamily = Bangers, fontSize = 22.sp, letterSpacing = 1.sp, color = color)
    }
}

/** Header with a back arrow and a logo-style title. */
@Composable
internal fun SaiyanHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) { Text("‹", color = GiOrange, fontFamily = Bangers, fontSize = 36.sp) }
        SaiyanTitle(title, color = SaiyanGold, fontSize = 40.sp)
    }
}

/** Small green senzu bean. */
@Composable
internal fun SenzuDot(size: Int = 12) {
    Box(
        Modifier.size(size.dp, (size * 1.35f).dp).clip(RoundedCornerShape(50))
            .background(SenzuGreen).border(1.dp, Color(0xFF2E8B3E), RoundedCornerShape(50))
    )
}

internal fun formatHm(ms: Long): String {
    val totalMin = (ms / 60_000L).coerceAtLeast(0)
    return "%d:%02d".format(totalMin / 60, totalMin % 60)
}

@Composable
fun HomeScreen(state: GameState) {
    val w = state.warrior
    val rec = state.records
    val phase = rememberPhase()
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { Game.refreshStamina(); delay(30_000) } }
    LaunchedEffect(Unit) { while (true) { delay(1000); nowMs = System.currentTimeMillis() } }

    val cfg = Game.config
    val rank = cfg.rankFor(w.bp)
    val next = cfg.ranks.firstOrNull { it.minBp > w.bp }
    val rankFraction = if (next == null) 1f else ((w.bp - rank.minBp) / (next.minBp - rank.minBp)).toFloat()
    val ballsThisCycle = state.claims.filter { it.cycle == Game.weekKey() }.map { it.orbNumber }.toSet()
    val staminaMax = cfg.fight.staminaMax
    val untilNext = if (nowMs > 0) Game.msUntilNextStamina() else 0L

    ScreenColumn(stars = true) {
        // Hero
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.Bottom) {
                    SaiyanTitle("SCOUTER", color = SaiyanGold, fontSize = 52.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("DBZ", fontFamily = SaiyanSans, fontSize = 24.sp, color = GiOrange, modifier = Modifier.padding(bottom = 8.dp))
                }
                Box(Modifier.width(220.dp).height(2.dp).background(GiOrange))
            }
            IconButton(onClick = { Nav.push(Screen.Settings) }) {
                Icon(painterResource(R.drawable.gi_sun), contentDescription = "Settings", tint = SaiyanGold, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.height(12.dp))

        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Warrior card
            PanelCard(accent = GiOrange, onClick = { Nav.push(Screen.Warrior) }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(140.dp, 180.dp), contentAlignment = Alignment.Center) {
                        if (w.unlockedTier >= 3) {
                            Box(Modifier.size(130.dp).clip(CircleShape).background(GoldBrush, CircleShape, alpha = 0.35f))
                        }
                        Image(
                            painter = painterResource(R.drawable.goku_hero),
                            contentDescription = "Goku",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(w.name, fontFamily = Bangers, fontSize = 28.sp, color = Cream, maxLines = 1)
                        Text("BATTLE POWER", fontFamily = Orbitron, fontSize = 10.sp, letterSpacing = 1.2.sp, color = GiOrange)
                        Text(formatBp(w.bp), fontFamily = Bangers, fontSize = 44.sp, color = SaiyanGold, maxLines = 1)
                        Text(rank.name, fontFamily = Bangers, fontSize = 18.sp, color = Cream)
                        Text(
                            if (next != null) "Next: ${next.name} at ${formatBp(next.minBp)} BP" else "Top rank reached",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Bar(rankFraction, GiOrange)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("Stamina")
                    Spacer(Modifier.width(8.dp))
                    for (i in 1..staminaMax) {
                        DragonBall(stars = i, size = 22.dp, dim = i > w.stamina)
                        Spacer(Modifier.width(2.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    if (w.stamina < staminaMax) {
                        Text("next in ${formatHm(untilNext)}", style = MaterialTheme.typography.labelSmall)
                    } else {
                        Text("FULL", style = MaterialTheme.typography.labelSmall, color = SaiyanGold)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SenzuDot()
                    Spacer(Modifier.width(6.dp))
                    Text("Senzu beans: ${w.healingItems}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.width(18.dp))
                    Icon(painterResource(R.drawable.gi_fire_dash), contentDescription = null, tint = GiOrange, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Streak: ${rec.streakDays} d", style = MaterialTheme.typography.bodyMedium)
                }
                if (rec.comebackFightsLeft > 0) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.clip(RoundedCornerShape(20.dp)).background(SaiyanGold.copy(alpha = 0.18f))
                            .border(1.dp, SaiyanGold.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("ZENKAI!", fontFamily = Bangers, fontSize = 16.sp, color = SaiyanGold)
                        Spacer(Modifier.width(8.dp))
                        Text("Gains x2 for ${rec.comebackFightsLeft} fights", style = MaterialTheme.typography.labelSmall, color = SaiyanGold)
                    }
                }
            }

            ActionTile("SCOUTER · scan & fight", "Point the lens at a friend and read their Power Level.", GiOrange, R.drawable.gi_fist) {
                Nav.push(Screen.Scouter(mirror = false))
            }
            ActionTile("MIRROR MODE · power up", "Scouter off. Scream, flex and transform.", SaiyanGold, R.drawable.gi_aura) {
                Nav.push(Screen.Scouter(mirror = true))
            }
            ActionTile("DRAGON RADAR · hunt", "Find the Dragon Balls near you. Seven per cycle.", SsjBlue, R.drawable.gi_dragon_balls) {
                Nav.push(Screen.Radar)
            }

            PanelCard {
                SectionTitle("Daily training", icon = R.drawable.gi_muscle_up)
                Spacer(Modifier.height(6.dp))
                val done = Game.dailyChallengeDone()
                Text("Hold a scream for ${cfg.hooks.dailyChallengeSeconds} s", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (done) "✔ Done today. Your Ki thanks you." else "○ Not done yet. Do it in the Scouter.",
                    color = if (done) SenzuGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            PanelCard {
                SectionTitle("This week", icon = R.drawable.gi_dragon_balls)
                Spacer(Modifier.height(6.dp))
                KeyValue("Best Power Level this week", formatPower(rec.bestWeeklyPower))
                Spacer(Modifier.height(6.dp))
                Label("Dragon Balls this cycle")
                Spacer(Modifier.height(4.dp))
                DragonBallRow(ballsThisCycle, size = 30.dp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "The Dragon Balls scatter again every Monday.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            PanelCard {
                SectionTitle("Personal records", icon = R.drawable.gi_punch_blast)
                Spacer(Modifier.height(6.dp))
                KeyValue("Highest Power Level", formatPower(rec.bestPower))
                KeyValue("Longest scream", "%.1f s".format(rec.bestScreamSeconds))
                KeyValue("Total fights", rec.totalFights.toString())
            }
        }
    }
}

@Composable
private fun ActionTile(title: String, subtitle: String, accent: Color, @DrawableRes icon: Int, onClick: () -> Unit) {
    PanelCard(accent = accent, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(60.dp).clip(CircleShape).background(accent.copy(alpha = 0.14f))
                    .border(1.dp, accent.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(painterResource(icon), contentDescription = null, tint = accent, modifier = Modifier.size(36.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontFamily = Bangers, fontSize = 26.sp, letterSpacing = 1.sp, color = accent)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", fontFamily = Bangers, fontSize = 34.sp, color = accent)
        }
    }
}
