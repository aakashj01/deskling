package com.deskling.ui

import com.deskling.ui.components.LocalWindowSizePx
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.alpha
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import android.content.pm.ActivityInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.ambient.BatteryInfo
import com.deskling.ambient.WaveDetector
import com.deskling.ambient.WindowBrightness
import com.deskling.ambient.findActivity
import com.deskling.ambient.rememberBattery
import com.deskling.ambient.rememberLux
import com.deskling.core.AlarmMath
import com.deskling.core.AmbientLogic
import com.deskling.core.ModeGate
import com.deskling.core.AmbientMode
import com.deskling.core.BurnIn
import com.deskling.core.FocusPhase
import com.deskling.core.Schedule
import com.deskling.core.SunCalc
import com.deskling.data.NightStyle
import com.deskling.data.ScreenOrientation
import com.deskling.ui.alarms.AlarmsPanel
import com.deskling.ui.calendar.CalendarPanel
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.LocalDeskClock
import com.deskling.ui.components.ThemedBackdrop
import com.deskling.ui.components.rememberNowMs
import com.deskling.ui.focus.FocusPanel
import com.deskling.ui.home.HomePanel
import com.deskling.ui.night.NightClock
import com.deskling.ui.night.SunriseOverlay
import com.deskling.ui.pet.CelebrationOverlay
import com.deskling.ui.pet.PetPanel
import com.deskling.ui.photos.PhotoPanel
import com.deskling.ui.settings.AppDrawer
import com.deskling.ui.settings.SettingsScreen
import com.deskling.ui.settings.WelcomeOverlay
import com.deskling.ui.theme.DeskLook
import com.deskling.ui.theme.LocalLook
import com.deskling.ui.theme.Themes
import com.deskling.ui.theme.materialScheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class Panel(val title: String, val blurb: String) {
    HOME("Home", "Clock, weather and what's next"),
    PET("Pet", "Your desk pet's room"),
    CALENDAR("Calendar", "Month view and agenda"),
    PHOTOS("Photos", "Photo deck from a folder"),
    FOCUS("Focus", "Focus timer and soundscapes"),
    ALARMS("Alarms", "Set and edit alarms"),
}

/** The panels to swipe through, in order. Home is always there. */
fun visiblePanels(hidden: Set<String>): List<Panel> = Panel.entries.filter { it == Panel.HOME || it.name !in hidden }

/** What the panels need to know about the room and the hardware. */
data class Ambient(val mode: AmbientMode, val lux: Float?, val battery: BatteryInfo, val sunrise: LocalTime?, val sunset: LocalTime?)

@Composable
fun DeskApp(vm: DeskViewModel, initialPanel: Panel = Panel.HOME, luxOverride: Float? = null, openSettings: Boolean = false) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val alarms by vm.stores.alarms.flow.collectAsStateWithLifecycle()
    val snooze by vm.stores.snooze.flow.collectAsStateWithLifecycle()
    val weather by vm.stores.weather.flow.collectAsStateWithLifecycle()
    val focus by vm.stores.focusTimer.flow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val sensorLux by rememberLux()
    val lux = luxOverride ?: sensorLux
    val battery by rememberBattery()
    val nowMs by rememberNowMs(1000)
    val zone = ZoneId.systemDefault()
    val now = Instant.ofEpochMilli(nowMs).atZone(zone)
    val scope = rememberCoroutineScope()

    // Orientation preference
    LaunchedEffect(settings.orientation) {
        context.findActivity()?.requestedOrientation = when (settings.orientation) {
            ScreenOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            ScreenOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            ScreenOrientation.AUTO -> ActivityInfo.SCREEN_ORIENTATION_FULL_USER
        }
    }

    // ---- sun times: forecast if we have one, otherwise computed from the chosen place
    val today = now.toLocalDate()
    val (sunrise, sunset) = remember(today, weather?.fetchedAt, settings.place) {
        val d = weather?.daily?.firstOrNull { Instant.ofEpochSecond(it.time).atZone(zone).toLocalDate() == today }
        if (d != null && d.sunrise > 0) {
            Instant.ofEpochSecond(d.sunrise).atZone(zone).toLocalTime() to Instant.ofEpochSecond(d.sunset).atZone(zone).toLocalTime()
        } else settings.place?.let { p ->
            val t = SunCalc.sunTimes(today, p.latitude, p.longitude)
            t.sunrise?.atZone(zone)?.toLocalTime() to t.sunset?.atZone(zone)?.toLocalTime()
        } ?: (null to null)
    }

    // ---- ambient mode with hysteresis
    var rawMode by remember { mutableStateOf(AmbientMode.DAY) }
    var mode by remember { mutableStateOf(AmbientMode.DAY) }
    val gate = remember { ModeGate() }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val minuteKey = nowMs / 60_000
    val schedule = remember(settings.bedtime, settings.wakeTime) {
        Schedule(runCatching { LocalTime.parse(settings.bedtime) }.getOrDefault(LocalTime.of(22, 30)), runCatching { LocalTime.parse(settings.wakeTime) }.getOrDefault(LocalTime.of(6, 30)))
    }
    val luxBucket = lux?.let { (it * 2).toInt() }
    LaunchedEffect(luxBucket, minuteKey, settings.nightTrigger, settings.eveningLook, schedule, sunrise, sunset) {
        rawMode = AmbientLogic.decide(settings.nightTrigger, lux, rawMode, now.toLocalTime(), sunrise, sunset, schedule, settings.eveningLook)
    }
    LaunchedEffect(rawMode, nowMs / 1000) {
        mode = if (luxOverride != null) rawMode else gate.update(rawMode, System.currentTimeMillis(), lastTouch)
    }

    // ---- touch tracking: night "peek", auto-hiding controls, return home
    var peekUntil by remember { mutableLongStateOf(0L) }
    val peeking = nowMs < peekUntil
    val redNight = mode == AmbientMode.NIGHT && settings.nightStyle == NightStyle.RED && !peeking

    // ---- sunrise before an alarm
    val next = remember(alarms, minuteKey) { AlarmMath.next(alarms, now) }
    val snoozeAt = snooze?.at?.takeIf { it > nowMs }
    val nextRingMs = listOfNotNull(next?.second?.toInstant()?.toEpochMilli(), snoozeAt).minOrNull()
    var sunriseHiddenFor by remember { mutableLongStateOf(0L) }
    val sunriseProgress: Float? = next?.let { (alarm, at) ->
        val t = at.toInstant().toEpochMilli()
        val window = AlarmMath.SUNRISE_MINUTES * 60_000
        if (alarm.sunrise && t - nowMs in 1..window && sunriseHiddenFor != t) 1f - (t - nowMs).toFloat() / window else null
    }

    // ---- brightness
    val target: Float? = when {
        sunriseProgress != null -> 0.05f + 0.95f * sunriseProgress
        !settings.autoBrightness -> null
        else -> AmbientLogic.brightness(lux, if (peeking && mode == AmbientMode.NIGHT) AmbientMode.EVENING else mode,
            settings.minBrightness, settings.maxBrightness, settings.nightBrightness)
    }
    WindowBrightness(target?.let { (it * 100).toInt() / 100f })

    val theme = Themes.byId(settings.themeId)
    val shownMode = if (peeking && mode == AmbientMode.NIGHT) AmbientMode.NIGHT else mode
    val palette = theme.palette(shownMode)
    val look = DeskLook(theme, shownMode, palette, settings.use24h, settings.showSeconds, settings.fahrenheit)
    val ambient = Ambient(mode, lux, battery, sunrise, sunset)

    val panels = remember(settings.hiddenPanels) { visiblePanels(settings.hiddenPanels) }
    val pager = rememberPagerState(initialPage = panels.indexOf(initialPanel).coerceAtLeast(0)) { panels.size }
    fun openPanel(p: Panel) { panels.indexOf(p).takeIf { it >= 0 }?.let { scope.launch { pager.animateScrollToPage(it) } } }
    // If the panel on screen was just switched off, go home.
    LaunchedEffect(panels) { if (pager.currentPage >= panels.size) pager.scrollToPage(0) }
    var showSettings by remember { mutableStateOf(openSettings) }
    var showApps by remember { mutableStateOf(false) }

    WaveDetector(settings.waveGesture && sunriseProgress == null) {
        lastTouch = System.currentTimeMillis()
        if (mode == AmbientMode.NIGHT) peekUntil = System.currentTimeMillis() + 20_000
        else scope.launch { pager.animateScrollToPage((pager.currentPage + 1) % panels.size) }
    }

    // Wander back to the home panel when left alone (not from photos or a running focus timer).
    // Keyed on the settled page, and the scroll runs in its own scope: keyed on the current page,
    // the effect restarted halfway through the turn and cancelled its own scroll, leaving the
    // screen stuck between two panels.
    LaunchedEffect(lastTouch, pager.settledPage, focus.running, settings.returnHomeMinutes) {
        val page = panels.getOrNull(pager.settledPage) ?: return@LaunchedEffect
        if (page == Panel.HOME || page == Panel.PHOTOS || settings.returnHomeMinutes <= 0) return@LaunchedEffect
        if (page == Panel.FOCUS && focus.running) return@LaunchedEffect
        delay(settings.returnHomeMinutes * 60_000L)
        if (!showSettings) scope.launch { pager.animateScrollToPage(0) }
    }
    // Safety net: whatever interrupts a turn, never leave the screen resting between two panels.
    LaunchedEffect(pager.isScrollInProgress) {
        if (pager.isScrollInProgress) return@LaunchedEffect
        delay(400)
        if (!pager.isScrollInProgress && kotlin.math.abs(pager.currentPageOffsetFraction) > 0.001f) {
            scope.launch { pager.animateScrollToPage(pager.currentPage) }
        }
    }

    val shift = if (settings.burnInShift) BurnIn.shift(minuteKey, with(LocalDensity.current) { 6.dp.roundToPx() }) else (0 to 0)
    val controlsVisible = nowMs - lastTouch < 6_000 && !showSettings && !showApps

    var windowPx by remember { mutableStateOf(IntSize.Zero) }
    CompositionLocalProvider(LocalLook provides look, LocalDensity provides cappedFontScale(LocalDensity.current), LocalWindowSizePx provides windowPx) {
        MaterialTheme(colorScheme = palette.materialScheme(), typography = deskTypography(look)) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { windowPx = it }
                    .background(palette.bg1)
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                val e = awaitPointerEvent(PointerEventPass.Initial)
                                if (e.type == PointerEventType.Press) lastTouch = System.currentTimeMillis()
                            }
                        }
                    },
            ) {
                ThemedBackdrop()
                Box(Modifier.fillMaxSize().offset { IntOffset(shift.first, shift.second) }) {
                    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0, key = { panels.getOrNull(it)?.name ?: it }) { page ->
                        Box(Modifier.fillMaxSize().padding(top = TopStrip)) {
                            when (panels.getOrNull(page) ?: Panel.HOME) {
                                Panel.HOME -> HomePanel(vm, ambient, nextRingMs, onOpen = { p -> openPanel(p) }, onSettings = { showSettings = true })
                                Panel.PET -> PetPanel(vm, ambient)
                                Panel.CALENDAR -> CalendarPanel(vm, onSettings = { showSettings = true })
                                Panel.PHOTOS -> PhotoPanel(vm)
                                Panel.FOCUS -> FocusPanel(vm)
                                Panel.ALARMS -> AlarmsPanel(vm)
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.TopCenter).fillMaxWidth()) {
                    ControlsBar(pager, panels, controlsVisible, onSettings = { showSettings = true }, onApps = { showApps = true }, onPage = { scope.launch { pager.animateScrollToPage(it) } })
                }
                if (redNight) {
                    NightClock(settings.use24h, nextRingMs, Modifier.fillMaxSize(), shift = IntOffset(shift.first * 2, shift.second * 2)) {
                        peekUntil = System.currentTimeMillis() + 20_000
                    }
                }
                if (sunriseProgress != null) {
                    SunriseOverlay(sunriseProgress, next?.first?.label ?: "") { sunriseHiddenFor = next?.second?.toInstant()?.toEpochMilli() ?: 0L }
                }
                CelebrationOverlay(vm)
                if (showSettings) SettingsScreen(vm, ambient, onClose = { showSettings = false }, onApps = { showApps = true })
                if (showApps) AppDrawer(onClose = { showApps = false })
                if (!settings.firstRunDone && !showSettings) WelcomeOverlay(vm, onOpenSettings = { showSettings = true })
            }
        }
    }
}

/**
 * Deskling's text is sized for reading across a desk. A very large system font size would only
 * push text out of its cards, so the system setting is honoured up to 115%.
 */
fun cappedFontScale(d: Density): Density = if (d.fontScale <= 1.15f) d else Density(d.density, 1.15f)

/** Height of the strip at the top that holds the page dots and controls. Panels start below it. */
val TopStrip = 36.dp

@Composable
private fun ControlsBar(pager: PagerState, panels: List<Panel>, active: Boolean, onSettings: () -> Unit, onApps: () -> Unit, onPage: (Int) -> Unit) {
    val p = LocalLook.current.palette
    val controlsAlpha by animateFloatAsState(if (active) 1f else 0f, tween(400), label = "controls")
    val dotsAlpha by animateFloatAsState(if (active) 1f else 0.45f, tween(400), label = "dots")
    Row(
        Modifier.fillMaxWidth().height(TopStrip).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(112.dp).padding(start = 8.dp).alpha(controlsAlpha)) {
            DeskText((panels.getOrNull(pager.currentPage) ?: Panel.HOME).title, size = 13.sp, color = p.subtext, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.alpha(dotsAlpha), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            panels.forEachIndexed { i, panel ->
                val selected = i == pager.currentPage
                Box(
                    Modifier.size(28.dp).clip(CircleShape)
                        .clickable(remember { MutableInteractionSource() }, null) { onPage(i) }
                        .semantics { contentDescription = panel.title },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(width = if (selected) 18.dp else 6.dp, height = 6.dp).clip(CircleShape)
                            .background(if (selected) p.accent else p.text.copy(alpha = 0.35f)),
                    )
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Row(Modifier.width(112.dp).alpha(controlsAlpha), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onApps, enabled = active, modifier = Modifier.size(TopStrip)) { Icon(Icons.Rounded.Apps, "Phone apps", Modifier.size(20.dp), tint = p.subtext) }
            IconButton(onClick = onSettings, enabled = active, modifier = Modifier.size(TopStrip)) { Icon(Icons.Rounded.Settings, "Settings", Modifier.size(20.dp), tint = p.subtext) }
        }
    }
}

fun deskTypography(look: DeskLook): Typography {
    val base = Typography()
    val f = look.theme.uiFont
    fun TextStyle.f() = copy(fontFamily = f)
    return Typography(
        displayLarge = base.displayLarge.f(), displayMedium = base.displayMedium.f(), displaySmall = base.displaySmall.f(),
        headlineLarge = base.headlineLarge.f(), headlineMedium = base.headlineMedium.f(), headlineSmall = base.headlineSmall.f(),
        titleLarge = base.titleLarge.f(), titleMedium = base.titleMedium.f(), titleSmall = base.titleSmall.f(),
        bodyLarge = base.bodyLarge.f(), bodyMedium = base.bodyMedium.f(), bodySmall = base.bodySmall.f(),
        labelLarge = base.labelLarge.f(), labelMedium = base.labelMedium.f(), labelSmall = base.labelSmall.f(),
    )
}
