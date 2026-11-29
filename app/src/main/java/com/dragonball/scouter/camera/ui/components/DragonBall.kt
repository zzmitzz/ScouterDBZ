package com.dragonball.scouter.camera.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonball.scouter.camera.ui.theme.BallOrange
import com.dragonball.scouter.camera.ui.theme.BallOrangeLight
import com.dragonball.scouter.camera.ui.theme.GiOrangeDeep
import com.dragonball.scouter.camera.ui.theme.SaiyanGold
import com.dragonball.scouter.camera.ui.theme.SaiyanSans
import com.dragonball.scouter.camera.ui.theme.SaiyanSansLeft
import com.dragonball.scouter.camera.ui.theme.SaiyanSansRight
import com.dragonball.scouter.camera.ui.theme.StarRed
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Star layout inside a dragon ball, as fractions of the radius, for 1 to 7 stars. */
private val StarLayouts: List<List<Offset>> = listOf(
    listOf(Offset(0f, 0f)),
    listOf(Offset(-0.32f, 0f), Offset(0.32f, 0f)),
    listOf(Offset(0f, -0.36f), Offset(-0.34f, 0.24f), Offset(0.34f, 0.24f)),
    listOf(Offset(-0.33f, -0.33f), Offset(0.33f, -0.33f), Offset(-0.33f, 0.33f), Offset(0.33f, 0.33f)),
    listOf(Offset(0f, -0.42f), Offset(-0.42f, -0.1f), Offset(0.42f, -0.1f), Offset(-0.26f, 0.4f), Offset(0.26f, 0.4f)),
    listOf(Offset(-0.26f, -0.42f), Offset(0.26f, -0.42f), Offset(-0.48f, 0f), Offset(0.48f, 0f), Offset(-0.26f, 0.42f), Offset(0.26f, 0.42f)),
    listOf(Offset(0f, 0f), Offset(0f, -0.5f), Offset(-0.44f, -0.24f), Offset(0.44f, -0.24f), Offset(-0.44f, 0.24f), Offset(0.44f, 0.24f), Offset(0f, 0.5f))
)

fun DrawScope.drawStar(center: Offset, radius: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) radius else radius * 0.45f
        val a = -PI / 2 + i * PI / 5
        val x = center.x + (cos(a) * r).toFloat()
        val y = center.y + (sin(a) * r).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}

/**
 * A dragon ball: glossy orange sphere with red stars. `stars` 1..7. `dim` draws it faded (already collected / locked).
 * `glow` adds a golden halo for the wish moment.
 */
fun DrawScope.drawDragonBall(center: Offset, radius: Float, stars: Int, dim: Boolean = false, glow: Float = 0f) {
    if (glow > 0f) {
        drawCircle(Brush.radialGradient(listOf(SaiyanGold.copy(alpha = 0.55f * glow), Color.Transparent), center, radius * 2.2f), radius * 2.2f, center)
    }
    val alpha = if (dim) 0.35f else 1f
    drawCircle(
        Brush.radialGradient(
            listOf(BallOrangeLight.copy(alpha = alpha), BallOrange.copy(alpha = alpha), GiOrangeDeep.copy(alpha = alpha)),
            center = Offset(center.x - radius * 0.35f, center.y - radius * 0.4f), radius = radius * 1.4f
        ),
        radius, center
    )
    // Stars
    val layout = StarLayouts[(stars - 1).coerceIn(0, 6)]
    val starR = radius * (if (stars <= 2) 0.26f else 0.2f)
    for (p in layout) drawStar(Offset(center.x + p.x * radius, center.y + p.y * radius), starR, StarRed.copy(alpha = alpha))
    // Gloss highlight
    drawCircle(Color.White.copy(alpha = 0.55f * alpha), radius * 0.22f, Offset(center.x - radius * 0.42f, center.y - radius * 0.45f))
    drawCircle(Color.White.copy(alpha = 0.18f * alpha), radius * 0.9f, center, style = Stroke(radius * 0.08f))
}

@Composable
fun DragonBall(stars: Int, size: Dp, modifier: Modifier = Modifier, dim: Boolean = false, glow: Float = 0f) {
    Canvas(modifier.size(size)) {
        drawDragonBall(Offset(this.size.width / 2, this.size.height / 2), this.size.minDimension / 2 * 0.92f, stars, dim, glow)
    }
}

/** Seven small balls in a row; `collected` are bright, the rest dim. */
@Composable
fun DragonBallRow(collected: Set<Int>, size: Dp = 26.dp, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        for (i in 1..7) DragonBall(i, size, dim = i !in collected)
    }
}

/**
 * Logo-style title in Saiyan Sans. The series logo uses the left and right oblique faces on each side of a ball,
 * so we draw the first half leaning left and the second half leaning right.
 */
@Composable
fun SaiyanTitle(text: String, modifier: Modifier = Modifier, color: Color = SaiyanGold, fontSize: TextUnit = 44.sp) {
    val mid = text.length / 2
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(text.substring(0, mid), fontFamily = SaiyanSansLeft, fontSize = fontSize, color = color, fontWeight = FontWeight.Normal)
        Text(text.substring(mid), fontFamily = SaiyanSansRight, fontSize = fontSize, color = color, fontWeight = FontWeight.Normal)
    }
}

@Composable
fun SaiyanWord(text: String, modifier: Modifier = Modifier, color: Color = SaiyanGold, fontSize: TextUnit = 28.sp, align: TextAlign = TextAlign.Start) {
    Text(text, modifier, fontFamily = SaiyanSans, fontSize = fontSize, color = color, textAlign = align, style = MaterialTheme.typography.displayMedium.copy(fontFamily = SaiyanSans, fontSize = fontSize))
}
