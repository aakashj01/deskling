package com.deskling.pet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.deskling.core.LifeStage
import com.deskling.core.Mood
import com.deskling.core.PetEngine
import com.deskling.core.PetState
import com.deskling.ui.components.LocalStillFrames
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

enum class PetAction { NONE, HOP, PURR, EAT, POUNCE }

/** How long one full stride takes. Walking speeds are set from this so the feet don't skate. */
const val STRIDE_MS = 640

/**
 * Ground covered in one second by a pet whose box is [boxHeight] tall: about one stride's length
 * (a third of its size) per [STRIDE_MS].
 */
fun walkSpeed(boxHeight: Float, stage: com.deskling.core.LifeStage): Float {
    val scale = when (stage) { com.deskling.core.LifeStage.BABY -> 0.72f; com.deskling.core.LifeStage.YOUNG -> 0.86f; com.deskling.core.LifeStage.GROWN -> 1f }
    return boxHeight * scale * 0.34f * 1000f / STRIDE_MS
}

fun poseFor(mood: Mood, action: PetAction, awake: Boolean, walking: Boolean = false): Pose = when {
    walking -> Pose.WALK
    action == PetAction.EAT -> Pose.EAT
    action == PetAction.POUNCE -> Pose.POUNCE
    action == PetAction.HOP || action == PetAction.PURR -> Pose.SIT
    mood == Mood.SLEEPING && !awake -> Pose.SLEEP
    mood == Mood.SLEEPY || mood == Mood.BORED || mood == Mood.FOCUS_BUDDY || mood == Mood.SUNBATHING -> Pose.LOAF
    else -> Pose.SIT
}

/** Whether this mood leaves the pet in the mood to wander about (not dozing, sunbathing or keeping you company). */
fun wandersIn(mood: Mood): Boolean = poseFor(mood, PetAction.NONE, awake = false) == Pose.SIT

/**
 * The living, breathing pet: idles, blinks, wags, follows your finger with its eyes, and
 * reacts to [action] each time [actionKey] changes. While [walking] it gets up on its four
 * legs and walks the way it is [facing] (-1 left, 1 right); bunnies hop.
 */
@Composable
fun PetFigure(
    pet: PetState,
    mood: Mood,
    modifier: Modifier = Modifier,
    action: PetAction = PetAction.NONE,
    actionKey: Int = 0,
    lookTarget: Offset? = null,
    awake: Boolean = false,
    stageOverride: LifeStage? = null,
    showParticles: Boolean = true,
    walking: Boolean = false,
    facing: Float = 0f,
    onAnchors: ((PetAnchors) -> Unit)? = null,
) {
    val still = LocalStillFrames.current
    val stage = stageOverride ?: PetEngine.stage(PetEngine.level(pet.xp))
    val pose = poseFor(mood, action, awake, walking)
    val happy = mood == Mood.HAPPY || mood == Mood.CELEBRATING || action == PetAction.PURR

    val loop = rememberInfiniteTransition(label = "pet")
    val breathe by if (still) remember { mutableStateOf(0.3f) } else loop.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(if (pose == Pose.SLEEP) 2600 else 1700, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "breathe",
    )
    val tail by if (still) remember { mutableStateOf(0.4f) } else loop.animateFloat(
        -1f, 1f, infiniteRepeatable(tween(if (happy) 420 else if (pose == Pose.SLEEP) 4000 else 1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "tail",
    )
    val particlePhase by if (still) remember { mutableStateOf(0.35f) } else loop.animateFloat(
        0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "particles",
    )
    // One full stride (all four feet) per cycle while walking.
    val gait by if (still) remember { mutableStateOf(0.15f) } else loop.animateFloat(
        0f, 1f, infiniteRepeatable(tween(STRIDE_MS, easing = LinearEasing)), label = "gait",
    )

    val blink = remember { Animatable(0f) }
    val ear = remember { Animatable(0f) }
    val hop = remember { Animatable(0f) }
    val glanceX = remember { Animatable(0f) }
    val glanceY = remember { Animatable(0f) }
    val tilt = remember { Animatable(0f) }
    val chew = remember { Animatable(0f) }
    val hearts = remember { Animatable(1f) }

    if (!still) {
        LaunchedEffect(Unit) {
            val rnd = Random(System.nanoTime())
            while (true) {
                delay(1800L + rnd.nextLong(4200))
                blink.animateTo(1f, tween(70)); blink.animateTo(0f, tween(110))
                if (rnd.nextFloat() < 0.25f) { delay(140); blink.animateTo(1f, tween(70)); blink.animateTo(0f, tween(110)) }
            }
        }
        LaunchedEffect(Unit) {
            val rnd = Random(System.nanoTime() + 1)
            while (true) {
                delay(3000L + rnd.nextLong(7000))
                ear.animateTo(1f, tween(90)); ear.animateTo(0f, tween(220))
            }
        }
        LaunchedEffect(mood) {
            val rnd = Random(System.nanoTime() + 2)
            while (true) {
                val (tx, ty) = when (mood) {
                    Mood.RAINY, Mood.SNOWY -> -0.9f to -0.7f
                    Mood.FOCUS_BUDDY -> 0.6f to 0.5f
                    Mood.BORED -> (rnd.nextFloat() - 0.5f) to 0.8f
                    else -> (rnd.nextFloat() * 2 - 1) * 0.9f to (rnd.nextFloat() * 2 - 1) * 0.5f
                }
                glanceX.animateTo(tx, tween(380)); glanceY.animateTo(ty, tween(380))
                if (mood == Mood.CONTENT && rnd.nextFloat() < 0.3f) { tilt.animateTo(if (rnd.nextBoolean()) 1f else -1f, tween(500)); delay(1400); tilt.animateTo(0f, tween(500)) }
                delay(2200L + rnd.nextLong(3500))
            }
        }
        LaunchedEffect(actionKey) {
            if (actionKey == 0) return@LaunchedEffect
            when (action) {
                PetAction.HOP, PetAction.POUNCE -> {
                    hop.animateTo(1f, tween(180, easing = FastOutSlowInEasing)); hop.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
                    hop.animateTo(0.35f, tween(140)); hop.animateTo(0f, tween(180))
                }
                PetAction.PURR -> { hearts.snapTo(0f); hearts.animateTo(1f, tween(1600, easing = LinearEasing)) }
                PetAction.EAT -> repeat(5) { chew.animateTo(1f, tween(150)); chew.animateTo(0f, tween(150)) }
                PetAction.NONE -> {}
            }
        }
        LaunchedEffect(mood) {
            if (mood == Mood.CELEBRATING) while (true) {
                hop.animateTo(1f, tween(220)); hop.animateTo(0f, tween(260)); delay(250)
            }
        }
    }

    val lookTargetState = remember { mutableStateOf<Offset?>(null) }
    lookTargetState.value = lookTarget
    val anchorsState = remember { mutableStateOf<PetAnchors?>(null) }
    val followX by animateFloatAsState(
        lookTarget?.let { t -> anchorsState.value?.let { a -> ((t.x - a.head.x) / (a.headRadius * 4)).coerceIn(-1f, 1f) } } ?: glanceX.value, tween(120), label = "fx",
    )
    val followY by animateFloatAsState(
        lookTarget?.let { t -> anchorsState.value?.let { a -> ((t.y - a.head.y) / (a.headRadius * 4)).coerceIn(-1f, 1f) } } ?: glanceY.value, tween(120), label = "fy",
    )

    val raster = remember { PetRaster() }
    Canvas(modifier.fillMaxSize()) {
        val frame = PetFrame(
            species = pet.species, stage = stage, pose = pose, equipped = pet.equipped,
            blink = if (pose == Pose.SLEEP) 1f else blink.value,
            breathe = breathe, tail = tail, earTwitch = ear.value,
            lookX = followX, lookY = followY, hop = hop.value,
            happyEyes = happy || (mood == Mood.SUNBATHING),
            sleepyEyes = mood == Mood.SLEEPY || mood == Mood.BORED,
            mouthOpen = when { action == PetAction.EAT -> chew.value; happy -> 0.35f; else -> 0f },
            blush = if (happy) 1f else 0f,
            tilt = tilt.value,
            facing = if (walking) facing else 0f,
            gait = gait,
        )
        val anchors = raster.paint(this) { drawPet(frame, Rect(Offset.Zero, size)) } ?: return@Canvas
        val prev = anchorsState.value
        if (prev == null || (prev.head - anchors.head).getDistance() > 6f || kotlin.math.abs(prev.headRadius - anchors.headRadius) > 2f) {
            anchorsState.value = anchors; onAnchors?.invoke(anchors)
        }
        if (showParticles) {
            if (pose == Pose.SLEEP) drawZzz(anchors, particlePhase)
            if (hearts.value < 1f) drawHearts(anchors, hearts.value)
            if (mood == Mood.CELEBRATING) drawSparkles(anchors, particlePhase)
        }
    }
}

private fun DrawScope.drawZzz(a: PetAnchors, phase: Float) {
    for (i in 0 until 3) {
        val t = (phase + i / 3f) % 1f
        val s = a.headRadius * (0.25f + 0.25f * t)
        val x = a.head.x + a.headRadius * (0.6f + t * 1.0f)
        val y = a.head.y - a.headRadius * (0.6f + t * 1.8f)
        val p = Path().apply { moveTo(x, y); lineTo(x + s, y); lineTo(x, y + s); lineTo(x + s, y + s) }
        drawPath(p, Color.White.copy(alpha = (1f - t) * 0.85f), style = Stroke(s * 0.18f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

fun heartPath(center: Offset, s: Float): Path = Path().apply {
    moveTo(center.x, center.y + s * 0.35f)
    cubicTo(center.x - s * 1.1f, center.y - s * 0.3f, center.x - s * 0.45f, center.y - s * 1.05f, center.x, center.y - s * 0.45f)
    cubicTo(center.x + s * 0.45f, center.y - s * 1.05f, center.x + s * 1.1f, center.y - s * 0.3f, center.x, center.y + s * 0.35f)
    close()
}

private fun DrawScope.drawHearts(a: PetAnchors, t: Float) {
    val rnd = Random(4)
    for (i in 0 until 5) {
        val delayT = i * 0.12f
        val lt = ((t - delayT) / (1f - delayT)).coerceIn(0f, 1f)
        if (lt <= 0f) continue
        val x = a.head.x + (rnd.nextFloat() - 0.5f) * a.headRadius * 2.4f + sin(lt * 6f + i) * a.headRadius * 0.15f
        val y = a.head.y - a.headRadius * (0.8f + lt * 2.2f)
        val s = a.headRadius * (0.22f + 0.1f * rnd.nextFloat())
        drawPath(heartPath(Offset(x, y), s), Color(0xFFFF5C8A).copy(alpha = (1f - lt) * 0.95f))
    }
}

private fun DrawScope.drawSparkles(a: PetAnchors, phase: Float) {
    val rnd = Random(8)
    for (i in 0 until 9) {
        val ang = rnd.nextFloat() * 2 * PI.toFloat()
        val dist = a.headRadius * (1.4f + rnd.nextFloat() * 1.4f)
        val tw = ((sin((phase * 2 * PI + i).toDouble()) + 1) / 2).toFloat()
        val c = Offset(a.head.x + kotlin.math.cos(ang) * dist, a.head.y + sin(ang) * dist * 0.8f)
        val s = a.headRadius * 0.16f * (0.4f + tw)
        val star = Path().apply {
            moveTo(c.x, c.y - s); quadraticTo(c.x, c.y, c.x + s, c.y); quadraticTo(c.x, c.y, c.x, c.y + s)
            quadraticTo(c.x, c.y, c.x - s, c.y); quadraticTo(c.x, c.y, c.x, c.y - s); close()
        }
        drawPath(star, listOf(Color(0xFFFFE082), Color(0xFFFFFFFF), Color(0xFF80DEEA))[i % 3].copy(alpha = 0.4f + 0.6f * tw))
    }
}
