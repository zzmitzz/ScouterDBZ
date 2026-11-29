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
internal val SenzuGreen = Color(0xFF5BD46A)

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

