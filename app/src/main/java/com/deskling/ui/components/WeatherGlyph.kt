package com.deskling.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.deskling.core.Condition
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Hand-drawn weather icons with soft gradients. */
@Composable
fun WeatherGlyph(condition: Condition, isDay: Boolean, size: Dp = 48.dp, modifier: Modifier = Modifier) {
    val phase = rememberLoop(4000).value
    Canvas(modifier.size(size)) { drawWeather(condition, isDay, phase) }
}

private val SunCore = listOf(Color(0xFFFFE27A), Color(0xFFFFB13B))
private val MoonCore = listOf(Color(0xFFF4F1E6), Color(0xFFC9C4B5))
private val CloudLight = listOf(Color(0xFFFFFFFF), Color(0xFFDCE3EE))
private val CloudDark = listOf(Color(0xFFB8C2D3), Color(0xFF7D889C))

fun DrawScope.drawWeather(c: Condition, isDay: Boolean, phase: Float) {
    val s = size.minDimension
    fun sun(cx: Float, cy: Float, r: Float) {
        val rot = phase * 2 * PI.toFloat() / 6
        for (i in 0 until 8) {
            val a = rot + i * PI.toFloat() / 4
            drawLine(Color(0xFFFFC24A), Offset(cx + cos(a) * r * 1.35f, cy + sin(a) * r * 1.35f), Offset(cx + cos(a) * r * 1.75f, cy + sin(a) * r * 1.75f),
                strokeWidth = s * 0.05f, cap = StrokeCap.Round)
        }
        drawCircle(Brush.radialGradient(SunCore, Offset(cx - r * 0.3f, cy - r * 0.3f), r * 1.4f), r, Offset(cx, cy))
    }
    fun moon(cx: Float, cy: Float, r: Float) {
        val p = Path().apply {
            addOval(androidx.compose.ui.geometry.Rect(Offset(cx, cy), r))
        }
        val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(cx + r * 0.55f, cy - r * 0.35f), r * 0.85f)) }
        val crescent = Path().apply { op(p, cut, androidx.compose.ui.graphics.PathOperation.Difference) }
        drawPath(crescent, Brush.radialGradient(MoonCore, Offset(cx - r * 0.4f, cy), r * 1.5f))
    }
    fun cloud(cx: Float, cy: Float, w: Float, dark: Boolean) {
        val colors = if (dark) CloudDark else CloudLight
        val brush = Brush.verticalGradient(colors, cy - w * 0.4f, cy + w * 0.25f)
        drawCircle(brush, w * 0.22f, Offset(cx - w * 0.22f, cy))
        drawCircle(brush, w * 0.30f, Offset(cx + w * 0.02f, cy - w * 0.12f))
        drawCircle(brush, w * 0.20f, Offset(cx + w * 0.27f, cy + w * 0.02f))
        drawRoundRect(brush, Offset(cx - w * 0.42f, cy), Size(w * 0.86f, w * 0.22f), androidx.compose.ui.geometry.CornerRadius(w * 0.11f))
    }
    fun drops(cx: Float, top: Float, n: Int, color: Color, snow: Boolean) {
        for (i in 0 until n) {
            val x = cx - s * 0.22f + i * s * 0.22f
            val fall = ((phase * 2 + i * 0.37f) % 1f)
            val y = top + fall * s * 0.18f
            if (snow) drawCircle(Color.White.copy(alpha = 1f - fall * 0.6f), s * 0.035f, Offset(x, y))
            else drawLine(color.copy(alpha = 1f - fall * 0.5f), Offset(x, y), Offset(x - s * 0.04f, y + s * 0.1f), strokeWidth = s * 0.045f, cap = StrokeCap.Round)
        }
    }
    val cx = size.width / 2; val cy = size.height / 2
    when (c) {
        Condition.CLEAR -> if (isDay) sun(cx, cy, s * 0.22f) else moon(cx, cy, s * 0.3f)
        Condition.MOSTLY_CLEAR, Condition.PARTLY_CLOUDY -> {
            if (isDay) sun(cx - s * 0.12f, cy - s * 0.12f, s * 0.17f) else moon(cx - s * 0.1f, cy - s * 0.12f, s * 0.22f)
            cloud(cx + s * 0.06f, cy + s * 0.12f, s * (if (c == Condition.PARTLY_CLOUDY) 0.7f else 0.55f), false)
        }
        Condition.CLOUDY -> {
            cloud(cx + s * 0.12f, cy - s * 0.08f, s * 0.55f, true)
            cloud(cx - s * 0.05f, cy + s * 0.08f, s * 0.75f, false)
        }
        Condition.FOG -> {
            cloud(cx, cy - s * 0.1f, s * 0.7f, true)
            for (i in 0 until 3) {
                val y = cy + s * (0.15f + i * 0.1f)
                drawLine(Color(0xFFC9D1DD), Offset(cx - s * 0.35f + i * s * 0.05f, y), Offset(cx + s * 0.32f - i * s * 0.04f, y), strokeWidth = s * 0.045f, cap = StrokeCap.Round)
            }
        }
        Condition.DRIZZLE, Condition.RAIN -> {
            cloud(cx, cy - s * 0.12f, s * 0.78f, c == Condition.RAIN)
            drops(cx, cy + s * 0.12f, 3, Color(0xFF5DB2FF), snow = false)
        }
        Condition.SNOW -> {
            cloud(cx, cy - s * 0.12f, s * 0.78f, false)
            drops(cx, cy + s * 0.12f, 3, Color.White, snow = true)
        }
        Condition.THUNDER -> {
            cloud(cx, cy - s * 0.12f, s * 0.8f, true)
            val bolt = Path().apply {
                moveTo(cx + s * 0.02f, cy + s * 0.02f); lineTo(cx - s * 0.1f, cy + s * 0.22f); lineTo(cx, cy + s * 0.22f)
                lineTo(cx - s * 0.06f, cy + s * 0.42f); lineTo(cx + s * 0.12f, cy + s * 0.16f); lineTo(cx + s * 0.02f, cy + s * 0.16f); close()
            }
            val flash = if (phase in 0.1f..0.16f) 1f else 0.85f
            drawPath(bolt, Brush.verticalGradient(listOf(Color(0xFFFFF27A), Color(0xFFFFB300))), alpha = flash)
        }
    }
}

/** Moon disc showing the current phase (0 new .. 0.5 full .. 1 new). */
@Composable
fun MoonDisc(phase: Double, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val r = this.size.minDimension / 2
        val c = center
        drawCircle(Color(0xFF2B2D36), r, c)
        val lit = Brush.radialGradient(MoonCore, Offset(c.x - r * 0.3f, c.y - r * 0.3f), r * 1.6f)
        // Terminator as an ellipse: x-scale = cos(2π·phase)
        val k = cos(2 * PI * phase).toFloat()
        val waxing = phase < 0.5
        val path = Path()
        val steps = 48
        for (i in 0..steps) { // outer limb (lit side)
            val a = -PI / 2 + PI * i / steps
            val x = c.x + (if (waxing) 1 else -1) * r * cos(a).toFloat()
            val y = c.y + r * sin(a).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (i in steps downTo 0) { // terminator
            val a = -PI / 2 + PI * i / steps
            val x = c.x + (if (waxing) 1 else -1) * r * k * cos(a).toFloat()
            val y = c.y + r * sin(a).toFloat()
            path.lineTo(x, y)
        }
        path.close()
        drawPath(path, lit)
        drawCircle(Color.White.copy(alpha = 0.08f), r, c, style = Stroke(1.5f))
    }
}
