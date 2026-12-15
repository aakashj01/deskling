package com.deskling.core

import java.time.ZoneId
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class CloseReasonsTest {
    private fun kind(reason: Int, description: String? = null, importance: Int = 100) =
        CloseReasons.read(CloseRecord(0, reason, description = description, importance = importance)).kind

    @Test fun crashesAndFreezesAreProblems() {
        assertEquals(CloseReasons.Kind.PROBLEM, kind(CloseReasons.CRASH))
        assertEquals(CloseReasons.Kind.PROBLEM, kind(CloseReasons.CRASH_NATIVE))
        assertEquals(CloseReasons.Kind.PROBLEM, kind(CloseReasons.ANR))
    }

    @Test fun phoneKillsAreSystemAndSayWhetherOnScreen() {
        assertEquals(CloseReasons.Kind.SYSTEM, kind(CloseReasons.LOW_MEMORY))
        val onScreen = CloseReasons.read(CloseRecord(0, CloseReasons.SIGNALED, status = 9, importance = 100))
        assertEquals("Closed by the phone", onScreen.title)
        assertTrue("on screen" in onScreen.explain)
        assertTrue("background" in CloseReasons.read(CloseRecord(0, CloseReasons.OTHER, importance = 400)).explain)
    }

    @Test fun youAndUpdatesAreExpected() {
        assertEquals("Swiped away", CloseReasons.read(CloseRecord(0, CloseReasons.OTHER, description = "remove task")).title)
        assertEquals(CloseReasons.Kind.EXPECTED, kind(CloseReasons.PACKAGE_UPDATED))
        assertEquals("Updated", CloseReasons.read(CloseRecord(0, CloseReasons.USER_REQUESTED, description = "installPackageLI")).title)
        assertEquals(CloseReasons.Kind.EXPECTED, kind(CloseReasons.USER_STOPPED))
    }

    @Test fun unknownReasonStillReads() {
        assertTrue("99" in CloseReasons.read(CloseRecord(0, 99)).title)
    }

    @Test fun crashNoteMatchesTheCloseItBelongsTo() {
        val notes = listOf(1_000_000L to "old", 1_995_000L to "this one", 2_100_000L to "later")
        assertEquals("this one", CloseReasons.matchCrash(2_000_000L, notes))
        assertNull(CloseReasons.matchCrash(1_500_000L, notes))
    }

    @Test fun mainThreadIsPickedOutOfAnAnrTrace() {
        val trace = """
            ----- pid 123 at 2026-12-15 03:12:00 -----
            "Signal Catcher" daemon prio=10 tid=2
              native: #00 pc 0001

            "main" prio=5 tid=1 Blocked
              at com.deskling.Foo.bar(Foo.kt:10)
              at android.os.Looper.loop(Looper.java:1)

            "RenderThread" prio=7 tid=9
        """.trimIndent()
        val main = CloseReasons.mainThread(trace)!!
        assertTrue(main.startsWith("\"main\""))
        assertTrue("Foo.kt:10" in main)
        assertTrue("RenderThread" !in main)
        assertNull(CloseReasons.mainThread("no threads here"))
    }

    @Test fun reportHasEverythingNeededAndReadsWell() {
        val text = CloseReasons.report(
            listOf(
                CloseRecord(1_765_768_320_000, CloseReasons.CRASH, importance = 100, pssKb = 204_800, stack = "thread main\njava.lang.IllegalStateException: boom\n\tat com.deskling.X(X.kt:1)"),
                CloseRecord(1_765_768_000_000, CloseReasons.SIGNALED, status = 9, description = "excessive cpu", importance = 400),
            ),
            listOf("Device: OnePlus GM1911, Android 12"),
            ZoneId.of("Asia/Kolkata"),
        )
        assertTrue("Device: OnePlus GM1911" in text)
        assertTrue("Crashed" in text && "IllegalStateException: boom" in text && "pss=200MB" in text)
        assertTrue("android says: excessive cpu" in text && "status=9" in text && "background (400)" in text)
        assertTrue("No closes" in CloseReasons.report(emptyList(), emptyList(), ZoneId.of("UTC")))
    }

    @Test fun nativeCrashAndMemoryTrendShowInTheReport() {
        val text = CloseReasons.report(
            listOf(CloseRecord(1_765_768_320_000, CloseReasons.CRASH_NATIVE, status = 6, trace = "abort: EGL_BAD_ALLOC")),
            emptyList(), ZoneId.of("UTC"),
            memory = listOf(MemorySample(1_765_760_000_000, 150 * 1024, 20 * 1024, 60 * 1024, 40 * 1024), MemorySample(1_765_761_800_000, 300 * 1024, 21 * 1024, 61 * 1024, 190 * 1024)),
        )
        assertTrue(text, "-- native crash\nabort: EGL_BAD_ALLOC" in text)
        assertTrue(text, "Memory over time" in text && "150 / 20 / 60 / 40" in text && "300 / 21 / 61 / 190" in text)
    }

    @Test fun memorySamplesRoundTrip() {
        val m = MemorySample(1, 2, 3, 4, 5)
        assertEquals(m, MemorySample.parse(m.csv()))
        assertNull(MemorySample.parse("1,2,x,4,5"))
        assertNull(MemorySample.parse("1,2,3"))
    }
}
