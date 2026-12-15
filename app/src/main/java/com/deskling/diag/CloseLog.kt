package com.deskling.diag

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.deskling.core.CloseReasons
import com.deskling.core.CloseRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Remembers why Deskling closed, so a close in the night can be explained in the morning.
 *
 * Two sources, both kept on the phone: Deskling's own note of any crash (written as it goes
 * down), and, on Android 11 and later, Android's record of every time the app's process ended.
 * Nothing is sent anywhere; Settings › Troubleshooting shows it and can copy or share it.
 */
object CloseLog {
    private const val DIR = "closes"
    private const val KEEP = 8

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { writeCrash(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun writeCrash(context: Context, thread: Thread, error: Throwable) {
        val dir = File(context.filesDir, DIR).apply { mkdirs() }
        val now = System.currentTimeMillis()
        File(dir, "crash-$now.txt").writeText("thread ${thread.name}\n" + error.stackTraceToString().take(48_000))
        dir.listFiles()?.sortedByDescending { it.name.removePrefix("crash-").removeSuffix(".txt").toLongOrNull() ?: 0L }
            ?.drop(KEEP)?.forEach { it.delete() }
    }

    /** Deskling's own crash notes, newest first: time and text. */
    private fun crashes(context: Context): List<Pair<Long, String>> =
        File(context.filesDir, DIR).listFiles().orEmpty().mapNotNull { f ->
            val t = f.name.removePrefix("crash-").removeSuffix(".txt").toLongOrNull() ?: return@mapNotNull null
            runCatching { t to f.readText() }.getOrNull()
        }.sortedByDescending { it.first }

    /** Recent closes, newest first. */
    suspend fun records(context: Context, max: Int = 6): List<CloseRecord> = withContext(Dispatchers.IO) {
        val notes = crashes(context)
        if (Build.VERSION.SDK_INT < 30) {
            return@withContext notes.take(max).map { (t, text) -> CloseRecord(t, CloseReasons.CRASH, stack = text) }
        }
        val am = context.getSystemService(ActivityManager::class.java) ?: return@withContext emptyList()
        val infos = runCatching { am.getHistoricalProcessExitReasons(null, 0, max) }.getOrDefault(emptyList())
        val records = infos.map { i ->
            CloseRecord(
                atMs = i.timestamp, reason = i.reason, status = i.status, description = i.description,
                importance = i.importance, pssKb = i.pss, rssKb = i.rss,
                stack = if (i.reason == CloseReasons.CRASH) CloseReasons.matchCrash(i.timestamp, notes) else null,
                trace = if (i.reason == CloseReasons.ANR) readTrace(i) else null,
            )
        }
        // A crash note Android didn't list (rare) still counts.
        val listed = records.mapNotNull { it.stack }.toSet()
        (records + notes.filter { it.second !in listed && records.none { r -> kotlin.math.abs(r.atMs - it.first) < 30_000 } }
            .map { (t, text) -> CloseRecord(t, CloseReasons.CRASH, stack = text) })
            .sortedByDescending { it.atMs }.take(max)
    }

    private fun readTrace(info: android.app.ApplicationExitInfo): String? = runCatching {
        if (Build.VERSION.SDK_INT < 30) return null
        info.traceInputStream?.use { s ->
            val text = s.bufferedReader().readText().take(2_000_000)
            CloseReasons.mainThread(text) ?: text.take(4_000)
        }
    }.getOrNull()

    /** Lines that describe this phone and setup, for the top of the report. Nothing personal. */
    fun header(context: Context): List<String> {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
        val pm = context.getSystemService(PowerManager::class.java)
        val unrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName)
        return listOf(
            "Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "Deskling: $version",
            "Battery optimisation: " + when (unrestricted) { true -> "off"; false -> "on"; null -> "unknown" },
        )
    }

    /** True when this Android version records closes by the system, not just crashes. */
    val fullHistory: Boolean get() = Build.VERSION.SDK_INT >= 30
}
