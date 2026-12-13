package com.deskling.core

import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

@Serializable
data class CalEvent(
    val title: String,
    val startMs: Long,
    val endMs: Long,
    val allDay: Boolean = false,
    val location: String? = null,
    val source: String = "",
    /** ARGB colour, or null to use the theme accent. */
    val color: Int? = null,
) {
    val start: Instant get() = Instant.ofEpochMilli(startMs)
    val end: Instant get() = Instant.ofEpochMilli(endMs)
}

/**
 * A small, forgiving iCalendar (.ics) reader: handles line folding, escaped text, all-day
 * events, TZID / UTC / floating times, DURATION, EXDATE, RECURRENCE-ID overrides, cancelled
 * events, and RRULE with DAILY/WEEKLY/MONTHLY/YEARLY, INTERVAL, COUNT, UNTIL, BYDAY, BYMONTHDAY.
 */
object IcsParser {
    private data class Prop(val name: String, val params: Map<String, String>, val value: String)

    private data class RawEvent(
        val uid: String?,
        val summary: String,
        val location: String?,
        val start: ZonedDateTime,
        val allDay: Boolean,
        val duration: Duration,
        val rrule: Map<String, String>?,
        val exdates: Set<Instant>,
        val recurrenceId: Instant?,
        val cancelled: Boolean,
    )

    fun unfold(text: String): List<String> {
        val out = ArrayList<String>()
        for (raw in text.replace("\r\n", "\n").replace('\r', '\n').split('\n')) {
            if ((raw.startsWith(" ") || raw.startsWith("\t")) && out.isNotEmpty()) {
                out[out.size - 1] = out.last() + raw.substring(1)
            } else if (raw.isNotEmpty()) out.add(raw)
        }
        return out
    }

    private fun parseProp(line: String): Prop? {
        // name;param=value;param="v":value  -- the first ':' outside quotes splits.
        var inQuotes = false
        var colon = -1
        for (i in line.indices) {
            val ch = line[i]
            if (ch == '"') inQuotes = !inQuotes
            if (ch == ':' && !inQuotes) { colon = i; break }
        }
        if (colon < 0) return null
        val head = line.substring(0, colon)
        val value = line.substring(colon + 1)
        val parts = head.split(';')
        val params = HashMap<String, String>()
        for (p in parts.drop(1)) {
            val eq = p.indexOf('=')
            if (eq > 0) params[p.substring(0, eq).uppercase()] = p.substring(eq + 1).trim('"')
        }
        return Prop(parts[0].uppercase(), params, value)
    }

    fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n', 'N' -> sb.append('\n')
                    else -> sb.append(n)
                }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    private val DATE = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val DATETIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

    /** Returns the time and whether it was a date-only (all-day) value. */
    private fun parseTime(value: String, params: Map<String, String>, zone: ZoneId): Pair<ZonedDateTime, Boolean>? = try {
        val v = value.trim()
        if (params["VALUE"] == "DATE" || (v.length == 8 && v.all(Char::isDigit))) {
            LocalDate.parse(v.take(8), DATE).atStartOfDay(zone) to true
        } else if (v.endsWith("Z")) {
            LocalDateTime.parse(v.dropLast(1).take(15), DATETIME).atZone(ZoneOffset.UTC).withZoneSameInstant(zone) to false
        } else {
            val tz = params["TZID"]?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
            LocalDateTime.parse(v.take(15), DATETIME).atZone(tz).withZoneSameInstant(zone) to false
        }
    } catch (e: Exception) { null }

    fun parseDuration(v: String): Duration? = try {
        // java.time.Duration can't parse weeks or days-with-time like P1DT2H directly in all cases.
        var s = v.trim()
        var negative = false
        if (s.startsWith("-")) { negative = true; s = s.substring(1) } else if (s.startsWith("+")) s = s.substring(1)
        val weeks = Regex("^P(\\d+)W$").find(s)
        val d = if (weeks != null) Duration.ofDays(7L * weeks.groupValues[1].toLong()) else Duration.parse(s)
        if (negative) d.negated() else d
    } catch (e: Exception) { null }

    private fun parseRaw(lines: List<String>, zone: ZoneId): List<RawEvent> {
        val out = ArrayList<RawEvent>()
        var inEvent = false
        var depth = 0
        var props = ArrayList<Prop>()
        for (line in lines) {
            val up = line.uppercase()
            if (up == "BEGIN:VEVENT") { inEvent = true; depth = 0; props = ArrayList(); continue }
            if (!inEvent) continue
            if (up.startsWith("BEGIN:")) { depth++; continue } // e.g. VALARM
            if (up.startsWith("END:") && depth > 0) { depth--; continue }
            if (up == "END:VEVENT") {
                inEvent = false
                buildEvent(props, zone)?.let(out::add)
                continue
            }
            if (depth == 0) parseProp(line)?.let(props::add)
        }
        return out
    }

    private fun buildEvent(props: List<Prop>, zone: ZoneId): RawEvent? {
        val dtStart = props.firstOrNull { it.name == "DTSTART" } ?: return null
        val (start, allDay) = parseTime(dtStart.value, dtStart.params, zone) ?: return null
        val dtEnd = props.firstOrNull { it.name == "DTEND" }?.let { parseTime(it.value, it.params, zone)?.first }
        val duration = when {
            dtEnd != null -> Duration.between(start, dtEnd)
            else -> props.firstOrNull { it.name == "DURATION" }?.let { parseDuration(it.value) }
                ?: if (allDay) Duration.ofDays(1) else Duration.ZERO
        }
        val rrule = props.firstOrNull { it.name == "RRULE" }?.value?.split(';')?.mapNotNull {
            val eq = it.indexOf('='); if (eq > 0) it.substring(0, eq).uppercase() to it.substring(eq + 1) else null
        }?.toMap()
        val ex = props.filter { it.name == "EXDATE" }.flatMap { p ->
            p.value.split(',').mapNotNull { parseTime(it, p.params, zone)?.first?.toInstant() }
        }.toSet()
        val recId = props.firstOrNull { it.name == "RECURRENCE-ID" }?.let { parseTime(it.value, it.params, zone)?.first?.toInstant() }
        return RawEvent(
            uid = props.firstOrNull { it.name == "UID" }?.value,
            summary = unescape(props.firstOrNull { it.name == "SUMMARY" }?.value ?: "(No title)"),
            location = props.firstOrNull { it.name == "LOCATION" }?.value?.let(::unescape)?.ifBlank { null },
            start = start,
            allDay = allDay,
            duration = if (duration.isNegative) Duration.ZERO else duration,
            rrule = rrule,
            exdates = ex,
            recurrenceId = recId,
            cancelled = props.firstOrNull { it.name == "STATUS" }?.value?.uppercase() == "CANCELLED",
        )
    }

    /** All event occurrences overlapping [from, to). */
    fun parse(text: String, from: Instant, to: Instant, zone: ZoneId, source: String = ""): List<CalEvent> {
        val raws = parseRaw(unfold(text), zone)
        val overrides = raws.filter { it.recurrenceId != null }
        val overriddenKeys = overrides.map { it.uid to it.recurrenceId }.toSet()
        val out = ArrayList<CalEvent>()
        for (ev in raws) {
            if (ev.recurrenceId != null) {
                if (!ev.cancelled) addIfOverlaps(out, ev, ev.start, from, to, source)
                continue
            }
            if (ev.cancelled) continue
            val starts = if (ev.rrule == null) sequenceOf(ev.start) else expand(ev.start, ev.rrule, to)
            for (s in starts) {
                val inst = s.toInstant()
                if (inst in ev.exdates) continue
                if ((ev.uid to inst) in overriddenKeys) continue
                addIfOverlaps(out, ev, s, from, to, source)
            }
        }
        return out.sortedBy { it.startMs }
    }

    private fun addIfOverlaps(out: MutableList<CalEvent>, ev: RawEvent, s: ZonedDateTime, from: Instant, to: Instant, source: String) {
        val e = if (ev.allDay) s.plusDays(maxOf(1, ev.duration.toDays())) else s.plus(ev.duration)
        val si = s.toInstant(); val ei = e.toInstant()
        val overlaps = si.isBefore(to) && (ei.isAfter(from) || (si == ei && !si.isBefore(from)))
        if (overlaps) out.add(CalEvent(ev.summary, si.toEpochMilli(), ei.toEpochMilli(), ev.allDay, ev.location, source))
    }

    private val DAY_CODES = mapOf(
        "MO" to DayOfWeek.MONDAY, "TU" to DayOfWeek.TUESDAY, "WE" to DayOfWeek.WEDNESDAY, "TH" to DayOfWeek.THURSDAY,
        "FR" to DayOfWeek.FRIDAY, "SA" to DayOfWeek.SATURDAY, "SU" to DayOfWeek.SUNDAY,
    )

    private data class ByDay(val ordinal: Int?, val day: DayOfWeek)

    private fun parseByDay(s: String?): List<ByDay> = s?.split(',')?.mapNotNull { tok ->
        val t = tok.trim().uppercase()
        val code = t.takeLast(2)
        val day = DAY_CODES[code] ?: return@mapNotNull null
        val ord = t.dropLast(2).takeIf { it.isNotEmpty() }?.toIntOrNull()
        ByDay(ord, day)
    } ?: emptyList()

    /** Occurrence starts in chronological order, stopping at COUNT, UNTIL or [hardEnd]. */
    fun expand(dtStart: ZonedDateTime, rule: Map<String, String>, hardEnd: Instant): Sequence<ZonedDateTime> = sequence {
        val freq = rule["FREQ"]?.uppercase() ?: return@sequence
        val interval = (rule["INTERVAL"]?.toIntOrNull() ?: 1).coerceAtLeast(1)
        val count = rule["COUNT"]?.toIntOrNull()
        val until = rule["UNTIL"]?.let { u ->
            val v = u.trim()
            when {
                v.length == 8 -> LocalDate.parse(v, DATE).atTime(23, 59, 59).atZone(dtStart.zone).toInstant()
                v.endsWith("Z") -> LocalDateTime.parse(v.dropLast(1).take(15), DATETIME).toInstant(ZoneOffset.UTC)
                else -> LocalDateTime.parse(v.take(15), DATETIME).atZone(dtStart.zone).toInstant()
            }
        }
        val byDay = parseByDay(rule["BYDAY"])
        val byMonthDay = rule["BYMONTHDAY"]?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
        val time = dtStart.toLocalTime()
        val zone = dtStart.zone
        var emitted = 0
        var period = 0L

        fun done(t: ZonedDateTime): Boolean {
            val i = t.toInstant()
            return (until != null && i.isAfter(until)) || i.isAfter(hardEnd) || (count != null && emitted >= count)
        }

        while (period < 20_000) {
            val candidates: List<LocalDate> = when (freq) {
                "DAILY" -> listOf(dtStart.toLocalDate().plusDays(period * interval))
                "WEEKLY" -> {
                    val weekStart = dtStart.toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(period * interval)
                    val days = if (byDay.isEmpty()) listOf(dtStart.dayOfWeek) else byDay.map { it.day }
                    days.distinct().sortedBy { it.value }.map { weekStart.plusDays((it.value - 1).toLong()) }
                }
                "MONTHLY" -> {
                    val month = dtStart.toLocalDate().withDayOfMonth(1).plusMonths(period * interval)
                    when {
                        byDay.isNotEmpty() -> byDay.flatMap { bd -> nthWeekdays(month, bd) }.sorted()
                        byMonthDay.isNotEmpty() -> byMonthDay.mapNotNull { md ->
                            val len = month.lengthOfMonth()
                            val day = if (md > 0) md else len + md + 1
                            if (day in 1..len) month.withDayOfMonth(day) else null
                        }.sorted()
                        else -> {
                            val d = dtStart.dayOfMonth
                            if (d <= month.lengthOfMonth()) listOf(month.withDayOfMonth(d)) else emptyList()
                        }
                    }
                }
                "YEARLY" -> {
                    val y = dtStart.year + period * interval
                    val d = dtStart.toLocalDate()
                    if (d.monthValue == 2 && d.dayOfMonth == 29 && !java.time.Year.isLeap(y)) emptyList()
                    else listOf(d.withYear(y.toInt()))
                }
                else -> return@sequence
            }
            for (date in candidates) {
                val occ = ZonedDateTime.of(date, time, zone)
                if (occ.isBefore(dtStart)) continue
                if (done(occ)) return@sequence
                emitted++
                yield(occ)
            }
            period++
        }
    }

    private fun nthWeekdays(monthStart: LocalDate, bd: ByDay): List<LocalDate> {
        val all = generateSequence(monthStart.with(TemporalAdjusters.firstInMonth(bd.day))) { it.plusWeeks(1) }
            .takeWhile { it.month == monthStart.month }.toList()
        return when {
            bd.ordinal == null -> all
            bd.ordinal > 0 -> listOfNotNull(all.getOrNull(bd.ordinal - 1))
            else -> listOfNotNull(all.getOrNull(all.size + bd.ordinal))
        }
    }
}

/** "In a meeting, 12 min left" / "Standup in 25 min" logic, plus the busy/free bar. */
object Agenda {
    data class Status(
        val current: CalEvent?,
        val minutesLeft: Long?,
        val next: CalEvent?,
        val minutesUntilNext: Long?,
    )

    fun status(events: List<CalEvent>, now: Instant): Status {
        val timed = events.filter { !it.allDay }.sortedBy { it.startMs }
        val current = timed.filter { !it.start.isAfter(now) && it.end.isAfter(now) }.minByOrNull { it.endMs }
        val next = timed.firstOrNull { it.start.isAfter(now) }
        return Status(
            current = current,
            minutesLeft = current?.let { ceilMinutes(now, it.end) },
            next = next,
            minutesUntilNext = next?.let { ceilMinutes(now, it.start) },
        )
    }

    private fun ceilMinutes(a: Instant, b: Instant): Long = (ChronoUnit.SECONDS.between(a, b) + 59) / 60

    /** Busy stretches of [day] between [startHour] and [endHour], as merged 0..1 fractions. */
    fun busyBlocks(events: List<CalEvent>, day: LocalDate, zone: ZoneId, startHour: Int = 7, endHour: Int = 21): List<Pair<Float, Float>> {
        val s = day.atTime(startHour, 0).atZone(zone).toInstant().toEpochMilli()
        val e = day.atTime(endHour, 0).atZone(zone).toInstant().toEpochMilli()
        val span = (e - s).toFloat()
        val ranges = events.filter { !it.allDay && it.endMs > s && it.startMs < e }
            .map { (maxOf(it.startMs, s) - s) / span to (minOf(it.endMs, e) - s) / span }
            .sortedBy { it.first }
        val merged = ArrayList<Pair<Float, Float>>()
        for (r in ranges) {
            val last = merged.lastOrNull()
            if (last != null && r.first <= last.second) merged[merged.size - 1] = last.first to maxOf(last.second, r.second)
            else merged.add(r)
        }
        return merged
    }

    fun eventsOn(events: List<CalEvent>, day: LocalDate, zone: ZoneId): List<CalEvent> {
        val s = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val e = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return events.filter { it.startMs < e && it.endMs > s || (it.startMs == it.endMs && it.startMs in s until e) }
            .sortedWith(compareBy({ !it.allDay }, { it.startMs }))
    }
}
