@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.deskling.ui.alarms

import androidx.compose.foundation.layout.FlowRow
import com.deskling.ui.components.SplitOrStack
import com.deskling.ui.components.isNarrow
import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AlarmOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Snooze
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WbTwilight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.Alarm
import com.deskling.core.AlarmMath
import com.deskling.ui.components.DeskSheet
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.GlassCard
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.components.WheelPicker
import com.deskling.ui.components.rememberNow
import com.deskling.ui.components.shortTime
import com.deskling.ui.theme.LocalLook
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AlarmsPanel(vm: DeskViewModel) {
    val alarms by vm.stores.alarms.flow.collectAsStateWithLifecycle()
    val snooze by vm.stores.snooze.flow.collectAsStateWithLifecycle()
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val now = rememberNow(30_000)
    var editing by remember { mutableStateOf<Alarm?>(null) }
    val use24h = settings.use24h
    val sorted = alarms.sortedWith(compareBy({ it.hour }, { it.minute }))

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val portrait = maxHeight > maxWidth
        val summary: @Composable (Modifier) -> Unit = { m ->
            Column(m, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                DeskText("Alarms", size = 30.sp, weight = FontWeight.SemiBold)
                val next = AlarmMath.next(alarms, now)
                GlassCard(Modifier.fillMaxWidth()) {
                    Column {
                        SectionLabel("Next alarm")
                        if (next == null) {
                            DeskText("None set", size = 20.sp)
                        } else {
                            DeskText(
                                next.second.format(DateTimeFormatter.ofPattern("EEE", Locale.getDefault())) + " " + shortTime(next.second.toLocalTime(), use24h),
                                size = 26.sp, weight = FontWeight.Medium,
                            )
                            SubText("in " + untilText(Duration.between(now, next.second)), size = 14.sp)
                        }
                    }
                }
                snooze?.let { s ->
                    val at = Instant.ofEpochMilli(s.at).atZone(ZoneId.systemDefault()).toLocalTime()
                    GlassCard(Modifier.fillMaxWidth(), onClick = { vm.cancelSnooze() }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Snooze, null, tint = LocalLook.current.palette.accent)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                DeskText("Snoozed until " + shortTime(at, use24h), size = 15.sp, weight = FontWeight.Medium)
                                SubText("Tap to cancel the snooze", size = 12.sp)
                            }
                        }
                    }
                }
                PermissionCards()
                Button(
                    onClick = { editing = Alarm(vm.newAlarmId(), 7, 0, days = setOf(1, 2, 3, 4, 5)) },
                    colors = ButtonDefaults.buttonColors(containerColor = LocalLook.current.palette.accent),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text("New alarm", fontSize = 16.sp)
                }
            }
        }
        val list: @Composable (Modifier) -> Unit = { m ->
            if (sorted.isEmpty()) {
                Box(m, contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.AlarmOn, null, Modifier.size(56.dp), tint = LocalLook.current.palette.subtext)
                        Spacer(Modifier.height(10.dp))
                        DeskText("No alarms yet", size = 18.sp)
                        SubText("Alarms ring with a 15-minute sunrise glow on the screen first.", size = 13.sp, maxLines = 2)
                    }
                }
            } else {
                LazyColumn(m, verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
                    items(sorted, key = { it.id }) { a -> AlarmRow(a, use24h, onToggle = { vm.saveAlarm(a.copy(enabled = it)) }, onClick = { editing = a }) }
                }
            }
        }
        if (portrait) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                summary(Modifier.fillMaxWidth())
                list(Modifier.fillMaxWidth().weight(1f))
            }
        } else {
            Row(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                summary(Modifier.width(290.dp).fillMaxHeight().verticalScroll(rememberScrollState()))
                list(Modifier.weight(1f).fillMaxHeight())
            }
        }
        editing?.let { a ->
            AlarmEditor(
                alarm = a, isNew = alarms.none { it.id == a.id }, use24h = use24h,
                onSave = { vm.saveAlarm(it); editing = null },
                onDelete = { vm.deleteAlarm(a.id); editing = null },
                onClose = { editing = null },
            )
        }
    }
}

private fun untilText(d: Duration): String {
    val mins = d.toMinutes().coerceAtLeast(0)
    val h = mins / 60
    val m = mins % 60
    return when {
        h >= 24 -> "${h / 24} d ${h % 24} h"
        h > 0 -> "$h h $m min"
        else -> "$m min"
    }
}

@Composable
private fun AlarmRow(a: Alarm, use24h: Boolean, onToggle: (Boolean) -> Unit, onClick: () -> Unit) {
    val look = LocalLook.current
    val p = look.palette
    val dim = if (a.enabled) 1f else 0.45f
    GlassCard(Modifier.fillMaxWidth(), onClick = onClick, padding = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val ct = com.deskling.ui.components.clockText(a.time, use24h)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(ct.hhmm, fontSize = 44.sp, fontFamily = look.theme.clockFont, fontWeight = FontWeight.Light, color = p.text.copy(alpha = dim), lineHeight = 44.sp)
                if (ct.suffix.isNotEmpty()) Text(" " + ct.suffix, fontSize = 16.sp, color = p.subtext.copy(alpha = dim), modifier = Modifier.padding(bottom = 6.dp))
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                DeskText(a.label.ifBlank { "Alarm" }, size = 16.sp, weight = FontWeight.Medium, color = p.text.copy(alpha = dim))
                SubText(AlarmMath.describeDays(a.days), size = 13.sp)
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (a.sunrise) Feature(Icons.Rounded.WbTwilight, "Sunrise")
                    if (a.gentle) Feature(Icons.Rounded.VolumeUp, "Gentle")
                }
            }
            Switch(
                checked = a.enabled, onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(checkedTrackColor = p.accent),
            )
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, text: String) {
    val p = LocalLook.current.palette
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(14.dp), tint = p.subtext)
        Spacer(Modifier.width(4.dp))
        SubText(text, size = 12.sp)
    }
}

/** Cards that appear only when Android would otherwise stop an alarm from showing. */
@Composable
private fun PermissionCards() {
    if (LocalInspectionMode.current) return
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val notifyLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val needNotify = tick >= 0 && Build.VERSION.SDK_INT >= 33 &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    val needFullScreen = tick >= 0 && Build.VERSION.SDK_INT >= 34 &&
        !context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
    if (needNotify) {
        GlassCard(Modifier.fillMaxWidth(), onClick = { notifyLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, tint = Color(0xFFFFB74D))
                Spacer(Modifier.width(10.dp))
                Column { DeskText("Allow notifications", size = 15.sp, weight = FontWeight.Medium); SubText("So alarms can ring over anything", size = 12.sp) }
            }
        }
    } else if (needFullScreen) {
        GlassCard(Modifier.fillMaxWidth(), onClick = {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + context.packageName)))
            }
        }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.NotificationsActive, null, tint = Color(0xFFFFB74D))
                Spacer(Modifier.width(10.dp))
                Column { DeskText("Allow full-screen alarms", size = 15.sp, weight = FontWeight.Medium); SubText("Lets the alarm fill the screen", size = 12.sp) }
            }
        }
    }
}

// ----------------------------------------------------------------------------- editor

@Composable
private fun AlarmEditor(alarm: Alarm, isNew: Boolean, use24h: Boolean, onSave: (Alarm) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val look = LocalLook.current
    val p = look.palette
    var hour by remember { mutableIntStateOf(alarm.hour) }
    var minute by remember { mutableIntStateOf(alarm.minute) }
    var days by remember { mutableStateOf(alarm.days) }
    var label by remember { mutableStateOf(alarm.label) }
    var sunrise by remember { mutableStateOf(alarm.sunrise) }
    var gentle by remember { mutableStateOf(alarm.gentle) }
    var snoozeMin by remember { mutableIntStateOf(alarm.snoozeMinutes) }
    val now = rememberNow(30_000)
    val draft = alarm.copy(hour = hour, minute = minute, days = days, label = label.trim(), sunrise = sunrise, gentle = gentle, snoozeMinutes = snoozeMin, enabled = true)

    val narrow = isNarrow()
    val saveRow: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!isNew) TextButton(onClick = onDelete) { Text("Delete", color = Color(0xFFE57373)) }
            Button(onClick = { onSave(draft) }, colors = ButtonDefaults.buttonColors(containerColor = p.accent)) { Text("Save", fontSize = 16.sp) }
        }
    }
    DeskSheet(if (isNew) "New alarm" else "Edit alarm", onClose, actions = { if (narrow) saveRow() }) {
        SplitOrStack(narrow, firstWidth = 260.dp, gap = 28.dp, first = { m ->
            // time
            Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (use24h) {
                        WheelPicker(24, alarm.hour, { "%02d".format(it) }, { hour = it }, Modifier.width(84.dp))
                    } else {
                        // 12-hour wheel; index 0..11 maps to 12, 1, ... 11 and keeps AM/PM from the current hour.
                        WheelPicker(12, alarm.hour % 12, { if (it == 0) "12" else "$it" }, { hour = it + if (hour >= 12) 12 else 0 }, Modifier.width(84.dp))
                    }
                    Text(":", fontSize = 34.sp, fontFamily = look.theme.clockFont, color = p.text)
                    WheelPicker(60, alarm.minute, { "%02d".format(it) }, { minute = it }, Modifier.width(84.dp))
                    if (!use24h) {
                        Column(Modifier.padding(start = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Choice("AM", hour < 12) { if (hour >= 12) hour -= 12 }
                            Choice("PM", hour >= 12) { if (hour < 12) hour += 12 }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                val ring = AlarmMath.nextTrigger(draft, now)
                SubText(ring?.let { "Rings in " + untilText(Duration.between(now, it)) } ?: "", size = 13.sp)
                if (!narrow) {
                    Spacer(Modifier.weight(1f))
                    saveRow()
                }
            }
        }, second = { m ->
            // options
            Column(if (narrow) m else m.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (narrow) Arrangement.SpaceBetween else Arrangement.spacedBy(6.dp)) {
                    val names = listOf("M", "T", "W", "T", "F", "S", "S")
                    for (d in 1..7) {
                        val on = d in days
                        Box(
                            Modifier.size(if (narrow) 36.dp else 38.dp).clip(CircleShape).background(if (on) p.accent else p.text.copy(alpha = 0.07f))
                                .clickable { days = if (on) days - d else days + d },
                            contentAlignment = Alignment.Center,
                        ) { DeskText(names[d - 1], size = 14.sp, weight = FontWeight.SemiBold, color = if (on) Color.White else p.text) }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Choice("Once", days.isEmpty()) { days = emptySet() }
                    Choice("Weekdays", days == setOf(1, 2, 3, 4, 5)) { days = setOf(1, 2, 3, 4, 5) }
                    Choice("Weekends", days == setOf(6, 7)) { days = setOf(6, 7) }
                    Choice("Every day", days.size == 7) { days = (1..7).toSet() }
                }
                FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SubText("Snooze", size = 14.sp, modifier = Modifier.width(64.dp))
                    for (m in listOf(5, 9, 10, 15)) Choice("$m min", snoozeMin == m) { snoozeMin = m }
                }
                OutlinedTextField(label, { label = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Label") }, singleLine = true)
                ToggleRow(Icons.Rounded.WbTwilight, "Sunrise glow", "Screen warms up for 15 minutes before", sunrise) { sunrise = it }
                ToggleRow(Icons.Rounded.VolumeUp, "Gentle volume", "Starts soft, grows over a minute", gentle) { gentle = it }
            }
        })
    }
}

@Composable
fun Choice(text: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalLook.current.palette
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (selected) p.accent else p.text.copy(alpha = 0.07f))
            .border(1.dp, if (selected) p.accent else Color.Transparent, RoundedCornerShape(50))
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    ) { DeskText(text, size = 13.sp, weight = FontWeight.Medium, color = if (selected) Color.White else p.text) }
}

@Composable
private fun ToggleRow(icon: ImageVector, title: String, sub: String, value: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalLook.current.palette
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }, verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = p.accent)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            DeskText(title, size = 15.sp, weight = FontWeight.Medium)
            SubText(sub, size = 12.sp)
        }
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent))
    }
}
