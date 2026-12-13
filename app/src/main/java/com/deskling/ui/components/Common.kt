package com.deskling.ui.components

import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deskling.ui.theme.LocalLook
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Where "now" comes from: the real clock, or a fixed one for previews and screenshots. */
fun interface DeskClock {
    fun nowMs(): Long
}

val LocalDeskClock = staticCompositionLocalOf { DeskClock { System.currentTimeMillis() } }
/** When true, looping animations hold still (screenshots, low-power). */
val LocalStillFrames = staticCompositionLocalOf { false }

/** Ticks on each wall-clock boundary of [periodMs]. */
@Composable
fun rememberNowMs(periodMs: Long = 1000L): State<Long> {
    val clock = LocalDeskClock.current
    val state = remember { mutableLongStateOf(clock.nowMs()) }
    val still = LocalStillFrames.current
    LaunchedEffect(periodMs, clock, still) {
        if (still) return@LaunchedEffect
        while (true) {
            val now = clock.nowMs()
            state.longValue = now
            delay(periodMs - now % periodMs + 5)
        }
    }
    return state
}

@Composable
fun rememberNow(periodMs: Long = 1000L): ZonedDateTime {
    val ms = rememberNowMs(periodMs).value
    return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    padding: Dp = 14.dp,
    corner: Dp = 20.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val p = LocalLook.current.palette
    val shape = RoundedCornerShape(corner)
    Box(
        modifier
            .clip(shape)
            .background(p.card)
            .border(1.dp, p.text.copy(alpha = if (p.isLight) 0.06f else 0.08f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content,
    )
}

@Composable
fun DeskText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    weight: FontWeight = FontWeight.Normal,
    color: Color = LocalLook.current.palette.text,
    maxLines: Int = 1,
    style: TextStyle = TextStyle.Default,
) {
    Text(
        text, modifier,
        color = color, fontSize = size, fontWeight = weight,
        fontFamily = LocalLook.current.theme.uiFont,
        maxLines = maxLines, overflow = TextOverflow.Ellipsis,
        style = style,
    )
}

@Composable
fun SubText(text: String, modifier: Modifier = Modifier, size: TextUnit = 13.sp, maxLines: Int = 1, align: TextAlign? = null) =
    DeskText(
        text, modifier, size, color = LocalLook.current.palette.subtext, maxLines = maxLines,
        style = if (align != null) TextStyle(textAlign = align) else TextStyle.Default,
    )

@Composable
fun Pill(
    modifier: Modifier = Modifier,
    tint: Color = LocalLook.current.palette.accent,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(tint.copy(alpha = 0.16f))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier, color: Color = LocalLook.current.palette.accent, height: Dp = 6.dp) {
    val p = LocalLook.current.palette
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(p.text.copy(alpha = 0.1f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(height).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    DeskText(text.uppercase(), modifier.padding(bottom = 6.dp), size = 11.sp, weight = FontWeight.SemiBold,
        color = LocalLook.current.palette.subtext, style = TextStyle(letterSpacing = 1.6.sp))
}

/** True on a phone held upright (or any screen under 600 dp wide): layouts stack instead of sitting side by side. */
@Composable
fun isNarrow(): Boolean = LocalConfiguration.current.screenWidthDp < 600

/**
 * Two parts side by side on wide screens ([first] is [firstWidth] wide, [second] takes the rest),
 * or stacked in one scrolling column on narrow ones.
 */
@Composable
fun SplitOrStack(
    narrow: Boolean,
    firstWidth: Dp,
    gap: Dp = 24.dp,
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit,
) {
    if (narrow) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            first(Modifier.fillMaxWidth())
            Spacer(Modifier.height(gap))
            second(Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
    } else {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            first(Modifier.width(firstWidth).fillMaxHeight())
            second(Modifier.weight(1f).fillMaxHeight())
        }
    }
}
