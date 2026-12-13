package com.deskling.focus

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Ambient sounds made on the phone from filtered noise: nothing to download, nothing recorded.
 */
class Soundscape {
    companion object {
        val KINDS = listOf("none" to "Off", "rain" to "Rain", "ocean" to "Ocean", "fire" to "Fireplace", "brown" to "Deep noise", "pink" to "Soft noise")
        private const val SR = 22050
    }

    @Volatile var kind: String = "none"
        private set
    @Volatile var volume: Float = 0.5f
    @Volatile private var running = false
    private var thread: Thread? = null

    val isPlaying: Boolean get() = running

    @Synchronized
    fun play(kind: String, volume: Float) {
        this.volume = volume
        if (kind == "none") { stop(); return }
        this.kind = kind
        if (running) return
        running = true
        thread = Thread({ loop() }, "soundscape").apply { priority = Thread.MAX_PRIORITY; start() }
    }

    @Synchronized
    fun stop() {
        running = false
        thread?.join(500)
        thread = null
    }

    private fun loop() {
        val minBuf = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(maxOf(minBuf, 16384))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (e: Exception) { running = false; return }
        track.play()
        val buf = ShortArray(1024)
        val rnd = Random(System.nanoTime())
        var b0 = 0.0; var b1 = 0.0; var b2 = 0.0
        var brown = 0.0; var lp = 0.0; var lp2 = 0.0
        var drop = 0.0; var dropLp = 0.0; var crack = 0.0
        var n = 0L
        var gain = 0.0
        while (running) {
            val k = kind
            val target = volume.toDouble().coerceIn(0.0, 1.0)
            for (i in buf.indices) {
                val w = rnd.nextDouble() * 2 - 1
                b0 = 0.99765 * b0 + w * 0.0990460
                b1 = 0.96300 * b1 + w * 0.2965164
                b2 = 0.57000 * b2 + w * 1.0526913
                val pink = (b0 + b1 + b2 + w * 0.1848) * 0.12
                brown = (brown + 0.02 * w) / 1.02
                val t = n / SR.toDouble()
                val s = when (k) {
                    "rain" -> {
                        lp += 0.35 * (pink - lp)
                        if (rnd.nextDouble() < 0.0012) drop = 0.6 + rnd.nextDouble() * 0.4
                        drop *= 0.985
                        dropLp += 0.6 * (w * drop - dropLp)
                        val sway = 0.85 + 0.15 * sin(2 * PI * t / 11.0)
                        (lp * 0.9 + dropLp * 0.22) * sway
                    }
                    "ocean" -> {
                        val swell = (0.5 - 0.5 * cos(2 * PI * t / 9.5)).pow(1.6)
                        lp2 += 0.08 * (pink - lp2)
                        brown * 3.0 * (0.25 + 0.75 * swell) + lp2 * 0.6 * swell
                    }
                    "fire" -> {
                        if (rnd.nextDouble() < 0.0006) crack = 0.5 + rnd.nextDouble() * 0.5
                        crack *= 0.93
                        lp += 0.5 * (w * crack - lp)
                        brown * 2.2 + lp * 0.9 + pink * 0.08
                    }
                    "brown" -> brown * 3.4
                    else -> pink * 0.8
                }
                gain += (target - gain) * 0.00008 // ~1.5 s fade
                buf[i] = (s.coerceIn(-1.0, 1.0) * gain * 26000).toInt().toShort()
                n++
            }
            track.write(buf, 0, buf.size)
        }
        runCatching { track.pause(); track.flush(); track.stop() }
        track.release()
    }

    /** A soft two-note bell for "session done". */
    fun chime() {
        Thread {
            val len = (SR * 1.6).toInt()
            val data = ShortArray(len)
            val notes = listOf(659.25 to 0.0, 987.77 to 0.22)
            for (i in 0 until len) {
                val t = i / SR.toDouble()
                var v = 0.0
                for ((f, start) in notes) {
                    if (t < start) continue
                    val tt = t - start
                    val env = exp(-tt * 3.2) * (1 - exp(-tt * 200))
                    v += env * (sin(2 * PI * f * tt) + 0.35 * sin(2 * PI * f * 2 * tt) + 0.12 * sin(2 * PI * f * 3.01 * tt))
                }
                data[i] = (v * 0.28 * 32767).toInt().coerceIn(-32767, 32767).toShort()
            }
            runCatching {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                    .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(SR).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                    .setBufferSizeInBytes(len * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(data, 0, len)
                track.play()
                Thread.sleep(1800)
                track.release()
            }
        }.start()
    }
}
