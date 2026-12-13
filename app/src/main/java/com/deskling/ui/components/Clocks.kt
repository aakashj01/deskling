package com.deskling.ui.components

import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deskling.ui.theme.ClockStyle
import com.deskling.ui.theme.DeskLook
import com.deskling.ui.theme.LocalLook
import java.time.LocalTime

data class ClockText(val hhmm: String, val seconds: String, val suffix: String)

fun clockText(t: LocalTime, use24h: Boolean): ClockText {
    val h = if (use24h) t.hour else ((t.hour + 11) % 12 + 1)
    val hh = if (use24h) "%02d".format(h) else h.toString()
    return ClockText("$hh:${"%02d".format(t.minute)}", "%02d".format(t.second), if (use24h) "" else if (t.hour < 12) "AM" else "PM")
}

fun shortTime(t: LocalTime, use24h: Boolean): String {
    val c = clockText(t, use24h)
    return if (c.suffix.isEmpty()) c.hhmm else "${c.hhmm} ${c.suffix.lowercase()}"
}

/** The big clock, drawn in the current theme's style. [size] is the digit height. */
@Composable
fun BigClock(time: LocalTime, size: TextUnit, modifier: Modifier = Modifier, look: DeskLook = LocalLook.current) {
    val ct = clockText(time, look.use24h)
    val p = look.palette
    val seconds = if (look.showSeconds) ct.seconds else null
    val font = look.theme.clockFont
    val weight = look.theme.clockWeight
    when (look.theme.clockStyle) {
        ClockStyle.FLIP -> FlipClock(ct, seconds, size, modifier)
        ClockStyle.TERMINAL -> {
            // Monospace digits are wider than the other clock faces, so the terminal face is drawn smaller.
            val ts = size * 0.72f
            val blink = (time.second % 2) == 0
            Row(modifier, verticalAlignment = Alignment.Bottom) {
                Text("> ", color = p.subtext, fontFamily = font, fontSize = ts * 0.45f, modifier = Modifier.padding(bottom = (ts.value * 0.12f).dp))
                Text(
                    ct.hhmm + (seconds?.let { ":$it" } ?: ""), color = p.text, fontFamily = font, fontWeight = weight, fontSize = ts,
                    style = TextStyle(shadow = Shadow(p.glow.copy(alpha = 0.7f), Offset.Zero, 24f)).tight(ts),
                )
                Text(if (blink) "_" else " ", color = p.text, fontFamily = font, fontSize = ts, style = TextStyle().tight(ts))
                if (ct.suffix.isNotEmpty()) Suffix(ct.suffix, ts, look)
            }
        }
        else -> Row(modifier, verticalAlignment = Alignment.Bottom) {
            val style = when (look.theme.clockStyle) {
                ClockStyle.GRADIENT -> TextStyle(brush = Brush.linearGradient(listOf(p.accent, p.accent2, p.text)))
                ClockStyle.NEON -> TextStyle(color = p.text, shadow = Shadow(p.glow, Offset.Zero, 36f))
                else -> TextStyle(color = p.text)
            }
            Text(
                ct.hhmm, fontFamily = font, fontWeight = weight, fontSize = size,
                style = style.copy(letterSpacing = if (look.theme.clockStyle == ClockStyle.THIN) (-2).sp else 0.sp).tight(size),
            )
            if (seconds != null) {
                Text(
                    seconds, fontFamily = font, fontWeight = weight, fontSize = size * 0.32f, color = p.subtext,
                    modifier = Modifier.padding(start = 8.dp, bottom = (size.value * 0.16f).dp),
                )
            }
            if (ct.suffix.isNotEmpty()) Suffix(ct.suffix, size, look)
        }
    }
}

@Composable
private fun Suffix(s: String, size: TextUnit, look: DeskLook) {
    Text(
        s, fontFamily = look.theme.uiFont, fontSize = size * 0.22f, color = look.palette.subtext, fontWeight = FontWeight.Medium,
        modifier = Modifier.padding(start = 8.dp, bottom = (size.value * 0.18f).dp),
    )
}

@Composable
private fun FlipClock(ct: ClockText, seconds: String?, size: TextUnit, modifier: Modifier) {
    val h = with(LocalDensity.current) { size.toDp() } * 1.18f
    val w = h * 0.66f
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val chars = ct.hhmm.toCharArray()
        for (c in chars) {
            if (c == ':') Spacer(Modifier.width(w * 0.18f)) else FlipDigit(c, w, h, size)
        }
        if (seconds != null) {
            Spacer(Modifier.width(w * 0.15f))
            for (c in seconds) FlipDigit(c, w * 0.45f, h * 0.45f, size * 0.45f)
        }
        if (ct.suffix.isNotEmpty()) Suffix(ct.suffix, size, LocalLook.current)
    }
}

@Composable
private fun FlipDigit(char: Char, w: androidx.compose.ui.unit.Dp, h: androidx.compose.ui.unit.Dp, size: TextUnit) {
    val look = LocalLook.current
    val p = look.palette
    var current by remember { mutableStateOf(char) }
    var previous by remember { mutableStateOf(char) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(char) {
        if (char != current) {
            previous = current; current = char
            progress.snapTo(0f)
            progress.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
    }
    val cardTop = if (p.isLight) Color(0xFF2A2A2C) else Color(0xFF2C2C30)
    val cardBottom = if (p.isLight) Color(0xFF1F1F21) else Color(0xFF232327)
    val ink = Color(0xFFF3F1EC)

    @Composable
    fun Half(c: Char, top: Boolean, mod: Modifier = Modifier) {
        Box(
            mod.size(w, h)
                .drawWithContent {
                    val half = this.size.height / 2
                    clipRect(top = if (top) 0f else half, bottom = if (top) half else this.size.height) { this@drawWithContent.drawContent() }
                },
        ) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(cardTop, cardBottom))))
            Text(
                c.toString(), color = ink, fontFamily = look.theme.clockFont, fontSize = size * 1.05f, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center), style = TextStyle(lineHeight = size * 1.05f),
            )
        }
    }

    val prog = progress.value
    Box(Modifier.size(w, h)) {
        Half(current, top = true)
        Half(if (prog < 1f) previous else current, top = false)
        if (prog < 0.5f) {
            Half(previous, top = true, Modifier.graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.5f); rotationX = -180f * prog; cameraDistance = 14f * density
            })
        } else if (prog < 1f) {
            Half(current, top = false, Modifier.graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.5f); rotationX = 180f * (1f - prog); cameraDistance = 14f * density
            })
        }
        // hinge line
        Box(Modifier.align(Alignment.Center).size(w, 2.dp).background(Color.Black.copy(alpha = 0.55f)))
    }
}

/**
 * The big clock, sized to fill the space it is given (width and height) whatever the
 * theme's face, font, 12/24 h setting or seconds. Sized from a fixed sample time so it
 * doesn't change size as the digits change.
 */
@Composable
fun FitClock(time: LocalTime, modifier: Modifier = Modifier, maxSize: TextUnit = 240.sp) {
    val look = LocalLook.current
    SubcomposeLayout(modifier) { c ->
        val ref = 100.sp
        val probe = subcompose("probe") { BigClock(LocalTime.of(23, 58, 58), ref, look = look) }
            .map { it.measure(Constraints()) }
        val w = probe.maxOf { it.width }.coerceAtLeast(1)
        val h = probe.maxOf { it.height }.coerceAtLeast(1)
        val byW = if (c.hasBoundedWidth) c.maxWidth.toFloat() / w else Float.MAX_VALUE
        val byH = if (c.hasBoundedHeight) c.maxHeight.toFloat() / h else Float.MAX_VALUE
        val size = (ref.value * minOf(byW, byH) * 0.96f).coerceIn(24f, maxSize.value).sp
        val real = subcompose("real") { BigClock(time, size, look = look) }
            .map { it.measure(Constraints(maxWidth = c.maxWidth, maxHeight = c.maxHeight)) }
        val rw = real.maxOf { it.width }
        val rh = real.maxOf { it.height }
        val width = if (c.hasBoundedWidth) maxOf(rw, c.minWidth) else rw
        val height = if (c.hasBoundedHeight) maxOf(rh, c.minHeight) else rh
        layout(width, height) { real.forEach { it.place(0, (height - it.height) / 2) } }
    }
}

/** Line box trimmed to the font size, so a fitted clock isn't held back by empty line padding. */
private fun TextStyle.tight(size: TextUnit) = copy(
    fontFeatureSettings = "tnum", // equal-width digits: the clock keeps its size as the time changes
    lineHeight = size,
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
    platformStyle = PlatformTextStyle(includeFontPadding = false),
)
