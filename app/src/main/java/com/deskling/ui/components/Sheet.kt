package com.deskling.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deskling.ui.theme.LocalLook
import kotlin.math.abs

/**
 * A large in-app sheet over a dimmed screen: used for the shop, editors and pickers. Tapping
 * outside closes it.
 */
@Composable
fun DeskSheet(
    title: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val p = LocalLook.current.palette
    val none = remember { MutableInteractionSource() }
    Box(
        Modifier
            .layout { measurable, constraints ->
                // Reach past the pager's top padding so the dimming covers the whole screen.
                val extra = 16.dp.roundToPx()
                val w = constraints.maxWidth + 2 * extra
                val h = constraints.maxHeight + 2 * extra
                val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h))
                layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-extra, -extra) }
            }
            .background(Color.Black.copy(alpha = 0.5f))
            .clickable(none, null, onClick = onClose)
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp).clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(lerp(p.bg1, p.card.copy(alpha = 1f), 0.15f), p.bg2)))
                .border(1.dp, p.text.copy(alpha = 0.1f), RoundedCornerShape(28.dp))
                .clickable(none, null) {}
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskText(title, size = 22.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                actions()
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close", tint = p.text) }
            }
            content()
        }
    }
}

/**
 * A looping scroll wheel, like a clock's time picker. [count] values, labelled by [label];
 * reports the centred value through [onSelected].
 */
@Composable
fun WheelPicker(
    count: Int,
    initial: Int,
    label: (Int) -> String,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 46.dp,
    textSize: TextUnit = 34.sp,
) {
    val p = LocalLook.current.palette
    val look = LocalLook.current
    val repeats = 1000
    val start = (repeats / 2) * count + initial
    val state = rememberLazyListState(start - 1)
    val fling = rememberSnapFlingBehavior(state)
    val centre by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - mid) }?.index ?: start
        }
    }
    val report by rememberUpdatedState(onSelected)
    LaunchedEffect(centre) { report(centre % count) }
    Box(modifier.height(itemHeight * 3)) {
        Box(
            Modifier.align(Alignment.Center).fillMaxWidth().height(itemHeight)
                .clip(RoundedCornerShape(14.dp)).background(p.accent.copy(alpha = 0.14f)),
        )
        LazyColumn(state = state, flingBehavior = fling, horizontalAlignment = Alignment.CenterHorizontally) {
            items(count * repeats) { i ->
                Box(Modifier.height(itemHeight).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        label(i % count),
                        fontSize = textSize, fontFamily = look.theme.clockFont,
                        color = if (i == centre) p.text else p.subtext.copy(alpha = 0.55f),
                        fontWeight = if (i == centre) FontWeight.Medium else FontWeight.Light,
                    )
                }
            }
        }
    }
}
