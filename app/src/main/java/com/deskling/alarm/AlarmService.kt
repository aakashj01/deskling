package com.deskling.alarm

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.deskling.desk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The alarm that is ringing right now, for the ringing screen. */
data class Ringing(val id: Int, val label: String, val fromSnooze: Boolean, val startedAt: Long)

/**
 * Plays a ringing alarm. Runs as a foreground service so the sound keeps going whatever is on
 * screen, raises the volume gently when the alarm asks for it, vibrates, and opens the ringing
 * screen. If nobody answers for 10 minutes it snoozes by itself.
 */
class AlarmService : Service() {
    companion object {
        private const val ACTION_RING = "com.deskling.alarm.RING"
        private const val AUTO_SNOOZE_MS = 10 * 60_000L
        private const val RAMP_MS = 60_000L

        private val _ringing = MutableStateFlow<Ringing?>(null)
        val ringing: StateFlow<Ringing?> = _ringing

        fun start(context: Context, id: Int, label: String, fromSnooze: Boolean) {
            val i = Intent(context, AlarmService::class.java).setAction(ACTION_RING)
                .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_LABEL, label).putExtra(AlarmScheduler.EXTRA_SNOOZE, fromSnooze)
            try {
                context.startForegroundService(i)
            } catch (e: Exception) {
                // Never stay silent: fall back to a loud, insistent notification.
                AlarmNotifier.ringLoud(context, id, label, fromSnooze)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, AlarmService::class.java))
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != ACTION_RING) { stopSelf(); return START_NOT_STICKY }
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: ""
        val fromSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)

        val notification = AlarmNotifier.build(this, id, label, fromSnooze, loud = false)
        try {
            when {
                Build.VERSION.SDK_INT >= 34 -> try {
                    startForeground(AlarmNotifier.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
                } catch (e: Exception) {
                    startForeground(AlarmNotifier.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                }
                Build.VERSION.SDK_INT >= 29 -> startForeground(AlarmNotifier.NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                else -> startForeground(AlarmNotifier.NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            AlarmNotifier.ringLoud(this, id, label, fromSnooze)
            stopSelf()
            return START_NOT_STICKY
        }

        stopSound()
        handler.removeCallbacksAndMessages(null)
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "deskling:alarm").apply { acquire(AUTO_SNOOZE_MS + 60_000L) }
        _ringing.value = Ringing(id, label, fromSnooze, System.currentTimeMillis())

        val gentle = desk.stores.alarms.value.firstOrNull { it.id == id }?.gentle ?: true
        startSound(gentle)
        // Vibrate straight away for a plain alarm; after half a minute for a gentle one.
        handler.postDelayed({ startVibration() }, if (gentle) 30_000L else 0L)
        handler.postDelayed({ AlarmActions.snooze(this, id, label) }, AUTO_SNOOZE_MS)

        runCatching {
            startActivity(
                Intent(this, AlarmActivity::class.java)
                    .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_LABEL, label).putExtra(AlarmScheduler.EXTRA_SNOOZE, fromSnooze)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            )
        }
        return START_NOT_STICKY
    }

    private fun startSound(gentle: Boolean) {
        val audio = getSystemService(AudioManager::class.java)
        // An alarm turned all the way down would never wake anyone.
        if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
            audio.setStreamVolume(AudioManager.STREAM_ALARM, (audio.getStreamMaxVolume(AudioManager.STREAM_ALARM) * 0.6f).toInt().coerceAtLeast(1), 0)
        }
        val uri = RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val p = MediaPlayer()
        try {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            p.setDataSource(this, uri)
            p.isLooping = true
            p.prepare()
            val v0 = if (gentle) 0.06f else 1f
            p.setVolume(v0, v0)
            p.start()
            player = p
        } catch (e: Exception) {
            p.release()
            runCatching { RingtoneManager.getRingtone(this, uri)?.play() }
            return
        }
        if (gentle) {
            val start = System.currentTimeMillis()
            val step = object : Runnable {
                override fun run() {
                    val t = ((System.currentTimeMillis() - start).toFloat() / RAMP_MS).coerceIn(0f, 1f)
                    val v = 0.06f + 0.94f * t * t
                    runCatching { player?.setVolume(v, v) }
                    if (t < 1f) handler.postDelayed(this, 1_000L)
                }
            }
            handler.postDelayed(step, 1_000L)
        }
    }

    private fun startVibration() {
        val v = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator
        else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        vibrator = v
        val pattern = longArrayOf(0, 500, 900)
        runCatching {
            v.vibrate(
                VibrationEffect.createWaveform(pattern, 0),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
    }

    private fun stopSound() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        stopSound()
        runCatching { if (wake?.isHeld == true) wake?.release() }
        _ringing.value = null
        super.onDestroy()
    }
}
