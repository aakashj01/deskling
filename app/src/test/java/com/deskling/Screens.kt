package com.deskling

import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.deskling.core.Alarm
import com.deskling.core.CalEvent
import com.deskling.core.Countdown
import com.deskling.core.CurrentWeather
import com.deskling.core.DayPoint
import com.deskling.core.FocusEntry
import com.deskling.core.HourPoint
import com.deskling.core.PetEngine
import com.deskling.core.Place
import com.deskling.core.RainPoint
import com.deskling.core.Slot
import com.deskling.core.Species
import com.deskling.core.WeatherSnapshot
import com.deskling.core.AirQuality
import com.deskling.pet.drawPet
import com.deskling.core.LifeStage
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import com.deskling.core.AqiScale
import com.deskling.core.HomeWidget
import com.deskling.core.HomeWidgets
import com.deskling.core.WidgetLayout
import com.deskling.data.StickyNote
import com.deskling.alarm.AlarmScreen
import com.deskling.core.AmbientMode
import com.deskling.ui.DeskApp
import com.deskling.ui.theme.DeskLook
import com.deskling.ui.theme.LocalLook
import com.deskling.ui.theme.Themes
import com.deskling.ui.Panel
import com.deskling.ui.components.DeskClock
import com.deskling.ui.components.LocalDeskClock
import com.deskling.ui.components.LocalStillFrames
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone

/** Renders every screen with realistic sample data so the look can be checked without a phone. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w915dp-h411dp-land-xhdpi")
class Screens : ScreenSet() {
    /** Every pet on its feet: mid-stride both ways, and the bunny mid-hop. */
    @Test fun petsWalking() {
        compose.setContent {
            androidx.compose.foundation.Canvas(androidx.compose.ui.Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFFF3EBE1))) {
                // Four across, three down: each pet gets a box shaped like the ones the app gives it.
                val cw = size.width / 4
                val rh = size.height / 3
                var k = 0
                for (row in 0..1) Species.entries.forEach { sp ->
                    val f = com.deskling.pet.PetFrame(
                        species = sp, stage = if (row == 0) LifeStage.YOUNG else LifeStage.GROWN, pose = com.deskling.pet.Pose.WALK,
                        gait = if (row == 0) 0.15f else 0.6f, facing = if (row == 0) 1f else -1f,
                        equipped = if (row == 1) mapOf(Slot.HEAD to "party_hat", Slot.NECK to "bandana") else emptyMap(),
                    )
                    val x = (k % 4) * cw; val y = (k / 4) * rh
                    val h = rh * 0.86f
                    drawPet(f, androidx.compose.ui.geometry.Rect(x + cw / 2 - h * 0.75f, y + rh - h, x + cw / 2 + h * 0.75f, y + rh))
                    k++
                }
            }
        }
        compose.onRoot().captureRoboImage("screenshots/pets_walking.png")
    }
}

/** OnePlus 7 Pro size (412 x 892 dp) held upright. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h892dp-port-xhdpi")
class PortraitScreens : ScreenSet("portrait/")

/** OnePlus 7 Pro size on its side, with large system text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w892dp-h412dp-land-xhdpi")
class BigTextScreens : ScreenSet("bigtext/", fontScale = 1.3f)

abstract class ScreenSet(private val dir: String = "", private val fontScale: Float = 1f) {
    @get:Rule val compose = createComposeRule()

    private val zone = ZoneId.of("Europe/London")
    private val fixed = ZonedDateTime.of(2026, 12, 14, 10, 41, 0, 0, zone)

    data class Shot(
        val name: String,
        val theme: String = "aurora",
        val panel: Panel = Panel.HOME,
        val lux: Float = 400f,
        val hour: Int = 10,
        val minute: Int = 41,
        val species: Species = Species.FOX,
        val xp: Long = 820,
        val adopted: Boolean = true,
        val condition: Int = 3,
        val equip: Map<Slot, String> = emptyMap(),
        val backdrop: String = "cozy_room",
        /** Text of a button to tap before the capture (opens a sheet or dialog). */
        val tap: String? = null,
        val settings: Boolean = false,
        val firstRun: Boolean = false,
        val ringing: Boolean = false,
        val hidden: Set<String> = emptySet(),
        val use24h: Boolean = true,
        val widgets: HomeWidgets = HomeWidgets(),
        val aqi: AqiScale = AqiScale.US,
        /** Fill Android's record of past closes before this shot. */
        val closes: Boolean = false,
        val air: AirQuality? = AirQuality(0, usAqi = 42, europeanAqi = 28, pm25 = 8.3, pm10 = 14.0, uvNow = 1.2, uvPeak = 1.6),
    )

    @Before fun tz() {
        TimeZone.setDefault(TimeZone.getTimeZone(zone))
        if (fontScale != 1f) org.robolectric.RuntimeEnvironment.setFontScale(fontScale)
    }

    private fun at(h: Int, m: Int) = fixed.withHour(h).withMinute(m)

    /** A night's worth of closes as Android would record them, newest first, plus Deskling's own crash note. */
    private fun addCloses(app: DesklingApp, now: Long) {
        val am = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.ActivityManager::class.java))
        fun info(minsAgo: Long, reason: Int, status: Int = 0, description: String? = null, importance: Int = 100, trace: ByteArray? = null) =
            org.robolectric.shadows.ShadowActivityManager.ApplicationExitInfoBuilder.newBuilder()
                .setTimestamp(now - minsAgo * 60_000).setReason(reason).setStatus(status).setDescription(description)
                .setImportance(importance).setPss(212_000).setRss(301_000).setProcessName(app.packageName)
                .apply { if (trace != null) setTraceInputStream(java.io.ByteArrayInputStream(trace)) }.build()
        // A tombstone holding just its abort message (field 14), as Android 12 writes it.
        val abort = "Encountered EGL error".toByteArray()
        val tombstone = byteArrayOf(0x72, abort.size.toByte()) + abort
        val crashAt = now - 7 * 60 * 60_000L
        java.io.File(app.filesDir, "closes").apply { mkdirs() }.resolve("crash-${crashAt - 200}.txt")
            .writeText("thread main\njava.lang.IllegalStateException: test crash\n\tat com.deskling.Fake.run(Fake.kt:1)")
        // Robolectric hands them back newest first when added oldest first.
        am.addApplicationExitInfo(info(26 * 60, com.deskling.core.CloseReasons.PACKAGE_UPDATED))
        am.addApplicationExitInfo(info(9 * 60, com.deskling.core.CloseReasons.SIGNALED, status = 9, description = "kill background"))
        am.addApplicationExitInfo(info(7 * 60, com.deskling.core.CloseReasons.CRASH))
        am.addApplicationExitInfo(info(3 * 60, com.deskling.core.CloseReasons.ANR, description = "Input dispatching timed out"))
        am.addApplicationExitInfo(info(60, com.deskling.core.CloseReasons.CRASH_NATIVE, status = 6, description = "crash", trace = tombstone))
    }

    private fun seed(app: DesklingApp, s: Shot) = runBlocking {
        val now = at(s.hour, s.minute)
        val st = app.stores
        st.settings.update {
            it.copy(
                themeId = s.theme, firstRunDone = !s.firstRun, place = Place("London", 51.5072, -0.1276, "England", "United Kingdom", "Europe/London"),
                icsLinks = listOf("https://calendar.invalid/basic.ics"), worldClocks = listOf("America/New_York", "Asia/Kolkata", "Asia/Tokyo"),
                hiddenPanels = s.hidden, use24h = s.use24h, homeWidgets = s.widgets, aqiScale = s.aqi,
            )
        }
        val base = now.toEpochSecond() - now.toEpochSecond() % 900
        st.weather.update {
            WeatherSnapshot(
                fetchedAt = now.toInstant().toEpochMilli(), fahrenheit = false,
                current = CurrentWeather(7.4, 4.8, 81, s.condition, s.hour in 8..16, 14.0),
                hourly = (0 until 12).map { HourPoint(base + it * 3600L, 7.0 + it * 0.2, if (it == 2) 70 else 10, 3) },
                daily = listOf(DayPoint(now.toLocalDate().atStartOfDay(zone).toEpochSecond(), 61, 9.2, 3.1,
                    now.toLocalDate().atTime(8, 1).atZone(zone).toEpochSecond(), now.toLocalDate().atTime(15, 51).atZone(zone).toEpochSecond(), 80, 1.1)),
                minutely = (0 until 24).map { RainPoint(base + it * 900L, if (it in 3..6) 0.4 else 0.0) },
                air = s.air?.copy(fetchedAt = now.toInstant().toEpochMilli(), uvPeakAt = s.air.uvPeakAt ?: now.toLocalDate().atTime(12, 0).atZone(zone).toEpochSecond()),
            )
        }
        val d = now.toLocalDate()
        fun ev(t: String, h1: Int, m1: Int, h2: Int, m2: Int, day: LocalDate = d) =
            CalEvent(t, day.atTime(h1, m1).atZone(zone).toInstant().toEpochMilli(), day.atTime(h2, m2).atZone(zone).toInstant().toEpochMilli(), source = "link0")
        st.events.update {
            listOf(
                ev("Standup", 9, 30, 9, 45), ev("Design review", 11, 0, 12, 0), ev("Lunch with Sam", 12, 30, 13, 30),
                ev("1:1 with Priya", 15, 0, 15, 30), ev("Gym", 18, 0, 19, 0),
                ev("Dentist", 9, 0, 9, 45, d.plusDays(1)), ev("Sprint planning", 14, 0, 15, 30, d.plusDays(2)),
                CalEvent("Mum's birthday", d.plusDays(3).atStartOfDay(zone).toInstant().toEpochMilli(), d.plusDays(4).atStartOfDay(zone).toInstant().toEpochMilli(), allDay = true, source = "link0"),
            )
        }
        st.alarms.update { listOf(Alarm(1, 7, 0, setOf(1, 2, 3, 4, 5), label = "Work"), Alarm(2, 9, 30, setOf(6, 7), label = "Weekend", enabled = false), Alarm(3, 6, 15, label = "Flight")) }
        st.countdowns.update { listOf(Countdown(1, "Lisbon trip", d.plusDays(12).toString()), Countdown(2, "Mum's birthday", d.plusDays(3).toString(), true), Countdown(3, "Launch day", d.plusDays(40).toString())) }
        st.note.update {
            StickyNote(listOf(StickyNote.Stroke(0xFF263238.toInt(), listOf(0.1f, 0.3f, 0.2f, 0.25f, 0.3f, 0.35f, 0.4f, 0.28f, 0.5f, 0.32f, 0.6f, 0.26f)),
                StickyNote.Stroke(0xFFD32F2F.toInt(), listOf(0.15f, 0.6f, 0.45f, 0.62f, 0.75f, 0.58f))))
        }
        st.focusLog.update {
            listOf(1L, 1L, 2L, 3L, 3L, 3L, 0L).flatMapIndexed { i, n -> List(n.toInt()) { FocusEntry(d.minusDays(i.toLong()).atTime(10, 0).atZone(zone).toInstant().toEpochMilli(), 25) } }
        }
        st.pet.update {
            if (!s.adopted) com.deskling.core.PetState() else PetEngine.adopt(s.species, "Biscuit", now.toInstant()).copy(
                xp = s.xp, coins = 145, streakDays = 6, bestStreak = 9, happiness = 82f,
                lastInteractionAt = now.minusMinutes(30).toInstant().toEpochMilli(), lastDecayAt = now.toInstant().toEpochMilli(),
                owned = PetEngine.STARTER_ITEMS + setOf("bandana", "party_hat", "round_glasses", "sunny_loft", "cushion") + s.equip.values + s.backdrop,
                equipped = PetEngine.STARTER_EQUIPPED + s.equip + (Slot.BACKDROP to s.backdrop),
                badges = setOf("first_focus", "focus_10", "streak_3", "early_bird"),
                counters = com.deskling.core.PetCounters(focusSessions = 14, focusMinutes = 350, wokeOnTime = 6, snoozes = 2, pets = 42, treats = 9, plays = 5),
            )
        }
        Thread.sleep(300)
    }

    /** The glance card on the home screen must swipe on its own, without turning the whole panel. */
    @Test fun glanceCardSwipes() {
        val app = ApplicationProvider.getApplicationContext<DesklingApp>()
        val s = Shot("home")
        seed(app, s)
        val vm = DeskViewModel(app)
        val ms = at(s.hour, s.minute).toInstant().toEpochMilli()
        compose.setContent {
            CompositionLocalProvider(LocalDeskClock provides DeskClock { ms }, LocalStillFrames provides true) {
                DeskApp(vm, initialPanel = Panel.HOME, luxOverride = s.lux)
            }
        }
        compose.waitForIdle()
        // Default grid: World clocks, Countdowns and Sticky note on the left; Air & UV and Sky on the right.
        compose.onNodeWithText("World clocks", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Air & UV", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithTag("glance0").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText("Countdowns", ignoreCase = true).assertIsDisplayed()
        // The right spot didn't move, and we're still on the home panel.
        compose.onNodeWithText("Air & UV", ignoreCase = true).assertIsDisplayed()
        compose.onAllNodesWithText("Monday, 14 December").onFirst().assertIsDisplayed()
        compose.onNodeWithTag("glance0").performTouchInput { swipeRight() }
        compose.waitForIdle()
        compose.onNodeWithText("World clocks", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithTag("glance1").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText("Sky & time", ignoreCase = true).assertIsDisplayed()
        // A long press opens the widget editor.
        compose.onNodeWithTag("glance1").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithText("Two side by side").assertIsDisplayed()
    }

    /** Left alone on another panel, the app turns all the way back to the clock, never stopping halfway. */
    @Test fun returnsHomeWhenLeftAlone() {
        val app = ApplicationProvider.getApplicationContext<DesklingApp>()
        val s = Shot("idle", panel = Panel.PET)
        seed(app, s)
        val vm = DeskViewModel(app)
        val ms = at(s.hour, s.minute).toInstant().toEpochMilli()
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalDeskClock provides DeskClock { ms }, LocalStillFrames provides true) {
                DeskApp(vm, initialPanel = Panel.PET, luxOverride = s.lux)
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Treat").assertIsDisplayed()
        // The default is three minutes; give the turn a few seconds to finish.
        repeat(190) { compose.mainClock.advanceTimeBy(1_000) }
        compose.onAllNodesWithText("Monday, 14 December").onFirst().assertIsDisplayed()
        compose.onNodeWithText("Treat").assertDoesNotExist()
    }

    /** Copy details hands over the plain report, with the crash's own stack trace matched to Android's record. */
    @Test fun closeReportCopies() {
        val app = ApplicationProvider.getApplicationContext<DesklingApp>()
        val s = Shot("trouble", settings = true)
        seed(app, s)
        val now = at(s.hour, s.minute).toInstant().toEpochMilli()
        addCloses(app, now)
        val vm = DeskViewModel(app)
        compose.setContent {
            CompositionLocalProvider(LocalDeskClock provides DeskClock { now }, LocalStillFrames provides true) {
                DeskApp(vm, luxOverride = s.lux, openSettings = true)
            }
        }
        compose.onNodeWithText("Troubleshooting").performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Crashed").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Copy details").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithText("Copied").assertExists()
        val clip = app.getSystemService(android.content.ClipboardManager::class.java).primaryClip!!.getItemAt(0).text.toString()
        val must = listOf("Deskling close report", "Battery optimisation:", "Froze, and Android closed it", "Closed by the phone",
            "android says: kill background", "status=9", "IllegalStateException: test crash", "Fake.kt:1", "Updated",
            "Crashed in system code", "-- native crash\nabort: Encountered EGL error", "Memory over time")
        must.forEach { org.junit.Assert.assertTrue("report is missing '$it':\n$clip", it in clip) }
    }

    @Test fun allScreens() {
        val app = ApplicationProvider.getApplicationContext<DesklingApp>()
        val shots = listOf(
            Shot("01_home_aurora"),
            Shot("02_home_flip_evening", theme = "flip", lux = 30f, hour = 19, minute = 8, condition = 0),
            Shot("03_home_neon", theme = "neon", lux = 25f, hour = 21, minute = 15, species = Species.CAT),
            Shot("04_home_paper", theme = "paper", species = Species.RED_PANDA, condition = 2),
            Shot("05_home_terminal", theme = "terminal", lux = 40f),
            Shot("06_home_minimal", theme = "minimal", condition = 61),
            Shot("07_night_red", lux = 0f, hour = 23, minute = 52),
            Shot("08_pet_fox", panel = Panel.PET, equip = mapOf(Slot.NECK to "bandana", Slot.HEAD to "party_hat")),
            Shot("09_pet_cat_loft", panel = Panel.PET, species = Species.CAT, xp = 120, backdrop = "sunny_loft", condition = 61, equip = mapOf(Slot.FACE to "round_glasses")),
            Shot("10_pet_panda_cabin", panel = Panel.PET, species = Species.RED_PANDA, xp = 4000, backdrop = "forest_cabin", lux = 30f, hour = 20, minute = 30, condition = 71, equip = mapOf(Slot.NECK to "scarf", Slot.HEAD to "beanie")),
            Shot("11_pet_adopt", panel = Panel.PET, adopted = false),
            Shot("16_pet_shop", panel = Panel.PET, xp = 900, equip = mapOf(Slot.HEAD to "party_hat"), tap = "Shop"),
            Shot("17_pet_badges", panel = Panel.PET, tap = "Badges"),
            Shot("18_alarm_ringing", hour = 7, minute = 0, ringing = true),
            Shot("19_settings", settings = true),
            Shot("20_welcome", firstRun = true),
            Shot("21_alarm_editor", panel = Panel.ALARMS, theme = "paper", tap = "New alarm"),
            Shot("22_settings_light", settings = true, theme = "neon", lux = 25f, hour = 21, minute = 5, tap = "Light & night"),
            Shot("12_calendar", panel = Panel.CALENDAR, theme = "minimal"),
            Shot("13_focus", panel = Panel.FOCUS, theme = "aurora"),
            Shot("14_alarms", panel = Panel.ALARMS, theme = "paper"),
            Shot("15_photos", panel = Panel.PHOTOS, theme = "neon"),
            Shot("23_pet_shiba", panel = Panel.PET, species = Species.SHIBA, xp = 900, equip = mapOf(Slot.NECK to "bandana")),
            Shot("24_pet_bunny", panel = Panel.PET, species = Species.BUNNY, xp = 120, backdrop = "sunny_loft"),
            Shot("25_pet_raccoon", panel = Panel.PET, species = Species.RACCOON, xp = 4000, backdrop = "forest_cabin", lux = 30f, hour = 20, minute = 30, condition = 71),
            Shot("26_change_pet", settings = true, tap = "Desk pet>Change pet…"),
            Shot("27_change_pet_confirm", settings = true, tap = "Desk pet>Change pet…>Continue"),
            Shot("28_settings_panels", settings = true, tap = "Panels", hidden = setOf("PHOTOS")),
            Shot("29_home_sky", theme = "minimal", hidden = setOf("PHOTOS"), tap = "~glance1:1", use24h = false, hour = 16, minute = 21),
            Shot("30_home_one_large", widgets = HomeWidgets(layout = WidgetLayout.ONE, single = listOf(HomeWidget.AIR, HomeWidget.CLOCKS))),
            Shot("31_home_air_poor", theme = "neon", aqi = AqiScale.EUROPEAN, widgets = HomeWidgets(layout = WidgetLayout.ONE, single = listOf(HomeWidget.AIR)),
                air = AirQuality(0, usAqi = 168, europeanAqi = 72, pm25 = 61.0, pm10 = 88.0, uvNow = 7.6, uvPeak = 9.1, uvPeakAt = null)),
            Shot("32_home_air_compact", theme = "paper", air = AirQuality(0, usAqi = 124, europeanAqi = 55, pm25 = 44.0, pm10 = 60.0, uvNow = 6.2, uvPeak = 8.0)),
            Shot("33_home_grid_mix", theme = "flip", widgets = HomeWidgets(left = listOf(HomeWidget.NOTE), right = listOf(HomeWidget.COUNTDOWNS, HomeWidget.SKY)), tap = "~glance1:1"),
            Shot("34_home_empty_spot", widgets = HomeWidgets(left = listOf(HomeWidget.SKY), right = emptyList())),
            Shot("35_widget_editor", tap = "~long0"),
            Shot("36_settings_widgets", settings = true, tap = "Home widgets"),
            Shot("37_settings_weather", settings = true, tap = "Weather"),
            Shot("38_settings_setup", settings = true, tap = "Desk setup"),
            Shot("39_home_air_india", aqi = AqiScale.INDIA,
                air = AirQuality(0, usAqi = 158, europeanAqi = 66, pm25 = 72.0, pm10 = 140.0, uvNow = 3.4, uvPeak = 5.2, indiaAqi = 168)),
            Shot("40_home_air_india_large", theme = "minimal", aqi = AqiScale.INDIA, widgets = HomeWidgets(layout = WidgetLayout.ONE, single = listOf(HomeWidget.AIR)),
                air = AirQuality(0, usAqi = 231, europeanAqi = 98, pm25 = 160.0, pm10 = 290.0, uvNow = 2.1, uvPeak = 3.0, indiaAqi = 342)),
            Shot("41_settings_trouble_empty", settings = true, tap = "Troubleshooting"),
            Shot("42_settings_trouble", settings = true, tap = "Troubleshooting", closes = true),
        )
        val only = System.getProperty("shots")?.takeIf { it.isNotBlank() }?.split(',')?.toSet()
        var current by mutableStateOf<Shot?>(null)
        val vm = DeskViewModel(app)
        compose.setContent {
            val s = current
            if (s != null) key(s) {
                val ms = at(s.hour, s.minute).toInstant().toEpochMilli()
                CompositionLocalProvider(LocalDeskClock provides DeskClock { ms }, LocalStillFrames provides true) {
                    if (s.ringing) {
                        val look = DeskLook(Themes.aurora, AmbientMode.DAY, Themes.aurora.day, true, false, false)
                        CompositionLocalProvider(LocalLook provides look) {
                            AlarmScreen("Work", false, 9, app.stores.pet.value, true, {}, {})
                        }
                    } else DeskApp(vm, initialPanel = s.panel, luxOverride = s.lux, openSettings = s.settings)
                }
            }
        }
        for (s in shots) {
            if (only != null && shots.indexOf(s).let { s.name.substring(0, 2) } !in only) continue
            seed(app, s)
            if (s.closes) addCloses(app, at(s.hour, s.minute).toInstant().toEpochMilli())
            current = s
            compose.waitForIdle()
            s.tap?.split('>')?.forEach { t ->
                if (t.startsWith("~glance")) {
                    val (spot, n) = t.removePrefix("~glance").split(':').map { it.toInt() }
                    repeat(n) { compose.onNodeWithTag("glance$spot").performTouchInput { swipeLeft() }; compose.waitForIdle() }
                } else if (t.startsWith("~long")) {
                    compose.onNodeWithTag("glance" + t.removePrefix("~long")).performTouchInput { longClick() }
                } else compose.onAllNodesWithText(t).onFirst().also { n -> runCatching { n.performScrollTo() } }.performClick()
                compose.waitForIdle()
            }
            compose.waitForIdle()
            compose.mainClock.advanceTimeBy(1500)
            // Lists read off the main thread (Troubleshooting) settle before the capture.
            if (s.tap == "Troubleshooting") compose.waitUntil(5_000) { compose.onAllNodesWithText("Checking\u2026").fetchSemanticsNodes().isEmpty() }
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("screenshots/$dir${s.name}.png")
        }
    }
}
