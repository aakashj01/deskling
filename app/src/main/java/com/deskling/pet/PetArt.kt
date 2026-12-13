package com.deskling.pet

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import com.deskling.core.LifeStage
import com.deskling.core.Slot
import com.deskling.core.Species
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

enum class Pose { SIT, LOAF, SLEEP, EAT, POUNCE, WALK }

/** Everything needed to draw one frame of the pet. */
data class PetFrame(
    val species: Species,
    val stage: LifeStage,
    val pose: Pose,
    val equipped: Map<Slot, String> = emptyMap(),
    /** 0 open .. 1 closed */
    val blink: Float = 0f,
    /** -1..1 breathing cycle */
    val breathe: Float = 0f,
    /** -1..1 tail sway */
    val tail: Float = 0f,
    /** 0..1 ear twitch */
    val earTwitch: Float = 0f,
    /** where the eyes look, -1..1 each axis */
    val lookX: Float = 0f,
    val lookY: Float = 0f,
    /** 0..1 jump height */
    val hop: Float = 0f,
    val happyEyes: Boolean = false,
    val sleepyEyes: Boolean = false,
    val mouthOpen: Float = 0f,
    val blush: Float = 0f,
    /** -1..1 head tilt */
    val tilt: Float = 0f,
    val facing: Float = 0f,
    /** Where a walking pet is in its stride, 0..1 (one full stride); used by [Pose.WALK]. */
    val gait: Float = 0f,
)

private class Coat(
    val base: Color, val shade: Color, val light: Color, val dark: Color,
    val innerEar: Color, val nose: Color, val iris: Color, val irisRim: Color,
    val pawsDark: Boolean, val slitPupil: Boolean,
)

private fun coat(s: Species) = when (s) {
    Species.CAT -> Coat(
        base = Color(0xFFF0A45E), shade = Color(0xFFC97538), light = Color(0xFFFFF0DE), dark = Color(0xFFB2612A),
        innerEar = Color(0xFFF4B3A6), nose = Color(0xFFE58A8A), iris = Color(0xFF8BCB5A), irisRim = Color(0xFF3F7A2A),
        pawsDark = false, slitPupil = true,
    )
    Species.FOX -> Coat(
        base = Color(0xFFEC7A31), shade = Color(0xFFB9501B), light = Color(0xFFFFF6EC), dark = Color(0xFF3B2A25),
        innerEar = Color(0xFFFFE3CF), nose = Color(0xFF2A1E1B), iris = Color(0xFFE9A93A), irisRim = Color(0xFF8A4F10),
        pawsDark = true, slitPupil = false,
    )
    Species.RED_PANDA -> Coat(
        base = Color(0xFFCB5A2C), shade = Color(0xFF8E3518), light = Color(0xFFFFF7EE), dark = Color(0xFF4A2014),
        innerEar = Color(0xFF3A1A10), nose = Color(0xFF231511), iris = Color(0xFF6B3B22), irisRim = Color(0xFF2B160C),
        pawsDark = true, slitPupil = false,
    )
    Species.SHIBA -> Coat(
        base = Color(0xFFDB8C48), shade = Color(0xFFAA6127), light = Color(0xFFFFF4E6), dark = Color(0xFF6E4020),
        innerEar = Color(0xFFFFE2CC), nose = Color(0xFF2A1E1B), iris = Color(0xFF7A4A22), irisRim = Color(0xFF3A2010),
        pawsDark = false, slitPupil = false,
    )
    Species.BUNNY -> Coat(
        base = Color(0xFFC4B6A9), shade = Color(0xFF8F8277), light = Color(0xFFFFFBF6), dark = Color(0xFF6F635A),
        innerEar = Color(0xFFF5B5BE), nose = Color(0xFFE48C9A), iris = Color(0xFF5A3A2A), irisRim = Color(0xFF241510),
        pawsDark = false, slitPupil = false,
    )
    Species.RACCOON -> Coat(
        base = Color(0xFF9C978F), shade = Color(0xFF68635C), light = Color(0xFFF4F2EE), dark = Color(0xFF2E2A27),
        innerEar = Color(0xFF4A4542), nose = Color(0xFF1E1A19), iris = Color(0xFF6B4A30), irisRim = Color(0xFF2A1A10),
        pawsDark = true, slitPupil = false,
    )
}

/** Species drawn with the long, pointed fox-style face. */
private fun Species.pointyFace() = this == Species.FOX || this == Species.SHIBA

/** Species with rounded ears instead of pointed ones. */
private fun Species.roundEars() = this == Species.RED_PANDA || this == Species.RACCOON || this == Species.BUNNY

private data class Proportions(val scale: Float, val head: Float, val eye: Float)

private fun props(stage: LifeStage) = when (stage) {
    LifeStage.BABY -> Proportions(0.72f, 1.18f, 1.28f)
    LifeStage.YOUNG -> Proportions(0.86f, 1.07f, 1.12f)
    LifeStage.GROWN -> Proportions(1f, 1f, 1f)
}

/** Anchor points (in canvas px) that the scene uses for hearts, bubbles etc. */
data class PetAnchors(val head: Offset, val headRadius: Float, val bodyCenter: Offset)

/**
 * Draws the pet into [area]: feet on the bottom edge, centred horizontally.
 * Painted with layered gradients and fur strokes for a soft, plush look.
 */
fun DrawScope.drawPet(f: PetFrame, area: Rect = Rect(Offset.Zero, size)): PetAnchors {
    val c = coat(f.species)
    val pr = props(f.stage)
    val u = area.height * pr.scale
    val ground = area.bottom - area.height * 0.03f - f.hop * area.height * 0.18f
    val cx = area.center.x
    if (f.pose == Pose.WALK) return drawWalk(f, c, pr, u, cx, area.bottom - area.height * 0.03f)
    // soft contact shadow (stays on the floor while hopping)
    val shadowW = when (f.pose) { Pose.SIT, Pose.EAT, Pose.POUNCE -> 0.62f; else -> 0.95f } * u * (1f - f.hop * 0.35f)
    drawOval(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent), Offset(cx, area.bottom - area.height * 0.02f), shadowW * 0.6f),
        topLeft = Offset(cx - shadowW / 2, area.bottom - area.height * 0.06f), size = Size(shadowW, area.height * 0.07f),
    )
    return when (f.pose) {
        Pose.SIT, Pose.EAT, Pose.POUNCE, Pose.WALK -> drawSitting(f, c, pr, u, cx, ground)
        Pose.LOAF, Pose.SLEEP -> drawLying(f, c, pr, u, cx, ground)
    }
}

// ----------------------------------------------------------------------------- sitting

private fun DrawScope.drawSitting(f: PetFrame, c: Coat, pr: Proportions, u: Float, cx: Float, ground: Float): PetAnchors {
    val breathe = 1f + 0.018f * f.breathe
    val bodyTop = ground - 0.52f * u * breathe
    val crouch = if (f.pose == Pose.POUNCE) 0.06f * u else 0f

    drawTail(f, c, u, Offset(cx + 0.2f * u, ground - 0.06f * u), sitting = true)

    // body
    val body = Path().apply {
        moveTo(cx, bodyTop + crouch)
        cubicTo(cx + 0.2f * u, bodyTop + crouch, cx + 0.31f * u, ground - 0.26f * u, cx + 0.27f * u, ground - 0.03f * u)
        quadraticTo(cx, ground + 0.03f * u, cx - 0.27f * u, ground - 0.03f * u)
        cubicTo(cx - 0.31f * u, ground - 0.26f * u, cx - 0.2f * u, bodyTop + crouch, cx, bodyTop + crouch)
        close()
    }
    drawPath(body, Brush.radialGradient(listOf(lerp(c.base, Color.White, 0.12f), c.base, c.shade), Offset(cx - 0.08f * u, ground - 0.36f * u), 0.5f * u))
    fuzz(body, cx, ground - 0.27f * u, 0.28f * u, 0.27f * u, c.shade, u, seed = 3, count = 46)

    // haunches
    for (side in listOf(-1f, 1f)) {
        drawOval(
            Brush.radialGradient(listOf(c.base, c.shade), Offset(cx + side * 0.2f * u, ground - 0.12f * u), 0.14f * u),
            topLeft = Offset(cx + side * 0.22f * u - 0.11f * u, ground - 0.19f * u), size = Size(0.22f * u, 0.18f * u),
        )
    }
    // chest / belly
    val chestColor = if (f.species == Species.RED_PANDA) c.dark else c.light
    drawOval(
        Brush.verticalGradient(listOf(chestColor.copy(alpha = 0.95f), chestColor.copy(alpha = 0.75f)), bodyTop, ground),
        topLeft = Offset(cx - 0.12f * u, bodyTop + 0.06f * u + crouch), size = Size(0.24f * u, 0.4f * u),
    )
    if (f.species == Species.CAT) { // tabby side stripes
        for (i in 0 until 3) {
            val y = ground - (0.18f + i * 0.09f) * u
            for (side in listOf(-1f, 1f)) {
                drawArc(c.dark.copy(alpha = 0.55f), if (side < 0) 150f else -30f, 60f, false,
                    topLeft = Offset(cx + side * 0.19f * u - 0.07f * u, y - 0.04f * u), size = Size(0.14f * u, 0.08f * u),
                    style = Stroke(0.018f * u, cap = StrokeCap.Round))
            }
        }
    }
    // front legs + paws
    val pawColor = if (c.pawsDark) c.dark else c.light
    for (side in listOf(-1f, 1f)) {
        val px = cx + side * 0.058f * u
        val top = ground - 0.3f * u + crouch
        // Tapered foreleg that grows out of the chest, slightly splayed.
        val leg = Path().apply {
            moveTo(px - 0.06f * u, top)
            cubicTo(px - 0.065f * u, top + 0.12f * u, px - 0.05f * u + side * 0.006f * u, ground - 0.1f * u, px - 0.046f * u + side * 0.01f * u, ground - 0.035f * u)
            lineTo(px + 0.046f * u + side * 0.01f * u, ground - 0.035f * u)
            cubicTo(px + 0.05f * u + side * 0.006f * u, ground - 0.1f * u, px + 0.065f * u, top + 0.12f * u, px + 0.06f * u, top)
            close()
        }
        val lower = if (c.pawsDark) c.dark else c.base
        drawPath(
            leg,
            Brush.verticalGradient(0f to c.base, 0.5f to c.base, 0.82f to lower, 1f to lower, startY = top, endY = ground),
        )
        // Shade on the outer edge so the two legs read as round, separate limbs.
        drawPath(
            leg,
            Brush.horizontalGradient(
                if (side < 0) listOf(c.shade.copy(alpha = 0.35f), Color.Transparent, Color.Transparent)
                else listOf(Color.Transparent, Color.Transparent, c.shade.copy(alpha = 0.35f)),
                startX = px - 0.065f * u, endX = px + 0.065f * u,
            ),
        )
        // Paw with a soft top highlight and toe lines.
        val pawC = Offset(px + side * 0.012f * u, ground - 0.032f * u)
        drawOval(
            Brush.radialGradient(listOf(lerp(pawColor, Color.White, 0.15f), pawColor), Offset(pawC.x, pawC.y - 0.02f * u), 0.08f * u),
            topLeft = Offset(pawC.x - 0.066f * u, pawC.y - 0.036f * u), size = Size(0.132f * u, 0.07f * u),
        )
        for (t in -1..1) {
            val tx = pawC.x + t * 0.024f * u
            drawLine(Color.Black.copy(alpha = 0.2f), Offset(tx, pawC.y - 0.004f * u), Offset(tx, pawC.y + 0.03f * u), 0.007f * u, cap = StrokeCap.Round)
        }
    }

    // neckwear sits between body and head
    val headR = 0.22f * u * pr.head
    val headX = cx + f.tilt * 0.02f * u + f.facing * 0.03f * u
    val eatDip = if (f.pose == Pose.EAT) 0.12f * u else 0f
    val headY = bodyTop - headR * 0.55f + crouch + eatDip
    drawNeckwear(f.equipped[Slot.NECK], Offset(cx, bodyTop + 0.05f * u + crouch), u)
    drawHead(f, c, headX, headY, headR, u)
    return PetAnchors(Offset(headX, headY), headR, Offset(cx, ground - 0.25f * u))
}

// ----------------------------------------------------------------------------- lying / sleeping

private fun DrawScope.drawLying(f: PetFrame, c: Coat, pr: Proportions, u: Float, cx: Float, ground: Float): PetAnchors {
    val sleeping = f.pose == Pose.SLEEP
    val breathe = 1f + (if (sleeping) 0.04f else 0.02f) * f.breathe
    val rx = 0.38f * u
    val ry = 0.16f * u * breathe
    val bodyC = Offset(cx + 0.05f * u, ground - ry)

    if (!sleeping) drawTail(f, c, u, Offset(bodyC.x + rx * 0.85f, ground - 0.05f * u), sitting = false)
    val body = Path().apply { addOval(Rect(bodyC.x - rx, bodyC.y - ry, bodyC.x + rx, bodyC.y + ry)) }
    drawPath(body, Brush.radialGradient(listOf(lerp(c.base, Color.White, 0.14f), c.base, c.shade), Offset(bodyC.x - 0.05f * u, bodyC.y - ry * 0.6f), rx * 1.1f))
    fuzz(body, bodyC.x, bodyC.y, rx, ry, c.shade, u, seed = 9, count = 60)
    if (f.species == Species.CAT) {
        for (i in 0 until 4) {
            val x = bodyC.x - rx * 0.2f + i * rx * 0.22f
            drawArc(c.dark.copy(alpha = 0.5f), 200f, 110f, false, Offset(x - 0.06f * u, bodyC.y - ry * 0.95f), Size(0.12f * u, ry * 0.9f), style = Stroke(0.02f * u, cap = StrokeCap.Round))
        }
    }
    // tail wrapped around the front when asleep
    if (sleeping) {
        val path = Path().apply {
            moveTo(bodyC.x + rx * 0.9f, ground - 0.06f * u)
            cubicTo(bodyC.x + rx * 1.1f, ground + 0.02f * u, bodyC.x, ground + 0.03f * u, bodyC.x - rx * 0.55f, ground - 0.03f * u)
        }
        tailAlong(path, f, c, u, sitting = false)
    }
    // front paws
    val pawColor = if (c.pawsDark) c.dark else c.light
    for (i in 0..1) {
        drawOval(pawColor, topLeft = Offset(bodyC.x - rx * 0.92f + i * 0.13f * u, ground - 0.075f * u), size = Size(0.14f * u, 0.075f * u))
    }
    val headR = 0.2f * u * pr.head
    val headX = bodyC.x - rx * 0.62f + f.facing * 0.02f * u
    val headY = if (sleeping) ground - headR * 0.9f else ground - ry * 1.55f - headR * 0.35f
    drawNeckwear(f.equipped[Slot.NECK], Offset(headX + 0.04f * u, headY + headR * 0.75f), u * 0.85f)
    val sleepFrame = if (sleeping) f.copy(blink = 1f, mouthOpen = 0f, tilt = -0.6f) else f
    drawHead(sleepFrame, c, headX, headY, headR, u)
    return PetAnchors(Offset(headX, headY), headR, bodyC)
}

// ----------------------------------------------------------------------------- tail

private fun DrawScope.drawTail(f: PetFrame, c: Coat, u: Float, root: Offset, sitting: Boolean) {
    val sway = f.tail * 0.08f * u
    val path = Path().apply {
        moveTo(root.x, root.y)
        if (sitting && f.species == Species.SHIBA) cubicTo(root.x + 0.2f * u, root.y - 0.04f * u, root.x + 0.3f * u + sway, root.y - 0.34f * u, root.x + 0.07f * u + sway, root.y - 0.33f * u)
        else if (sitting) cubicTo(root.x + 0.22f * u, root.y + 0.02f * u, root.x + 0.3f * u + sway, root.y - 0.18f * u, root.x + 0.18f * u + sway * 1.6f, root.y - 0.36f * u)
        else cubicTo(root.x + 0.18f * u, root.y, root.x + 0.3f * u + sway, root.y - 0.06f * u, root.x + 0.34f * u + sway * 1.3f, root.y - 0.2f * u)
    }
    tailAlong(path, f, c, u, sitting)
}

private fun DrawScope.tailAlong(path: Path, f: PetFrame, c: Coat, u: Float, sitting: Boolean) {
    val measure = androidx.compose.ui.graphics.PathMeasure().apply { setPath(path, false) }
    val len = measure.length
    if (f.species == Species.BUNNY) { // a round cotton tail, no long tail
        val p = measure.getPosition(len * 0.1f)
        val r = 0.075f * u
        drawCircle(Brush.radialGradient(listOf(Color.White, c.light, lerp(c.light, c.shade, 0.35f)), Offset(p.x - r * 0.3f, p.y - r * 0.3f), r * 1.4f), r, p)
        val rnd = Random(11)
        repeat(18) {
            val a = rnd.nextFloat() * 2 * PI.toFloat()
            drawLine(c.light.copy(alpha = 0.8f), p + Offset(cos(a) * r * 0.8f, sin(a) * r * 0.8f), p + Offset(cos(a) * r * 1.2f, sin(a) * r * 1.2f), 0.01f * u, StrokeCap.Round)
        }
        return
    }
    val n = 26
    for (i in 0..n) {
        val t = i / n.toFloat()
        val p = measure.getPosition(len * t)
        val r = when (f.species) {
            Species.CAT -> 0.042f * u * (1f - 0.25f * t)
            Species.FOX -> 0.05f * u + 0.07f * u * sin(PI * (0.15 + t * 0.85)).toFloat()
            Species.RED_PANDA -> 0.065f * u * (1f - 0.15f * t)
            Species.SHIBA -> 0.055f * u * (1f - 0.1f * t)
            Species.RACCOON -> 0.06f * u * (1f - 0.2f * t)
            Species.BUNNY -> 0f
        }
        val color = when (f.species) {
            Species.CAT -> if (((t * 6).toInt()) % 2 == 1) c.dark else c.base
            Species.FOX -> if (t > 0.82f) c.light else c.base
            Species.RED_PANDA -> if (((t * 7).toInt()) % 2 == 1) Color(0xFFE9A673) else c.base
            Species.SHIBA -> if (t > 0.7f) c.light else c.base
            Species.RACCOON -> if (t > 0.88f || ((t * 7).toInt()) % 2 == 1) c.dark else c.base
            Species.BUNNY -> c.light
        }
        drawCircle(Brush.radialGradient(listOf(lerp(color, Color.White, 0.12f), color, lerp(color, Color.Black, 0.18f)), Offset(p.x - r * 0.3f, p.y - r * 0.3f), r * 1.3f), r, p)
    }
    if (f.species != Species.CAT) { // fluffy tip strokes
        val tip = measure.getPosition(len)
        val rnd = Random(5)
        repeat(14) {
            val a = rnd.nextFloat() * 2 * PI.toFloat()
            val r = 0.06f * u
            drawLine((if (f.species == Species.FOX || f.species == Species.SHIBA) c.light else c.dark).copy(alpha = 0.5f), tip, tip + Offset(cos(a) * r, sin(a) * r), 0.012f * u, StrokeCap.Round)
        }
    }
}

// ----------------------------------------------------------------------------- head

private fun DrawScope.drawHead(f: PetFrame, c: Coat, hx: Float, hy: Float, r: Float, u: Float) {
    rotate(f.tilt * 9f, Offset(hx, hy + r * 0.6f)) {
        drawEars(f, c, hx, hy, r)
        // cheek fluff
        if (!f.species.pointyFace()) {
            for (side in listOf(-1f, 1f)) {
                val tuft = Path().apply {
                    moveTo(hx + side * r * 0.75f, hy - r * 0.1f)
                    lineTo(hx + side * r * 1.22f, hy + r * 0.28f)
                    lineTo(hx + side * r * 0.98f, hy + r * 0.32f)
                    lineTo(hx + side * r * 1.12f, hy + r * 0.52f)
                    lineTo(hx + side * r * 0.6f, hy + r * 0.62f)
                    close()
                }
                drawPath(tuft, if (f.species == Species.RED_PANDA || f.species == Species.RACCOON) c.light else c.base)
            }
        }
        val headPath = Path().apply {
            if (f.species.pointyFace()) {
                moveTo(hx - r * 1.05f, hy - r * 0.15f)
                cubicTo(hx - r * 1.0f, hy - r * 1.0f, hx + r * 1.0f, hy - r * 1.0f, hx + r * 1.05f, hy - r * 0.15f)
                cubicTo(hx + r * 1.15f, hy + r * 0.35f, hx + r * 0.35f, hy + r * 0.9f, hx, hy + r * 0.92f)
                cubicTo(hx - r * 0.35f, hy + r * 0.9f, hx - r * 1.15f, hy + r * 0.35f, hx - r * 1.05f, hy - r * 0.15f)
                close()
            } else addOval(Rect(Offset(hx - r * 1.02f, hy - r * 0.9f), Size(r * 2.04f, r * 1.72f)))
        }
        drawPath(headPath, Brush.radialGradient(listOf(lerp(c.base, Color.White, 0.18f), c.base, c.shade), Offset(hx - r * 0.25f, hy - r * 0.35f), r * 1.5f))
        fuzz(headPath, hx, hy, r * 1.02f, r * 0.86f, c.shade, u, seed = 1, count = 54, top = true)

        // species markings
        when (f.species) {
            Species.FOX, Species.SHIBA -> {
                val muzzle = Path().apply {
                    moveTo(hx - r * 0.95f, hy + r * 0.05f)
                    cubicTo(hx - r * 0.5f, hy - r * 0.05f, hx - r * 0.25f, hy + r * 0.1f, hx, hy + r * 0.18f)
                    cubicTo(hx + r * 0.25f, hy + r * 0.1f, hx + r * 0.5f, hy - r * 0.05f, hx + r * 0.95f, hy + r * 0.05f)
                    cubicTo(hx + r * 0.9f, hy + r * 0.45f, hx + r * 0.35f, hy + r * 0.9f, hx, hy + r * 0.92f)
                    cubicTo(hx - r * 0.35f, hy + r * 0.9f, hx - r * 0.9f, hy + r * 0.45f, hx - r * 0.95f, hy + r * 0.05f)
                    close()
                }
                drawPath(muzzle, Brush.verticalGradient(listOf(c.light, lerp(c.light, c.base, 0.15f)), hy, hy + r))
                if (f.species == Species.SHIBA) {
                    for (side in listOf(-1f, 1f)) { // cream eyebrow spots
                        drawOval(c.light, Offset(hx + side * r * 0.4f - r * 0.12f, hy - r * 0.5f), Size(r * 0.24f, r * 0.16f))
                    }
                    // a rounder dog snout
                    drawOval(Brush.radialGradient(listOf(Color.White, c.light), Offset(hx, hy + r * 0.3f), r * 0.5f), Offset(hx - r * 0.36f, hy + r * 0.1f), Size(r * 0.72f, r * 0.5f))
                }
            }
            Species.BUNNY -> {
                drawOval(c.light.copy(alpha = 0.95f), Offset(hx - r * 0.45f, hy + r * 0.08f), Size(r * 0.9f, r * 0.66f))
                drawOval(c.light.copy(alpha = 0.6f), Offset(hx - r * 0.12f, hy - r * 0.85f), Size(r * 0.24f, r * 0.7f)) // blaze
            }
            Species.RACCOON -> {
                drawOval(c.light, Offset(hx - r * 0.5f, hy + r * 0.1f), Size(r * 1.0f, r * 0.74f))
                for (side in listOf(-1f, 1f)) drawOval(c.light, Offset(hx + side * r * 0.42f - r * 0.26f, hy - r * 0.62f), Size(r * 0.52f, r * 0.24f))
                // the bandit mask
                val mask = Path().apply {
                    moveTo(hx - r * 0.95f, hy - r * 0.02f)
                    cubicTo(hx - r * 0.85f, hy - r * 0.42f, hx - r * 0.2f, hy - r * 0.36f, hx, hy - r * 0.18f)
                    cubicTo(hx + r * 0.2f, hy - r * 0.36f, hx + r * 0.85f, hy - r * 0.42f, hx + r * 0.95f, hy - r * 0.02f)
                    cubicTo(hx + r * 0.8f, hy + r * 0.3f, hx + r * 0.3f, hy + r * 0.28f, hx, hy + r * 0.12f)
                    cubicTo(hx - r * 0.3f, hy + r * 0.28f, hx - r * 0.8f, hy + r * 0.3f, hx - r * 0.95f, hy - r * 0.02f)
                    close()
                }
                drawPath(mask, Brush.verticalGradient(listOf(c.dark, lerp(c.dark, c.shade, 0.4f)), hy - r * 0.4f, hy + r * 0.3f))
                drawLine(c.dark.copy(alpha = 0.7f), Offset(hx, hy - r * 0.8f), Offset(hx, hy - r * 0.2f), r * 0.1f, StrokeCap.Round)
            }
            Species.RED_PANDA -> {
                drawOval(c.light, Offset(hx - r * 0.55f, hy + r * 0.12f), Size(r * 1.1f, r * 0.72f))
                for (side in listOf(-1f, 1f)) {
                    drawOval(c.light, Offset(hx + side * r * 0.42f - r * 0.2f, hy - r * 0.6f), Size(r * 0.4f, r * 0.26f))
                    // tear marks
                    drawLine(c.shade.copy(alpha = 0.8f), Offset(hx + side * r * 0.42f, hy + r * 0.1f), Offset(hx + side * r * 0.5f, hy + r * 0.55f), r * 0.12f, StrokeCap.Round)
                }
            }
            Species.CAT -> {
                drawOval(c.light.copy(alpha = 0.9f), Offset(hx - r * 0.42f, hy + r * 0.12f), Size(r * 0.84f, r * 0.62f))
                for (i in -1..1) { // forehead "M"
                    drawLine(c.dark.copy(alpha = 0.55f), Offset(hx + i * r * 0.18f, hy - r * 0.8f), Offset(hx + i * r * 0.12f, hy - r * 0.48f), r * 0.07f, StrokeCap.Round)
                }
            }
        }

        // eyes
        val eyeR = r * 0.24f * (props(f.stage).eye)
        val ey = hy - r * 0.05f
        for (side in listOf(-1f, 1f)) {
            val ex = hx + side * r * 0.42f
            drawEye(f, c, Offset(ex, ey), eyeR, side)
        }
        // blush
        val blushA = 0.2f + 0.35f * f.blush
        for (side in listOf(-1f, 1f)) {
            drawOval(Color(0xFFFF8A9A).copy(alpha = blushA), Offset(hx + side * r * 0.62f - r * 0.16f, hy + r * 0.24f), Size(r * 0.32f, r * 0.16f))
        }
        // nose + mouth
        val ny = hy + r * 0.26f
        val nose = Path().apply {
            moveTo(hx - r * 0.1f, ny - r * 0.04f); lineTo(hx + r * 0.1f, ny - r * 0.04f)
            quadraticTo(hx + r * 0.06f, ny + r * 0.08f, hx, ny + r * 0.09f)
            quadraticTo(hx - r * 0.06f, ny + r * 0.08f, hx - r * 0.1f, ny - r * 0.04f); close()
        }
        drawPath(nose, Brush.verticalGradient(listOf(lerp(c.nose, Color.White, 0.25f), c.nose), ny - r * 0.05f, ny + r * 0.1f))
        val mouthColor = Color(0xFF3A2420)
        if (f.species == Species.SHIBA && (f.happyEyes || f.blink < 0.85f)) {
            // a happy dog pants: a little pink tongue
            val tongue = Path().apply {
                moveTo(hx - r * 0.09f, ny + r * 0.14f)
                cubicTo(hx - r * 0.1f, ny + r * 0.36f, hx + r * 0.1f, ny + r * 0.36f, hx + r * 0.09f, ny + r * 0.14f)
                close()
            }
            drawPath(tongue, Brush.verticalGradient(listOf(Color(0xFFF27A8A), Color(0xFFE0566B)), ny + r * 0.14f, ny + r * 0.34f))
            drawLine(Color(0xFFC9475B), Offset(hx, ny + r * 0.17f), Offset(hx, ny + r * 0.27f), r * 0.02f, StrokeCap.Round)
        } else if (f.mouthOpen > 0.05f) {
            drawOval(Color(0xFF7A2E2E), Offset(hx - r * 0.1f, ny + r * 0.1f), Size(r * 0.2f, r * 0.2f * f.mouthOpen + r * 0.04f))
            drawOval(Color(0xFFFF8E9E), Offset(hx - r * 0.06f, ny + r * 0.14f + r * 0.1f * f.mouthOpen), Size(r * 0.12f, r * 0.08f))
        }
        val m = Path().apply {
            moveTo(hx - r * 0.17f, ny + r * 0.12f)
            quadraticTo(hx - r * 0.08f, ny + r * 0.2f, hx, ny + r * 0.1f)
            quadraticTo(hx + r * 0.08f, ny + r * 0.2f, hx + r * 0.17f, ny + r * 0.12f)
        }
        drawPath(m, mouthColor, style = Stroke(r * 0.035f, cap = StrokeCap.Round))
        if (!f.species.pointyFace()) {
            for (side in listOf(-1f, 1f)) for (k in -1..1) {
                drawLine(Color.White.copy(alpha = 0.75f), Offset(hx + side * r * 0.3f, ny + r * 0.08f + k * r * 0.06f),
                    Offset(hx + side * r * 1.15f, ny + r * 0.02f + k * r * 0.14f), r * 0.018f, StrokeCap.Round)
            }
        }
        headwearAt(f.equipped[Slot.HEAD], hx, hy, r)
        eyewearAt(f.equipped[Slot.FACE], hx, ey, r, eyeR)
    }
}

private fun DrawScope.drawEars(f: PetFrame, c: Coat, hx: Float, hy: Float, r: Float) {
    val (h, w) = when (f.species) {
        Species.CAT -> 0.75f to 0.5f; Species.FOX -> 1.05f to 0.6f; Species.RED_PANDA -> 0.55f to 0.55f
        Species.SHIBA -> 0.72f to 0.62f; Species.BUNNY -> 1.3f to 0.44f; Species.RACCOON -> 0.5f to 0.5f
    }
    val splay = if (f.species == Species.BUNNY) 10f else 18f
    for (side in listOf(-1f, 1f)) {
        val twitch = if (side > 0) f.earTwitch * 12f else 0f
        val bx = hx + side * r * 0.62f
        val by = hy - r * 0.55f
        rotate(side * splay + twitch, Offset(bx, by)) {
            val outer = Path().apply {
                moveTo(bx - r * w / 2, by + r * 0.15f)
                if (f.species.roundEars()) {
                    cubicTo(bx - r * w / 2, by - r * h, bx + r * w / 2, by - r * h, bx + r * w / 2, by + r * 0.15f)
                } else {
                    quadraticTo(bx - r * w * 0.15f, by - r * h * 0.6f, bx, by - r * h)
                    quadraticTo(bx + r * w * 0.15f, by - r * h * 0.6f, bx + r * w / 2, by + r * 0.15f)
                }
                close()
            }
            val outerColor = if (f.species == Species.RED_PANDA || f.species == Species.RACCOON) c.light else c.base
            drawPath(outer, Brush.verticalGradient(listOf(outerColor, c.shade), by - r * h, by + r * 0.2f))
            if (f.species == Species.FOX) { // dark tips
                val tip = Path().apply {
                    moveTo(bx - r * w * 0.2f, by - r * h * 0.62f); quadraticTo(bx, by - r * h * 1.0f, bx, by - r * h)
                    quadraticTo(bx, by - r * h * 1.0f, bx + r * w * 0.2f, by - r * h * 0.62f); close()
                }
                drawPath(tip, c.dark)
            }
            val inner = Path().apply {
                moveTo(bx - r * w * 0.28f, by + r * 0.1f)
                if (f.species.roundEars()) cubicTo(bx - r * w * 0.3f, by - r * h * 0.7f, bx + r * w * 0.3f, by - r * h * 0.7f, bx + r * w * 0.28f, by + r * 0.1f)
                else { quadraticTo(bx - r * w * 0.08f, by - r * h * 0.45f, bx, by - r * h * 0.72f); quadraticTo(bx + r * w * 0.08f, by - r * h * 0.45f, bx + r * w * 0.28f, by + r * 0.1f) }
                close()
            }
            drawPath(inner, Brush.verticalGradient(listOf(c.innerEar.copy(alpha = 0.9f), c.innerEar), by - r * h, by))
        }
    }
}

private fun DrawScope.drawEye(f: PetFrame, c: Coat, center: Offset, er: Float, side: Float) {
    val dark = Color(0xFF1E1412)
    if (f.happyEyes) {
        val p = Path().apply {
            moveTo(center.x - er, center.y + er * 0.2f)
            quadraticTo(center.x, center.y - er * 1.1f, center.x + er, center.y + er * 0.2f)
        }
        drawPath(p, dark, style = Stroke(er * 0.32f, cap = StrokeCap.Round))
        return
    }
    val closed = f.blink.coerceIn(0f, 1f)
    if (closed > 0.85f) {
        val p = Path().apply {
            moveTo(center.x - er, center.y)
            quadraticTo(center.x, center.y + er * 0.7f, center.x + er, center.y)
        }
        drawPath(p, dark, style = Stroke(er * 0.28f, cap = StrokeCap.Round))
        return
    }
    val openness = (1f - closed) * (if (f.sleepyEyes) 0.55f else 1f)
    val ry = er * openness
    val eyeRect = Rect(Offset(center.x - er, center.y - ry), Size(er * 2, ry * 2))
    val clip = Path().apply { addOval(eyeRect) }
    drawPath(clip, Color(0xFF120B0A))
    // iris + pupil, clipped to the eye opening
    clipPath(clip) {
        val lx = center.x + f.lookX * er * 0.28f
        val ly = center.y + f.lookY * er * 0.22f
        drawCircle(Brush.radialGradient(listOf(lerp(c.iris, Color.White, 0.35f), c.iris, c.irisRim), Offset(lx, ly + er * 0.25f), er * 1.05f), er * 0.86f, Offset(lx, ly))
        if (c.slitPupil) drawOval(Color(0xFF0D0807), Offset(lx - er * 0.16f, ly - er * 0.62f), Size(er * 0.32f, er * 1.24f))
        else drawCircle(Color(0xFF0D0807), er * 0.46f, Offset(lx, ly))
        drawCircle(Color.White.copy(alpha = 0.95f), er * 0.26f, Offset(lx - er * 0.3f, ly - er * 0.32f))
        drawCircle(Color.White.copy(alpha = 0.7f), er * 0.11f, Offset(lx + er * 0.3f, ly + er * 0.28f))
        if (f.sleepyEyes || closed > 0.05f) {
            drawRect(lerp(c.base, c.shade, 0.3f), topLeft = Offset(center.x - er, center.y - er), size = Size(er * 2, er * (0.15f + closed)))
        }
    }
    drawPath(clip, Color(0xFF120B0A), style = Stroke(er * 0.1f))
}

// ----------------------------------------------------------------------------- fur texture

/** Short strokes along the outline of an ellipse for a fluffy edge. */
private fun DrawScope.fuzz(shape: Path, cx: Float, cy: Float, rx: Float, ry: Float, color: Color, u: Float, seed: Int, count: Int, top: Boolean = false) {
    val rnd = Random(seed)
    for (i in 0 until count) {
        val a = (i.toFloat() / count) * 2 * PI.toFloat() + rnd.nextFloat() * 0.1f
        if (top && sin(a) > 0.6f) continue
        val px = cx + cos(a) * rx * 0.97f
        val py = cy + sin(a) * ry * 0.97f
        val len = u * (0.018f + rnd.nextFloat() * 0.02f)
        val out = Offset(cos(a + (rnd.nextFloat() - 0.5f) * 0.6f), sin(a + (rnd.nextFloat() - 0.5f) * 0.6f))
        drawLine(color.copy(alpha = 0.35f), Offset(px, py), Offset(px + out.x * len, py + out.y * len), u * 0.01f, StrokeCap.Round)
    }
    // inner fur strands for texture
    clipPath(shape) {
        repeat(count) {
            val x = cx + (rnd.nextFloat() * 2 - 1) * rx
            val y = cy + (rnd.nextFloat() * 2 - 1) * ry
            val len = u * (0.015f + rnd.nextFloat() * 0.02f)
            drawLine(Color.White.copy(alpha = 0.07f), Offset(x, y), Offset(x + len * 0.3f, y + len), u * 0.006f, StrokeCap.Round)
            drawLine(color.copy(alpha = 0.09f), Offset(x + u * 0.01f, y), Offset(x + u * 0.01f + len * 0.2f, y + len), u * 0.006f, StrokeCap.Round)
        }
    }
}

// ----------------------------------------------------------------------------- accessories

private val Gold = listOf(Color(0xFFFFE58A), Color(0xFFE0A526), Color(0xFFA86F12))

fun DrawScope.drawNeckwear(id: String?, at: Offset, u: Float) {
    when (id) {
        "bandana" -> {
            val p = Path().apply {
                moveTo(at.x - 0.17f * u, at.y - 0.03f * u); lineTo(at.x + 0.17f * u, at.y - 0.03f * u); lineTo(at.x, at.y + 0.15f * u); close()
            }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFFE53935), Color(0xFFB71C1C)), at.y - 0.03f * u, at.y + 0.15f * u))
            val rnd = Random(2)
            repeat(10) { drawCircle(Color.White.copy(alpha = 0.85f), 0.008f * u, Offset(at.x + (rnd.nextFloat() - 0.5f) * 0.2f * u, at.y + rnd.nextFloat() * 0.08f * u)) }
        }
        "bow" -> {
            val c = Color(0xFFFF6FA8)
            for (side in listOf(-1f, 1f)) {
                val p = Path().apply {
                    moveTo(at.x, at.y); lineTo(at.x + side * 0.12f * u, at.y - 0.06f * u); lineTo(at.x + side * 0.12f * u, at.y + 0.06f * u); close()
                }
                drawPath(p, Brush.horizontalGradient(listOf(c, Color(0xFFD94B86))))
            }
            drawCircle(Color(0xFFE0558F), 0.03f * u, at)
        }
        "bell_collar" -> {
            drawArc(Color(0xFF2F6FD6), 15f, 150f, false, Offset(at.x - 0.17f * u, at.y - 0.12f * u), Size(0.34f * u, 0.16f * u), style = Stroke(0.035f * u, cap = StrokeCap.Round))
            drawCircle(Brush.radialGradient(Gold, Offset(at.x - 0.01f * u, at.y + 0.04f * u), 0.05f * u), 0.04f * u, Offset(at.x, at.y + 0.055f * u))
            drawLine(Color(0xFF7A5210), Offset(at.x - 0.02f * u, at.y + 0.065f * u), Offset(at.x + 0.02f * u, at.y + 0.065f * u), 0.006f * u)
        }
        "scarf" -> {
            val knit = Brush.horizontalGradient(listOf(Color(0xFF26A69A), Color(0xFF00796B)))
            drawRoundRect(knit, Offset(at.x - 0.18f * u, at.y - 0.05f * u), Size(0.36f * u, 0.08f * u), CornerRadius(0.04f * u))
            drawRoundRect(knit, Offset(at.x + 0.05f * u, at.y), Size(0.07f * u, 0.2f * u), CornerRadius(0.02f * u))
            for (i in 0 until 3) drawLine(Color(0xFFFFF59D), Offset(at.x + 0.05f * u, at.y + (0.06f + i * 0.05f) * u), Offset(at.x + 0.12f * u, at.y + (0.06f + i * 0.05f) * u), 0.012f * u)
        }
    }
}

fun DrawScope.headwearAt(id: String?, hx: Float, hy: Float, r: Float) {
    val top = hy - r * 0.86f
    when (id) {
        "party_hat" -> withTransform({ rotate(-12f, Offset(hx, top)) }) {
            val p = Path().apply { moveTo(hx - r * 0.36f, top + r * 0.08f); lineTo(hx + r * 0.36f, top + r * 0.08f); lineTo(hx, top - r * 0.95f); close() }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFF7C4DFF), Color(0xFF536DFE)), top - r, top))
            for (i in 1..3) {
                val y = top + r * 0.08f - i * r * 0.24f
                val half = r * 0.36f * (1 - i * 0.25f)
                drawLine(Color(0xFFFFEB3B), Offset(hx - half, y), Offset(hx + half, y), r * 0.06f)
            }
            drawCircle(Color(0xFFFF4081), r * 0.12f, Offset(hx, top - r * 0.95f))
        }
        "beanie" -> {
            drawArc(Brush.verticalGradient(listOf(Color(0xFFEF5350), Color(0xFFC62828)), top - r * 0.5f, top + r * 0.3f), 180f, 180f, true,
                Offset(hx - r * 0.82f, top - r * 0.45f), Size(r * 1.64f, r * 1.1f))
            drawRoundRect(Color(0xFFF5F5F5), Offset(hx - r * 0.88f, top + r * 0.02f), Size(r * 1.76f, r * 0.24f), CornerRadius(r * 0.12f))
            drawCircle(Color(0xFFFAFAFA), r * 0.17f, Offset(hx, top - r * 0.48f))
        }
        "flower_crown" -> {
            val colors = listOf(Color(0xFFFF8FB1), Color(0xFFFFD54F), Color(0xFFB39DDB), Color(0xFF81D4FA))
            for (i in 0 until 7) {
                val a = PI.toFloat() * (1.12f + i * 0.127f)
                val p = Offset(hx + cos(a) * r * 0.92f, hy - r * 0.1f + sin(a) * r * 0.82f)
                val col = colors[i % colors.size]
                for (k in 0 until 5) {
                    val pa = k * 2 * PI.toFloat() / 5
                    drawCircle(col, r * 0.075f, p + Offset(cos(pa) * r * 0.07f, sin(pa) * r * 0.07f))
                }
                drawCircle(Color(0xFFFFF59D), r * 0.05f, p)
            }
        }
        "crown" -> {
            val p = Path().apply {
                moveTo(hx - r * 0.42f, top + r * 0.1f); lineTo(hx - r * 0.48f, top - r * 0.42f); lineTo(hx - r * 0.2f, top - r * 0.15f)
                lineTo(hx, top - r * 0.55f); lineTo(hx + r * 0.2f, top - r * 0.15f); lineTo(hx + r * 0.48f, top - r * 0.42f); lineTo(hx + r * 0.42f, top + r * 0.1f); close()
            }
            drawPath(p, Brush.verticalGradient(Gold, top - r * 0.55f, top + r * 0.1f))
            drawCircle(Color(0xFFE53935), r * 0.07f, Offset(hx, top - r * 0.05f))
            drawCircle(Color(0xFF1E88E5), r * 0.05f, Offset(hx - r * 0.26f, top - r * 0.02f))
            drawCircle(Color(0xFF43A047), r * 0.05f, Offset(hx + r * 0.26f, top - r * 0.02f))
        }
    }
}

fun DrawScope.eyewearAt(id: String?, hx: Float, ey: Float, r: Float, er: Float) {
    val lx = hx - r * 0.42f; val rx = hx + r * 0.42f
    when (id) {
        "round_glasses" -> {
            for (x in listOf(lx, rx)) {
                drawCircle(Color.White.copy(alpha = 0.12f), er * 1.35f, Offset(x, ey))
                drawCircle(Color(0xFF3E2723), er * 1.35f, Offset(x, ey), style = Stroke(r * 0.05f))
            }
            drawLine(Color(0xFF3E2723), Offset(lx + er * 1.35f, ey), Offset(rx - er * 1.35f, ey), r * 0.05f)
        }
        "sunglasses" -> {
            for (x in listOf(lx, rx)) {
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF263238), Color(0xFF000000)), ey - er * 1.2f, ey + er * 1.2f),
                    Offset(x - er * 1.45f, ey - er * 1.05f), Size(er * 2.9f, er * 2.1f), CornerRadius(er * 0.8f))
                drawLine(Color.White.copy(alpha = 0.35f), Offset(x - er * 0.8f, ey - er * 0.5f), Offset(x - er * 0.2f, ey - er * 0.8f), r * 0.03f, StrokeCap.Round)
            }
            drawLine(Color(0xFF111111), Offset(lx + er * 1.4f, ey - er * 0.4f), Offset(rx - er * 1.4f, ey - er * 0.4f), r * 0.05f)
        }
        "monocle" -> {
            drawCircle(Color.White.copy(alpha = 0.15f), er * 1.4f, Offset(rx, ey))
            drawCircle(Brush.linearGradient(Gold), er * 1.4f, Offset(rx, ey), style = Stroke(r * 0.05f))
            val chain = Path().apply { moveTo(rx + er * 1.2f, ey + er * 0.8f); quadraticTo(rx + er * 2.2f, ey + r * 0.9f, rx + er * 0.6f, ey + r * 1.3f) }
            drawPath(chain, Brush.linearGradient(Gold), style = Stroke(r * 0.02f))
        }
    }
}

// ----------------------------------------------------------------------------- walking

/**
 * On its feet and walking, seen side-on with its face turned towards you, mid-stride at
 * [PetFrame.gait]. Faces right unless [PetFrame.facing] is negative. Bunnies hop.
 */
private fun DrawScope.drawWalk(f: PetFrame, c: Coat, pr: Proportions, u: Float, cx: Float, ground: Float): PetAnchors {
    val gait = f.gait
    val faceLeft = f.facing < 0f
    val hopper = f.species == Species.BUNNY
    val air = if (hopper) 0.16f * u * kotlin.math.max(0f, sin(2 * PI.toFloat() * gait)) else 0f
    val sw = 0.86f * u * (1f - air / u)
    drawOval(
        Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.26f), Color.Transparent), Offset(cx, ground), sw * 0.55f),
        topLeft = Offset(cx - sw / 2, ground - 0.035f * u), size = Size(sw, 0.07f * u),
    )
    var a: PetAnchors? = null
    withTransform({ if (faceLeft) scale(-1f, 1f, Offset(cx, ground)) }) { a = drawWalking(f, c, pr, u, cx, ground, gait, air) }
    val drawn = a!!
    // Anchors were worked out facing right; mirror them back for a pet walking left.
    return if (!faceLeft) drawn else drawn.copy(
        head = Offset(2 * cx - drawn.head.x, drawn.head.y), bodyCenter = Offset(2 * cx - drawn.bodyCenter.x, drawn.bodyCenter.y),
    )
}

/** A limb that narrows from [w0] at its top to [w1] at its foot, bending through [ctrl]. */
private fun limb(p0: Offset, ctrl: Offset, p1: Offset, w0: Float, w1: Float): Path {
    val n = 14
    val left = ArrayList<Offset>(); val right = ArrayList<Offset>()
    for (i in 0..n) {
        val t = i / n.toFloat()
        val mt = 1 - t
        val p = Offset(mt * mt * p0.x + 2 * mt * t * ctrl.x + t * t * p1.x, mt * mt * p0.y + 2 * mt * t * ctrl.y + t * t * p1.y)
        val d = Offset(2 * mt * (ctrl.x - p0.x) + 2 * t * (p1.x - ctrl.x), 2 * mt * (ctrl.y - p0.y) + 2 * t * (p1.y - ctrl.y))
        val len = kotlin.math.max(d.getDistance(), 0.001f)
        val nrm = Offset(-d.y / len, d.x / len)
        val w = (w0 + (w1 - w0) * t) / 2
        left += p + nrm * w; right += p - nrm * w
    }
    return Path().apply {
        moveTo(left[0].x, left[0].y)
        for (p in left.drop(1)) lineTo(p.x, p.y)
        for (p in right.reversed()) lineTo(p.x, p.y)
        close()
    }
}

private fun DrawScope.drawWalking(f: PetFrame, c: Coat, pr: Proportions, u: Float, cx: Float, ground: Float, gait: Float, air: Float): PetAnchors {
    val tau = 2 * PI.toFloat()
    val hopper = f.species == Species.BUNNY
    val legLen = when (f.species) { Species.BUNNY -> 0.17f * u; Species.RED_PANDA, Species.RACCOON -> 0.2f * u; else -> 0.25f * u }
    val bodyW = if (hopper) 0.5f * u else 0.6f * u
    val bodyH = if (hopper) 0.3f * u else 0.26f * u
    val bob = if (hopper) air else 0.012f * u * cos(2 * tau * gait)
    val bodyCy = ground - legLen - bodyH * 0.38f - bob
    val shoulderX = cx + bodyW * 0.3f
    val hipX = cx - bodyW * 0.3f
    val legTop = bodyCy + bodyH * 0.12f
    val stride = if (hopper) 0.08f * u else 0.085f * u

    // Lateral walk: left hind, left fore, right hind, right fore a quarter stride apart. Bunnies hop: pairs together.
    data class Leg(val front: Boolean, val near: Boolean, val phase: Float)
    val legs = if (hopper) listOf(Leg(false, false, 0.02f), Leg(true, false, 0.52f), Leg(false, true, 0f), Leg(true, true, 0.5f))
    else listOf(Leg(false, false, 0.5f), Leg(true, false, 0.75f), Leg(false, true, 0f), Leg(true, true, 0.25f))
    val pawColor = if (c.pawsDark) c.dark else c.light
    fun drawLeg(l: Leg) {
        val ang = tau * (gait + l.phase)
        val topX = if (l.front) shoulderX else hipX
        val footX = topX + stride * sin(ang) + (if (l.front) 0.01f * u else -0.01f * u)
        val lift = if (hopper) kotlin.math.max(0f, air - 0.02f * u) else 0.055f * u * kotlin.math.max(0f, cos(ang))
        val foot = Offset(footX, ground - 0.03f * u - lift)
        val top = Offset(topX, legTop)
        val mid = (top + foot) / 2f
        // Fore legs bend a touch at the wrist; hind legs at the hock, which points backwards.
        val ctrl = mid + if (l.front) Offset(0.02f * u, 0f) else Offset(-0.06f * u, -0.01f * u)
        val w0 = if (l.front) 0.11f * u else 0.13f * u
        val legBase = if (f.species == Species.RED_PANDA) c.dark else c.base
        val lower = if (c.pawsDark) c.dark else legBase
        val tint = if (l.near) 0f else 0.38f
        val path = limb(top, ctrl, foot, w0, 0.065f * u)
        drawPath(path, Brush.verticalGradient(0f to lerp(legBase, c.shade, tint), 0.55f to lerp(legBase, c.shade, tint), 0.85f to lerp(lower, Color.Black, tint * 0.4f), startY = top.y, endY = foot.y))
        drawPath(path, Brush.horizontalGradient(listOf(Color.Transparent, c.shade.copy(alpha = 0.25f)), startX = foot.x - 0.05f * u, endX = foot.x + 0.06f * u))
        val pc = lerp(pawColor, Color.Black, tint * 0.4f)
        drawOval(
            Brush.radialGradient(listOf(lerp(pc, Color.White, 0.15f), pc), Offset(foot.x + 0.01f * u, foot.y - 0.01f * u), 0.07f * u),
            topLeft = Offset(foot.x - 0.045f * u, foot.y - 0.028f * u), size = Size(0.11f * u, 0.056f * u),
        )
    }

    // far side first, then tail, body, near side
    legs.filter { !it.near }.forEach(::drawLeg)

    val tailRoot = Offset(cx - bodyW * 0.46f, bodyCy - bodyH * 0.12f)
    val sway = f.tail * 0.04f * u + 0.02f * u * sin(tau * gait)
    val tailPath = Path().apply {
        val r = tailRoot
        moveTo(r.x, r.y)
        when (f.species) {
            Species.CAT -> cubicTo(r.x - 0.16f * u, r.y - 0.02f * u, r.x - 0.2f * u + sway, r.y - 0.26f * u, r.x - 0.1f * u + sway, r.y - 0.38f * u)
            Species.FOX -> cubicTo(r.x - 0.16f * u, r.y + 0.06f * u, r.x - 0.32f * u, r.y + 0.04f * u + sway, r.x - 0.42f * u, r.y - 0.06f * u + sway)
            Species.SHIBA -> cubicTo(r.x - 0.1f * u, r.y - 0.22f * u, r.x + 0.1f * u, r.y - 0.3f * u + sway * 0.5f, r.x + 0.12f * u, r.y - 0.12f * u)
            Species.RED_PANDA, Species.RACCOON -> cubicTo(r.x - 0.14f * u, r.y + 0.04f * u, r.x - 0.28f * u, r.y + 0.02f * u + sway, r.x - 0.36f * u, r.y - 0.08f * u + sway)
            Species.BUNNY -> lineTo(r.x - 0.02f * u, r.y)
        }
    }
    if (f.species != Species.SHIBA) tailAlong(tailPath, f, c, u, sitting = false)

    // body: a soft bean, a little higher at the shoulders
    val l = cx - bodyW / 2; val r = cx + bodyW / 2; val t = bodyCy - bodyH / 2; val b = bodyCy + bodyH / 2
    val body = Path().apply {
        moveTo(l + bodyW * 0.1f, b)
        cubicTo(l - bodyW * 0.06f, b, l - bodyW * 0.04f, t + bodyH * 0.1f, l + bodyW * 0.2f, t + bodyH * 0.04f)
        cubicTo(cx, t - bodyH * 0.06f, r - bodyW * 0.1f, t - bodyH * 0.14f, r - bodyW * 0.02f, t + bodyH * 0.18f)
        cubicTo(r + bodyW * 0.06f, t + bodyH * 0.5f, r, b, r - bodyW * 0.16f, b)
        close()
    }
    drawPath(body, Brush.radialGradient(listOf(lerp(c.base, Color.White, 0.14f), c.base, c.shade), Offset(cx + bodyW * 0.05f, t + bodyH * 0.2f), bodyW * 0.62f))
    clipPath(body) {
        val belly = if (f.species == Species.RED_PANDA) c.dark else c.light
        drawOval(
            Brush.verticalGradient(listOf(belly.copy(alpha = 0f), belly.copy(alpha = 0.9f)), startY = b - bodyH * 0.26f, endY = b - bodyH * 0.02f),
            topLeft = Offset(l + bodyW * 0.16f, b - bodyH * 0.26f), size = Size(bodyW * 0.72f, bodyH * 0.5f),
        )
        if (f.species == Species.CAT) for (i in 0 until 4) {
            val x = l + bodyW * (0.22f + i * 0.15f)
            drawArc(c.dark.copy(alpha = 0.5f), 60f, 60f, false, Offset(x - 0.07f * u, t - bodyH * 0.25f), Size(0.14f * u, bodyH * 0.75f), style = Stroke(0.022f * u, cap = StrokeCap.Round))
        }
        if (f.species == Species.RACCOON) drawRect(c.dark.copy(alpha = 0.18f), topLeft = Offset(l, t), size = Size(bodyW, bodyH * 0.3f))
    }
    fuzz(body, cx, bodyCy, bodyW / 2, bodyH / 2, c.shade, u, seed = 13, count = 54)
    if (f.species == Species.SHIBA) tailAlong(tailPath, f, c, u, sitting = false)

    // near thigh, then near legs
    drawOval(
        Brush.radialGradient(listOf(lerp(c.base, Color.White, 0.1f), c.base, c.shade), Offset(hipX - 0.02f * u, bodyCy - 0.02f * u), 0.16f * u),
        topLeft = Offset(hipX - 0.13f * u, bodyCy - bodyH * 0.38f), size = Size(0.24f * u, bodyH * 0.95f),
    )
    legs.filter { it.near }.forEach(::drawLeg)

    // neck and head, held up and turned a little towards you
    val headR = 0.2f * u * pr.head
    val hx = r + headR * 0.05f
    val hy = t - headR * 0.5f + 0.006f * u * sin(2 * tau * gait)
    drawOval(
        Brush.radialGradient(listOf(lerp(c.base, Color.White, 0.1f), c.base, c.shade), Offset(hx - 0.06f * u, hy + headR * 0.6f), 0.18f * u),
        topLeft = Offset(r - bodyW * 0.3f, t - bodyH * 0.25f), size = Size(bodyW * 0.36f, bodyH * 0.85f),
    )
    drawNeckwear(f.equipped[Slot.NECK], Offset(hx - headR * 0.25f, hy + headR * 0.85f), u * 0.9f)
    drawHead(f.copy(lookX = 1f, lookY = 0.1f, tilt = 0.15f), c, hx, hy, headR, u)
    return PetAnchors(Offset(hx, hy), headR, Offset(cx, bodyCy))
}
