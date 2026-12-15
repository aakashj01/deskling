package com.deskling.diag

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.PowerManager
import com.deskling.core.CloseReasons
import com.deskling.core.CloseRecord
import com.deskling.core.MemorySample
import com.deskling.core.Tombstone
import android.os.Debug
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    suspend fun records(context: Context, max: Int = 10): List<CloseRecord> = withContext(Dispatchers.IO) {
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
                trace = when (i.reason) {
                    CloseReasons.ANR -> readTrace(i) { text -> CloseReasons.mainThread(text) ?: text.take(4_000) }
                    CloseReasons.CRASH_NATIVE -> readTrace(i, binary = true)
                    else -> null
                },
            )
        }
        // A crash note Android didn't list (rare) still counts.
        val listed = records.mapNotNull { it.stack }.toSet()
        (records + notes.filter { it.second !in listed && records.none { r -> kotlin.math.abs(r.atMs - it.first) < 30_000 } }
            .map { (t, text) -> CloseRecord(t, CloseReasons.CRASH, stack = text) })
            .sortedByDescending { it.atMs }.take(max)
    }

    /**
     * Android's own record for a freeze (text) or a native crash (a tombstone, Android 12+).
     * Read with a cap: a tombstone carries memory dumps and can run to a few megabytes.
     */
    private fun readTrace(info: android.app.ApplicationExitInfo, binary: Boolean = false, text: (String) -> String = { it }): String? = runCatching {
        if (Build.VERSION.SDK_INT < 30) return null
        info.traceInputStream?.use { s ->
            val bytes = s.readNBytesCompat(8 shl 20)
            if (binary) Tombstone.summary(bytes) ?: Tombstone.strings(bytes).ifBlank { null }
            else text(bytes.toString(Charsets.UTF_8))
        }
    }.getOrNull()

    private fun java.io.InputStream.readNBytesCompat(max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (out.size() < max) {
            val n = read(buf, 0, minOf(buf.size, max - out.size()))
            if (n < 0) break
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    // ---- memory over time

    private const val MEMORY_FILE = "health/memory.csv"
    private const val MEMORY_KEEP = 96 // two days at one sample every half hour

    /** Samples Deskling's memory a minute after start, then every half hour, for the report. */
    fun startMemorySampling(app: Application, scope: CoroutineScope) {
        scope.launch {
            // Every 5 minutes for the first 2 hours, so a leak shows quickly, then every 30.
            delay(60_000)
            var n = 0
            while (true) {
                runCatching { recordMemory(app) }
                delay(if (n++ < 24) 5 * 60_000L else 30 * 60_000L)
            }
        }
    }

    private fun sampleNow(): MemorySample {
        val mi = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }
        fun stat(k: String) = mi.getMemoryStat(k)?.toLongOrNull() ?: 0L
        return MemorySample(System.currentTimeMillis(), stat("summary.total-pss").takeIf { it > 0 } ?: mi.totalPss.toLong(),
            stat("summary.java-heap"), stat("summary.native-heap"), stat("summary.graphics"))
    }

    @Synchronized
    private fun recordMemory(context: Context) {
        val f = File(context.filesDir, MEMORY_FILE).apply { parentFile?.mkdirs() }
        val lines = (if (f.exists()) f.readLines() else emptyList()) + sampleNow().csv()
        f.writeText(lines.takeLast(MEMORY_KEEP).joinToString("\n", postfix = "\n"))
    }

    /** The samples so far, plus one taken now, oldest first. */
    suspend fun memory(context: Context): List<MemorySample> = withContext(Dispatchers.IO) {
        val f = File(context.filesDir, MEMORY_FILE)
        val saved = if (f.exists()) f.readLines().mapNotNull(MemorySample::parse) else emptyList()
        saved + runCatching { sampleNow() }.getOrNull().let { listOfNotNull(it) }
    }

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
