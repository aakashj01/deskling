package com.deskling.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * One time Deskling's process ended: what Android recorded (ApplicationExitInfo on Android 11+),
 * plus Deskling's own crash record when it has one.
 */
data class CloseRecord(
    val atMs: Long,
    /** ApplicationExitInfo.REASON_* value. */
    val reason: Int,
    /** Exit code, or the signal number for [CloseReasons.SIGNALED]. */
    val status: Int = 0,
    /** Android's own short note, e.g. "remove task" or "excessive cpu". */
    val description: String? = null,
    /** RunningAppProcessInfo.IMPORTANCE_* at the time: 100 on screen, higher when in the background. */
    val importance: Int = 0,
    val pssKb: Long = 0,
    val rssKb: Long = 0,
    /** Java/Kotlin crash: the thread and stack trace Deskling wrote as it went down. */
    val stack: String? = null,
    /** Freeze: what the main thread was doing. Native crash: the abort message, backtrace and last log lines. */
    val trace: String? = null,
)

/** Deskling's own memory use at one moment, in KB, from Debug.MemoryInfo's summary. */
data class MemorySample(val atMs: Long, val totalKb: Long, val javaKb: Long, val nativeKb: Long, val graphicsKb: Long) {
    fun csv() = "$atMs,$totalKb,$javaKb,$nativeKb,$graphicsKb"

    companion object {
        fun parse(line: String): MemorySample? {
            val v = line.trim().split(',').map { it.toLongOrNull() ?: return null }
            return if (v.size == 5) MemorySample(v[0], v[1], v[2], v[3], v[4]) else null
        }
    }
}

/** Plain-words reading of why Deskling closed. */
object CloseReasons {
    // ApplicationExitInfo.REASON_* values, copied so this stays testable without Android.
    const val UNKNOWN = 0
    const val EXIT_SELF = 1
    const val SIGNALED = 2
    const val LOW_MEMORY = 3
    const val CRASH = 4
    const val CRASH_NATIVE = 5
    const val ANR = 6
    const val INITIALIZATION_FAILURE = 7
    const val PERMISSION_CHANGE = 8
    const val EXCESSIVE_RESOURCE_USAGE = 9
    const val USER_REQUESTED = 10
    const val USER_STOPPED = 11
    const val DEPENDENCY_DIED = 12
    const val OTHER = 13
    const val FREEZER = 14
    const val PACKAGE_STATE_CHANGE = 15
    const val PACKAGE_UPDATED = 16

    private const val IMPORTANCE_FOREGROUND = 100
    private const val IMPORTANCE_VISIBLE = 200

    /** [PROBLEM]: something went wrong in Deskling. [SYSTEM]: the phone closed it. [EXPECTED]: you did, or an update. */
    enum class Kind { PROBLEM, SYSTEM, EXPECTED }

    data class Reading(val title: String, val explain: String, val kind: Kind)

    fun read(r: CloseRecord): Reading {
        val note = r.description?.lowercase(Locale.ROOT).orEmpty()
        return when (r.reason) {
            CRASH -> Reading("Crashed", "An error inside Deskling closed it. The details show where.", Kind.PROBLEM)
            CRASH_NATIVE -> Reading("Crashed in system code", "Deskling closed during drawing or another part of Android it relies on.", Kind.PROBLEM)
            ANR -> Reading("Froze, and Android closed it", "Deskling stopped responding for several seconds.", Kind.PROBLEM)
            INITIALIZATION_FAILURE -> Reading("Failed to start", "Android couldn't start Deskling.", Kind.PROBLEM)
            LOW_MEMORY -> Reading("Closed to free memory", "The phone ran short of memory and closed Deskling.", Kind.SYSTEM)
            EXCESSIVE_RESOURCE_USAGE -> Reading("Closed for using too much power", "Android judged that Deskling was using too much battery or processor.", Kind.SYSTEM)
            FREEZER -> Reading("Closed while paused", "Android closed Deskling while it was paused in the background.", Kind.SYSTEM)
            USER_REQUESTED, USER_STOPPED ->
                if ("update" in note || "install" in note) Reading("Updated", "A new version of Deskling was installed.", Kind.EXPECTED)
                else Reading("Closed from phone settings", "Force stop, clear data or a similar action closed Deskling.", Kind.EXPECTED)
            PACKAGE_UPDATED -> Reading("Updated", "A new version of Deskling was installed.", Kind.EXPECTED)
            PACKAGE_STATE_CHANGE -> Reading("App setting changed", "Deskling was turned off or its settings changed in the phone's settings.", Kind.EXPECTED)
            PERMISSION_CHANGE -> Reading("Permission changed", "A permission was changed, which restarts the app.", Kind.EXPECTED)
            EXIT_SELF -> Reading("Closed itself", "Deskling ended on its own.", Kind.SYSTEM)
            SIGNALED, OTHER, DEPENDENCY_DIED, UNKNOWN ->
                if ("remove task" in note) Reading("Swiped away", "Deskling was swiped away from recent apps.", Kind.EXPECTED)
                else Reading(
                    "Closed by the phone",
                    if (r.importance in 1..IMPORTANCE_VISIBLE) "The phone closed Deskling while it was on screen, often battery saving or a memory cleaner."
                    else "The phone closed Deskling while it was in the background, often battery saving or a memory cleaner.",
                    Kind.SYSTEM,
                )
            else -> Reading("Closed (reason ${r.reason})", "Android gave a reason this version of Deskling doesn't know.", Kind.SYSTEM)
        }
    }

    /**
     * Deskling's own crash note that belongs to the close Android recorded at [atMs]. The note is
     * written a moment before the process dies, so it sits just before (or at) Android's time.
     */
    fun matchCrash(atMs: Long, crashes: List<Pair<Long, String>>): String? =
        crashes.filter { (t, _) -> t in (atMs - 30_000)..(atMs + 5_000) }.minByOrNull { (t, _) -> kotlin.math.abs(atMs - t) }?.second

    /** The main thread's part of an ANR trace: what Deskling was stuck on. */
    fun mainThread(trace: String, maxLines: Int = 60): String? {
        val lines = trace.lines()
        val start = lines.indexOfFirst { it.startsWith("\"main\"") }
        if (start < 0) return null
        val end = (start + 1 until lines.size).firstOrNull { lines[it].isBlank() } ?: lines.size
        return lines.subList(start, minOf(end, start + maxLines)).joinToString("\n")
    }

    private fun importanceLabel(i: Int) = when {
        i <= 0 -> "unknown"
        i <= IMPORTANCE_FOREGROUND -> "on screen ($i)"
        i <= IMPORTANCE_VISIBLE -> "visible ($i)"
        else -> "background ($i)"
    }

    /** The text that Copy and Share hand over: plain, complete, nothing personal. */
    fun report(records: List<CloseRecord>, header: List<String>, zone: ZoneId, memory: List<MemorySample> = emptyList()): String {
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM yyyy, HH:mm:ss", Locale.UK).withZone(zone)
        return buildString {
            appendLine("Deskling close report")
            header.forEach { appendLine(it) }
            if (records.isEmpty()) appendLine("\nNo closes recorded.")
            for (r in records) {
                val reading = read(r)
                appendLine()
                appendLine("== ${fmt.format(Instant.ofEpochMilli(r.atMs))}: ${reading.title}")
                appendLine("reason=${r.reason} status=${r.status} importance=${importanceLabel(r.importance)}" +
                    (if (r.pssKb > 0 || r.rssKb > 0) " pss=${r.pssKb / 1024}MB rss=${r.rssKb / 1024}MB" else ""))
                r.description?.takeIf { it.isNotBlank() }?.let { appendLine("android says: $it") }
                r.stack?.let { appendLine("-- crash"); appendLine(it.trimEnd()) }
                r.trace?.let { appendLine(if (r.reason == ANR) "-- main thread" else "-- native crash"); appendLine(it.trimEnd()) }
            }
            if (memory.isNotEmpty()) {
                val short = DateTimeFormatter.ofPattern("EEE HH:mm", Locale.UK).withZone(zone)
                appendLine()
                appendLine("== Memory over time (MB): total / java / native / graphics")
                for (m in memory) {
                    appendLine("${short.format(Instant.ofEpochMilli(m.atMs))}  ${m.totalKb / 1024} / ${m.javaKb / 1024} / ${m.nativeKb / 1024} / ${m.graphicsKb / 1024}")
                }
            }
        }
    }
}
