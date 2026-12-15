package com.deskling.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class TombstoneTest {
    // A tiny protobuf writer, enough to build a tombstone the way debuggerd lays it out.
    private class W {
        val out = ByteArrayOutputStream()
        private fun varint(v: Long) { var x = v; while (true) { if (x and 0x7FL.inv() == 0L) { out.write(x.toInt()); return }; out.write(((x and 0x7F) or 0x80).toInt()); x = x ushr 7 } }
        fun int(field: Int, v: Long) = apply { varint((field shl 3).toLong()); varint(v) }
        fun bytes(field: Int, b: ByteArray) = apply { varint(((field shl 3) or 2).toLong()); varint(b.size.toLong()); out.write(b) }
        fun str(field: Int, s: String) = bytes(field, s.toByteArray())
        fun msg(field: Int, w: W) = bytes(field, w.out.toByteArray())
        fun fixed64(field: Int, v: Long) = apply { varint(((field shl 3) or 1).toLong()); for (k in 0 until 8) out.write(((v ushr (8 * k)) and 0xFF).toInt()) }
        fun build() = out.toByteArray()
    }

    private fun frame(pc: Long, file: String, fn: String = "", off: Long = 0) =
        W().int(1, pc).int(2, pc + 0x7000_0000L).str(6, file).also { if (fn.isNotEmpty()) it.str(4, fn).int(5, off) }

    private fun tombstone(): ByteArray {
        val render = W().int(1, 24790).str(2, "RenderThread")
            .msg(4, frame(0x4e830, "/apex/com.android.runtime/lib64/bionic/libc.so", "abort", 164))
            .msg(4, frame(0x2a1f0, "/system/lib64/libhwui.so", "android::uirenderer::renderthread::EglManager::swapBuffers", 512))
            .msg(4, frame(0x10, "/system/lib64/libhwui.so"))
        val main = W().int(1, 24776).str(2, "com.deskling.app")
            .msg(4, frame(0x75f30, "/apex/com.android.runtime/lib64/bionic/libc.so", "syscall", 32))
        val log = { tag: String, msg: String, pri: Long -> W().str(1, "12-15 07:28:06.991").int(2, 24776).int(3, 24790).int(4, pri).str(5, tag).str(6, msg) }
        return W()
            .int(1, 1).str(2, "OnePlus/OnePlus7Pro/...").int(5, 24776).int(6, 24790)
            .msg(10, W().int(1, 6).str(2, "SIGABRT").int(3, -1).str(4, "SI_TKILL"))
            .str(14, "Encountered EGL error 12291 EGL_BAD_ALLOC during rendering\n")
            .msg(15, W().str(1, "out of graphics memory"))
            // Threads are a map: entries of key (1) and value (2). The main thread comes first.
            .msg(16, W().int(1, 24776).msg(2, main))
            .msg(16, W().int(1, 24790).msg(2, render))
            .msg(18, W().str(1, "main").msg(2, log("OpenGLRenderer", "GL error: GL_OUT_OF_MEMORY", 6)).msg(2, log("libc", "Fatal signal 6 (SIGABRT)", 7)))
            .fixed64(20, 12345)
            .build()
    }

    @Test fun readsTheCrashingThreadAbortAndLogs() {
        val s = Tombstone.summary(tombstone())!!
        assertTrue(s, s.startsWith("abort: Encountered EGL error 12291 EGL_BAD_ALLOC during rendering"))
        assertTrue(s, "cause: out of graphics memory" in s)
        assertTrue(s, "signal: SIGABRT (6) SI_TKILL" in s)
        assertTrue(s, "thread: RenderThread (tid 24790)" in s)
        assertTrue(s, "#00 pc 0004e830  /apex/com.android.runtime/lib64/bionic/libc.so (abort+164)" in s)
        assertTrue(s, "#01 pc 0002a1f0  /system/lib64/libhwui.so (android::uirenderer::renderthread::EglManager::swapBuffers+512)" in s)
        assertTrue(s, "#02 pc 00000010  /system/lib64/libhwui.so" in s && "#02 pc 00000010  /system/lib64/libhwui.so (" !in s)
        assertTrue(s, "syscall" !in s) // the main thread isn't the one that crashed
        assertTrue(s, "E OpenGLRenderer: GL error: GL_OUT_OF_MEMORY" in s && "F libc: Fatal signal 6" in s)
    }

    @Test fun rejectsWhatIsNotATombstone() {
        assertNull(Tombstone.summary("*** *** *** plain text tombstone".toByteArray()))
        assertNull(Tombstone.parse(byteArrayOf(0x0A, 0x7F))) // length past the end
        assertNull(Tombstone.summary(ByteArray(0)))
    }

    @Test fun fallbackPicksOutLibrariesAndErrors() {
        val raw = "\u0001\u0002/system/lib64/libhwui.so\u0000junk\u0000Abort message: boom\u0003xy".toByteArray()
        assertEquals("/system/lib64/libhwui.so\nAbort message: boom", Tombstone.strings(raw))
    }
}
