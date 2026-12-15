package com.deskling.ui.settings

import com.deskling.ui.pet.ChangePetSheet
import androidx.compose.material.icons.rounded.ViewCarousel
import com.deskling.ui.Panel
import com.deskling.ui.home.WidgetEditor
import com.deskling.core.AqiScale
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.horizontalScroll
import com.deskling.ui.components.isNarrow
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Event
import com.deskling.core.CalendarLinks
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.WavingHand
import androidx.compose.material.icons.rounded.Swipe
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.BugReport
import android.content.ClipData
import android.content.ClipboardManager
import com.deskling.core.CloseReasons
import com.deskling.core.CloseRecord
import com.deskling.diag.CloseLog
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Cloud
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.AmbientMode
import com.deskling.core.NightTrigger
import com.deskling.core.Place
import com.deskling.data.NightStyle
import com.deskling.data.ScreenOrientation
import com.deskling.data.Settings
import com.deskling.desk
import com.deskling.ui.Ambient
import com.deskling.ui.alarms.Choice
import com.deskling.ui.components.DeskSheet
import com.deskling.ui.components.LocalDeskClock
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.GlassCard
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.home.CountdownEditor
import com.deskling.ui.theme.DeskTheme
import com.deskling.ui.theme.LocalLook
import com.deskling.ui.theme.Themes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

private enum class Section(val title: String, val icon: ImageVector) {
    LOOK("Look", Icons.Rounded.Palette),
    PANELS("Panels", Icons.Rounded.ViewCarousel),
    WIDGETS("Home widgets", Icons.Rounded.Widgets),
    LIGHT("Light & night", Icons.Rounded.Brightness6),
    WEATHER("Weather", Icons.Rounded.Cloud),
    CALENDAR("Calendar", Icons.Rounded.CalendarMonth),
    CLOCKS("Clocks & countdowns", Icons.Rounded.Public),
    PET("Desk pet", Icons.Rounded.Pets),
    SETUP("Desk setup", Icons.Rounded.Home),
    TROUBLE("Troubleshooting", Icons.Rounded.BugReport),
    ABOUT("About", Icons.Rounded.Info),
}

@Composable
fun SettingsScreen(vm: DeskViewModel, ambient: Ambient, onClose: () -> Unit, onApps: () -> Unit) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    var section by remember { mutableStateOf(Section.LOOK) }
    var countdowns by remember { mutableStateOf(false) }
    var changePet by remember { mutableStateOf(false) }
    val p = LocalLook.current.palette
    val update: ((Settings) -> Settings) -> Unit = { vm.updateSettings(it) }

    val narrow = isNarrow()
    val body: @Composable (Modifier) -> Unit = { mod ->
        Column(mod.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (section) {
                Section.LOOK -> LookSection(settings, ambient, update)
                Section.PANELS -> PanelsSection(settings, update)
                Section.WIDGETS -> WidgetEditor(settings, update)
                Section.LIGHT -> LightSection(settings, ambient, update)
                Section.WEATHER -> WeatherSection(vm, settings, update)
                Section.CALENDAR -> CalendarSection(vm, settings, update)
                Section.CLOCKS -> ClocksSection(settings, update) { countdowns = true }
                Section.PET -> PetSection(vm) { changePet = true }
                Section.SETUP -> SetupSection(ambient, onApps)
                Section.TROUBLE -> TroubleshootingSection(settings.use24h)
                Section.ABOUT -> AboutSection()
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    DeskSheet("Settings", onClose) {
        if (narrow) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (s in Section.entries) {
                    val on = s == section
                    Row(
                        Modifier.clip(RoundedCornerShape(50)).background(if (on) p.accent.copy(alpha = 0.16f) else p.text.copy(alpha = 0.05f))
                            .clickable { section = s }.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(s.icon, null, Modifier.size(16.dp), tint = if (on) p.accent else p.subtext)
                        Spacer(Modifier.width(6.dp))
                        DeskText(s.title, size = 13.sp, weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            body(Modifier.fillMaxWidth().weight(1f).padding(top = 6.dp))
        } else Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            Column(Modifier.width(224.dp).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                for (s in Section.entries) {
                    val on = s == section
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (on) p.accent.copy(alpha = 0.16f) else Color.Transparent)
                            .clickable { section = s }.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(s.icon, null, Modifier.size(18.dp), tint = if (on) p.accent else p.subtext)
                        Spacer(Modifier.width(10.dp))
                        DeskText(s.title, size = 14.sp, weight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            body(Modifier.weight(1f).fillMaxHeight())
        }
    }
    if (countdowns) CountdownEditor(vm) { countdowns = false }
    if (changePet) ChangePetSheet(vm) { changePet = false }
}

// ----------------------------------------------------------------------------- building blocks

@Composable
private fun Group(title: String, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), padding = 16.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(title)
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String?, value: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val p = LocalLook.current.palette
    Row(Modifier.fillMaxWidth().clickable(enabled = enabled) { onChange(!value) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            DeskText(title, size = 15.sp)
            if (sub != null) SubText(sub, size = 12.sp, maxLines = 2)
        }
        Switch(value, onChange, enabled = enabled, colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
    }
}

@Composable
private fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, label: (Float) -> String, onDone: (Float) -> Unit) {
    val p = LocalLook.current.palette
    var v by remember(value) { mutableFloatStateOf(value) }
    Column {
        Row {
            DeskText(title, size = 15.sp, modifier = Modifier.weight(1f))
            SubText(label(v), size = 13.sp)
        }
        Slider(v, { v = it }, valueRange = range, onValueChangeFinished = { onDone(v) }, modifier = Modifier.height(30.dp),
            colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChoiceRow(title: String?, options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (title != null) DeskText(title, size = 15.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (o in options) Choice(label(o), o == selected) { onPick(o) }
        }
    }
}

// ----------------------------------------------------------------------------- sections

@Composable
private fun LookSection(s: Settings, ambient: Ambient, update: ((Settings) -> Settings) -> Unit) {
    Group("Theme") {
        val mode = if (ambient.mode == AmbientMode.NIGHT) AmbientMode.EVENING else ambient.mode
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cols = (maxWidth / 168.dp).toInt().coerceIn(1, 3).coerceAtLeast(if (maxWidth >= 300.dp) 2 else 1)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in Themes.all.chunked(cols)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        for (t in row) Box(Modifier.weight(1f)) { ThemeCard(t, mode, t.id == s.themeId) { update { it.copy(themeId = t.id) } } }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        SubText("Each theme has a day and an evening look; it switches on its own with the room light.", size = 12.sp, maxLines = 2)
    }
    Group("Clock") {
        SwitchRow("24-hour clock", null, s.use24h) { v -> update { it.copy(use24h = v) } }
        SwitchRow("Show seconds", null, s.showSeconds) { v -> update { it.copy(showSeconds = v) } }
        ChoiceRow("Screen orientation", ScreenOrientation.entries, s.orientation, { it.label }) { v -> update { it.copy(orientation = v) } }
    }
}

@Composable
private fun ThemeCard(t: DeskTheme, mode: AmbientMode, selected: Boolean, onClick: () -> Unit) {
    val pal = t.palette(mode)
    val p = LocalLook.current.palette
    val shape = RoundedCornerShape(16.dp)
    Column(
        Modifier.clip(shape).border(if (selected) 2.5.dp else 1.dp, if (selected) p.accent else p.text.copy(alpha = 0.1f), shape).clickable(onClick = onClick),
    ) {
        Box(
            Modifier.fillMaxWidth().height(70.dp).background(Brush.linearGradient(listOf(pal.bg1, pal.bg2))),
            contentAlignment = Alignment.Center,
        ) {
            Text("10:41", color = pal.text, fontSize = 34.sp, fontFamily = t.clockFont, fontWeight = t.clockWeight)
            Box(Modifier.align(Alignment.BottomStart).padding(8.dp).size(28.dp, 4.dp).clip(RoundedCornerShape(2.dp)).background(pal.accent))
        }
        Column(Modifier.fillMaxWidth().background(p.card).padding(horizontal = 10.dp, vertical = 6.dp)) {
            DeskText(t.name, size = 14.sp, weight = FontWeight.SemiBold)
            SubText(t.tagline, size = 11.sp)
        }
    }
}

@Composable
private fun PanelsSection(s: Settings, update: ((Settings) -> Settings) -> Unit) {
    Group("Panels to swipe through") {
        for (panel in Panel.entries) {
            if (panel == Panel.HOME) {
                SwitchRow(panel.title, panel.blurb + " · always on", true, enabled = false) {}
            } else {
                SwitchRow(panel.title, panel.blurb, panel.name !in s.hiddenPanels) { on ->
                    update { it.copy(hiddenPanels = if (on) it.hiddenPanels - panel.name else it.hiddenPanels + panel.name) }
                }
            }
        }
        SubText("A hidden panel only leaves the swipe order. Alarms still ring, the focus timer keeps running and your pet keeps its progress.", size = 12.sp, maxLines = 3)
    }
}

@Composable
private fun LightSection(s: Settings, ambient: Ambient, update: ((Settings) -> Settings) -> Unit) {
    Group("Right now") {
        val lux = ambient.lux?.let { "%.0f lux".format(it) } ?: "no light sensor"
        DeskText("Room light: $lux  ·  ${ambient.mode.name.lowercase().replaceFirstChar { it.uppercase() }} look", size = 15.sp)
        SubText(lookReason(s, ambient), size = 12.sp, maxLines = 3)
    }
    Group("Evening") {
        SwitchRow(
            "Evening look after sunset",
            ambient.sunset?.let { "Softer colours from sunset (${formatClock(it, s.use24h)}) to sunrise" } ?: "Softer colours from sunset to sunrise",
            s.eveningLook,
        ) { v -> update { it.copy(eveningLook = v) } }
    }
    Group("Brightness") {
        SwitchRow("Automatic brightness", "Uses the light sensor; no camera", s.autoBrightness) { v -> update { it.copy(autoBrightness = v) } }
        SliderRow("Dimmest (dark room)", s.minBrightness, 0.01f..0.4f, { "${(it * 100).toInt()}%" }) { v -> update { it.copy(minBrightness = v) } }
        SliderRow("Brightest (sunny room)", s.maxBrightness, 0.3f..1f, { "${(it * 100).toInt()}%" }) { v -> update { it.copy(maxBrightness = v) } }
    }
    Group("Night") {
        ChoiceRow(
            "Night mode starts", NightTrigger.entries, s.nightTrigger,
            { when (it) { NightTrigger.AUTO -> "When the room goes dark"; NightTrigger.SCHEDULE -> "On a schedule"; NightTrigger.NEVER -> "Never" } },
        ) { v -> update { it.copy(nightTrigger = v) } }
        if (s.nightTrigger == NightTrigger.SCHEDULE) {
            TimeStepper("Bedtime", s.bedtime) { v -> update { it.copy(bedtime = v) } }
            TimeStepper("Wake up", s.wakeTime) { v -> update { it.copy(wakeTime = v) } }
        }
        ChoiceRow("Night look", NightStyle.entries, s.nightStyle, { it.label }) { v -> update { it.copy(nightStyle = v) } }
        SliderRow("Night brightness", s.nightBrightness, 0f..0.1f, { if (it < 0.005f) "lowest" else "${(it * 100).toInt()}%" }) { v -> update { it.copy(nightBrightness = v) } }
    }
    Group("Screen care") {
        SwitchRow("Pixel shift", "Moves everything a few pixels each minute so nothing burns in", s.burnInShift) { v -> update { it.copy(burnInShift = v) } }
        SwitchRow("Wave to flip", "Wave over the top of the phone: next panel by day, peek at night, snooze an alarm", s.waveGesture) { v -> update { it.copy(waveGesture = v) } }
        ChoiceRow("Go back to the clock after", listOf(0, 1, 3, 10), s.returnHomeMinutes, { if (it == 0) "Never" else "$it min" }) { v -> update { it.copy(returnHomeMinutes = v) } }
    }
}

private fun formatClock(t: LocalTime, use24h: Boolean): String =
    if (use24h) "%02d:%02d".format(t.hour, t.minute)
    else "%d:%02d %s".format(if (t.hour % 12 == 0) 12 else t.hour % 12, t.minute, if (t.hour < 12) "am" else "pm")

/** One plain sentence saying why the screen looks the way it does right now. */
private fun lookReason(s: Settings, ambient: Ambient): String {
    val sunset = ambient.sunset?.let { formatClock(it, s.use24h) }
    val sunrise = ambient.sunrise?.let { formatClock(it, s.use24h) }
    return when (ambient.mode) {
        AmbientMode.NIGHT -> when (s.nightTrigger) {
            NightTrigger.SCHEDULE -> "Night look because it's past bedtime. It ends at wake-up time."
            else -> if (ambient.lux != null) "Night look because the room is dark. It ends when the lights come on."
                else "Night look because it's past bedtime (no light sensor on this phone)."
        }
        AmbientMode.EVENING -> "Evening look because the sun has set${sunset?.let { " ($it)" } ?: ""}. Day look returns at sunrise${sunrise?.let { " ($it)" } ?: ""}."
        AmbientMode.DAY -> buildString {
            append("Day look until sunset${sunset?.let { " ($it)" } ?: ""}. ")
            append(if (s.nightTrigger == NightTrigger.AUTO) "Night look only when the room goes dark; brightness follows the room all day."
                else "Brightness follows the room all day.")
        }
    }
}

@Composable
private fun TimeStepper(title: String, value: String, onChange: (String) -> Unit) {
    val t = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(22, 30))
    Row(verticalAlignment = Alignment.CenterVertically) {
        DeskText(title, size = 15.sp, modifier = Modifier.weight(1f))
        Choice("−15", false) { onChange(t.minusMinutes(15).toString()) }
        DeskText("%02d:%02d".format(t.hour, t.minute), size = 18.sp, weight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 12.dp))
        Choice("+15", false) { onChange(t.plusMinutes(15).toString()) }
    }
}

@Composable
private fun WeatherSection(vm: DeskViewModel, s: Settings, update: ((Settings) -> Settings) -> Unit) {
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); error = null; return@LaunchedEffect }
        delay(450)
        vm.searchPlaces(query.trim()).onSuccess { results = it; error = if (it.isEmpty()) "No places found" else null }
            .onFailure { error = "Can't reach the weather service right now" }
    }
    Group("Your city") {
        DeskText(s.place?.display ?: "Not set yet", size = 16.sp, weight = FontWeight.Medium)
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Search for a city") },
        )
        error?.let { SubText(it, size = 12.sp) }
        for (pl in results.take(6)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.setPlace(pl); query = ""; results = emptyList() }.padding(8.dp),
            ) { DeskText(pl.display, size = 15.sp) }
        }
        SubText("Weather comes from Open-Meteo using just the city you pick. The app never asks for your location.", size = 12.sp, maxLines = 2)
    }
    Group("Units") {
        ChoiceRow(null, listOf(false, true), s.fahrenheit, { if (it) "°F" else "°C" }) { v -> update { it.copy(fahrenheit = v) } }
    }
    Group("Air quality") {
        ChoiceRow("Scale", AqiScale.entries, s.aqiScale, { it.label }) { v -> update { it.copy(aqiScale = v) } }
        SubText(
            "US AQI is the scale most weather apps use. India AQI follows CPCB's national index (Good, Satisfactory, Moderate, Poor, Very poor, Severe). European AQI is stricter about fine dust. Show it with the Air & UV widget in Home widgets.",
            size = 12.sp, maxLines = 5,
        )
    }
}

@Composable
private fun CalendarSection(vm: DeskViewModel, s: Settings, update: ((Settings) -> Settings) -> Unit) {
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    var granted by remember {
        mutableStateOf(!inPreview && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) vm.updateSettings { it.copy(useDeviceCalendar = true) }
    }
    val calendars by produceState(emptyList<com.deskling.data.DeviceCalendar>(), granted) {
        value = if (granted) withContext(Dispatchers.IO) { runCatching { context.desk.calendar.deviceCalendars() }.getOrDefault(emptyList()) } else emptyList()
    }
    Group("Calendars on this phone") {
        SwitchRow("Show this phone's calendars", "Google, Samsung, Outlook… whatever the phone already syncs", s.useDeviceCalendar && granted) { v ->
            if (v && !granted) ask.launch(Manifest.permission.READ_CALENDAR) else update { it.copy(useDeviceCalendar = v) }
        }
        if (s.useDeviceCalendar && granted) {
            for (c in calendars) {
                val shown = c.id !in s.hiddenCalendarIds
                Row(Modifier.fillMaxWidth().clickable {
                    update { st -> st.copy(hiddenCalendarIds = if (shown) st.hiddenCalendarIds + c.id else st.hiddenCalendarIds - c.id) }
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(shown, null, colors = CheckboxDefaults.colors(checkedColor = Color(c.color or 0xFF000000.toInt())))
                    Column {
                        DeskText(c.name, size = 14.sp)
                        SubText(c.account, size = 11.sp)
                    }
                }
            }
        }
    }
    Group("Calendar links (iCal)") {
        var link by remember { mutableStateOf("") }
        val p = LocalLook.current.palette
        for ((i, l) in s.icsLinks.withIndex()) {
            val problem = vm.calendarLinkProblems[i]
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (problem == null) Icons.Rounded.Event else Icons.Rounded.ErrorOutline, null,
                    Modifier.size(18.dp), tint = if (problem == null) p.accent else Color(0xFFE5484D),
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    DeskText(linkTitle(l), size = 14.sp)
                    SubText(l, size = 11.sp)
                    if (problem != null) DeskText(problem, size = 12.sp, color = Color(0xFFE5484D), maxLines = 4)
                }
                IconButton(onClick = { update { st -> st.copy(icsLinks = st.icsLinks.filterIndexed { j, _ -> j != i }) }; vm.refreshCalendar() }) {
                    Icon(Icons.Rounded.Close, "Remove", tint = p.subtext)
                }
            }
        }
        val normalized = CalendarLinks.normalize(link)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(link, { link = it.trim() }, Modifier.weight(1f), singleLine = true, placeholder = { Text("Paste a calendar link") })
            Button(
                onClick = {
                    val add = normalized ?: return@Button
                    update { st -> st.copy(icsLinks = (st.icsLinks + add).distinct()) }
                    link = ""
                    vm.refreshCalendar()
                },
                enabled = normalized != null,
                colors = ButtonDefaults.buttonColors(containerColor = p.accent),
            ) { Text("Add") }
        }
        SubText(
            "Google Calendar: on a computer open Settings › your calendar › \"Secret address in iCal format\". A calendar's share link works only if the calendar is public. Outlook and iCloud have a similar \"publish\" link.",
            size = 12.sp, maxLines = 4,
        )
        vm.calendarStatus?.let { SubText(it, size = 12.sp) }
        OutlinedButton(onClick = { vm.refreshCalendar() }) { Text("Refresh now", color = LocalLook.current.palette.text) }
    }
}

@Composable
private fun ClocksSection(s: Settings, update: ((Settings) -> Settings) -> Unit, onCountdowns: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val zones = remember { ZoneId.getAvailableZoneIds().filter { '/' in it && !it.startsWith("Etc") && !it.startsWith("SystemV") }.sorted() }
    val matches = remember(query) {
        if (query.length < 2) emptyList() else zones.filter { cityOf(it).contains(query, ignoreCase = true) }.take(6)
    }
    Group("World clocks") {
        for (z in s.worldClocks) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskText(cityOf(z), size = 15.sp, modifier = Modifier.weight(1f))
                val t = ZonedDateTime.now(ZoneId.of(z))
                SubText("%02d:%02d".format(t.hour, t.minute), size = 14.sp)
                IconButton(onClick = { update { st -> st.copy(worldClocks = st.worldClocks - z) } }) { Icon(Icons.Rounded.Close, "Remove", tint = LocalLook.current.palette.subtext) }
            }
        }
        if (s.worldClocks.size < 4) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Add a city") })
            for (z in matches) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { update { st -> st.copy(worldClocks = (st.worldClocks + z).distinct()) }; query = "" }.padding(8.dp)) {
                    DeskText(cityOf(z), size = 15.sp); Spacer(Modifier.width(8.dp)); SubText(z, size = 12.sp)
                }
            }
        }
    }
    Group("Countdowns") {
        SubText("Birthdays, holidays, deadlines: they show in the Countdowns widget on the home screen.", size = 13.sp, maxLines = 2)
        OutlinedButton(onClick = onCountdowns) { Text("Edit countdowns", color = LocalLook.current.palette.text) }
    }
}

private fun cityOf(zone: String) = zone.substringAfterLast('/').replace('_', ' ')

@Composable
private fun PetSection(vm: DeskViewModel, onChangePet: () -> Unit) {
    val pet by vm.stores.pet.flow.collectAsStateWithLifecycle()
    Group("Your desk pet") {
        if (!pet.adopted) {
            SubText("No pet yet. Swipe to the pet panel to adopt one.", size = 14.sp)
        } else {
            var name by remember(pet.name) { mutableStateOf(pet.name) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it.take(16) }, Modifier.weight(1f), singleLine = true, label = { Text("Name") })
                Button(onClick = { vm.renamePet(name) }, enabled = name.isNotBlank() && name != pet.name, colors = ButtonDefaults.buttonColors(containerColor = LocalLook.current.palette.accent)) { Text("Rename") }
            }
        }
    }
    if (pet.adopted) Group("Change pet") {
        SubText("Swap ${pet.name} for a different pet. The new one starts as a baby; your coins, items, badges and streak stay.", size = 13.sp, maxLines = 3)
        OutlinedButton(onClick = onChangePet) { Text("Change pet…", color = LocalLook.current.palette.text) }
    }
    Group("Good to know") {
        SubText("Your pet never gets sick and never makes you feel bad. Left alone, it just naps or gets a bit bored until you're back.", size = 12.sp, maxLines = 2)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupSection(ambient: Ambient, onApps: () -> Unit) {
    val context = LocalContext.current
    fun open(intent: Intent) { runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
    Group("Always on show") {
        SubText("Make Deskling the phone's home screen so it comes back on its own after a restart or a tap on Home. Your other apps stay one tap away.", size = 13.sp, maxLines = 3)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { open(Intent(AndroidSettings.ACTION_HOME_SETTINGS)) }, colors = ButtonDefaults.buttonColors(containerColor = LocalLook.current.palette.accent)) { Text("Choose home screen") }
            OutlinedButton(onClick = onApps) { Text("All apps", color = LocalLook.current.palette.text) }
            OutlinedButton(onClick = { open(Intent(AndroidSettings.ACTION_SETTINGS)) }) { Text("Phone settings", color = LocalLook.current.palette.text) }
        }
    }
    Group("Battery guard") {
        val b = ambient.battery
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BatteryChargingFull, null, tint = if (b.hot) Color(0xFFE57373) else if (b.warm) Color(0xFFFFB74D) else Color(0xFF81C784))
            Spacer(Modifier.width(8.dp))
            val temp = b.tempC?.let { "%.0f °C".format(it) } ?: "temperature unknown"
            DeskText((if (b.level >= 0) "${b.level}% · " else "") + (if (b.plugged) "plugged in · " else "on battery · ") + temp, size = 15.sp)
        }
        SubText(
            when {
                b.hot -> "Too warm. Take it out of any case, keep it out of the sun, and consider a lower brightness."
                b.warm -> "A bit warm. Fine for now; Deskling will tell you if it gets hot."
                else -> "All good."
            }, size = 13.sp, maxLines = 2,
        )
        SubText("A phone that is always plugged in lasts much longer with a charge limit. Look for \"Protect battery\", \"Adaptive charging\" or an 80% limit in the phone's battery settings.", size = 12.sp, maxLines = 3)
        OutlinedButton(onClick = { open(Intent(Intent.ACTION_POWER_USAGE_SUMMARY)) }) { Text("Open battery settings", color = LocalLook.current.palette.text) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TroubleshootingSection(use24h: Boolean) {
    val context = LocalContext.current
    val p = LocalLook.current.palette
    val zone = ZoneId.systemDefault()
    val records by produceState<List<CloseRecord>?>(null) { value = CloseLog.records(context) }
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) { if (copied) { delay(2_500); copied = false } }
    val memory by produceState(emptyList<com.deskling.core.MemorySample>()) { value = CloseLog.memory(context) }
    fun report() = CloseReasons.report(records.orEmpty(), CloseLog.header(context), zone, memory)
    Group("When Deskling closed") {
        val list = records
        when {
            list == null -> SubText("Checking…", size = 13.sp)
            list.isEmpty() -> SubText("Nothing recorded yet. If Deskling closes, the reason shows here the next time it opens.", size = 13.sp, maxLines = 3)
            else -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { for (r in list) CloseRow(r, zone, use24h) }
        }
        if (!CloseLog.fullHistory) {
            SubText("This phone's Android version only lets Deskling record its own crashes, not closes by the phone itself.", size = 12.sp, maxLines = 3)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Deskling close report", report()))
                    copied = true
                },
                enabled = records != null,
                colors = ButtonDefaults.buttonColors(containerColor = p.accent),
            ) { Text(if (copied) "Copied" else "Copy details") }
            OutlinedButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report())
                runCatching { context.startActivity(Intent.createChooser(send, "Share close report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }, enabled = records != null) { Text("Share", color = if (records != null) p.text else p.subtext.copy(alpha = 0.5f)) }
        }
        SubText("Kept on this phone. Nothing is sent unless you copy or share it.", size = 12.sp, maxLines = 2)
    }
}

@Composable
private fun CloseRow(r: CloseRecord, zone: ZoneId, use24h: Boolean) {
    val p = LocalLook.current.palette
    val reading = CloseReasons.read(r)
    val dot = when (reading.kind) {
        CloseReasons.Kind.PROBLEM -> Color(0xFFE5484D)
        CloseReasons.Kind.SYSTEM -> Color(0xFFF5A524)
        CloseReasons.Kind.EXPECTED -> p.subtext.copy(alpha = 0.5f)
    }
    val at = Instant.ofEpochMilli(r.atMs).atZone(zone)
    val today = Instant.ofEpochMilli(LocalDeskClock.current.nowMs()).atZone(zone).toLocalDate()
    val day = when (at.toLocalDate()) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> at.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault()))
    }
    Row(verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DeskText(reading.title, size = 15.sp, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false), maxLines = 1)
                Spacer(Modifier.width(8.dp))
                SubText("$day \u00b7 ${formatClock(at.toLocalTime(), use24h)}", size = 12.sp)
            }
            SubText(reading.explain, size = 12.sp, maxLines = 2)
        }
    }
}

@Composable
private fun AboutSection() {
    Group("Deskling") {
        DeskText("A calm desk display, made from a spare phone.", size = 15.sp)
        SubText("Private by design: no camera, no microphone, no location. The light and proximity sensors stay on the phone. Your photos, notes and calendar never leave it.", size = 13.sp, maxLines = 3)
    }
    Group("Credits") {
        SubText("Weather data by Open-Meteo.com, licensed CC BY 4.0.", size = 13.sp, maxLines = 2)
        SubText("Air quality from the Copernicus Atmosphere Monitoring Service (CAMS), via Open-Meteo.com.", size = 13.sp, maxLines = 2)
        SubText("Fonts: Inter, Space Grotesk, Bebas Neue, Orbitron, Fraunces and JetBrains Mono, under the SIL Open Font License.", size = 13.sp, maxLines = 2)
        SubText("Pets, rooms and sounds are drawn and generated by the app itself.", size = 13.sp, maxLines = 2)
    }
}

// ----------------------------------------------------------------------------- apps

private data class AppEntry(val label: String, val pkg: String, val cls: String, val icon: ImageBitmap?)

/** The phone's other apps, for when Deskling is the home screen. */
@Composable
fun AppDrawer(onClose: () -> Unit) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    val apps by produceState(emptyList<AppEntry>()) {
        value = withContext(Dispatchers.IO) {
            val pm = context.packageManager
            pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .filter { it.activityInfo.packageName != context.packageName }
                .map { ri ->
                    AppEntry(
                        ri.loadLabel(pm).toString(), ri.activityInfo.packageName, ri.activityInfo.name,
                        runCatching { ri.loadIcon(pm).toBitmap(112, 112).asImageBitmap() }.getOrNull(),
                    )
                }
                .sortedBy { it.label.lowercase() }
        }
    }
    val shown = if (query.isBlank()) apps else apps.filter { it.label.contains(query, ignoreCase = true) }
    DeskSheet("Apps", onClose, actions = {
        OutlinedTextField(query, { query = it }, Modifier.widthIn(max = 260.dp).height(52.dp), singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Search") })
        Spacer(Modifier.width(8.dp))
    }) {
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(shown, key = { it.pkg + it.cls }) { a ->
                Column(
                    Modifier.clip(RoundedCornerShape(14.dp)).clickable {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(a.pkg, a.cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                        onClose()
                    }.padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (a.icon != null) Image(a.icon, null, Modifier.size(52.dp)) else Box(Modifier.size(52.dp))
                    Spacer(Modifier.height(4.dp))
                    SubText(a.label, size = 12.sp)
                }
            }
        }
    }
}

// ----------------------------------------------------------------------------- welcome

/** First-run tips. */
@Composable
fun WelcomeOverlay(vm: DeskViewModel, onOpenSettings: () -> Unit) {
    val p = LocalLook.current.palette
    val scope = rememberCoroutineScope()
    fun done() = scope.launch { vm.stores.settings.update { it.copy(firstRunDone = true) } }
    DeskSheet("Welcome to Deskling", onClose = { done() }) {
        val tips = listOf(
            Triple(Icons.Rounded.Swipe, "Swipe sideways", "Clock, pet, calendar, photos, focus and alarms, one panel each."),
            Triple(Icons.Rounded.Brightness6, "It follows the light", "Bright by day, softer at dusk, a dim red clock at night."),
            Triple(Icons.Rounded.WavingHand, "Wave, don't touch", "Wave over the phone to flip panels or snooze."),
            Triple(Icons.Rounded.Pets, "Adopt a pet", "It grows as you focus, get up on time and say hello."),
        )
        if (isNarrow()) {
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for ((icon, title, body) in tips) TipRow(icon, title, body)
            }
            SubText("Start with your city and calendar so the home screen fills in.", size = 13.sp, maxLines = 2, modifier = Modifier.padding(vertical = 8.dp))
            Button(onClick = { done(); onOpenSettings() }, Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text("Set up weather & calendar") }
            TextButton(onClick = { done() }, Modifier.fillMaxWidth()) { Text("Later", color = p.subtext) }
        } else {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((icon, title, body) in tips) Tip(Modifier.weight(1f), icon, title, body)
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                SubText("Start with your city and calendar so the home screen fills in.", size = 13.sp, maxLines = 2, modifier = Modifier.weight(1f).padding(end = 12.dp))
                OutlinedButton(onClick = { done() }) { Text("Later", color = p.text) }
                Spacer(Modifier.width(10.dp))
                Button(onClick = { done(); onOpenSettings() }, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text("Set up weather & calendar") }
            }
        }
    }
}

@Composable
private fun Tip(modifier: Modifier, icon: ImageVector, title: String, body: String) {
    val p = LocalLook.current.palette
    GlassCard(modifier.fillMaxHeight(), padding = 16.dp) {
        Column(Modifier.fillMaxHeight()) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent.copy(alpha = 0.9f), p.accent2.copy(alpha = 0.75f)))),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(26.dp), tint = Color.White) }
            Spacer(Modifier.height(14.dp))
            DeskText(title, size = 17.sp, weight = FontWeight.SemiBold, maxLines = 2)
            Spacer(Modifier.height(6.dp))
            SubText(body, size = 13.sp, maxLines = 7)
        }
    }
}

/** A short name for a calendar link: "Google Calendar", "iCloud", or the site's name. */
private fun linkTitle(url: String): String {
    val host = runCatching { java.net.URI(url).host }.getOrNull()?.lowercase() ?: return "Calendar link"
    return when {
        host == "calendar.google.com" -> if (CalendarLinks.isGooglePublic(url)) "Google Calendar (public)" else "Google Calendar"
        host.endsWith("icloud.com") -> "iCloud"
        host.contains("outlook") || host.contains("office365") || host.contains("live.com") -> "Outlook"
        else -> host.removePrefix("www.")
    }
}

@Composable
private fun TipRow(icon: ImageVector, title: String, body: String) {
    val p = LocalLook.current.palette
    GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(Brush.linearGradient(listOf(p.accent.copy(alpha = 0.9f), p.accent2.copy(alpha = 0.75f)))),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(24.dp), tint = Color.White) }
            Spacer(Modifier.width(14.dp))
            Column {
                DeskText(title, size = 16.sp, weight = FontWeight.SemiBold, maxLines = 2)
                SubText(body, size = 13.sp, maxLines = 4)
            }
        }
    }
}
