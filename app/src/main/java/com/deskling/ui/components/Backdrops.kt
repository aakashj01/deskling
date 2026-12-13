package com.deskling.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import com.deskling.ui.theme.Backdrop
import com.deskling.ui.theme.LocalLook
import com.deskling.ui.theme.Palette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** A slowly looping 0..1 phase; holds still in screenshot mode. */
@Composable
fun rememberLoop(periodMs: Int, still: Float = 0.3f): State<Float> {
    if (LocalStillFrames.current) return remember { mutableFloatStateOf(still) }
    val t = rememberInfiniteTransition(label = "loop")
    return t.animateFloat(0f, 1f, infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart), label = "phase")
}

@Composable
fun ThemedBackdrop(modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val p = look.palette
    when (look.theme.backdrop) {
        Backdrop.AURORA -> AuroraBackdrop(p, modifier)
        Backdrop.NEON_GRID -> NeonBackdrop(p, modifier)
        Backdrop.PAPER -> PaperBackdrop(p, modifier)
        Backdrop.TERMINAL -> TerminalBackdrop(p, modifier)
        Backdrop.FLIP, Backdrop.PLAIN -> Canvas(modifier.fillMaxSize()) {
            drawRect(Brush.verticalGradient(listOf(p.bg1, p.bg2)))
            vignette(if (p.isLight) 0.10f else 0.35f)
        }
    }
}

private fun DrawScope.vignette(strength: Float) {
    drawRect(
        Brush.radialGradient(
            listOf(Color.Transparent, Color.Black.copy(alpha = strength)),
            center = center, radius = size.maxDimension * 0.75f,
        ),
    )
}

@Composable
private fun AuroraBackdrop(p: Palette, modifier: Modifier) {
    val phase by rememberLoop(48_000)
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(p.bg1, p.bg2)))
        val a = if (p.isLight) 0.55f else 0.42f
        val blobs = listOf(
            Triple(p.accent, 0.0f, 0.62f),
            Triple(p.accent2, 0.33f, 0.55f),
            Triple(lerp(p.accent, Color(0xFFFF7EB3), 0.6f), 0.66f, 0.5f),
        )
        for ((color, off, r) in blobs) {
            val t = (phase + off) * 2 * PI
            val cx = size.width * (0.5f + 0.38f * cos(t).toFloat())
            val cy = size.height * (0.45f + 0.30f * sin(t * 2).toFloat())
            drawCircle(
                Brush.radialGradient(listOf(color.copy(alpha = a), Color.Transparent), center = Offset(cx, cy), radius = size.maxDimension * r),
                radius = size.maxDimension * r, center = Offset(cx, cy),
            )
        }
        // curtain ribbons
        // Soft-edged ribbons: several faint strokes of shrinking width stack into a glow.
        for (i in 0 until 3) {
            val y0 = size.height * (0.15f + i * 0.08f)
            val step = size.width / 48
            fun yAt(x: Float) = y0 + sin((x / size.width * 3 + phase * 2 * PI + i).toDouble()).toFloat() * size.height * 0.06f
            val path = androidx.compose.ui.graphics.Path().apply {
                var x = -step
                moveTo(x, yAt(x))
                while (x <= size.width + step) { x += step; lineTo(x, yAt(x)) }
            }
            for (k in 1..5) {
                drawPath(
                    path, p.accent2.copy(alpha = 0.028f),
                    style = Stroke(width = size.height * 0.022f * k, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
                )
            }
        }
        if (!p.isLight) vignette(0.3f)
    }
}

@Composable
private fun NeonBackdrop(p: Palette, modifier: Modifier) {
    val phase by rememberLoop(6_000)
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(p.bg1, p.bg2, Color.Black)))
        val horizon = size.height * 0.8f
        // sunset glow at horizon
        drawCircle(
            Brush.radialGradient(listOf(p.accent2.copy(alpha = 0.35f), Color.Transparent), center = Offset(size.width / 2, horizon), radius = size.width * 0.45f),
            radius = size.width * 0.45f, center = Offset(size.width / 2, horizon),
        )
        // Perspective grid. It fades in from the horizon so it stays out from behind the cards
        // and only reads clearly along the bottom edge of the screen.
        val gridColor = p.accent.copy(alpha = 0.3f)
        val vanishing = Offset(size.width / 2, horizon)
        val fade = Brush.verticalGradient(
            0f to Color.Transparent, 0.45f to gridColor.copy(alpha = 0.05f), 1f to gridColor,
            startY = horizon, endY = size.height,
        )
        for (i in -14..14) {
            val xBottom = size.width / 2 + i * size.width / 9
            drawLine(fade, vanishing, Offset(xBottom, size.height), strokeWidth = 1.5f)
        }
        for (k in 0 until 9) {
            val f = ((k + phase) / 9f)
            val y = horizon + (size.height - horizon) * f * f
            drawLine(gridColor.copy(alpha = 0.32f * f * f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
        }
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, p.accent2.copy(alpha = 0.10f), Color.Transparent), startY = horizon - 24f, endY = horizon + 24f),
            topLeft = Offset(0f, horizon - 24f), size = androidx.compose.ui.geometry.Size(size.width, 48f),
        )
        // stars
        val rnd = Random(7)
        repeat(60) {
            drawCircle(Color.White.copy(alpha = 0.15f + rnd.nextFloat() * 0.4f), 1f + rnd.nextFloat() * 1.5f,
                Offset(rnd.nextFloat() * size.width, rnd.nextFloat() * horizon * 0.9f))
        }
    }
}

@Composable
private fun PaperBackdrop(p: Palette, modifier: Modifier) {
    val specks = remember {
        val rnd = Random(11)
        List(900) { Triple(rnd.nextFloat(), rnd.nextFloat(), rnd.nextFloat()) }
    }
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.verticalGradient(listOf(p.bg1, p.bg2)))
        val ink = if (p.isLight) Color(0xFF5A4630) else Color(0xFFFFF1D6)
        for ((x, y, s) in specks) {
            drawCircle(ink.copy(alpha = 0.035f + s * 0.05f), radius = 0.6f + s * 1.6f, center = Offset(x * size.width, y * size.height))
        }
        // faint fibres
        val rnd = Random(3)
        repeat(70) {
            val x = rnd.nextFloat() * size.width; val y = rnd.nextFloat() * size.height
            val len = 8f + rnd.nextFloat() * 26f; val ang = rnd.nextFloat() * PI.toFloat()
            drawLine(ink.copy(alpha = 0.05f), Offset(x, y), Offset(x + cos(ang) * len, y + sin(ang) * len), strokeWidth = 0.8f)
        }
        vignette(if (p.isLight) 0.12f else 0.35f)
    }
}

@Composable
private fun TerminalBackdrop(p: Palette, modifier: Modifier) {
    val phase by rememberLoop(8_000)
    Canvas(modifier.fillMaxSize()) {
        drawRect(Brush.radialGradient(listOf(lerp(p.bg2, p.glow, 0.06f), p.bg1), center = center, radius = size.maxDimension * 0.7f))
        var y = 0f
        while (y < size.height) {
            drawLine(Color.Black.copy(alpha = 0.28f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.2f)
            y += 4f
        }
        // rolling refresh band
        val by = size.height * phase
        drawRect(
            Brush.verticalGradient(listOf(Color.Transparent, p.glow.copy(alpha = 0.05f), Color.Transparent), startY = by - 80f, endY = by + 80f),
            topLeft = Offset(0f, by - 80f), size = androidx.compose.ui.geometry.Size(size.width, 160f),
        )
        vignette(0.55f)
    }
}
