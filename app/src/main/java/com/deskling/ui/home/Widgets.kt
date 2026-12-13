@file:OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)

package com.deskling.ui.home

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.AirLevels
import com.deskling.core.AirQuality
import com.deskling.core.AqiScale
import com.deskling.core.Band
import com.deskling.core.Countdown
import com.deskling.core.CountdownMath
import com.deskling.core.HomeWidget
import com.deskling.core.HomeWidgets
import com.deskling.core.MoonCalc
import com.deskling.core.Progress
import com.deskling.core.WidgetLayout
import com.deskling.data.Settings
import com.deskling.data.StickyNote
import com.deskling.ui.components.DeskSheet
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.GlassCard
import com.deskling.ui.components.LocalStillFrames
import com.deskling.ui.components.MoonDisc
import com.deskling.ui.components.ProgressBar
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.components.rememberNow
import com.deskling.ui.components.shortTime
import com.deskling.ui.theme.LocalLook
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Below this width a widget switches to its compact layout. */
private val CompactWidth = 240.dp

val HomeWidget.icon: ImageVector
    get() = when (this) {
        HomeWidget.CLOCKS -> Icons.Rounded.Public
        HomeWidget.COUNTDOWNS -> Icons.Rounded.HourglassBottom
        HomeWidget.AIR -> Icons.Rounded.Air
        HomeWidget.SKY -> Icons.Rounded.NightsStay
        HomeWidget.NOTE -> Icons.Rounded.StickyNote2
    }

/** Colours for levels 0 (best) to 5 (worst), the familiar green-to-maroon air quality ramp. */
private val LevelColors = listOf(
    Color(0xFF3FB97A), Color(0xFFE2C33F), Color(0xFFF0913A), Color(0xFFE5484D), Color(0xFF9A5BD6), Color(0xFF8E2C48),
)

/** India's AQI has its own familiar colours: dark green, light green, yellow, orange, red, maroon. */
private val IndiaColors = listOf(
    Color(0xFF2E9E5B), Color(0xFF9CCB3B), Color(0xFFE2C33F), Color(0xFFF0913A), Color(0xFFE5484D), Color(0xFF8E2C48),
)

private fun AqiScale.colors() = if (this == AqiScale.INDIA) IndiaColors else LevelColors

// ----------------------------------------------------------------------------- the grid

/** The home screen's widget area: one large spot, or two spots side by side. */
@Composable
internal fun WidgetArea(
    vm: DeskViewModel,
    modifier: Modifier,
    onNote: () -> Unit,
    onCountdowns: () -> Unit,
    onSettings: () -> Unit,
    onEdit: () -> Unit,
) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val spots = settings.homeWidgets.spots
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        spots.forEachIndexed { i, list ->
            val m = Modifier.weight(1f).fillMaxHeight()
            if (list.isEmpty()) EmptySpot(m, onEdit)
            else WidgetStack(vm, list, i, m, onNote, onCountdowns, onSettings, onEdit)
        }
    }
}

@Composable
private fun EmptySpot(modifier: Modifier, onEdit: () -> Unit) {
    val p = LocalLook.current.palette
    GlassCard(modifier, onClick = onEdit) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(Icons.Rounded.Add, null, Modifier.size(28.dp), tint = p.accent)
            Spacer(Modifier.height(6.dp))
            DeskText("Add a widget", size = 14.sp, color = p.subtext)
        }
    }
}

/**
 * One spot. With several widgets it turns to the next every 15 seconds (the second spot half a
 * turn later, so the two never flip together) and stays put for a minute after a swipe.
 * A long press opens the widget editor.
 */
@Composable
private fun WidgetStack(
    vm: DeskViewModel,
    widgets: List<HomeWidget>,
    index: Int,
    modifier: Modifier,
    onNote: () -> Unit,
    onCountdowns: () -> Unit,
    onSettings: () -> Unit,
    onEdit: () -> Unit,
) {
    val look = LocalLook.current
    val haptics = LocalHapticFeedback.current
    val pager = rememberPagerState { widgets.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    var lastSwipe by remember { mutableLongStateOf(0L) }
    LaunchedEffect(dragged) { if (dragged) lastSwipe = System.currentTimeMillis() }
    val still = LocalStillFrames.current
    LaunchedEffect(widgets) {
        if (still || widgets.size < 2) return@LaunchedEffect
        delay(index * 7_500L)
        while (true) {
            delay(15_000)
            if (System.currentTimeMillis() - lastSwipe > 60_000 && !pager.isScrollInProgress) {
                pager.animateScrollToPage((pager.currentPage + 1) % widgets.size, animationSpec = tween(700))
            }
        }
    }
    GlassCard(modifier, padding = 0.dp) {
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().testTag("glance$index"), key = { widgets.getOrElse(it) { HomeWidget.CLOCKS }.name }) { i ->
                val w = widgets.getOrNull(i) ?: return@HorizontalPager
                BoxWithConstraints(
                    Modifier.fillMaxSize()
                        .combinedClickable(
                            onClick = {
                                when (w) {
                                    HomeWidget.NOTE -> onNote()
                                    HomeWidget.COUNTDOWNS -> onCountdowns()
                                    HomeWidget.CLOCKS, HomeWidget.AIR -> onSettings()
                                    HomeWidget.SKY -> {}
                                }
                            },
                            onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onEdit() },
                            onLongClickLabel = "Edit widgets",
                        ),
                ) {
                    val compact = maxWidth < CompactWidth
                    Box(Modifier.fillMaxSize().padding(start = if (compact) 12.dp else 16.dp, end = if (compact) 12.dp else 16.dp, top = 14.dp)) {
                        WidgetBody(vm, w, compact)
                    }
                }
            }
            if (widgets.size > 1) {
                Row(
                    Modifier.fillMaxWidth().height(22.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                ) {
                    widgets.indices.forEach { i ->
                        val selected = i == pager.currentPage
                        Box(
                            Modifier.padding(horizontal = 3.dp).size(width = if (selected) 14.dp else 5.dp, height = 5.dp).clip(CircleShape)
                                .background(look.palette.text.copy(alpha = if (selected) 0.65f else 0.22f)),
                        )
                    }
                }
            } else Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun WidgetBody(vm: DeskViewModel, w: HomeWidget, compact: Boolean) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val now = rememberNow(1000)
    when (w) {
        HomeWidget.CLOCKS -> {
            WorldClocks(settings.worldClocks, compact)
        }
        HomeWidget.COUNTDOWNS -> {
            val countdowns by vm.stores.countdowns.flow.collectAsStateWithLifecycle()
            Countdowns(countdowns, now.toLocalDate(), compact)
        }
        HomeWidget.AIR -> AirCard(vm, compact)
        HomeWidget.SKY -> SkyCard(vm, compact)
        HomeWidget.NOTE -> {
            val note by vm.stores.note.flow.collectAsStateWithLifecycle()
            NoteCard(note)
        }
    }
}

// ----------------------------------------------------------------------------- widgets

@Composable
private fun WorldClocks(zones: List<String>, compact: Boolean) {
    val now = rememberNow(1000)
    val look = LocalLook.current
    Column(Modifier.fillMaxSize()) {
        SectionLabel("World clocks")
        if (zones.isEmpty()) {
            SubText("Tap to add cities.", size = 14.sp, maxLines = 2)
            return
        }
        Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp)) {
            zones.take(if (compact) 3 else 4).forEach { id ->
                val z = runCatching { ZoneId.of(id) }.getOrNull() ?: return@forEach
                val t = now.withZoneSameInstant(z)
                val dayDiff = t.toLocalDate().toEpochDay() - now.toLocalDate().toEpochDay()
                val night = t.hour < 6 || t.hour >= 20
                val dot: @Composable () -> Unit = {
                    Box(Modifier.size(if (compact) 7.dp else 8.dp).clip(CircleShape).background(if (night) Color(0xFF7C83FD) else Color(0xFFFFC94A)))
                }
                val dayTag = if (dayDiff > 0) "+1d" else if (dayDiff < 0) "-1d" else null
                if (compact) Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        dot(); Spacer(Modifier.width(6.dp))
                        SubText(cityOf(id), Modifier.weight(1f), size = 12.sp)
                        if (dayTag != null) SubText(dayTag, size = 10.sp)
                    }
                    DeskText(shortTime(t.toLocalTime(), look.use24h), size = 17.sp, weight = FontWeight.Medium)
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    dot(); Spacer(Modifier.width(8.dp))
                    DeskText(cityOf(id), Modifier.weight(1f), size = 15.sp)
                    if (dayTag != null) SubText("$dayTag ", size = 11.sp)
                    DeskText(shortTime(t.toLocalTime(), look.use24h), size = 17.sp, weight = FontWeight.Medium)
                }
            }
        }
    }
}

private fun cityOf(zone: String) = zone.substringAfterLast('/').replace('_', ' ')

@Composable
private fun Countdowns(list: List<Countdown>, today: LocalDate, compact: Boolean) {
    val p = LocalLook.current.palette
    Column(Modifier.fillMaxSize()) {
        SectionLabel("Countdowns")
        if (list.isEmpty()) {
            SubText("Tap to add a trip, birthday or deadline.", size = 14.sp, maxLines = 3)
            return
        }
        val sorted = list.sortedBy { CountdownMath.daysUntil(it, today).let { d -> if (d < 0) Long.MAX_VALUE else d } }
        if (compact) {
            val first = sorted.first()
            DeskText(CountdownMath.label(CountdownMath.daysUntil(first, today)), size = 24.sp, weight = FontWeight.SemiBold, color = p.accent)
            DeskText(first.title, size = 14.sp, maxLines = 2)
            Spacer(Modifier.height(8.dp))
            sorted.drop(1).take(2).forEach { c ->
                val d = CountdownMath.daysUntil(c, today)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SubText(c.title, Modifier.weight(1f), size = 12.sp)
                    SubText(if (d > 1) " ${d}d" else " " + CountdownMath.label(d), size = 12.sp)
                }
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            sorted.take(4).forEach { c ->
                val d = CountdownMath.daysUntil(c, today)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DeskText(c.title, Modifier.weight(1f), size = 15.sp)
                    DeskText(CountdownMath.label(d), size = 16.sp, weight = FontWeight.SemiBold, color = p.accent)
                }
            }
        }
    }
}

@Composable
private fun SunTime(icon: ImageVector, label: String, time: String) {
    val p = LocalLook.current.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, label, Modifier.size(13.dp), tint = p.accent)
        Spacer(Modifier.width(3.dp))
        SubText(time)
    }
}

@Composable
private fun SkyCard(vm: DeskViewModel, compact: Boolean) {
    val weather by vm.stores.weather.flow.collectAsStateWithLifecycle()
    val now = rememberNow(60_000)
    val look = LocalLook.current
    val moon = MoonCalc.phase(now.toInstant())
    val zone = ZoneId.systemDefault()
    val today = weather?.daily?.firstOrNull()?.takeIf { it.sunrise > 0 }
    val rise = today?.let { shortTime(Instant.ofEpochSecond(it.sunrise).atZone(zone).toLocalTime(), look.use24h) }
    val set = today?.let { shortTime(Instant.ofEpochSecond(it.sunset).atZone(zone).toLocalTime(), look.use24h) }
    val ldt = now.toLocalDateTime()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionLabel("Sky & time")
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoonDisc(moon.phase, if (compact) 28.dp else 34.dp)
            Spacer(Modifier.width(if (compact) 8.dp else 10.dp))
            Column(Modifier.weight(1f)) {
                DeskText(moon.name.label, size = if (compact) 13.sp else 15.sp, maxLines = 2)
                SubText("${(moon.illumination * 100).roundToInt()}% lit", size = if (compact) 11.sp else 13.sp)
            }
            if (!compact && rise != null && set != null) {
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    SunTime(Icons.Rounded.ArrowUpward, "Sunrise", rise)
                    SunTime(Icons.Rounded.ArrowDownward, "Sunset", set)
                }
            }
        }
        if (compact) {
            if (rise != null && set != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SunTime(Icons.Rounded.ArrowUpward, "Sunrise", rise)
                SunTime(Icons.Rounded.ArrowDownward, "Sunset", set)
            }
            val f = Progress.day(ldt)
            Row(verticalAlignment = Alignment.CenterVertically) {
                SubText("Day", Modifier.width(32.dp), size = 11.sp)
                ProgressBar(f, Modifier.weight(1f), height = 5.dp)
                SubText(" ${(f * 100).roundToInt()}%", size = 11.sp)
            }
        } else {
            for ((label, f) in listOf("Day" to Progress.day(ldt), "Week" to Progress.week(ldt), "Year" to Progress.year(ldt))) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SubText(label, Modifier.width(44.dp), size = 12.sp)
                    ProgressBar(f, Modifier.weight(1f), height = 6.dp)
                    SubText(" ${(f * 100).roundToInt()}%", Modifier.width(40.dp), size = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun NoteCard(note: StickyNote) {
    Column(Modifier.fillMaxSize()) {
        SectionLabel("Sticky note")
        if (note.strokes.isEmpty()) {
            SubText("Tap to scribble a note with your finger.", size = 14.sp, maxLines = 3)
            return
        }
        Box(
            Modifier.fillMaxSize().padding(bottom = 6.dp).clip(RoundedCornerShape(10.dp)).background(NotePapers[note.paper % NotePapers.size]),
        ) { NoteDrawing(note, Modifier.fillMaxSize()) }
    }
}

// ----------------------------------------------------------------------------- air & UV

@Composable
private fun AirCard(vm: DeskViewModel, compact: Boolean) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val weather by vm.stores.weather.flow.collectAsStateWithLifecycle()
    val now = rememberNow(60_000)
    val look = LocalLook.current
    val air = weather?.air
    // Compact cards don't scroll: the advice takes what room is left and ends in "…" if it must.
    Column(if (compact) Modifier.fillMaxSize().padding(bottom = 4.dp) else Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        SectionLabel("Air & UV")
        when {
            settings.place == null -> { SubText("Tap to choose your city for air quality and UV.", size = 14.sp, maxLines = 3); return@Column }
            air == null -> { SubText("Air quality will show after the next weather update.", size = 13.sp, maxLines = 3); return@Column }
        }
        air!!
        val scale = settings.aqiScale
        val aqi = AirLevels.aqi(air, scale)
        val uvNow = air.uvNow
        val uvBand = uvNow?.let { AirLevels.uv(it) }
        val peakLine = uvPeakLine(air, weather?.daily?.firstOrNull()?.uvMax, now.toEpochSecond(), look.use24h)
        if (compact) {
            Reading(aqi?.first?.toString() ?: "–", aqi?.second, aqi?.second?.short ?: "No reading", "AQI", compact = true, colors = scale.colors())
            Spacer(Modifier.height(6.dp))
            Reading(uvNow?.let { AirLevels.uvText(it) } ?: "–", uvBand, uvBand?.label ?: "No reading", "UV", compact = true)
            Spacer(Modifier.height(6.dp))
            adviceOf(aqi?.second, uvBand, single = true)?.let { SubText(it, Modifier.weight(1f, fill = false), size = 12.sp, maxLines = 3) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    SubText(scale.label, size = 12.sp)
                    Reading(aqi?.first?.toString() ?: "–", aqi?.second, aqi?.second?.label ?: "No reading", null, compact = false, colors = scale.colors())
                    air.pm25?.let { SubText("PM2.5 ${it.roundToInt()} µg/m³", size = 11.sp, maxLines = 2) }
                }
                Column(Modifier.weight(1f)) {
                    SubText("UV index", size = 12.sp)
                    Reading(uvNow?.let { AirLevels.uvText(it) } ?: "–", uvBand, uvBand?.label ?: "No reading", null, compact = false)
                    peakLine?.let { SubText(it, size = 11.sp, maxLines = 2) }
                }
            }
            Spacer(Modifier.height(8.dp))
            adviceOf(aqi?.second, uvBand)?.let { SubText(it, size = 12.sp, maxLines = 2) }
        }
    }
}

/** A number with a coloured dot and its band, e.g. "87 ● Moderate". */
@Composable
private fun Reading(value: String, band: Band?, label: String, tag: String?, compact: Boolean, colors: List<Color> = LevelColors) {
    val p = LocalLook.current.palette
    val color = band?.let { colors[it.level] } ?: p.subtext
    val dotLabel: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(5.dp))
            DeskText(label, size = if (compact) 12.sp else 13.sp, weight = FontWeight.Medium, maxLines = 2)
        }
    }
    if (compact) {
        // Narrow: the band goes under the number so long names like "Very unhealthy" get the full width.
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                DeskText(value, size = 22.sp, weight = FontWeight.SemiBold)
                if (tag != null) { Spacer(Modifier.width(5.dp)); SubText(tag, Modifier.padding(bottom = 3.dp), size = 11.sp) }
            }
            dotLabel()
        }
    } else Row(verticalAlignment = Alignment.CenterVertically) {
        DeskText(value, size = 34.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        dotLabel()
    }
}

/**
 * What to do about it: both pieces of advice when both matter, or with [single] (small widgets)
 * only the more pressing one.
 */
private fun adviceOf(aqi: Band?, uv: Band?, single: Boolean = false): String? {
    val a = aqi?.takeIf { it.level >= 1 }
    val u = uv?.takeIf { it.level >= 1 }
    return when {
        a != null && u != null && single -> (if (u.level > a.level) u else a).advice + "."
        a != null && u != null -> "${a.advice}. ${u.advice}."
        a != null -> "${a.advice}."
        u != null -> "${u.advice}."
        aqi != null -> "${aqi.advice}."
        else -> null
    }
}

private fun uvPeakLine(air: AirQuality, dailyMax: Double?, nowS: Long, use24h: Boolean): String? {
    val peak = air.uvPeak
    val at = air.uvPeakAt
    if (peak != null && at != null && peak >= 0.5 && at > nowS + 1800) {
        val t = Instant.ofEpochSecond(at).atZone(ZoneId.systemDefault()).toLocalTime()
        return "Peaks at ${AirLevels.uvText(peak)} around ${shortTime(t, use24h)}"
    }
    return dailyMax?.takeIf { it > 0 }?.let { "Today's high ${AirLevels.uvText(it)}" }
}

// ----------------------------------------------------------------------------- editor

/** Sheet for editing the home widgets, opened by a long press on any widget. */
@Composable
internal fun WidgetEditorSheet(vm: DeskViewModel, onClose: () -> Unit) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    DeskSheet("Home widgets", onClose) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            WidgetEditor(settings) { f -> vm.updateSettings(f) }
        }
    }
}

/** Choose the layout, then what goes in each spot and in which order. Used in the sheet and in Settings. */
@Composable
fun WidgetEditor(s: Settings, update: ((Settings) -> Settings) -> Unit) {
    val hw = s.homeWidgets
    fun set(f: (HomeWidgets) -> HomeWidgets) = update { it.copy(homeWidgets = f(it.homeWidgets)) }
    val p = LocalLook.current.palette
    GlassCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel("Layout")
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (l in WidgetLayout.entries) LayoutTile(l, hw.layout == l) { set { it.copy(layout = l) } }
            }
        }
    }
    val spotNames = if (hw.layout == WidgetLayout.ONE) listOf("Widgets") else listOf("Left", "Right")
    val spotCards: @Composable (Modifier) -> Unit = { m ->
        hw.spots.forEachIndexed { i, list ->
            GlassCard(m, padding = 16.dp) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionLabel(spotNames[i])
                    if (list.isEmpty()) SubText("Empty. Add a widget below.", size = 13.sp)
                    list.forEachIndexed { k, w ->
                        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(w.icon, null, Modifier.size(20.dp), tint = p.accent)
                            Spacer(Modifier.width(10.dp))
                            DeskText(w.label, Modifier.weight(1f), size = 15.sp)
                            IconButton(onClick = { set { it.move(i, w, -1) } }, enabled = k > 0, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowUp, "Move ${w.label} up", tint = if (k > 0) p.text else p.text.copy(alpha = 0.2f))
                            }
                            IconButton(onClick = { set { it.move(i, w, +1) } }, enabled = k < list.lastIndex, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.KeyboardArrowDown, "Move ${w.label} down", tint = if (k < list.lastIndex) p.text else p.text.copy(alpha = 0.2f))
                            }
                            IconButton(onClick = { set { it.remove(i, w) } }, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.Close, "Remove ${w.label}", tint = p.subtext)
                            }
                        }
                    }
                    val addable = hw.addable(i)
                    if (addable.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            for (w in addable) AddChip(w.label) { set { it.add(i, w) } }
                        }
                    }
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Side by side only when each list still has room for its name and three buttons.
        if (hw.layout == WidgetLayout.TWO && maxWidth >= 600.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) { spotCards(Modifier.weight(1f)) }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { spotCards(Modifier.fillMaxWidth()) }
        }
    }
    SubText(
        (if (hw.layout == WidgetLayout.TWO) "Adding a widget that's in the other spot moves it here. " else "") +
            "A spot with more than one widget changes every 15 seconds; swipe it to flip through. " +
            "Long-press any widget on the home screen to come back here.",
        size = 12.sp, maxLines = 4,
    )
}

@Composable
private fun LayoutTile(layout: WidgetLayout, selected: Boolean, onClick: () -> Unit) {
    val p = LocalLook.current.palette
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.clip(shape).border(if (selected) 2.dp else 1.dp, if (selected) p.accent else p.text.copy(alpha = 0.12f), shape)
            .background(if (selected) p.accent.copy(alpha = 0.1f) else Color.Transparent)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.size(80.dp, 40.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            val block = Modifier.fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(if (selected) p.accent.copy(alpha = 0.55f) else p.text.copy(alpha = 0.15f))
            if (layout == WidgetLayout.ONE) Box(block.weight(1f))
            else { Box(block.weight(1f)); Box(block.weight(1f)) }
        }
        Spacer(Modifier.height(6.dp))
        DeskText(layout.label, size = 13.sp, weight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
    }
}

@Composable
private fun AddChip(text: String, onClick: () -> Unit) {
    val p = LocalLook.current.palette
    Row(
        Modifier.clip(RoundedCornerShape(50)).background(p.text.copy(alpha = 0.07f)).clickable(onClick = onClick)
            .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Add, null, Modifier.size(16.dp), tint = p.accent)
        Spacer(Modifier.width(4.dp))
        DeskText(text, size = 13.sp, weight = FontWeight.Medium)
    }
}
