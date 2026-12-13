package com.deskling.ui.focus

import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.DeskViewModel
import com.deskling.core.FocusMath
import com.deskling.core.FocusPhase
import com.deskling.core.Mood
import com.deskling.focus.Soundscape
import com.deskling.pet.PetFigure
import com.deskling.ui.alarms.Choice
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.GlassCard
import com.deskling.ui.components.SectionLabel
import com.deskling.ui.components.SubText
import com.deskling.ui.components.rememberNow
import com.deskling.ui.components.rememberNowMs
import com.deskling.ui.components.shortTime
import com.deskling.ui.theme.LocalLook
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FocusPanel(vm: DeskViewModel) {
    val timer by vm.stores.focusTimer.flow.collectAsStateWithLifecycle()
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val log by vm.stores.focusLog.flow.collectAsStateWithLifecycle()
    val pet by vm.stores.pet.flow.collectAsStateWithLifecycle()
    val nowMs by rememberNowMs(250)
    val look = LocalLook.current
    val p = look.palette

    LaunchedEffect(settings.focusMinutes, settings.shortBreakMinutes, settings.longBreakMinutes) { vm.syncIdleTimer() }

    val remaining = if (timer.running) (timer.endsAt - nowMs).coerceAtLeast(0) else timer.remainingMs
    val total = timer.phaseTotalMs.coerceAtLeast(1)
    val fraction by animateFloatAsState(1f - remaining.toFloat() / total, tween(600), label = "ring")
    val onBreak = timer.phase != FocusPhase.FOCUS
    val ringColors = if (onBreak) listOf(Color(0xFF5EE6A8), Color(0xFF3FB8F5)) else listOf(p.accent, p.accent2)
    val today = rememberNow(60_000).toLocalDate()
    val sessionsToday = FocusMath.sessionsOn(log, today, ZoneId.systemDefault())

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val portrait = maxHeight > maxWidth
        val timerBlock: @Composable (Modifier) -> Unit = { m ->
            Row(m, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(if (portrait) 280.dp else 262.dp), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val stroke = size.minDimension * 0.055f
                            val inset = stroke / 2 + 8f
                            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                            drawArc(p.text.copy(alpha = 0.08f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                            // tick marks every minute of the phase, up to 60
                            val ticks = (total / 60_000L).toInt().coerceIn(1, 60)
                            val r = arcSize.width / 2
                            for (i in 0 until ticks) {
                                val a = Math.toRadians(-90.0 + i * 360.0 / ticks)
                                val c = Offset(size.width / 2, size.height / 2)
                                val o = Offset((cos(a) * (r - stroke * 1.2f)).toFloat(), (sin(a) * (r - stroke * 1.2f)).toFloat())
                                drawCircle(p.text.copy(alpha = 0.12f), stroke * 0.09f, c + o)
                            }
                            rotate(-90f) {
                                drawArc(
                                    Brush.sweepGradient(ringColors + ringColors.first()), 0f, 360f * fraction.coerceIn(0f, 1f), false,
                                    Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round),
                                )
                            }
                            // a glowing bead at the tip
                            val a = Math.toRadians(-90.0 + 360.0 * fraction.coerceIn(0f, 1f))
                            val tip = Offset(size.width / 2 + (cos(a) * r).toFloat(), size.height / 2 + (sin(a) * r).toFloat())
                            drawCircle(Brush.radialGradient(listOf(ringColors.last().copy(alpha = 0.6f), Color.Transparent), tip, stroke * 1.6f), stroke * 1.6f, tip)
                            drawCircle(Color.White, stroke * 0.32f, tip)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            DeskText(timer.phase.label.uppercase(), size = 13.sp, weight = FontWeight.SemiBold, color = if (onBreak) Color(0xFF5EE6A8) else p.accent)
                            val mm = remaining / 60_000
                            val ss = (remaining / 1000) % 60
                            Text("%02d:%02d".format(mm, ss), fontSize = 64.sp, fontFamily = look.theme.clockFont, fontWeight = FontWeight.Light, color = p.text)
                            if (timer.running) {
                                val end = Instant.ofEpochMilli(timer.endsAt).atZone(ZoneId.systemDefault()).toLocalTime()
                                SubText("until " + shortTime(end, settings.use24h), size = 13.sp)
                            } else SubText(if (remaining == total) "ready" else "paused", size = 13.sp)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        RoundButton(Icons.Rounded.RestartAlt, "Reset", 48) { vm.focusReset() }
                        RoundButton(if (timer.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (timer.running) "Pause" else "Start", 68, primary = true) {
                            if (timer.running) vm.focusPause() else vm.focusStart()
                        }
                        RoundButton(Icons.Rounded.SkipNext, "Skip", 48) { vm.focusSkip() }
                    }
                }
                if (pet.adopted && !portrait) {
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.width(150.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(150.dp, 120.dp)) {
                            val mood = if (timer.running && !onBreak) Mood.FOCUS_BUDDY else if (onBreak) Mood.HAPPY else Mood.CONTENT
                            PetFigure(pet, mood, Modifier.fillMaxSize(), showParticles = false)
                        }
                        val reward = settings.focusMinutes * 2
                        SubText(
                            if (timer.running && !onBreak) "${pet.name} is focusing with you" else "Finish one: +$reward XP for ${pet.name}",
                            size = 12.sp, maxLines = 2, align = TextAlign.Center,
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            val inCycle = sessionsToday % 4
                            for (i in 0 until 4) Box(Modifier.size(9.dp).clip(CircleShape).background(if (i < inCycle) p.accent else p.text.copy(alpha = 0.15f)))
                        }
                        SubText("$sessionsToday today", size = 12.sp)
                    }
                }
            }
        }
        val side: @Composable (Modifier) -> Unit = { m ->
            Column(m.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SoundCard(vm)
                LengthCard(settings.focusMinutes, settings.shortBreakMinutes) { f, b ->
                    vm.updateSettings { it.copy(focusMinutes = f, shortBreakMinutes = b, longBreakMinutes = b * 3) }
                }
                WeekCard(FocusMath.weekMinutes(log, today, ZoneId.systemDefault()), today.dayOfWeek.value - 1)
            }
        }
        if (portrait) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                timerBlock(Modifier.fillMaxWidth())
                side(Modifier.fillMaxWidth().weight(1f))
            }
        } else {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                timerBlock(Modifier.weight(1f).fillMaxHeight())
                side(Modifier.width(330.dp).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, sizeDp: Int, primary: Boolean = false, onClick: () -> Unit) {
    val p = LocalLook.current.palette
    Box(
        Modifier.size(sizeDp.dp).clip(CircleShape)
            .background(if (primary) Brush.linearGradient(listOf(p.accent, p.accent2)) else Brush.linearGradient(listOf(p.text.copy(alpha = 0.08f), p.text.copy(alpha = 0.08f))))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, Modifier.size((sizeDp * 0.48f).dp), tint = if (primary) Color.White else p.text)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundCard(vm: DeskViewModel) {
    val settings by vm.stores.settings.flow.collectAsStateWithLifecycle()
    val p = LocalLook.current.palette
    var volume by remember(settings.soundVolume) { mutableFloatStateOf(settings.soundVolume) }
    GlassCard(Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("Sound while focusing", Modifier.weight(1f))
                if (settings.focusSound != "none") {
                    Row(
                        Modifier.clip(CircleShape).clickable { vm.toggleSoundPreview() }.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (vm.soundPreview) Icons.Rounded.Stop else Icons.Rounded.Headphones, null, Modifier.size(16.dp), tint = p.accent)
                        Spacer(Modifier.width(4.dp))
                        DeskText(if (vm.soundPreview) "Stop" else "Listen", size = 12.sp, color = p.accent)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((kind, name) in Soundscape.KINDS) Choice(name, settings.focusSound == kind) { vm.setSound(kind, volume) }
            }
            if (settings.focusSound != "none") {
                Slider(
                    value = volume, onValueChange = { volume = it }, onValueChangeFinished = { vm.setSound(settings.focusSound, volume) },
                    modifier = Modifier.height(32.dp),
                    colors = SliderDefaults.colors(thumbColor = p.accent, activeTrackColor = p.accent),
                )
            }
        }
    }
}

@Composable
private fun LengthCard(focus: Int, rest: Int, onPick: (Int, Int) -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Column {
            SectionLabel("Length")
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for ((f, b) in listOf(15 to 3, 25 to 5, 45 to 10, 60 to 10)) Choice("$f / $b", focus == f && rest == b) { onPick(f, b) }
            }
        }
    }
}

@Composable
private fun WeekCard(minutes: IntArray, todayIdx: Int) {
    val p = LocalLook.current.palette
    val totalMin = minutes.sum()
    GlassCard(Modifier.fillMaxWidth()) {
        Column {
            Row(verticalAlignment = Alignment.Bottom) {
                SectionLabel("This week", Modifier.weight(1f))
                DeskText(if (totalMin >= 60) "${totalMin / 60} h ${totalMin % 60} m" else "$totalMin min", size = 14.sp, weight = FontWeight.Medium)
            }
            val max = (minutes.maxOrNull() ?: 0).coerceAtLeast(30)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                val names = listOf("M", "T", "W", "T", "F", "S", "S")
                for (i in 0 until 7) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val h = (minutes[i].toFloat() / max).coerceIn(0f, 1f)
                        Box(Modifier.width(22.dp).height(48.dp), contentAlignment = Alignment.BottomCenter) {
                            Box(
                                Modifier.fillMaxWidth().fillMaxHeight(h.coerceAtLeast(0.04f)).clip(CircleShape)
                                    .background(
                                        if (i == todayIdx) Brush.verticalGradient(listOf(p.accent2, p.accent))
                                        else Brush.verticalGradient(listOf(p.accent.copy(alpha = 0.35f), p.accent.copy(alpha = 0.35f))),
                                    ),
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        DeskText(names[i], size = 11.sp, color = if (i == todayIdx) p.text else p.subtext, weight = if (i == todayIdx) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}
