package com.deskling.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.deskling.MainActivity
import com.deskling.R
import com.deskling.core.AlarmMath
import com.deskling.core.PetEvent
import com.deskling.data.SnoozeState
import com.deskling.desk
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

object AlarmScheduler {
    const val EXTRA_ID = "alarm_id"
    const val EXTRA_SNOOZE = "snooze"
    const val EXTRA_LABEL = "label"
    private const val SNOOZE_REQUEST = 900_000
    private const val PREFS = "alarm_sched"

    private fun ringIntent(context: Context, id: Int, snooze: Boolean, label: String, request: Int): PendingIntent {
        val i = Intent(context, AlarmReceiver::class.java)
            .putExtra(EXTRA_ID, id).putExtra(EXTRA_SNOOZE, snooze).putExtra(EXTRA_LABEL, label)
        return PendingIntent.getBroadcast(context, request, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun showIntent(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 1, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun set(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        if (exactOk) am.setAlarmClock(AlarmManager.AlarmClockInfo(at, showIntent(context)), pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    /** Cancels everything scheduled before and schedules the next ring of every alarm + any snooze. */
    fun rescheduleAll(context: Context) {
        val app = context.desk
        val am = context.getSystemService(AlarmManager::class.java)
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val previous = prefs.getStringSet("ids", emptySet())!!.mapNotNull { it.toIntOrNull() }
        for (id in previous) am.cancel(ringIntent(context, id, false, "", id))
        am.cancel(ringIntent(context, -1, true, "", SNOOZE_REQUEST))

        val now = ZonedDateTime.now()
        val scheduled = HashSet<String>()
        for (a in app.stores.alarms.value) {
            val t = AlarmMath.nextTrigger(a, now) ?: continue
            set(context, t.toInstant().toEpochMilli(), ringIntent(context, a.id, false, a.label, a.id))
            scheduled += a.id.toString()
        }
        app.stores.snooze.value?.let { s ->
            if (s.at > System.currentTimeMillis()) set(context, s.at, ringIntent(context, s.alarmId, true, s.label, SNOOZE_REQUEST))
        }
        prefs.edit().putStringSet("ids", scheduled).apply()
    }
}

object AlarmNotifier {
    /** Silent channel: the service plays the sound itself so it can start soft and grow. */
    const val CHANNEL = "alarm_ring_v2"
    /** Loud channel, only used if the ringing service could not start. */
    const val CHANNEL_LOUD = "alarms_v1"
    const val NOTIFICATION_ID = 4242

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Ringing alarms"
                    setSound(null, null)
                    enableVibration(false)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
        if (nm.getNotificationChannel(CHANNEL_LOUD) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_LOUD, "Alarms (backup)", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Used only if the alarm sound could not start normally"
                    setSound(
                        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                    )
                    enableVibration(true)
                    setBypassDnd(true)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                },
            )
        }
    }

    private fun activityIntent(context: Context, id: Int, label: String, fromSnooze: Boolean) =
        Intent(context, AlarmActivity::class.java)
            .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_SNOOZE, fromSnooze).putExtra(AlarmScheduler.EXTRA_LABEL, label)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)

    fun build(context: Context, id: Int, label: String, fromSnooze: Boolean, loud: Boolean): Notification {
        ensureChannels(context)
        val full = PendingIntent.getActivity(context, 2, activityIntent(context, id, label, fromSnooze), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        fun action(kind: String, req: Int) = PendingIntent.getBroadcast(
            context, req,
            Intent(context, AlarmActionReceiver::class.java).setAction(kind)
                .putExtra(AlarmScheduler.EXTRA_ID, id).putExtra(AlarmScheduler.EXTRA_SNOOZE, fromSnooze).putExtra(AlarmScheduler.EXTRA_LABEL, label),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, if (loud) CHANNEL_LOUD else CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_alarm)
            .setContentTitle(label.ifBlank { "Alarm" })
            .setContentText("Tap to open")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, "Snooze", action(AlarmActionReceiver.SNOOZE, 3))
            .addAction(0, "Dismiss", action(AlarmActionReceiver.DISMISS, 4))
            .build()
            .apply { if (loud) flags = flags or Notification.FLAG_INSISTENT }
    }

    /** Backup path: a loud, repeating notification plus the ringing screen. */
    fun ringLoud(context: Context, id: Int, label: String, fromSnooze: Boolean) {
        runCatching { context.getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, build(context, id, label, fromSnooze, loud = true)) }
        runCatching { context.startActivity(activityIntent(context, id, label, fromSnooze)) }
    }

    fun cancel(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }
}

/** Shared snooze / dismiss logic for the ringing screen and the notification buttons. */
object AlarmActions {
    private fun silence(context: Context) {
        AlarmService.stop(context)
        AlarmNotifier.cancel(context)
        context.sendBroadcast(Intent(AlarmActivity.ACTION_FINISH).setPackage(context.packageName))
    }

    fun snooze(context: Context, id: Int, label: String) {
        val app = context.desk
        silence(context)
        app.scope.launch {
            val minutes = app.stores.alarms.value.firstOrNull { it.id == id }?.snoozeMinutes ?: 9
            app.stores.snooze.update { SnoozeState(id, System.currentTimeMillis() + minutes * 60_000L, label) }
            AlarmScheduler.rescheduleAll(context)
            app.petEvent(PetEvent.Snoozed)
        }
    }

    fun dismiss(context: Context, fromSnooze: Boolean) {
        val app = context.desk
        silence(context)
        app.scope.launch {
            app.stores.snooze.update { null }
            AlarmScheduler.rescheduleAll(context)
            if (!fromSnooze) app.petEvent(PetEvent.WokeOnTime)
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        val snooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: ""
        val app = context.desk
        val pending = goAsync()
        app.scope.launch {
            try {
                if (snooze) app.stores.snooze.update { null }
                else {
                    val alarm = app.stores.alarms.value.firstOrNull { it.id == id }
                    if (alarm != null && !alarm.repeats) app.stores.alarms.update { list -> list.map { if (it.id == id) it.copy(enabled = false) else it } }
                }
                AlarmScheduler.rescheduleAll(context)
                AlarmService.start(context, id, label, snooze)
            } finally {
                pending.finish()
            }
        }
    }
}

class AlarmActionReceiver : BroadcastReceiver() {
    companion object {
        const val SNOOZE = "com.deskling.alarm.SNOOZE"
        const val DISMISS = "com.deskling.alarm.DISMISS"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: ""
        when (intent.action) {
            SNOOZE -> AlarmActions.snooze(context, id, label)
            DISMISS -> AlarmActions.dismiss(context, intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false))
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.rescheduleAll(context)
    }
}
