package com.deskling.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.Agenda
import com.deskling.core.CalEvent
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.GlassCard
import com.deskling.ui.components.SubText
import com.deskling.ui.components.rememberNow
import com.deskling.ui.components.shortTime
import com.deskling.ui.theme.LocalLook
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

@Composable
fun CalendarPanel(vm: DeskViewModel, onSettings: () -> Unit) {
    val events by vm.stores.events.flow.collectAsStateWithLifecycle()
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val now = rememberNow(30_000)
    val zone = ZoneId.systemDefault()
    val today = now.toLocalDate()
    var selected by remember { mutableStateOf(today) }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val connected = settings.useDeviceCalendar || settings.icsLinks.isNotEmpty()

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val portrait = maxHeight > maxWidth
        val gridH = minOf(maxWidth, 360.dp)
        val grid: @Composable (Modifier) -> Unit = { m ->
            MonthGrid(month, today, selected, events, zone, m,
                onMonth = { month = it },
                onPick = { selected = it; month = YearMonth.from(it) },
            )
        }
        val agenda: @Composable (Modifier) -> Unit = { m ->
            if (!connected) ConnectCard(m, onSettings)
            else AgendaList(events, selected, today, now.toInstant(), zone, settings.use24h, vm.calendarStatus, m)
        }
        if (portrait) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                grid(Modifier.fillMaxWidth().height(gridH))
                agenda(Modifier.fillMaxWidth().weight(1f))
            }
        } else {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                grid(Modifier.width(370.dp).fillMaxHeight())
                agenda(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

private fun eventColor(e: CalEvent, fallback: Color) = e.color?.let { Color(it) } ?: fallback

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    events: List<CalEvent>,
    zone: ZoneId,
    modifier: Modifier,
    onMonth: (YearMonth) -> Unit,
    onPick: (LocalDate) -> Unit,
) {
    val p = LocalLook.current.palette
    val first = month.atDay(1)
    val gridStart = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val byDay = remember(events, month) {
        val m = HashMap<LocalDate, MutableList<CalEvent>>()
        for (e in events) {
            var d = Instant.ofEpochMilli(e.startMs).atZone(zone).toLocalDate()
            val last = Instant.ofEpochMilli((e.endMs - 1).coerceAtLeast(e.startMs)).atZone(zone).toLocalDate()
            var guard = 0
            while (!d.isAfter(last) && guard++ < 40) { m.getOrPut(d) { mutableListOf() } += e; d = d.plusDays(1) }
        }
        m
    }
    GlassCard(modifier, padding = 14.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskText(
                    month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.year,
                    size = 20.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                IconButton(onClick = { onMonth(month.minusMonths(1)) }, Modifier.size(36.dp)) { Icon(Icons.Rounded.ChevronLeft, "Previous month", tint = p.text) }
                IconButton(onClick = { onMonth(month.plusMonths(1)) }, Modifier.size(36.dp)) { Icon(Icons.Rounded.ChevronRight, "Next month", tint = p.text) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp)) {
                for (d in DayOfWeek.entries) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        SubText(d.getDisplayName(TextStyle.NARROW, Locale.getDefault()), size = 12.sp)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f)) {
                for (week in 0 until 6) {
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        for (dow in 0 until 7) {
                            val day = gridStart.plusDays((week * 7 + dow).toLong())
                            val inMonth = day.month == month.month
                            val isToday = day == today
                            val isSel = day == selected
                            Box(
                                Modifier.weight(1f).fillMaxHeight().padding(2.dp).clip(RoundedCornerShape(12.dp))
                                    .then(if (isSel && !isToday) Modifier.border(1.5.dp, p.accent, RoundedCornerShape(12.dp)) else Modifier)
                                    .clickable { onPick(day) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Box(
                                        Modifier.size(30.dp).clip(CircleShape).background(if (isToday) p.accent else Color.Transparent),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        DeskText(
                                            day.dayOfMonth.toString(), size = 14.sp,
                                            weight = if (isToday) FontWeight.SemiBold else FontWeight.Normal,
                                            color = when { isToday -> Color.White; inMonth -> p.text; else -> p.subtext.copy(alpha = 0.5f) },
                                        )
                                    }
                                    Row(Modifier.height(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        byDay[day]?.take(3)?.forEach { e ->
                                            Box(Modifier.size(4.dp).clip(CircleShape).background(eventColor(e, p.accent).copy(alpha = if (inMonth) 1f else 0.4f)))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgendaList(
    events: List<CalEvent>,
    selected: LocalDate,
    today: LocalDate,
    now: Instant,
    zone: ZoneId,
    use24h: Boolean,
    status: String?,
    modifier: Modifier,
) {
    val p = LocalLook.current.palette
    val days = remember(events, selected) {
        (0L until 14L).map { selected.plusDays(it) }
            .map { it to Agenda.eventsOn(events, it, zone) }
            .filterIndexed { i, (_, list) -> i == 0 || list.isNotEmpty() }
    }
    val state = rememberLazyListState()
    LaunchedEffect(selected) { state.scrollToItem(0) }
    Column(modifier) {
        if (status != null) {
            Row(
                Modifier.padding(bottom = 8.dp).clip(RoundedCornerShape(50)).background(p.text.copy(alpha = 0.07f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.CloudOff, null, Modifier.size(14.dp), tint = p.subtext)
                Spacer(Modifier.width(6.dp))
                SubText("$status · showing saved events", size = 12.sp)
            }
        }
        LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 48.dp)) {
            for ((day, list) in days) {
                item(key = "h$day") { DayHeader(day, today, list.size) }
                if (list.isEmpty()) item(key = "e$day") { SubText("Nothing planned. Enjoy the space.", size = 14.sp, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)) }
                items(list, key = { "$day${it.startMs}${it.title}${it.source}" }) { e -> EventRow(e, now, zone, use24h) }
            }
        }
    }
}

@Composable
private fun DayHeader(day: LocalDate, today: LocalDate, count: Int) {
    val rel = when (day) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))
    }
    Row(Modifier.padding(top = 6.dp, start = 4.dp), verticalAlignment = Alignment.Bottom) {
        DeskText(rel, size = 20.sp, weight = FontWeight.SemiBold)
        Spacer(Modifier.width(10.dp))
        SubText(day.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())) + if (count > 0) " · $count event" + (if (count > 1) "s" else "") else "", size = 14.sp)
    }
}

@Composable
private fun EventRow(e: CalEvent, now: Instant, zone: ZoneId, use24h: Boolean) {
    val p = LocalLook.current.palette
    val color = eventColor(e, p.accent)
    val start = Instant.ofEpochMilli(e.startMs).atZone(zone)
    val end = Instant.ofEpochMilli(e.endMs).atZone(zone)
    val nowMs = now.toEpochMilli()
    val live = !e.allDay && nowMs in e.startMs until e.endMs
    val past = !e.allDay && nowMs >= e.endMs
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(shape)
            .background(if (live) color.copy(alpha = 0.16f) else p.card)
            .then(if (live) Modifier.border(1.dp, color.copy(alpha = 0.6f), shape) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(82.dp)) {
            if (e.allDay) DeskText("All day", size = 14.sp, weight = FontWeight.Medium)
            else {
                DeskText(shortTime(start.toLocalTime(), use24h), size = 15.sp, weight = FontWeight.Medium, color = if (past) p.subtext else p.text)
                SubText(shortTime(end.toLocalTime(), use24h), size = 12.sp)
            }
        }
        Box(Modifier.width(4.dp).height(38.dp).clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = if (past) 0.4f else 1f)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            DeskText(e.title.ifBlank { "(No title)" }, size = 16.sp, weight = FontWeight.Medium, color = if (past) p.subtext else p.text)
            e.location?.takeIf { it.isNotBlank() }?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Place, null, Modifier.size(12.dp), tint = p.subtext)
                    Spacer(Modifier.width(3.dp))
                    SubText(it, size = 12.sp)
                }
            }
        }
        if (live) {
            val left = (e.endMs - nowMs + 59_999) / 60_000
            Box(Modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 4.dp)) {
                Text("now · $left min left", color = Color.White, fontSize = 12.sp, fontFamily = LocalLook.current.theme.uiFont, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun ConnectCard(modifier: Modifier, onSettings: () -> Unit) {
    val p = LocalLook.current.palette
    Box(modifier, contentAlignment = Alignment.Center) {
        GlassCard(Modifier.widthIn(max = 460.dp), padding = 22.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.CalendarMonth, null, Modifier.size(44.dp), tint = p.accent)
                Spacer(Modifier.height(10.dp))
                DeskText("Connect a calendar", size = 20.sp, weight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                SubText(
                    "Show the calendars already on this phone, or paste a private iCal link from Google, Outlook or iCloud. Nothing leaves the phone.",
                    size = 13.sp, maxLines = 4,
                )
                Spacer(Modifier.height(14.dp))
                Button(onClick = onSettings, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text("Open settings") }
            }
        }
    }
}
