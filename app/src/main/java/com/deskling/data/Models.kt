package com.deskling.data

import com.deskling.core.AqiScale
import com.deskling.core.HomeWidgets
import com.deskling.core.NightTrigger
import com.deskling.core.Place
import kotlinx.serialization.Serializable

enum class NightStyle(val label: String) { RED("Red clock on black"), DIM("Dimmed theme") }

enum class ScreenOrientation(val label: String) { LANDSCAPE("Landscape"), PORTRAIT("Portrait"), AUTO("Follow the phone") }

@Serializable
data class Settings(
    val themeId: String = "aurora",
    val use24h: Boolean = true,
    val showSeconds: Boolean = false,
    val orientation: ScreenOrientation = ScreenOrientation.LANDSCAPE,
    // Light & night
    val autoBrightness: Boolean = true,
    val minBrightness: Float = 0.06f,
    val maxBrightness: Float = 0.85f,
    val nightBrightness: Float = 0.01f,
    val nightTrigger: NightTrigger = NightTrigger.AUTO,
    val nightStyle: NightStyle = NightStyle.RED,
    /** Switch to the theme's softer evening colours between sunset and sunrise. */
    val eveningLook: Boolean = true,
    val bedtime: String = "22:30",
    val wakeTime: String = "06:30",
    val burnInShift: Boolean = true,
    val waveGesture: Boolean = true,
    val returnHomeMinutes: Int = 3,
    // Weather
    val place: Place? = null,
    val fahrenheit: Boolean = false,
    val aqiScale: AqiScale = AqiScale.US,
    // Calendar
    val useDeviceCalendar: Boolean = false,
    val hiddenCalendarIds: Set<Long> = emptySet(),
    val icsLinks: List<String> = emptyList(),
    // Photos
    val photoFolder: String? = null,
    val photoUris: List<String> = emptyList(),
    val photoSeconds: Int = 20,
    val photoShuffle: Boolean = true,
    val photoShowClock: Boolean = true,
    // Home widgets
    val homeWidgets: HomeWidgets = HomeWidgets(),
    val worldClocks: List<String> = listOf("America/New_York", "Europe/London", "Asia/Tokyo"),
    // Focus
    val focusMinutes: Int = 25,
    val shortBreakMinutes: Int = 5,
    val longBreakMinutes: Int = 15,
    val focusSound: String = "rain",
    val soundVolume: Float = 0.5f,
    val firstRunDone: Boolean = false,
    /** Panels left out of the swipe order, by name ("PHOTOS"). Home is always shown. */
    val hiddenPanels: Set<String> = emptySet(),
)

/** A note drawn with a finger: strokes of points in 0..1 coordinates. */
@Serializable
data class StickyNote(
    val strokes: List<Stroke> = emptyList(),
    val paper: Int = 0,
    val updatedAt: Long = 0,
) {
    @Serializable
    data class Stroke(val color: Int, val points: List<Float>) // x0,y0,x1,y1...
}

@Serializable
data class SnoozeState(val alarmId: Int, val at: Long, val label: String = "")

@Serializable
data class FocusTimerState(
    val phase: com.deskling.core.FocusPhase = com.deskling.core.FocusPhase.FOCUS,
    val running: Boolean = false,
    /** Epoch ms when the running phase ends. */
    val endsAt: Long = 0,
    /** Remaining ms while paused / not started. */
    val remainingMs: Long = 25 * 60_000L,
    val phaseTotalMs: Long = 25 * 60_000L,
    val completedToday: Int = 0,
    val completedDate: String? = null,
)
