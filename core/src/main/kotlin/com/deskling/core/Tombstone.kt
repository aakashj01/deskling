package com.deskling.core

/**
 * Reads Android's native crash record (a "tombstone", protobuf, Android 12+) into a few lines
 * a person can paste: the abort message, the signal, the crashing thread's backtrace, and the
 * app's last log lines before the crash. Only the fields needed are read; anything unexpected
 * returns null rather than guessing.
 */
object Tombstone {

    /** A decoded protobuf message: field number to the values seen, in order. */
    class Msg internal constructor(private val fields: Map<Int, List<Any>>) {
        fun long(n: Int): Long? = fields[n]?.lastOrNull() as? Long
        fun bytes(n: Int): ByteArray? = fields[n]?.lastOrNull() as? ByteArray
        fun string(n: Int): String? = bytes(n)?.toString(Charsets.UTF_8)
        fun msg(n: Int): Msg? = bytes(n)?.let { parse(it) }
        fun msgs(n: Int): List<Msg> = fields[n].orEmpty().mapNotNull { (it as? ByteArray)?.let(::parse) }
    }

    /** Protobuf wire format, just enough of it. Null when the bytes aren't a well-formed message. */
    fun parse(b: ByteArray): Msg? {
        val out = HashMap<Int, MutableList<Any>>()
        var i = 0
        fun varint(): Long? {
            var r = 0L; var shift = 0
            while (i < b.size && shift < 64) {
                val x = b[i++].toInt() and 0xFF
                r = r or ((x and 0x7F).toLong() shl shift)
                if (x and 0x80 == 0) return r
                shift += 7
            }
            return null
        }
        while (i < b.size) {
            val key = varint() ?: return null
            val field = (key ushr 3).toInt()
            if (field <= 0) return null
            val value: Any = when ((key and 7).toInt()) {
                0 -> varint() ?: return null
                1 -> { if (i + 8 > b.size) return null; var r = 0L; for (k in 0 until 8) r = r or ((b[i + k].toLong() and 0xFF) shl (8 * k)); i += 8; r }
                2 -> {
                    val len = varint() ?: return null
                    if (len < 0 || i + len > b.size) return null
                    b.copyOfRange(i, i + len.toInt()).also { i += len.toInt() }
                }
                5 -> { if (i + 4 > b.size) return null; var r = 0L; for (k in 0 until 4) r = r or ((b[i + k].toLong() and 0xFF) shl (8 * k)); i += 4; r }
                else -> return null
            }
            out.getOrPut(field) { mutableListOf() } += value
        }
        return Msg(out)
    }

    // Field numbers from AOSP system/core/debuggerd/proto/tombstone.proto.
    private const val T_TID = 6
    private const val T_SIGNAL = 10
    private const val T_ABORT = 14
    private const val T_CAUSES = 15
    private const val T_THREADS = 16
    private const val T_LOGS = 18
    private const val TH_ID = 1
    private const val TH_NAME = 2
    private const val TH_FRAMES = 4
    private const val F_REL_PC = 1
    private const val F_FUNCTION = 4
    private const val F_OFFSET = 5
    private const val F_FILE = 6

    /** The readable summary, or null when [bytes] isn't a tombstone this can read. */
    fun summary(bytes: ByteArray, maxFrames: Int = 32, maxLogs: Int = 40): String? {
        val t = parse(bytes) ?: return null
        val tid = t.long(T_TID)
        val threads = t.msgs(T_THREADS).mapNotNull { it.msg(2) } // map<uint32, Thread>: key 1, value 2
        val crashed = threads.firstOrNull { it.long(TH_ID) == tid } ?: threads.firstOrNull()
        if (crashed == null && t.string(T_ABORT) == null) return null
        return buildString {
            t.string(T_ABORT)?.takeIf { it.isNotBlank() }?.let { appendLine("abort: ${it.trim()}") }
            t.msgs(T_CAUSES).mapNotNull { it.string(1)?.takeIf(String::isNotBlank) }.forEach { appendLine("cause: $it") }
            t.msg(T_SIGNAL)?.let { s ->
                appendLine("signal: ${s.string(2) ?: "?"} (${s.long(1) ?: "?"}) ${s.string(4).orEmpty()}".trimEnd())
            }
            if (crashed != null) {
                appendLine("thread: ${crashed.string(TH_NAME) ?: "?"} (tid ${crashed.long(TH_ID) ?: "?"})")
                crashed.msgs(TH_FRAMES).take(maxFrames).forEachIndexed { n, f ->
                    val fn = f.string(F_FUNCTION)?.takeIf { it.isNotBlank() }?.let { " ($it+${f.long(F_OFFSET) ?: 0})" }.orEmpty()
                    appendLine("  #%02d pc %08x  %s%s".format(n, f.long(F_REL_PC) ?: 0L, f.string(F_FILE) ?: "?", fn))
                }
            }
            val logs = t.msgs(T_LOGS).flatMap { it.msgs(2) }.takeLast(maxLogs)
            if (logs.isNotEmpty()) {
                appendLine("last log lines:")
                for (l in logs) {
                    val level = "??VDIWEF".getOrElse((l.long(4) ?: 0L).toInt()) { '?' }
                    appendLine("  ${l.string(1).orEmpty()} $level ${l.string(5).orEmpty()}: ${l.string(6).orEmpty().trim()}")
                }
            }
        }.trimEnd()
    }

    /** Fallback for a record this can't decode: readable fragments that name libraries or errors. */
    fun strings(bytes: ByteArray, max: Int = 80): String {
        val found = ArrayList<String>()
        val sb = StringBuilder()
        fun flush() {
            val s = sb.toString()
            if (s.length >= 6 && (".so" in s || "abort" in s.lowercase() || "error" in s.lowercase() || "fail" in s.lowercase())) found += s
            sb.clear()
        }
        for (x in bytes) { val c = x.toInt() and 0xFF; if (c in 0x20..0x7E) sb.append(c.toChar()) else flush() }
        flush()
        return found.distinct().take(max).joinToString("\n")
    }
}
