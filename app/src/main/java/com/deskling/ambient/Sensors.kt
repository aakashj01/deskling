package com.deskling.ambient

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.SystemClock
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.deskling.core.AmbientLogic
import kotlinx.coroutines.delay

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Room light in lux, smoothed; null when the phone has no light sensor. */
@Composable
fun rememberLux(): State<Float?> {
    val context = LocalContext.current
    val state = remember { mutableStateOf<Float?>(null) }
    DisposableEffect(Unit) {
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (sensor == null) return@DisposableEffect onDispose { }
        var smoothed = -1f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val v = e.values[0].coerceAtLeast(0f)
                smoothed = if (smoothed < 0) v else smoothed + (v - smoothed) * 0.2f
                state.value = smoothed
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(listener) }
    }
    return state
}

/**
 * Calls [onWave] when a hand passes over the proximity sensor (near, then far again
 * within 1.5 s). Uses only the proximity sensor next to the earpiece: no camera, no mic.
 */
@Composable
fun WaveDetector(enabled: Boolean, onWave: () -> Unit) {
    val context = LocalContext.current
    val callback by rememberUpdatedState(onWave)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_PROXIMITY) ?: return@DisposableEffect onDispose { }
        var nearSince = 0L
        var lastWave = 0L
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val near = e.values[0] < minOf(sensor.maximumRange, 4f)
                val now = SystemClock.elapsedRealtime()
                if (near) {
                    if (nearSince == 0L) nearSince = now
                } else if (nearSince != 0L) {
                    val held = now - nearSince
                    nearSince = 0L
                    if (held in 60..1500 && now - lastWave > 900) { lastWave = now; callback() }
                }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }
}

data class BatteryInfo(
    val level: Int = -1,
    val plugged: Boolean = true,
    val tempC: Float? = null,
    val overheated: Boolean = false,
) {
    val warm: Boolean get() = overheated || (tempC ?: 0f) >= 40f
    val hot: Boolean get() = overheated || (tempC ?: 0f) >= 45f
}

@Composable
fun rememberBattery(): State<BatteryInfo> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(BatteryInfo()) }
    DisposableEffect(Unit) {
        fun read(i: Intent?) {
            if (i == null) return
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val temp = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            state.value = BatteryInfo(
                level = if (level >= 0) level * 100 / scale else -1,
                plugged = i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
                tempC = if (temp == Int.MIN_VALUE) null else temp / 10f,
                overheated = i.getIntExtra(BatteryManager.EXTRA_HEALTH, 0) == BatteryManager.BATTERY_HEALTH_OVERHEAT,
            )
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) = read(i)
        }
        read(context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return state
}

/** Smoothly drives this window's backlight toward [target] (0..1), or hands control back to the system when null. */
@Composable
fun WindowBrightness(target: Float?) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val current = remember { mutableStateOf(-1f) }
    LaunchedEffect(target) {
        val window = activity?.window ?: return@LaunchedEffect
        if (target == null) {
            window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            current.value = -1f
            return@LaunchedEffect
        }
        if (current.value < 0f) current.value = target
        while (true) {
            val next = AmbientLogic.smooth(current.value, target, 0.12f)
            current.value = next
            window.attributes = window.attributes.apply { screenBrightness = next.coerceIn(0.004f, 1f) }
            if (next == target) break
            delay(60)
        }
    }
}
