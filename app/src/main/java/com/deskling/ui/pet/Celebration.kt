package com.deskling.ui.pet

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deskling.DeskViewModel
import com.deskling.core.Mood
import com.deskling.core.PetEngine
import com.deskling.core.PetState
import com.deskling.pet.PetFigure
import com.deskling.ui.components.DeskText
import com.deskling.ui.components.LocalStillFrames
import com.deskling.ui.components.SubText
import com.deskling.ui.theme.LocalLook
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class Banner(val id: Long, val title: String, val body: String, val pet: PetState?, val badge: Boolean)
private data class Toast(val id: Long, val text: String)

/**
 * Celebrates the pet's milestones wherever you are in the app: a banner with confetti for a new
 * level, life stage or badge, and a quiet toast for coins and XP.
 */
@Composable
fun CelebrationOverlay(vm: DeskViewModel) {
    val banners = remember { mutableStateListOf<Banner>() }
    var toast by remember { mutableStateOf<Toast?>(null) }
    var seq by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        vm.petResults.collect { r ->
            val s = r.state
            val level = PetEngine.level(s.xp)
            when {
                r.newStage != null -> banners += Banner(++seq, "${s.name} grew up!", "Now a ${r.newStage!!.label.lowercase()} ${s.species.label.lowercase()} · level $level", s, false)
                r.leveledUp -> banners += Banner(++seq, "Level $level!", "${s.name} is growing. Keep it up.", s, false)
            }
            for (b in r.newBadges) banners += Banner(++seq, "Badge: ${b.name}", b.description, null, true)
            val gains = buildList {
                if (r.xpGained >= 3) add("+${r.xpGained} XP")
                if (r.coinsGained > 0) add("+${r.coinsGained} coins")
            }.joinToString("   ")
            val text = listOfNotNull(r.note, gains.ifBlank { null }).joinToString("  ·  ")
            if (text.isNotBlank()) toast = Toast(++seq, text)
        }
    }

    val current = banners.firstOrNull()
    if (current != null) {
        LaunchedEffect(current.id) { delay(4_800); banners.remove(current) }
        BannerView(current) { banners.remove(current) }
    }

    val t = toast
    LaunchedEffect(t?.id) { if (t != null) { delay(3_200); if (toast?.id == t.id) toast = null } }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = t != null && current == null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            val p = LocalLook.current.palette
            Row(
                Modifier.padding(bottom = 46.dp).clip(RoundedCornerShape(50))
                    .background(if (p.isLight) Color(0xF2FFFFFF) else Color(0xE61B1D2A))
                    .border(1.dp, p.accent.copy(alpha = 0.4f), RoundedCornerShape(50))
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoinGlyph(Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                DeskText(t?.text ?: "", size = 15.sp, weight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun BannerView(b: Banner, onDismiss: () -> Unit) {
    val p = LocalLook.current.palette
    Box(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss),
        contentAlignment = Alignment.TopCenter,
    ) {
        Confetti(b.id)
        Row(
            Modifier.padding(top = 36.dp).widthIn(max = 560.dp).clip(RoundedCornerShape(28.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF2B1B4A), Color(0xFF14233F))))
                .border(1.5.dp, Brush.linearGradient(listOf(Color(0xFFFFD36E), p.accent)), RoundedCornerShape(28.dp))
                .padding(horizontal = 22.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(86.dp)) {
                if (b.pet != null) PetFigure(b.pet, Mood.CELEBRATING, Modifier.fillMaxSize(), showParticles = false)
                else Medal(true, Modifier.fillMaxSize().padding(8.dp))
            }
            Column {
                DeskText(b.title, size = 24.sp, weight = FontWeight.SemiBold, color = Color(0xFFFFE7A8))
                SubText(b.body, size = 14.sp, maxLines = 2)
            }
        }
    }
}

@Composable
private fun Confetti(seed: Long) {
    val still = LocalStillFrames.current
    val t = remember(seed) { Animatable(if (still) 0.35f else 0f) }
    LaunchedEffect(seed) { if (!still) t.animateTo(1f, tween(4_600, easing = LinearEasing)) }
    val colors = listOf(Color(0xFFFFD36E), Color(0xFFFF6F91), Color(0xFF6EE7F9), Color(0xFF9B8CFF), Color(0xFF7CF29C), Color(0xFFFF9F43))
    val bits = remember(seed) {
        val r = Random(seed)
        List(90) { floatArrayOf(r.nextFloat(), r.nextFloat() * 0.35f, 0.6f + r.nextFloat() * 0.8f, r.nextFloat() * 360f, r.nextFloat() * 6f, r.nextInt(colors.size).toFloat()) }
    }
    Canvas(Modifier.fillMaxSize()) {
        val time = t.value
        val fade = if (time > 0.8f) (1f - time) / 0.2f else 1f
        for (b in bits) {
            val (x0, delayF, speed, rot, wobble, ci) = Bits(b)
            val local = ((time - delayF) / (1f - delayF)).coerceIn(0f, 1f)
            if (local <= 0f) continue
            val y = -20f + local * speed * size.height * 1.1f
            val x = x0 * size.width + sin((local * 6 + wobble) * PI).toFloat() * 24f
            rotate(rot + local * 540f, Offset(x, y)) {
                drawRect(colors[ci.toInt()].copy(alpha = fade), Offset(x - 5f, y - 3f), Size(10f, 6f))
            }
        }
    }
}

private class Bits(val a: FloatArray) {
    operator fun component1() = a[0]
    operator fun component2() = a[1]
    operator fun component3() = a[2]
    operator fun component4() = a[3]
    operator fun component5() = a[4]
    operator fun component6() = a[5]
}
