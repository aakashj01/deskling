package com.deskling.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

val DeskJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    coerceInputValues = true
}

object Progress {
    fun day(now: LocalDateTime): Float = now.toLocalTime().toSecondOfDay() / 86_400f

    fun week(now: LocalDateTime): Float {
        val monday = now.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay()
        return ChronoUnit.SECONDS.between(monday, now) / (7 * 86_400f)
    }

    fun year(now: LocalDateTime): Float {
        val start = LocalDate.of(now.year, 1, 1).atStartOfDay()
        val end = start.plusYears(1)
        return ChronoUnit.SECONDS.between(start, now).toFloat() / ChronoUnit.SECONDS.between(start, end)
    }
}

// ---------------------------------------------------------------- Alarms

@Serializable
data class Alarm(
    val id: Int,
    val hour: Int,
    val minute: Int,
    /** ISO days 1 = Monday .. 7 = Sunday. Empty = rings once. */
    val days: Set<Int> = emptySet(),
    val enabled: Boolean = true,
    val label: String = "",
    /** Screen glows warmer and brighter for 15 minutes before the alarm. */
    val sunrise: Boolean = true,
    val snoozeMinutes: Int = 9,
    /** Gradually raise the volume over the first minute. */
    val gentle: Boolean = true,
) {
    val time: LocalTime get() = LocalTime.of(hour, minute)
    val repeats: Boolean get() = days.isNotEmpty()
}

object AlarmMath {
    const val SUNRISE_MINUTES = 15L

    /** The next moment after [now] that [alarm] should ring, or null if disabled. */
    fun nextTrigger(alarm: Alarm, now: ZonedDateTime): ZonedDateTime? {
        if (!alarm.enabled) return null
        for (offset in 0..7) {
            val date = now.toLocalDate().plusDays(offset.toLong())
            if (alarm.repeats && date.dayOfWeek.value !in alarm.days) continue
            val candidate = ZonedDateTime.of(date, alarm.time, now.zone)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    fun next(alarms: List<Alarm>, now: ZonedDateTime): Pair<Alarm, ZonedDateTime>? =
        alarms.mapNotNull { a -> nextTrigger(a, now)?.let { a to it } }.minByOrNull { it.second }

    fun describeDays(days: Set<Int>): String = when {
        days.isEmpty() -> "Once"
        days.size == 7 -> "Every day"
        days == setOf(1, 2, 3, 4, 5) -> "Weekdays"
        days == setOf(6, 7) -> "Weekends"
        else -> days.sorted().joinToString(" ") { DayOfWeek.of(it).name.take(3).lowercase().replaceFirstChar(Char::uppercase) }
    }
}

// ---------------------------------------------------------------- Countdowns

@Serializable
data class Countdown(
    val id: Long,
    val title: String,
    /** ISO date, e.g. 2027-03-14 */
    val date: String,
    /** Birthdays & anniversaries roll over to next year. */
    val yearly: Boolean = false,
)

object CountdownMath {
    fun targetDate(c: Countdown, today: LocalDate): LocalDate {
        val d = LocalDate.parse(c.date)
        if (!c.yearly) return d
        var next = safeWithYear(d, today.year)
        if (next.isBefore(today)) next = safeWithYear(d, today.year + 1)
        return next
    }

    private fun safeWithYear(d: LocalDate, year: Int): LocalDate =
        if (d.monthValue == 2 && d.dayOfMonth == 29 && !java.time.Year.isLeap(year.toLong())) LocalDate.of(year, 2, 28)
        else d.withYear(year)

    fun daysUntil(c: Countdown, today: LocalDate): Long = ChronoUnit.DAYS.between(today, targetDate(c, today))

    fun label(days: Long): String = when {
        days == 0L -> "Today!"
        days == 1L -> "Tomorrow"
        days > 1 -> "$days days"
        days == -1L -> "Yesterday"
        else -> "${-days} days ago"
    }
}

// ---------------------------------------------------------------- Focus

@Serializable
data class FocusEntry(val endedAt: Long, val minutes: Int)

enum class FocusPhase(val label: String) { FOCUS("Focus"), SHORT_BREAK("Short break"), LONG_BREAK("Long break") }

object FocusMath {
    fun nextPhase(current: FocusPhase, completedFocusSessions: Int, longEvery: Int = 4): FocusPhase = when (current) {
        FocusPhase.FOCUS -> if (completedFocusSessions > 0 && completedFocusSessions % longEvery == 0) FocusPhase.LONG_BREAK else FocusPhase.SHORT_BREAK
        else -> FocusPhase.FOCUS
    }

    /** Minutes focused on each day of the week containing [today], Monday first. */
    fun weekMinutes(log: List<FocusEntry>, today: LocalDate, zone: java.time.ZoneId): IntArray {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val out = IntArray(7)
        for (e in log) {
            val d = java.time.Instant.ofEpochMilli(e.endedAt).atZone(zone).toLocalDate()
            val idx = ChronoUnit.DAYS.between(monday, d)
            if (idx in 0..6) out[idx.toInt()] += e.minutes
        }
        return out
    }

    fun sessionsOn(log: List<FocusEntry>, day: LocalDate, zone: java.time.ZoneId): Int =
        log.count { java.time.Instant.ofEpochMilli(it.endedAt).atZone(zone).toLocalDate() == day }
}
