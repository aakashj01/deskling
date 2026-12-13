package com.deskling.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset

class AstroAmbientTest {
    private fun near(expected: String, actual: Instant?, minutes: Long = 3) {
        val e = Instant.parse(expected)
        val diff = Duration.between(e, actual!!).abs().toMinutes()
        assertTrue("expected ~$e got $actual (off by $diff min)", diff <= minutes)
    }

    @Test fun londonSummerSolstice() {
        val t = SunCalc.sunTimes(LocalDate.of(2026, 6, 21), 51.5074, -0.1278)
        near("2026-06-21T03:43:00Z", t.sunrise)
        near("2026-06-21T20:21:00Z", t.sunset)
    }

    @Test fun sydneyWinter() {
        // Sydney 2026-06-21: sunrise ~07:00 AEST (21:00Z prev day), sunset ~16:54 AEST (06:54Z)
        val t = SunCalc.sunTimes(LocalDate.of(2026, 6, 21), -33.8688, 151.2093)
        near("2026-06-20T21:00:00Z", t.sunrise, 4)
        near("2026-06-21T06:54:00Z", t.sunset, 4)
    }

    @Test fun polarNightInTromsoDecember() {
        val t = SunCalc.sunTimes(LocalDate.of(2026, 12, 21), 69.6492, 18.9553)
        assertNull(t.sunrise)
        assertEquals(true, t.polarNight)
    }

    @Test fun moonPhaseKnownDates() {
        val full = MoonCalc.phase(Instant.parse("2025-01-13T22:27:00Z"))
        assertEquals(0.5, full.phase, 0.035)
        assertEquals(MoonPhaseName.FULL, full.name)
        val new = MoonCalc.phase(Instant.parse("2025-01-29T12:36:00Z"))
        assertTrue(new.phase < 0.035 || new.phase > 0.965)
        assertEquals(MoonPhaseName.NEW, new.name)
        assertTrue(new.illumination < 0.02)
    }

    @Test fun lightModeHasHysteresis() {
        var m = AmbientMode.DAY
        m = AmbientLogic.modeFromLight(40f, m); assertEquals(AmbientMode.EVENING, m)
        m = AmbientLogic.modeFromLight(70f, m); assertEquals(AmbientMode.EVENING, m) // not above exit
        m = AmbientLogic.modeFromLight(2f, m); assertEquals(AmbientMode.NIGHT, m)
        m = AmbientLogic.modeFromLight(6f, m); assertEquals(AmbientMode.NIGHT, m) // stays until 10 lux
        m = AmbientLogic.modeFromLight(20f, m); assertEquals(AmbientMode.EVENING, m)
        m = AmbientLogic.modeFromLight(500f, m); assertEquals(AmbientMode.DAY, m)
    }

    @Test fun clockModeAndWrappingBedtime() {
        val s = Schedule(LocalTime.of(22, 30), LocalTime.of(6, 30))
        val rise = LocalTime.of(7, 10); val set = LocalTime.of(17, 0)
        assertEquals(AmbientMode.NIGHT, AmbientLogic.modeFromClock(LocalTime.of(23, 0), rise, set, s))
        assertEquals(AmbientMode.NIGHT, AmbientLogic.modeFromClock(LocalTime.of(3, 0), rise, set, s))
        assertEquals(AmbientMode.EVENING, AmbientLogic.modeFromClock(LocalTime.of(6, 45), rise, set, s))
        assertEquals(AmbientMode.DAY, AmbientLogic.modeFromClock(LocalTime.of(12, 0), rise, set, s))
        assertEquals(AmbientMode.EVENING, AmbientLogic.modeFromClock(LocalTime.of(19, 0), rise, set, s))
    }

    @Test fun autoUsesLightWhenAvailableAndNeverSkipsNight() {
        val s = Schedule()
        val rise = LocalTime.of(7, 4); val set = LocalTime.of(17, 25)
        // Bright room after sunset: evening look, never night.
        assertEquals(AmbientMode.EVENING, AmbientLogic.decide(NightTrigger.AUTO, 300f, AmbientMode.DAY, LocalTime.of(23, 30), rise, set, s))
        // No sensor: bedtime decides night.
        assertEquals(AmbientMode.NIGHT, AmbientLogic.decide(NightTrigger.AUTO, null, AmbientMode.DAY, LocalTime.of(23, 30), rise, set, s))
        assertEquals(AmbientMode.EVENING, AmbientLogic.decide(NightTrigger.NEVER, 0f, AmbientMode.DAY, LocalTime.of(23, 30), rise, set, s))
        // Evening look switched off: day look until night.
        assertEquals(AmbientMode.DAY, AmbientLogic.decide(NightTrigger.AUTO, 300f, AmbientMode.DAY, LocalTime.of(21, 0), rise, set, s, eveningLook = false))
        assertEquals(AmbientMode.NIGHT, AmbientLogic.decide(NightTrigger.AUTO, 1f, AmbientMode.DAY, LocalTime.of(21, 0), rise, set, s, eveningLook = false))
    }

    /** The bug seen on a desk at 4:21 pm: a dim afternoon room must keep the day look. */
    @Test fun dimAfternoonRoomStaysDay() {
        val s = Schedule()
        val rise = LocalTime.of(7, 4); val set = LocalTime.of(17, 25)
        var m = AmbientMode.DAY
        for (lux in listOf(120f, 45f, 20f, 8f, 60f, 30f)) {
            m = AmbientLogic.decide(NightTrigger.AUTO, lux, m, LocalTime.of(16, 21), rise, set, s)
            assertEquals(AmbientMode.DAY, m)
        }
        // Lights off: night, and it stays until the room is clearly lit again.
        m = AmbientLogic.decide(NightTrigger.AUTO, 1f, m, LocalTime.of(16, 21), rise, set, s); assertEquals(AmbientMode.NIGHT, m)
        m = AmbientLogic.decide(NightTrigger.AUTO, 6f, m, LocalTime.of(16, 21), rise, set, s); assertEquals(AmbientMode.NIGHT, m)
        m = AmbientLogic.decide(NightTrigger.AUTO, 40f, m, LocalTime.of(16, 21), rise, set, s); assertEquals(AmbientMode.DAY, m)
    }

    @Test fun brightnessFollowsLightWithinBounds() {
        val dark = AmbientLogic.brightness(0f, AmbientMode.EVENING, 0.05f, 0.9f, 0.01f)
        val office = AmbientLogic.brightness(300f, AmbientMode.DAY, 0.05f, 0.9f, 0.01f)
        val sun = AmbientLogic.brightness(20000f, AmbientMode.DAY, 0.05f, 0.9f, 0.01f)
        assertEquals(0.05f, dark, 0.001f)
        assertTrue(office in 0.5f..0.85f)
        assertEquals(0.9f, sun, 0.001f)
        assertEquals(0.01f, AmbientLogic.brightness(500f, AmbientMode.NIGHT, 0.05f, 0.9f, 0.01f), 0.0001f)
    }

    @Test fun burnInShiftStaysWithinRadius() {
        for (i in 0L..2000L) {
            val (x, y) = BurnIn.shift(i, 12)
            assertTrue(x * x + y * y <= 13 * 13)
        }
    }

    @Test fun progressBars() {
        assertEquals(0.5f, Progress.day(LocalDateTime.of(2026, 12, 12, 12, 0)), 0.0001f)
        // Monday 00:00 -> 0, Thursday 12:00 -> 3.5/7
        assertEquals(0.5f, Progress.week(LocalDateTime.of(2026, 12, 10, 12, 0)), 0.0001f)
        assertTrue(Progress.year(LocalDateTime.of(2026, 12, 31, 23, 0)) > 0.99f)
    }
}
