package com.deskling.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class CalendarTest {
    private val zone = ZoneId.of("Europe/London")
    private val from = Instant.parse("2026-12-01T00:00:00Z")
    private val to = Instant.parse("2027-01-01T00:00:00Z")

    private fun cal(vararg events: String) =
        "BEGIN:VCALENDAR\r\nVERSION:2.0\r\n" + events.joinToString("") { "BEGIN:VEVENT\r\n$it\r\nEND:VEVENT\r\n" } + "END:VCALENDAR\r\n"

    @Test fun foldedAndEscapedSummary() {
        val ics = cal("UID:1\r\nDTSTART:20261212T090000Z\r\nDTEND:20261212T093000Z\r\nSUMMARY:Team sync\\, weekly\r\n  part two")
        val ev = IcsParser.parse(ics, from, to, zone).single()
        assertEquals("Team sync, weekly part two", ev.title)
        assertEquals(Instant.parse("2026-12-12T09:00:00Z").toEpochMilli(), ev.startMs)
        assertEquals(30 * 60_000L, ev.endMs - ev.startMs)
    }

    @Test fun tzidAndAllDay() {
        val ics = cal(
            "UID:a\r\nDTSTART;TZID=America/New_York:20261212T090000\r\nDURATION:PT1H\r\nSUMMARY:NY call",
            "UID:b\r\nDTSTART;VALUE=DATE:20261225\r\nDTEND;VALUE=DATE:20261226\r\nSUMMARY:Christmas",
        )
        val evs = IcsParser.parse(ics, from, to, zone)
        assertEquals(Instant.parse("2026-12-12T14:00:00Z").toEpochMilli(), evs.first { it.title == "NY call" }.startMs)
        val xmas = evs.first { it.title == "Christmas" }
        assertTrue(xmas.allDay)
        assertEquals(LocalDate.of(2026, 12, 25).atStartOfDay(zone).toInstant().toEpochMilli(), xmas.startMs)
    }

    @Test fun weeklyByDayWithCountAndExdate() {
        val ics = cal(
            "UID:w\r\nDTSTART;TZID=Europe/London:20261130T100000\r\nDTEND;TZID=Europe/London:20261130T101500\r\n" +
                "RRULE:FREQ=WEEKLY;BYDAY=MO,WE;COUNT=6\r\nEXDATE;TZID=Europe/London:20261202T100000\r\nSUMMARY:Standup",
        )
        val evs = IcsParser.parse(ics, from, to, zone)
        // Mon 30 Nov (before window), Wed 2 Dec (excluded), Mon 7, Wed 9, Mon 14, Wed 16 -> COUNT 6 stops before Mon 21
        assertEquals(listOf(7, 9, 14, 16), evs.map { it.start.atZone(zone).dayOfMonth })
    }

    @Test fun dailyUntilAndOverride() {
        val ics = cal(
            "UID:d\r\nDTSTART:20261210T080000Z\r\nDTEND:20261210T083000Z\r\nRRULE:FREQ=DAILY;UNTIL=20261213T080000Z\r\nSUMMARY:Gym",
            "UID:d\r\nRECURRENCE-ID:20261211T080000Z\r\nDTSTART:20261211T180000Z\r\nDTEND:20261211T183000Z\r\nSUMMARY:Gym (evening)",
        )
        val evs = IcsParser.parse(ics, from, to, zone)
        assertEquals(4, evs.size)
        assertEquals("Gym (evening)", evs[1].title)
        assertEquals(18, evs[1].start.atZone(ZoneId.of("UTC")).hour)
    }

    @Test fun monthlyNthWeekdayAndCancelled() {
        val ics = cal(
            "UID:m\r\nDTSTART:20261001T170000Z\r\nDURATION:PT2H\r\nRRULE:FREQ=MONTHLY;BYDAY=-1FR\r\nSUMMARY:Last Friday drinks",
            "UID:c\r\nDTSTART:20261215T170000Z\r\nDURATION:PT1H\r\nSTATUS:CANCELLED\r\nSUMMARY:Cancelled thing",
        )
        val evs = IcsParser.parse(ics, from, to, zone)
        assertEquals(1, evs.size)
        assertEquals(LocalDate.of(2026, 12, 25), evs[0].start.atZone(zone).toLocalDate())
    }

    @Test fun yearlyBirthdaySkipsNestedAlarm() {
        val ics = cal("UID:y\r\nDTSTART;VALUE=DATE:19901212\r\nRRULE:FREQ=YEARLY\r\nSUMMARY:Sam's birthday\r\nBEGIN:VALARM\r\nTRIGGER:-PT15M\r\nSUMMARY:Alarm text\r\nEND:VALARM")
        val ev = IcsParser.parse(ics, from, to, zone).single()
        assertEquals("Sam's birthday", ev.title)
        assertEquals(LocalDate.of(2026, 12, 12), ev.start.atZone(zone).toLocalDate())
    }

    @Test fun agendaStatusAndBusyBlocks() {
        val day = LocalDate.of(2026, 12, 14)
        fun ev(t: String, sh: Int, sm: Int, eh: Int, em: Int) = CalEvent(t,
            day.atTime(sh, sm).atZone(zone).toInstant().toEpochMilli(), day.atTime(eh, em).atZone(zone).toInstant().toEpochMilli())
        val events = listOf(ev("A", 9, 0, 10, 0), ev("B", 9, 30, 10, 30), ev("C", 14, 0, 15, 0))
        val now = day.atTime(9, 48).atZone(zone).toInstant()
        val st = Agenda.status(events, now)
        assertEquals("A", st.current!!.title)
        assertEquals(12L, st.minutesLeft)
        assertEquals("C", st.next!!.title)
        val blocks = Agenda.busyBlocks(events, day, zone, 7, 21)
        assertEquals(2, blocks.size)
        assertEquals(2f / 14f, blocks[0].first, 0.001f)
        assertEquals(3.5f / 14f, blocks[0].second, 0.001f)
        val later = Agenda.status(events, day.atTime(16, 0).atZone(zone).toInstant())
        assertNull(later.current); assertNull(later.next)
    }
}
