package com.deskling.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class AlarmFocusTest {
    private val zone = ZoneId.of("Europe/London")
    private fun at(s: String) = ZonedDateTime.of(java.time.LocalDateTime.parse(s), zone)

    @Test fun oneShotRingsTodayOrTomorrow() {
        val a = Alarm(1, 7, 0)
        assertEquals(at("2026-12-12T07:00"), AlarmMath.nextTrigger(a, at("2026-12-12T06:00")))
        assertEquals(at("2026-12-13T07:00"), AlarmMath.nextTrigger(a, at("2026-12-12T07:00")))
    }

    @Test fun weekdaysSkipWeekend() {
        val a = Alarm(1, 7, 0, days = setOf(1, 2, 3, 4, 5))
        // 2026-12-12 is a Saturday
        assertEquals(at("2026-12-14T07:00"), AlarmMath.nextTrigger(a, at("2026-12-12T06:00")))
    }

    @Test fun disabledHasNoTrigger() {
        assertNull(AlarmMath.nextTrigger(Alarm(1, 7, 0, enabled = false), at("2026-12-12T06:00")))
    }

    @Test fun dstGapMovesForward() {
        // UK clocks jump 01:00 -> 02:00 on 2027-03-28
        val a = Alarm(1, 1, 30)
        val t = AlarmMath.nextTrigger(a, at("2027-03-28T00:10"))!!
        assertEquals(2, t.hour)
    }

    @Test fun earliestAlarmWins() {
        val alarms = listOf(Alarm(1, 9, 0), Alarm(2, 6, 30), Alarm(3, 5, 0, enabled = false))
        assertEquals(2, AlarmMath.next(alarms, at("2026-12-12T05:00"))!!.first.id)
    }

    @Test fun daysDescription() {
        assertEquals("Weekdays", AlarmMath.describeDays(setOf(1, 2, 3, 4, 5)))
        assertEquals("Mon Wed", AlarmMath.describeDays(setOf(3, 1)))
    }

    @Test fun countdownsRollYearly() {
        val today = LocalDate.of(2026, 12, 12)
        assertEquals(3, CountdownMath.daysUntil(Countdown(1, "Trip", "2026-12-15"), today))
        assertEquals(-2, CountdownMath.daysUntil(Countdown(1, "Past", "2026-12-10"), today))
        assertEquals(363, CountdownMath.daysUntil(Countdown(2, "Bday", "1990-12-10", yearly = true), today))
        assertEquals(LocalDate.of(2027, 2, 28), CountdownMath.targetDate(Countdown(3, "Leap", "2000-02-29", true), today))
        assertEquals("Tomorrow", CountdownMath.label(1))
    }

    @Test fun pomodoroCycle() {
        assertEquals(FocusPhase.SHORT_BREAK, FocusMath.nextPhase(FocusPhase.FOCUS, 1))
        assertEquals(FocusPhase.LONG_BREAK, FocusMath.nextPhase(FocusPhase.FOCUS, 4))
        assertEquals(FocusPhase.FOCUS, FocusMath.nextPhase(FocusPhase.LONG_BREAK, 4))
    }

    @Test fun weekMinutesBucketsByDay() {
        val z = ZoneId.of("UTC")
        val log = listOf(
            FocusEntry(Instant.parse("2026-12-07T10:00:00Z").toEpochMilli(), 25), // Mon
            FocusEntry(Instant.parse("2026-12-07T11:00:00Z").toEpochMilli(), 25), // Mon
            FocusEntry(Instant.parse("2026-12-12T09:00:00Z").toEpochMilli(), 50), // Sat
            FocusEntry(Instant.parse("2026-12-05T09:00:00Z").toEpochMilli(), 99), // last week
        )
        assertArrayEquals(intArrayOf(50, 0, 0, 0, 0, 50, 0), FocusMath.weekMinutes(log, LocalDate.of(2026, 12, 12), z))
        assertEquals(1, FocusMath.sessionsOn(log, LocalDate.of(2026, 12, 12), z))
    }
}
