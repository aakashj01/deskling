@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.deskling.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import com.deskling.core.Mood
import com.deskling.pet.Walker
import com.deskling.pet.walkSpeed
import com.deskling.pet.wandersIn
import kotlin.random.Random
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.ui.platform.testTag
import com.deskling.ui.components.LocalStillFrames
import com.deskling.ui.components.FitClock
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.animation.core.tween
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.Agenda
import com.deskling.core.CountdownMath
import com.deskling.core.FocusPhase
import com.deskling.core.MoodContext
import com.deskling.core.MoonCalc
import com.deskling.core.OpenMeteo
import com.deskling.core.PetChatter
import com.deskling.core.PetEngine
import com.deskling.core.Progress
import com.deskling.core.RainOutlook
import com.deskling.core.WeatherSnapshot
import com.deskling.data.StickyNote
import com.deskling.pet.PetFigure
import com.deskling.ui.Ambient
import com.deskling.ui.Panel
import com.deskling.ui.components.BigClock
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.GlassCard
import com.deskling.ui.components.MoonDisc
import com.deskling.ui.components.Pill
import com.deskling.ui.components.ProgressBar
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.components.WeatherGlyph
import com.deskling.ui.components.rememberNow
import com.deskling.ui.components.shortTime
import com.deskling.ui.theme.LocalLook
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

fun temp(t: Double): String = "${t.roundToInt()}°"

@Composable
fun HomePanel(vm: DeskViewModel, ambient: Ambient, nextRingMs: Long?, onOpen: (Panel) -> Unit, onSettings: () -> Unit) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val weather by vm.stores.weather.flow.collectAsStateWithLifecycle()
    val events by vm.stores.events.flow.collectAsStateWithLifecycle()
    val now = rememberNow(1000)
    val look = LocalLook.current
    val zone = ZoneId.systemDefault()
    val status = remember(events, now.minute) { Agenda.status(events, now.toInstant()) }
    var editNote by remember { mutableStateOf(false) }
    var editCountdowns by remember { mutableStateOf(false) }
    var editWidgets by remember { mutableStateOf(false) }
    // The pet's spot beside its speech bubble (in this page's coordinates) and whether it's off exploring.
    var petSpotRoot by remember { mutableStateOf<Rect?>(null) }
    var pageOrigin by remember { mutableStateOf(Offset.Zero) }
    var petAway by remember { mutableStateOf(false) }

    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 28.dp, end = 28.dp, top = 4.dp, bottom = 20.dp)) {
        val portrait = maxHeight > maxWidth

        val left: @Composable (Modifier) -> Unit = { mod ->
            Column(mod) {
                DeskText(
                    now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
                    size = 20.sp, weight = FontWeight.Medium, color = look.palette.subtext,
                )
                // The clock takes every bit of room the rest of the column leaves free.
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    FitClock(now.toLocalTime(), Modifier.fillMaxSize())
                }
                WeatherRow(weather, settings.place?.name, now.toInstant(), onSettings)
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    EventPill(status, events, now.toLocalDate(), onClick = { onOpen(Panel.CALENDAR) })
                    if (nextRingMs != null) {
                        val t = Instant.ofEpochMilli(nextRingMs).atZone(zone)
                        val sameDay = t.toLocalDate() == now.toLocalDate()
                        Pill(tint = look.palette.accent2, onClick = { onOpen(Panel.ALARMS) }) {
                            Icon(Icons.Rounded.Alarm, null, Modifier.size(16.dp), tint = look.palette.accent2)
                            DeskText((if (sameDay) "" else t.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()) + " ") + shortTime(t.toLocalTime(), look.use24h), size = 14.sp)
                        }
                    }
                    if (ambient.battery.warm) {
                        Pill(tint = Color(0xFFFF7043), onClick = onSettings) {
                            Icon(Icons.Rounded.Thermostat, null, Modifier.size(16.dp), tint = Color(0xFFFF7043))
                            DeskText("Phone warm ${ambient.battery.tempC?.roundToInt() ?: ""}°C", size = 14.sp)
                        }
                    }
                }
                if (events.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    BusyBar(events, now.toLocalDate(), zone, now.toInstant(), Modifier.fillMaxWidth(0.94f))
                }
            }
        }
        val glance: @Composable (Modifier) -> Unit = { mod ->
            WidgetArea(
                vm, mod, onNote = { editNote = true }, onCountdowns = { editCountdowns = true },
                onSettings = onSettings, onEdit = { editWidgets = true },
            )
        }
        val peek: @Composable (Modifier) -> Unit = { mod ->
            PetPeek(vm, ambient, status, weather, nextRingMs, mod, away = petAway, onSpot = { petSpotRoot = it }) { onOpen(Panel.PET) }
        }
        if (portrait) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            left(Modifier.fillMaxWidth().weight(1.3f))
            glance(Modifier.fillMaxWidth().weight(0.8f))
            peek(Modifier.fillMaxWidth().weight(0.7f))
        } else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            left(Modifier.weight(1.55f).fillMaxHeight())
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                glance(Modifier.weight(1.25f).fillMaxWidth())
                peek(Modifier.weight(0.75f).fillMaxWidth())
            }
        }
        // The pet itself lives on top of the whole page so it can wander off along the bottom.
        Box(Modifier.matchParentSize().onGloballyPositioned { pageOrigin = it.positionInRoot() }) {
            petSpotRoot?.let { spot ->
                RoamingPet(vm, ambient, weather, spot.translate(-pageOrigin), onAway = { petAway = it }) { onOpen(Panel.PET) }
            }
        }
    }
    if (editNote) NoteEditor(vm, onClose = { editNote = false })
    if (editCountdowns) CountdownEditor(vm, onClose = { editCountdowns = false })
    if (editWidgets) WidgetEditorSheet(vm, onClose = { editWidgets = false })
}

@Composable
private fun WeatherRow(w: WeatherSnapshot?, placeName: String?, now: Instant, onSettings: () -> Unit) {
    val look = LocalLook.current
    if (placeName == null) {
        Pill(onClick = onSettings) {
            Icon(Icons.Rounded.LocationOn, null, Modifier.size(16.dp), tint = look.palette.accent)
            DeskText("Set your city for weather", size = 14.sp)
        }
        return
    }
    if (w == null) { SubText("Fetching weather for $placeName…", size = 15.sp); return }
    val today = w.daily.firstOrNull()
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        WeatherGlyph(w.condition, w.current.isDay, 44.dp)
        DeskText(temp(w.current.temp), size = 30.sp, weight = FontWeight.Light)
        Column {
            DeskText(w.condition.label, size = 15.sp, weight = FontWeight.Medium)
            SubText(buildString {
                if (today != null) append("H ${temp(today.max)}  L ${temp(today.min)}  ·  ")
                append("Feels ${temp(w.current.feelsLike)}")
            })
        }
        val rain = OpenMeteo.rainOutlook(w, now)
        OpenMeteo.describe(rain)?.let { text ->
            Pill(tint = Color(0xFF5DB2FF)) {
                Icon(Icons.Rounded.Umbrella, null, Modifier.size(16.dp), tint = Color(0xFF5DB2FF))
                DeskText(text, size = 14.sp)
            }
        }
    }
}

@Composable
private fun EventPill(status: Agenda.Status, events: List<com.deskling.core.CalEvent>, today: LocalDate, onClick: () -> Unit) {
    val look = LocalLook.current
    val cur = status.current
    val nxt = status.next
    val until = status.minutesUntilNext
    val text = when {
        cur != null -> "${cur.title.take(26)} · ${status.minutesLeft} min left"
        nxt != null && until != null && until < 24 * 60 ->
            "${nxt.title.take(26)} · " + nextWhen(nxt.start.atZone(ZoneId.systemDefault()), until, today, look.use24h)
        events.isEmpty() -> null
        else -> "Nothing else today"
    } ?: return
    Pill(onClick = onClick) {
        Icon(Icons.Rounded.Event, null, Modifier.size(16.dp), tint = look.palette.accent)
        DeskText(text, size = 14.sp)
    }
}

/** "in 12 min", "at 14:00", "tomorrow 09:00" or "Sat 09:00" for the next event. */
private fun nextWhen(start: java.time.ZonedDateTime, minutesUntil: Long, today: LocalDate, use24h: Boolean): String {
    if (minutesUntil < 60) return "in $minutesUntil min"
    val time = shortTime(start.toLocalTime(), use24h)
    return when (start.toLocalDate()) {
        today -> "at $time"
        today.plusDays(1) -> "tomorrow $time"
        else -> start.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault()) + " " + time
    }
}

/** Today's busy/free bar from 7:00 to 21:00 with a "now" marker. */
@Composable
fun BusyBar(events: List<com.deskling.core.CalEvent>, day: LocalDate, zone: ZoneId, now: Instant, modifier: Modifier = Modifier, height: Dp = 10.dp) {
    val look = LocalLook.current
    val blocks = remember(events, day) { Agenda.busyBlocks(events, day, zone, 7, 21) }
    val nowFrac = remember(now.epochSecond / 60) {
        val s = day.atTime(7, 0).atZone(zone).toInstant().toEpochMilli(); val e = day.atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
        ((now.toEpochMilli() - s).toFloat() / (e - s))
    }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val r = CornerRadius(size.height / 2)
            drawRoundRect(look.palette.text.copy(alpha = 0.1f), cornerRadius = r)
            for ((a, b) in blocks) drawRoundRect(look.palette.accent.copy(alpha = 0.75f), Offset(size.width * a, 0f), Size(size.width * (b - a), size.height), r)
            if (nowFrac in 0f..1f) drawLine(look.palette.text, Offset(size.width * nowFrac, -3f), Offset(size.width * nowFrac, size.height + 3f), 3f, StrokeCap.Round)
        }
        Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
            listOf("7", "11", "15", "19").forEachIndexed { i, t ->
                SubText(t, size = 10.sp)
                if (i < 3) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.weight(0.5f))
        }
    }
}

// ----------------------------------------------------------------------------- sticky note drawing

val NotePapers = listOf(Color(0xFFFFF59D), Color(0xFFFFCCBC), Color(0xFFC8E6C9), Color(0xFFB3E5FC), Color(0xFFF8BBD0))

@Composable
fun NoteDrawing(note: StickyNote, modifier: Modifier) {
    Canvas(modifier) {
        for (s in note.strokes) {
            if (s.points.size < 4) continue
            val path = Path().apply {
                moveTo(s.points[0] * size.width, s.points[1] * size.height)
                var i = 2
                while (i + 1 < s.points.size) { lineTo(s.points[i] * size.width, s.points[i + 1] * size.height); i += 2 }
            }
            drawPath(path, Color(s.color), style = Stroke(size.minDimension * 0.018f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        }
    }
}

// ----------------------------------------------------------------------------- pet peek

/** The pet's mood on the home page, from the same things its own panel looks at. */
@Composable
private fun homeMood(vm: DeskViewModel, ambient: Ambient, weather: WeatherSnapshot?): Mood {
    val pet by vm.stores.pet.flow.collectAsStateWithLifecycle()
    val focus by vm.stores.focusTimer.flow.collectAsStateWithLifecycle()
    val now = rememberNow(1000)
    return PetEngine.mood(pet, MoodContext(now.toInstant(), now.zone, ambient.mode, weather?.condition, weather?.current?.isDay ?: (now.hour in 7..18),
        focus.running && focus.phase == FocusPhase.FOCUS, false))
}

/**
 * The speech bubble and the empty spot where the pet sits; the pet is drawn by [RoamingPet] so it
 * can leave the spot. The bubble fades while the pet is away.
 */
@Composable
private fun PetPeek(
    vm: DeskViewModel, ambient: Ambient, status: Agenda.Status, weather: WeatherSnapshot?, nextRingMs: Long?, modifier: Modifier,
    away: Boolean, onSpot: (Rect?) -> Unit, onOpen: () -> Unit,
) {
    val pet by vm.stores.pet.flow.collectAsStateWithLifecycle()
    val focusLog by vm.stores.focusLog.flow.collectAsStateWithLifecycle()
    val now = rememberNow(1000)
    if (!pet.adopted) {
        LaunchedEffect(Unit) { onSpot(null) }
        GlassCard(modifier, onClick = onOpen) {
            Column(Modifier.align(Alignment.CenterStart)) {
                DeskText("Adopt a desk pet", size = 18.sp, weight = FontWeight.SemiBold)
                SubText("A cat, fox, shiba or bunny that grows with your good habits.", size = 13.sp, maxLines = 2)
            }
        }
        return
    }
    val mood = homeMood(vm, ambient, weather)
    val minuteSeed = now.toEpochSecond() / 45
    val line = remember(minuteSeed, mood, status.current, status.next) {
        PetChatter.line(
            PetChatter.Context(
                name = pet.name, mood = mood, hour = now.hour, rain = weather?.let { OpenMeteo.rainOutlook(it, now.toInstant()) },
                tempLabel = weather?.let { temp(it.current.temp) }, tempC = weather?.let { if (it.fahrenheit) (it.current.temp - 32) / 1.8 else it.current.temp },
                nextEventTitle = status.next?.title, minutesUntilNext = status.minutesUntilNext, meetingMinutesLeft = status.minutesLeft,
                focusToday = com.deskling.core.FocusMath.sessionsOn(focusLog, now.toLocalDate(), now.zone), streak = pet.streakDays,
                minutesToAlarm = nextRingMs?.let { (it - now.toInstant().toEpochMilli()) / 60_000 },
            ),
            minuteSeed,
        )
    }
    val bubbleAlpha by animateFloatAsState(if (away) 0f else 1f, tween(400), label = "bubble")
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        SpeechBubble(
            line,
            Modifier.weight(1f).padding(bottom = 30.dp).graphicsLayer { alpha = bubbleAlpha }
                .clickable(enabled = !away, interactionSource = null, indication = null, onClick = onOpen),
        )
        Box(Modifier.fillMaxHeight().width(130.dp).onGloballyPositioned { onSpot(it.boundsInRoot()) })
    }
}

/**
 * The home page's pet. Every so often, when it's in the mood, it trots off along the bottom of the
 * page, sits a while somewhere new, then wanders back to its spot. Tap it to visit its room.
 */
@Composable
private fun RoamingPet(vm: DeskViewModel, ambient: Ambient, weather: WeatherSnapshot?, spot: Rect, onAway: (Boolean) -> Unit, onOpen: () -> Unit) {
    val pet by vm.stores.pet.flow.collectAsStateWithLifecycle()
    if (!pet.adopted) return
    val mood = homeMood(vm, ambient, weather)
    val density = LocalDensity.current
    val still = LocalStillFrames.current
    val walker = remember { Walker(0f) }
    // Pixels it may go left of its spot: right to the page edge, less the empty margin of its box.
    val farthest = -(spot.left - spot.width * 0.2f).coerceAtLeast(0f)
    val dp = density.density
    val speed = walkSpeed(spot.height, com.deskling.core.PetEngine.stage(com.deskling.core.PetEngine.level(pet.xp)))
    val canRoam = !still && wandersIn(mood) && farthest < -60f * dp
    LaunchedEffect(canRoam, farthest) {
        if (!canRoam) { walker.walkTo(0f, speed * 1.5f); return@LaunchedEffect }
        if (walker.x.value < farthest) walker.place(farthest)
        val rnd = Random(System.nanoTime())
        while (true) {
            delay(18_000L + rnd.nextLong(30_000))
            val r = rnd.nextFloat()
            val to = when {
                r < 0.55f -> farthest * (0.45f + 0.55f * rnd.nextFloat())            // a proper stroll across the page
                r < 0.85f -> -(50f + 70f * rnd.nextFloat()) * dp                       // a few steps to stretch its legs
                else -> continue
            }.coerceAtLeast(farthest)
            walker.walkTo(to, speed)
            // Out over the clock's side it only pauses for a look around, so nothing stays covered for long.
            delay(if (r < 0.55f) 2_500L + rnd.nextLong(2_500) else 6_000L + rnd.nextLong(8_000))
            walker.walkTo(0f, speed)
        }
    }
    val away = walker.x.value < -24f * dp
    LaunchedEffect(away) { onAway(away) }
    Box(
        Modifier
            .offset { IntOffset((spot.left + walker.x.value).roundToInt(), spot.top.roundToInt()) }
            .size(with(density) { spot.width.toDp() }, with(density) { spot.height.toDp() })
            .clickable(interactionSource = null, indication = null, onClick = onOpen),
    ) {
        PetFigure(pet, mood, Modifier.fillMaxSize(), walking = walker.walking, facing = walker.facing)
    }
}

@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier) {
    val p = LocalLook.current.palette
    val bubble = if (p.isLight) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.12f)
    Box(modifier) {
        Box(Modifier.clip(RoundedCornerShape(16.dp)).background(bubble).padding(horizontal = 14.dp, vertical = 10.dp)) {
            DeskText(text, size = 14.sp, maxLines = 3)
        }
        Canvas(Modifier.align(Alignment.BottomEnd).padding(end = 2.dp).size(14.dp).padding(top = 0.dp)) {
            val path = Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height); lineTo(size.width * 0.1f, size.height * 0.2f); close() }
            drawPath(path, bubble)
        }
    }
}
