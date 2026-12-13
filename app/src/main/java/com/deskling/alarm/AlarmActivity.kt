package com.deskling.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.deskling.ambient.WaveDetector
import com.deskling.core.AmbientMode
import com.deskling.core.Mood
import com.deskling.core.PetState
import com.deskling.desk
import com.deskling.pet.PetAction
import com.deskling.pet.PetFigure
import com.deskling.ui.components.LocalStillFrames
import com.deskling.ui.components.clockText
import com.deskling.ui.components.rememberNow
import com.deskling.ui.deskTypography
import com.deskling.ui.theme.DeskLook
import com.deskling.ui.theme.LocalLook
import com.deskling.ui.theme.Themes
import com.deskling.ui.theme.materialScheme
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Full-screen ringing alarm: big time, your pet waking up, and two big buttons. */
class AlarmActivity : ComponentActivity() {
    companion object {
        const val ACTION_FINISH = "com.deskling.alarm.FINISH"
    }

    private val finisher = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) { finish() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply { screenBrightness = 0.8f }
        ContextCompat.registerReceiver(this, finisher, IntentFilter(ACTION_FINISH), ContextCompat.RECEIVER_NOT_EXPORTED)
        // You have to choose: snooze or get up.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() {} })

        val id = intent.getIntExtra(AlarmScheduler.EXTRA_ID, -1)
        val label = intent.getStringExtra(AlarmScheduler.EXTRA_LABEL) ?: ""
        val fromSnooze = intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)
        val app = desk

        setContent {
            val settings by app.stores.settings.flow.collectAsStateWithLifecycle()
            val pet by app.stores.pet.flow.collectAsStateWithLifecycle()
            val ringing by AlarmService.ringing.collectAsStateWithLifecycle()
            val alarms by app.stores.alarms.flow.collectAsStateWithLifecycle()
            // Closed elsewhere (notification button, auto-snooze): don't linger.
            LaunchedEffect(ringing) { if (ringing == null) { delay(1500); if (AlarmService.ringing.value == null) finish() } }
            val snoozeMin = alarms.firstOrNull { it.id == id }?.snoozeMinutes ?: 9
            val theme = Themes.byId(settings.themeId)
            val look = DeskLook(theme, AmbientMode.DAY, theme.day, settings.use24h, false, settings.fahrenheit)
            CompositionLocalProvider(LocalLook provides look, androidx.compose.ui.platform.LocalDensity provides com.deskling.ui.cappedFontScale(androidx.compose.ui.platform.LocalDensity.current)) {
                MaterialTheme(colorScheme = look.palette.materialScheme(), typography = deskTypography(look)) {
                    WaveDetector(enabled = settings.waveGesture) { AlarmActions.snooze(this, id, label); finish() }
                    AlarmScreen(
                        label = label, fromSnooze = fromSnooze, snoozeMinutes = snoozeMin, pet = pet, use24h = settings.use24h,
                        onSnooze = { AlarmActions.snooze(this, id, label); finish() },
                        onDismiss = { AlarmActions.dismiss(this, fromSnooze); finish() },
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(finisher) }
        super.onDestroy()
    }
}

@Composable
fun AlarmScreen(
    label: String,
    fromSnooze: Boolean,
    snoozeMinutes: Int,
    pet: PetState,
    use24h: Boolean,
    onSnooze: () -> Unit,
    onDismiss: () -> Unit,
) {
    val now = rememberNow(1000)
    val look = LocalLook.current
    val ct = clockText(now.toLocalTime(), use24h)
    val ink = Color(0xFF3A1D10)
    val still = LocalStillFrames.current
    var hopKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (!still) while (true) { delay(2600); hopKey++ } }

    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFFFFB27A), Color(0xFFFFD29A), Color(0xFFFFF1CF))),
        ),
    ) {
        // the sun, just over the horizon
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 0.dp).size(520.dp, 260.dp)
                .clip(RoundedCornerShape(topStart = 260.dp, topEnd = 260.dp))
                .background(Brush.radialGradient(listOf(Color(0xFFFFF7E0), Color(0xFFFFE08A).copy(alpha = 0.6f), Color.Transparent))),
        )
        BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 28.dp)) {
            val portrait = maxHeight > maxWidth
            val timeBlock: @Composable () -> Unit = {
                Column(horizontalAlignment = if (portrait) Alignment.CenterHorizontally else Alignment.Start) {
                    Text(
                        now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())),
                        color = ink.copy(alpha = 0.7f), fontSize = 20.sp, fontFamily = look.theme.uiFont,
                    )
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(ct.hhmm, color = ink, fontSize = 112.sp, fontFamily = look.theme.clockFont, fontWeight = FontWeight.Light, lineHeight = 112.sp)
                        if (ct.suffix.isNotEmpty()) Text(" " + ct.suffix, color = ink.copy(alpha = 0.7f), fontSize = 28.sp, fontFamily = look.theme.uiFont, modifier = Modifier.padding(bottom = 18.dp))
                    }
                    Text(label.ifBlank { "Good morning" }, color = ink, fontSize = 26.sp, fontWeight = FontWeight.Medium, fontFamily = look.theme.uiFont)
                }
            }
            val petBlock: @Composable (Modifier) -> Unit = { m ->
                if (pet.adopted) {
                    Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.75f)).padding(horizontal = 14.dp, vertical = 9.dp),
                        ) {
                            Text(
                                if (fromSnooze) "${pet.name} is up. Your turn!" else "Up now and ${pet.name} gets +30 XP",
                                color = ink, fontSize = 15.sp, fontFamily = look.theme.uiFont, textAlign = TextAlign.Center,
                            )
                        }
                        Box(Modifier.size(200.dp, 150.dp)) {
                            PetFigure(pet, Mood.HAPPY, Modifier.fillMaxSize(), action = PetAction.HOP, actionKey = hopKey, awake = true, showParticles = false)
                        }
                    }
                }
            }
            val buttons: @Composable (Modifier) -> Unit = { m ->
                Row(m, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Box(
                        Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(38.dp)).background(Color.White.copy(alpha = 0.45f))
                            .border(1.5.dp, ink.copy(alpha = 0.25f), RoundedCornerShape(38.dp)).clickable(onClick = onSnooze),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Snooze", color = ink, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, fontFamily = look.theme.uiFont)
                            Text("$snoozeMinutes min · or wave", color = ink.copy(alpha = 0.6f), fontSize = 13.sp, fontFamily = look.theme.uiFont)
                        }
                    }
                    Box(
                        Modifier.weight(1f).height(76.dp).clip(RoundedCornerShape(38.dp)).background(ink).clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("I'm up", color = Color(0xFFFFE9C2), fontSize = 24.sp, fontWeight = FontWeight.SemiBold, fontFamily = look.theme.uiFont)
                    }
                }
            }
            if (portrait) {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    timeBlock()
                    petBlock(Modifier)
                    buttons(Modifier.fillMaxWidth())
                }
            } else {
                Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                        timeBlock()
                        buttons(Modifier.widthIn(max = 520.dp).fillMaxWidth())
                    }
                    Spacer(Modifier.width(24.dp))
                    petBlock(Modifier.align(Alignment.CenterVertically))
                }
            }
        }
    }
}
