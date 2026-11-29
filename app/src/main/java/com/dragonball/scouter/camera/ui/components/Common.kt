package com.dragonball.scouter.camera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.ui.theme.Bangers
import com.dragonball.scouter.camera.ui.theme.Cream
import com.dragonball.scouter.camera.ui.theme.GiOrange
import com.dragonball.scouter.camera.ui.theme.Navy
import com.dragonball.scouter.camera.ui.theme.NavyLine
import com.dragonball.scouter.camera.ui.theme.NavyPanel
import com.dragonball.scouter.camera.ui.theme.Orbitron
import com.dragonball.scouter.camera.ui.theme.SaiyanGold

private val CardShape = RoundedCornerShape(18.dp)

@Composable
fun PanelCard(modifier: Modifier = Modifier, accent: Color = NavyLine, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(NavyPanel)
            .border(if (accent == NavyLine) 1.dp else 1.5.dp, accent.copy(alpha = if (accent == NavyLine) 1f else 0.8f), CardShape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(16.dp)
    ) {
        // Panels sit on a dark navy background: default text must be light, not Material's black.
        CompositionLocalProvider(LocalContentColor provides Cream) { content() }
    }
}

@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) { Text("‹", color = GiOrange, fontFamily = Bangers, fontSize = 36.sp) }
        } else Spacer(Modifier.width(12.dp))
        Text(title, fontFamily = Bangers, fontSize = 28.sp, letterSpacing = 1.5.sp, color = Cream, modifier = Modifier.weight(1f))
        trailing()
    }
}

@Composable
fun Label(text: String, color: Color = GiOrange) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color)
}

@Composable
fun StatChip(label: String, value: String, color: Color = SaiyanGold, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(Navy).border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, fontFamily = Orbitron, fontSize = 16.sp, color = color, fontWeight = FontWeight.Bold)
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Bar(fraction: Float, color: Color = GiOrange, modifier: Modifier = Modifier, height: Int = 8) {
    Box(
        modifier.fillMaxWidth().height(height.dp).clip(RoundedCornerShape(height.dp / 2)).background(Navy)
            .border(1.dp, NavyLine, RoundedCornerShape(height.dp / 2))
    ) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height.dp).clip(RoundedCornerShape(height.dp / 2)).background(color))
    }
}

@Composable
fun Swatch(color: Color, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(color)
            .border(if (selected) 3.dp else 1.dp, if (selected) SaiyanGold else NavyLine, RoundedCornerShape(10.dp))
            .clickable { onClick() }
    )
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) GiOrange else NavyPanel)
            .border(1.dp, if (selected) GiOrange else NavyLine, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        color = if (selected) Navy else MaterialTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.labelLarge
    )
}

@Composable
fun KeyValue(key: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(key, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.labelLarge)
    }
}
