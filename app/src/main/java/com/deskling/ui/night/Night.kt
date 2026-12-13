package com.deskling.ui.night

import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deskling.ui.components.clockText
import com.deskling.ui.components.rememberNow
import com.deskling.ui.components.shortTime
import com.deskling.ui.theme.LocalLook
import java.time.Instant
import java.time.ZoneId

private val NightRed = Color(0xFFB0281C)

/** Dim red clock on pure black: easy on sleepy eyes, almost no light, nothing to burn in. */
@Composable
fun NightClock(use24h: Boolean, nextRingMs: Long?, modifier: Modifier = Modifier, shift: IntOffset = IntOffset.Zero, onTap: () -> Unit) {
    val now = rememberNow(1000)
    val look = LocalLook.current
    val ct = clockText(now.toLocalTime(), use24h)
    Box(
        modifier.background(Color.Black).clickable(remember { MutableInteractionSource() }, null, onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        // Only the digits move (anti burn-in); the black fills the whole screen.
        Column(Modifier.offset { shift }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                ct.hhmm + if (ct.suffix.isNotEmpty()) " " + ct.suffix.lowercase() else "",
                color = NightRed.copy(alpha = 0.85f), fontFamily = look.theme.clockFont, fontWeight = FontWeight.Light, fontSize = 120.sp,
            )
            if (nextRingMs != null) {
                val t = Instant.ofEpochMilli(nextRingMs).atZone(ZoneId.systemDefault()).toLocalTime()
                Text("Alarm " + shortTime(t, use24h), color = NightRed.copy(alpha = 0.5f), fontFamily = look.theme.uiFont, fontSize = 18.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("Tap or wave to peek", color = NightRed.copy(alpha = 0.25f), fontFamily = look.theme.uiFont, fontSize = 12.sp)
        }
    }
}

/** The 15-minute dawn before a sunrise alarm: the screen warms from deep red to golden light. */
@Composable
fun SunriseOverlay(progress: Float, label: String, onHide: () -> Unit) {
    val p by animateFloatAsState(progress, label = "sunrise")
    val now = rememberNow(1000)
    val look = LocalLook.current
    val top = lerp(lerp(Color(0xFF05010A), Color(0xFF5A1A2E), (p * 2).coerceAtMost(1f)), Color(0xFFFFB46B), ((p - 0.5f) * 2).coerceIn(0f, 1f))
    val bottom = lerp(lerp(Color(0xFF1A0505), Color(0xFFE2532E), (p * 1.6f).coerceAtMost(1f)), Color(0xFFFFF1C9), ((p - 0.45f) * 1.8f).coerceIn(0f, 1f))
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(top, bottom)))
            .clickable(remember { MutableInteractionSource() }, null, onClick = onHide),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val ink = lerp(Color(0xFFFFC7A8), Color(0xFF5A2A10), ((p - 0.5f) * 2).coerceIn(0f, 1f))
            Text(shortTime(now.toLocalTime(), look.use24h), color = ink, fontFamily = look.theme.clockFont, fontSize = 96.sp, fontWeight = FontWeight.Light)
            Text(if (label.isBlank()) "Good morning. Sunrise is on its way." else "$label · sunrise is on its way", color = ink.copy(alpha = 0.8f), fontFamily = look.theme.uiFont, fontSize = 18.sp)
            Text("Tap to skip the sunrise", color = ink.copy(alpha = 0.45f), fontFamily = look.theme.uiFont, fontSize = 12.sp)
        }
    }
}
