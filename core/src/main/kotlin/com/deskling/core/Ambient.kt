package com.deskling.core

import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin

/** How bright and how "awake" the display should look. */
enum class AmbientMode { DAY, EVENING, NIGHT }

/** What switches the display into night mode. */
enum class NightTrigger {
    /** Room light when a light sensor exists, otherwise the clock (sunset / bedtime). */
    AUTO,
    /** Only the clock: evening after sunset, night between bedtime and wake time. */
    SCHEDULE,
    /** Never switch to night mode. */
    NEVER,
}

data class Schedule(
    val bedtime: LocalTime = LocalTime.of(22, 30),
    val wakeTime: LocalTime = LocalTime.of(6, 30),
)

object AmbientLogic {
    // Lux thresholds with hysteresis so the screen doesn't flicker between modes.
    const val NIGHT_ENTER_LUX = 3f
    const val NIGHT_EXIT_LUX = 10f
    const val EVENING_ENTER_LUX = 50f
    const val EVENING_EXIT_LUX = 90f

    fun modeFromLight(lux: Float, previous: AmbientMode): AmbientMode = when (previous) {
        AmbientMode.NIGHT -> when {
            lux < NIGHT_EXIT_LUX -> AmbientMode.NIGHT
            lux < EVENING_EXIT_LUX -> AmbientMode.EVENING
            else -> AmbientMode.DAY
        }
        AmbientMode.EVENING -> when {
            lux < NIGHT_ENTER_LUX -> AmbientMode.NIGHT
            lux > EVENING_EXIT_LUX -> AmbientMode.DAY
            else -> AmbientMode.EVENING
        }
        AmbientMode.DAY -> when {
            lux < NIGHT_ENTER_LUX -> AmbientMode.NIGHT
            lux < EVENING_ENTER_LUX -> AmbientMode.EVENING
            else -> AmbientMode.DAY
        }
    }

    /**
     * Mode from the clock alone. [sunrise]/[sunset] are local times (null in polar regions,
     * where 07:00/19:00 are used).
     */
    fun modeFromClock(now: LocalTime, sunrise: LocalTime?, sunset: LocalTime?, schedule: Schedule): AmbientMode {
        val rise = sunrise ?: LocalTime.of(7, 0)
        val set = sunset ?: LocalTime.of(19, 0)
        if (inWindow(now, schedule.bedtime, schedule.wakeTime)) return AmbientMode.NIGHT
        return if (!now.isBefore(rise) && now.isBefore(set)) AmbientMode.DAY else AmbientMode.EVENING
    }

    /** True if [t] lies in [start, end), where the window may wrap past midnight. */
    fun inWindow(t: LocalTime, start: LocalTime, end: LocalTime): Boolean =
        if (start <= end) !t.isBefore(start) && t.isBefore(end)
        else !t.isBefore(start) || t.isBefore(end)

    /** True while the room is dark enough for night mode, with hysteresis. */
    fun isDark(lux: Float, wasNight: Boolean): Boolean =
        if (wasNight) lux < NIGHT_EXIT_LUX else lux < NIGHT_ENTER_LUX

    /** Day between sunrise and sunset, evening otherwise. */
    fun modeFromSun(now: LocalTime, sunrise: LocalTime?, sunset: LocalTime?): AmbientMode {
        val rise = sunrise ?: LocalTime.of(7, 0)
        val set = sunset ?: LocalTime.of(19, 0)
        return if (!now.isBefore(rise) && now.isBefore(set)) AmbientMode.DAY else AmbientMode.EVENING
    }

    /**
     * Picks the mode. Day and evening always follow the sun, so a cloud or a shadow can never
     * turn the screen to its evening look in the afternoon. The room light only decides night
     * (lights off), and brightness keeps following the room smoothly in every mode.
     * With [eveningLook] off, the day look stays on until night.
     */
    fun decide(
        trigger: NightTrigger,
        lux: Float?,
        previous: AmbientMode,
        now: LocalTime,
        sunrise: LocalTime?,
        sunset: LocalTime?,
        schedule: Schedule,
        eveningLook: Boolean = true,
    ): AmbientMode {
        val sun = modeFromSun(now, sunrise, sunset).let { if (!eveningLook) AmbientMode.DAY else it }
        val night = when (trigger) {
            NightTrigger.NEVER -> false
            NightTrigger.SCHEDULE -> inWindow(now, schedule.bedtime, schedule.wakeTime)
            NightTrigger.AUTO -> if (lux == null) inWindow(now, schedule.bedtime, schedule.wakeTime)
                else isDark(lux, previous == AmbientMode.NIGHT)
        }
        return if (night) AmbientMode.NIGHT else sun
    }

    /**
     * Target screen brightness 0..1 for the room light. Follows a log curve, because eyes
     * perceive light logarithmically. Without a sensor, uses the mode.
     */
    fun brightness(lux: Float?, mode: AmbientMode, min: Float, max: Float, night: Float): Float {
        if (mode == AmbientMode.NIGHT) return night.coerceIn(0.005f, 1f)
        val lo = min.coerceIn(0.01f, 1f)
        val hi = max.coerceIn(lo, 1f)
        if (lux == null) return if (mode == AmbientMode.DAY) hi else lo + (hi - lo) * 0.3f
        val t = (log10(lux.coerceAtLeast(0f) + 1f) / log10(1001f)).coerceIn(0f, 1f)
        return lo + (hi - lo) * t
    }

    /** One step of exponential smoothing toward [target]; [rate] 0..1 per step. */
    fun smooth(current: Float, target: Float, rate: Float = 0.15f): Float {
        val next = current + (target - current) * rate
        return if (kotlin.math.abs(next - target) < 0.004f) target else next
    }
}

/** Slowly wanders the whole layout by a few pixels so nothing burns into an OLED screen. */
object BurnIn {
    fun shift(minuteIndex: Long, radiusPx: Int): Pair<Int, Int> {
        if (radiusPx <= 0) return 0 to 0
        val angle = (minuteIndex % 360) * 137.508 * PI / 180.0 // golden angle walk
        val r = radiusPx * (((minuteIndex % 7) + 1) / 7.0)
        return (r * cos(angle)).roundToInt() to (r * sin(angle)).roundToInt()
    }
}

/**
 * Smooths mode changes so a passing shadow can't flip the display.
 * Brighter modes apply at once. A darker mode applies only after it has been asked for
 * continuously for [darkerDelayMs] and nobody has touched the screen for [touchQuietMs]
 * (a hand stroking the pet shades the light sensor at the top of the phone).
 */
class ModeGate(private val darkerDelayMs: Long = 30_000, private val touchQuietMs: Long = 30_000) {
    private var shown: AmbientMode? = null
    private var pending: AmbientMode? = null
    private var pendingSince = 0L

    fun update(target: AmbientMode, nowMs: Long, lastTouchMs: Long): AmbientMode {
        val current = shown
        if (current == null || target.ordinal <= current.ordinal) {
            shown = target; pending = null
            return target
        }
        if (pending != target) { pending = target; pendingSince = nowMs }
        if (nowMs - pendingSince >= darkerDelayMs && nowMs - lastTouchMs >= touchQuietMs) {
            shown = target; pending = null
        }
        return shown!!
    }
}
