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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import com.deskling.core.Condition
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

data class SkyState(
    /** Local hour, fractional (13.5 = 1:30 pm). */
    val hour: Float,
    val condition: Condition?,
    val moonPhase: Double = 0.5,
)

data class RoomLayout(
    val floorY: Float,
    val petArea: Rect,
    val bedArea: Rect,
    val toyAt: Offset,
    val bowlAt: Offset,
    val window: Rect,
)

private fun skyColors(h: Float): Pair<Color, Color> = when {
    h < 5f || h >= 21.5f -> Color(0xFF0A1030) to Color(0xFF1C2556)
    h < 7f -> lerp(Color(0xFF1C2556), Color(0xFFFF9A6B), (h - 5f) / 2f) to lerp(Color(0xFF3A3F7A), Color(0xFFFFD3A0), (h - 5f) / 2f)
    h < 17f -> Color(0xFF5FB8F5) to Color(0xFFBFE6FF)
    h < 19.5f -> lerp(Color(0xFF5FB8F5), Color(0xFFFF7A59), (h - 17f) / 2.5f) to lerp(Color(0xFFBFE6FF), Color(0xFFFFC07A), (h - 17f) / 2.5f)
    else -> lerp(Color(0xFF5B4B8A), Color(0xFF0A1030), (h - 19.5f) / 2f) to lerp(Color(0xFFFF9E6E), Color(0xFF1C2556), (h - 19.5f) / 2f)
}

/** 0 = bright day, 1 = deep night. */
fun darkness(h: Float): Float = when {
    h < 5f || h >= 21.5f -> 1f
    h < 7.5f -> 1f - (h - 5f) / 2.5f
    h < 17.5f -> 0f
    else -> ((h - 17.5f) / 4f).coerceIn(0f, 1f)
}

/** Draws the whole room for [backdropId] into [area] and returns where things go. */
/** Where things sit in a room of this size: floor line, pet, bed, toy, bowl and window. */
fun roomLayout(backdropId: String, area: Rect): RoomLayout {
    val w = area.width; val h = area.height
    val floorY = area.top + h * 0.74f
    val window = when (backdropId) {
        "sunny_loft" -> Rect(area.left + w * 0.05f, area.top + h * 0.08f, area.left + w * 0.38f, area.top + h * 0.6f)
        "night_city" -> Rect(area.left + w * 0.04f, area.top + h * 0.06f, area.left + w * 0.46f, area.top + h * 0.6f)
        "space_station" -> Rect(area.left + w * 0.08f, area.top + h * 0.1f, area.left + w * 0.08f + h * 0.48f, area.top + h * 0.58f)
        else -> Rect(area.left + w * 0.07f, area.top + h * 0.12f, area.left + w * 0.33f, area.top + h * 0.55f)
    }
    val petH = h * 0.5f
    val petCx = area.left + w * 0.5f
    return RoomLayout(
        floorY = floorY,
        petArea = Rect(petCx - petH * 0.75f, floorY + h * 0.1f - petH, petCx + petH * 0.75f, floorY + h * 0.1f),
        bedArea = Rect(area.left + w * 0.7f, floorY - h * 0.02f, area.left + w * 0.96f, floorY + h * 0.17f),
        toyAt = Offset(area.left + w * 0.34f, floorY + h * 0.12f),
        bowlAt = Offset(area.left + w * 0.27f, floorY + h * 0.14f),
        window = window,
    )
}

fun DrawScope.drawRoom(backdropId: String, sky: SkyState, phase: Float, area: Rect = Rect(Offset.Zero, size), lampOn: Boolean = true): RoomLayout {
    val w = area.width; val h = area.height
    val layout = roomLayout(backdropId, area)
    val floorY = layout.floorY
    val window = layout.window
    val dark = darkness(sky.hour)
    clipRect(area.left, area.top, area.right, area.bottom) {
        drawWall(backdropId, area, floorY, dark)
        drawWindow(backdropId, window, sky, phase)
        drawFloor(backdropId, area, floorY, dark)
        drawDecor(backdropId, area, floorY, dark, phase, lampOn)
        // evening lamp light pooling in the room
        if (dark > 0.2f && lampOn) {
            val lamp = Offset(area.left + w * 0.62f, area.top + h * 0.3f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC874).copy(alpha = 0.22f * dark), Color.Transparent), lamp, h * 0.9f), h * 0.9f, lamp)
        }
        // overall night dimming
        drawRect(Color(0xFF05060F).copy(alpha = 0.38f * dark), topLeft = area.topLeft, size = area.size)
    }
    return layout
}

private fun DrawScope.drawWall(id: String, a: Rect, floorY: Float, dark: Float) {
    val wallRect = Rect(a.left, a.top, a.right, floorY)
    when (id) {
        "sunny_loft" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFF7F3EE), Color(0xFFE8E1D8)), a.top, floorY), wallRect.topLeft, wallRect.size)
            val bh = a.height * 0.045f; val bw = bh * 2.6f
            var row = 0; var y = a.top
            while (y < floorY) {
                var x = a.left - (if (row % 2 == 0) 0f else bw / 2)
                while (x < a.right) { drawRect(Color(0x14000000), Offset(x, y), Size(bw, bh), style = Stroke(1.2f)); x += bw }
                y += bh; row++
            }
        }
        "forest_cabin" -> {
            val logH = a.height * 0.075f
            var y = a.top; var i = 0
            while (y < floorY) {
                val base = if (i % 2 == 0) Color(0xFF9C6B43) else Color(0xFF8E5F3A)
                drawRect(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.12f), base, lerp(base, Color.Black, 0.35f)), y, y + logH), Offset(a.left, y), Size(a.width, logH))
                y += logH; i++
            }
        }
        "night_city" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF2B3040), Color(0xFF1F232F)), a.top, floorY), wallRect.topLeft, wallRect.size)
            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color(0x22FF4FD8), Color.Transparent), a.left + a.width * 0.6f, a.right), Offset(a.left + a.width * 0.55f, a.top), Size(a.width * 0.45f, floorY - a.top))
        }
        "space_station" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF5B6676), Color(0xFF3C4552)), a.top, floorY), wallRect.topLeft, wallRect.size)
            val pw = a.width / 6f
            for (i in 0..6) drawLine(Color(0x33000000), Offset(a.left + i * pw, a.top), Offset(a.left + i * pw, floorY), 2f)
            for (j in 0..3) drawLine(Color(0x22000000), Offset(a.left, a.top + j * (floorY - a.top) / 3), Offset(a.right, a.top + j * (floorY - a.top) / 3), 2f)
            val rnd = Random(1)
            repeat(40) { drawCircle(Color(0x55FFFFFF), 1.6f, Offset(a.left + rnd.nextFloat() * a.width, a.top + rnd.nextFloat() * (floorY - a.top))) }
        }
        else -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFFEBD8BE), Color(0xFFDCC3A2)), a.top, floorY), wallRect.topLeft, wallRect.size)
            val sw = a.width / 28f
            for (i in 0..28) if (i % 2 == 0) drawRect(Color(0x0F7A4E2D), Offset(a.left + i * sw, a.top), Size(sw, floorY - a.top))
            drawRect(Color(0xFFBF9A73), Offset(a.left, floorY - a.height * 0.04f), Size(a.width, a.height * 0.04f)) // skirting
        }
    }
}

private fun DrawScope.drawFloor(id: String, a: Rect, floorY: Float, dark: Float) {
    val fr = Rect(a.left, floorY, a.right, a.bottom)
    when (id) {
        "space_station" -> {
            drawRect(Brush.verticalGradient(listOf(Color(0xFF2C323C), Color(0xFF1C2028)), floorY, a.bottom), fr.topLeft, fr.size)
            val step = a.height * 0.06f
            var y = floorY; while (y < a.bottom) { drawLine(Color(0x3354E1FF), Offset(a.left, y), Offset(a.right, y), 1.5f); y += step }
            for (i in -10..10) drawLine(Color(0x2254E1FF), Offset(a.center.x, floorY), Offset(a.center.x + i * a.width * 0.12f, a.bottom), 1.5f)
        }
        "night_city" -> drawRect(Brush.verticalGradient(listOf(Color(0xFF4A4E58), Color(0xFF34373F)), floorY, a.bottom), fr.topLeft, fr.size)
        else -> {
            val (c1, c2) = when (id) {
                "sunny_loft" -> Color(0xFFDDB98C) to Color(0xFFC89F70)
                "forest_cabin" -> Color(0xFF6B4528) to Color(0xFF55361F)
                else -> Color(0xFFB27B4C) to Color(0xFF946236)
            }
            drawRect(Brush.verticalGradient(listOf(c1, c2), floorY, a.bottom), fr.topLeft, fr.size)
            val plankH = (a.bottom - floorY) / 5f
            for (i in 0..5) drawLine(Color(0x26000000), Offset(a.left, floorY + i * plankH), Offset(a.right, floorY + i * plankH), 1.5f)
            val rnd = Random(4)
            for (i in 0 until 5) {
                var x = a.left + rnd.nextFloat() * a.width * 0.3f
                while (x < a.right) { drawLine(Color(0x22000000), Offset(x, floorY + i * plankH), Offset(x, floorY + (i + 1) * plankH), 1.5f); x += a.width * (0.22f + rnd.nextFloat() * 0.15f) }
            }
        }
    }
    // rug
    val rugColor = when (id) { "sunny_loft" -> Color(0xFF7FB7BE); "forest_cabin" -> Color(0xFFB5473A); "night_city" -> Color(0xFF6B4FA0); "space_station" -> Color(0x0000000); else -> Color(0xFFC0583E) }
    if (rugColor.alpha > 0f) {
        val rug = Rect(a.left + a.width * 0.3f, floorY + a.height * 0.05f, a.left + a.width * 0.72f, a.bottom - a.height * 0.03f)
        drawOval(rugColor, rug.topLeft, rug.size)
        drawOval(lerp(rugColor, Color.White, 0.35f), rug.topLeft + Offset(rug.width * 0.08f, rug.height * 0.12f), Size(rug.width * 0.84f, rug.height * 0.76f), style = Stroke(a.height * 0.008f))
    }
}

private fun DrawScope.drawWindow(id: String, r: Rect, sky: SkyState, phase: Float) {
    val clip = Path().apply {
        when (id) {
            "space_station" -> addOval(r)
            "sunny_loft" -> {
                moveTo(r.left, r.bottom); lineTo(r.left, r.top + r.width / 2)
                arcTo(Rect(r.left, r.top, r.right, r.top + r.width), 180f, 180f, false)
                lineTo(r.right, r.bottom); close()
            }
            else -> addRoundRect(androidx.compose.ui.geometry.RoundRect(r, CornerRadius(6f)))
        }
    }
    clipPath(clip) {
        if (id == "space_station") {
            drawRect(Color(0xFF02030A), r.topLeft, r.size)
            val rnd = Random(12)
            repeat(80) { drawCircle(Color.White.copy(alpha = 0.3f + rnd.nextFloat() * 0.7f), 0.8f + rnd.nextFloat() * 1.6f, Offset(r.left + rnd.nextFloat() * r.width, r.top + rnd.nextFloat() * r.height)) }
            val pc = Offset(r.left + r.width * (0.65f - 0.1f * sin(phase * 2 * PI).toFloat()), r.top + r.height * 0.62f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFF7FD3FF), Color(0xFF2E6FD6), Color(0xFF0B1E4A)), pc - Offset(r.width * 0.08f, r.width * 0.08f), r.width * 0.42f), r.width * 0.32f, pc)
            drawOval(Color(0x66FFFFFF), Offset(pc.x - r.width * 0.5f, pc.y - r.width * 0.05f), Size(r.width, r.width * 0.1f), style = Stroke(2.5f))
            return@clipPath
        }
        val (top, bottom) = skyColors(sky.hour)
        val gray = when (sky.condition) { Condition.CLOUDY, Condition.FOG -> 0.45f; Condition.RAIN, Condition.DRIZZLE, Condition.SNOW -> 0.55f; Condition.THUNDER -> 0.7f; else -> 0f }
        val g = Color(0xFF8B95A5)
        drawRect(Brush.verticalGradient(listOf(lerp(top, g, gray), lerp(bottom, g, gray)), r.top, r.bottom), r.topLeft, r.size)
        val dark = darkness(sky.hour)
        if (dark > 0.5f && gray < 0.5f) {
            val rnd = Random(21)
            repeat(40) { drawCircle(Color.White.copy(alpha = (dark - 0.5f) * 2f * (0.3f + rnd.nextFloat() * 0.7f)), 0.8f + rnd.nextFloat() * 1.4f, Offset(r.left + rnd.nextFloat() * r.width, r.top + rnd.nextFloat() * r.height * 0.7f)) }
        }
        // sun or moon on an arc across the window
        val isDayTime = sky.hour in 6.5f..19.5f
        val t = if (isDayTime) (sky.hour - 6.5f) / 13f else (((sky.hour + 24f - 19.5f) % 24f) / 11f).coerceIn(0f, 1f)
        val body = Offset(r.left + r.width * (0.1f + 0.8f * t), r.top + r.height * (0.55f - 0.4f * sin(PI * t).toFloat()))
        if (gray < 0.6f) {
            if (isDayTime) {
                drawCircle(Brush.radialGradient(listOf(Color(0x66FFF3B0), Color.Transparent), body, r.width * 0.35f), r.width * 0.35f, body)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF6C8), Color(0xFFFFC94A)), body, r.width * 0.09f), r.width * 0.08f, body)
            } else {
                val mr = r.width * 0.065f
                drawCircle(Color(0xFFF2EEDC), mr, body)
                val illum = ((1 - cos(2 * PI * sky.moonPhase)) / 2).toFloat()
                val dir = if (sky.moonPhase < 0.5) -1f else 1f
                drawCircle(lerp(top, g, gray), mr * 1.02f, body + Offset(dir * mr * 2f * illum, 0f))
            }
        }
        // outdoor silhouette
        drawOutside(id, r, dark)
        // clouds
        val cloudCount = when (sky.condition) { Condition.PARTLY_CLOUDY -> 2; Condition.MOSTLY_CLEAR -> 1; Condition.CLOUDY, Condition.RAIN, Condition.DRIZZLE, Condition.THUNDER, Condition.SNOW, Condition.FOG -> 4; else -> 0 }
        val cloudColor = lerp(Color.White, Color(0xFF6E7684), gray * 0.8f + dark * 0.4f)
        for (i in 0 until cloudCount) {
            val x = r.left + ((phase * 0.6f + i * 0.31f) % 1.3f - 0.15f) * r.width
            val y = r.top + r.height * (0.15f + (i % 2) * 0.15f)
            val s = r.width * (0.16f + (i % 3) * 0.04f)
            drawCircle(cloudColor.copy(alpha = 0.9f), s * 0.5f, Offset(x, y))
            drawCircle(cloudColor.copy(alpha = 0.9f), s * 0.38f, Offset(x + s * 0.45f, y + s * 0.08f))
            drawCircle(cloudColor.copy(alpha = 0.9f), s * 0.33f, Offset(x - s * 0.45f, y + s * 0.1f))
        }
        when (sky.condition) {
            Condition.RAIN, Condition.DRIZZLE, Condition.THUNDER -> {
                val rnd = Random(33)
                val n = if (sky.condition == Condition.DRIZZLE) 30 else 60
                repeat(n) {
                    val x = r.left + rnd.nextFloat() * r.width
                    val y = r.top + ((rnd.nextFloat() + phase * 6f) % 1f) * r.height
                    drawLine(Color(0xAAD6E6FF), Offset(x, y), Offset(x - r.width * 0.02f, y + r.height * 0.06f), 1.6f, StrokeCap.Round)
                }
                if (sky.condition == Condition.THUNDER && (phase * 10f) % 1f < 0.06f) drawRect(Color(0x99FFFFFF), r.topLeft, r.size)
            }
            Condition.SNOW -> {
                val rnd = Random(44)
                repeat(50) {
                    val y = r.top + ((rnd.nextFloat() + phase * 1.5f) % 1f) * r.height
                    val x = r.left + rnd.nextFloat() * r.width + sin(y / 20f) * 4f
                    drawCircle(Color.White.copy(alpha = 0.9f), 1.5f + rnd.nextFloat() * 2f, Offset(x, y))
                }
            }
            Condition.FOG -> drawRect(Brush.verticalGradient(listOf(Color(0x33FFFFFF), Color(0xAAE0E4EA)), r.top, r.bottom), r.topLeft, r.size)
            else -> {}
        }
        // glass reflection
        drawLine(Color(0x22FFFFFF), Offset(r.left + r.width * 0.15f, r.bottom), Offset(r.left + r.width * 0.55f, r.top), r.width * 0.06f)
    }
    // frame
    val frame = when (id) { "forest_cabin" -> Color(0xFF5A3A22); "night_city" -> Color(0xFF15171D); "space_station" -> Color(0xFF9AA6B5); else -> Color(0xFFF6F1E8) }
    drawPath(clip, frame, style = Stroke(r.width * 0.035f))
    if (id != "space_station") {
        drawLine(frame, Offset(r.center.x, r.top + (if (id == "sunny_loft") r.width * 0.0f else 0f)), Offset(r.center.x, r.bottom), r.width * 0.025f)
        drawLine(frame, Offset(r.left, r.center.y), Offset(r.right, r.center.y), r.width * 0.025f)
        drawRoundRect(lerp(frame, Color.Black, 0.1f), Offset(r.left - r.width * 0.05f, r.bottom), Size(r.width * 1.1f, r.height * 0.05f), CornerRadius(4f))
    } else {
        for (i in 0 until 8) {
            val a = i * PI.toFloat() / 4
            drawCircle(Color(0xFF6B7684), r.width * 0.018f, r.center + Offset(cos(a) * r.width * 0.52f, sin(a) * r.width * 0.52f))
        }
    }
}

private fun DrawScope.drawOutside(id: String, r: Rect, dark: Float) {
    when (id) {
        "forest_cabin" -> {
            val c = lerp(Color(0xFF2F5D3A), Color(0xFF0C1A12), dark)
            for (i in 0 until 6) {
                val x = r.left + r.width * (i / 5f)
                val h = r.height * (0.35f + (i % 3) * 0.1f)
                val p = Path().apply { moveTo(x - r.width * 0.09f, r.bottom); lineTo(x, r.bottom - h); lineTo(x + r.width * 0.09f, r.bottom); close() }
                drawPath(p, c)
            }
        }
        "night_city", "sunny_loft" -> {
            val c = lerp(Color(0xFF7D8AA3), Color(0xFF10131E), dark * 0.9f + 0.1f)
            val rnd = Random(if (id == "night_city") 7 else 9)
            var x = r.left
            while (x < r.right) {
                val bw = r.width * (0.08f + rnd.nextFloat() * 0.08f)
                val bh = r.height * (if (id == "night_city") 0.3f + rnd.nextFloat() * 0.45f else 0.12f + rnd.nextFloat() * 0.18f)
                drawRect(c, Offset(x, r.bottom - bh), Size(bw, bh))
                if (dark > 0.3f) {
                    var wy = r.bottom - bh + 6f
                    while (wy < r.bottom - 4f) {
                        var wx = x + 4f
                        while (wx < x + bw - 5f) { if (rnd.nextFloat() < 0.45f) drawRect(Color(0xFFFFD27A).copy(alpha = dark), Offset(wx, wy), Size(3f, 4f)); wx += 7f }
                        wy += 9f
                    }
                }
                x += bw + 2f
            }
        }
        else -> {
            val c1 = lerp(Color(0xFF7DBA6A), Color(0xFF10201A), dark)
            val p = Path().apply {
                moveTo(r.left, r.bottom); lineTo(r.left, r.bottom - r.height * 0.18f)
                quadraticTo(r.left + r.width * 0.3f, r.bottom - r.height * 0.32f, r.left + r.width * 0.6f, r.bottom - r.height * 0.2f)
                quadraticTo(r.left + r.width * 0.85f, r.bottom - r.height * 0.1f, r.right, r.bottom - r.height * 0.22f)
                lineTo(r.right, r.bottom); close()
            }
            drawPath(p, c1)
        }
    }
}

private fun DrawScope.drawDecor(id: String, a: Rect, floorY: Float, dark: Float, phase: Float, lampOn: Boolean) {
    val w = a.width; val h = a.height
    when (id) {
        "cozy_room" -> {
            // framed picture
            val pr = Rect(a.left + w * 0.5f, a.top + h * 0.12f, a.left + w * 0.62f, a.top + h * 0.3f)
            drawRect(Color(0xFF7A5232), pr.topLeft, pr.size)
            drawRect(Brush.verticalGradient(listOf(Color(0xFF9FD3E0), Color(0xFFF2D08A))), pr.topLeft + Offset(6f, 6f), Size(pr.width - 12f, pr.height - 12f))
            drawCircle(Color(0xFFE76F51), pr.width * 0.12f, Offset(pr.center.x + pr.width * 0.15f, pr.center.y - pr.height * 0.1f))
            plant(Offset(a.left + w * 0.93f, floorY + h * 0.02f), h * 0.32f)
        }
        "sunny_loft" -> {
            plant(Offset(a.left + w * 0.43f, floorY + h * 0.03f), h * 0.36f)
            // hanging plant
            drawLine(Color(0xFF8D6E63), Offset(a.left + w * 0.62f, a.top), Offset(a.left + w * 0.62f, a.top + h * 0.18f), 2f)
            drawArc(Color(0xFFE07A5F), 0f, 180f, true, Offset(a.left + w * 0.6f, a.top + h * 0.15f), Size(w * 0.04f, h * 0.08f))
            for (i in 0 until 5) drawLine(Color(0xFF4CAF50), Offset(a.left + w * 0.62f, a.top + h * 0.2f), Offset(a.left + w * (0.6f + i * 0.01f), a.top + h * (0.3f + i * 0.03f)), 4f, StrokeCap.Round)
            if (dark > 0.2f) { // string lights
                for (i in 0 until 14) {
                    val x = a.left + w * (0.42f + i * 0.04f)
                    val y = a.top + h * 0.05f + sin(i * 0.9f) * h * 0.02f
                    drawCircle(listOf(Color(0xFFFFE082), Color(0xFFFFAB91), Color(0xFFB39DDB))[i % 3].copy(alpha = dark), h * 0.008f, Offset(x, y))
                }
            }
        }
        "forest_cabin" -> {
            // fireplace with live fire
            val fp = Rect(a.left + w * 0.45f, floorY - h * 0.3f, a.left + w * 0.66f, floorY)
            drawRect(Color(0xFF6D6D6D), fp.topLeft, fp.size)
            drawRect(Color(0xFF1B1210), fp.topLeft + Offset(fp.width * 0.15f, fp.height * 0.3f), Size(fp.width * 0.7f, fp.height * 0.7f))
            val fc = Offset(fp.center.x, fp.bottom - fp.height * 0.15f)
            for (i in 0 until 3) {
                val flick = sin((phase * 2 * PI * 6 + i * 2).toDouble()).toFloat()
                val fh = fp.height * (0.38f + 0.06f * flick - i * 0.08f)
                val p = Path().apply {
                    moveTo(fc.x - fp.width * (0.22f - i * 0.05f), fc.y)
                    quadraticTo(fc.x - fp.width * 0.1f, fc.y - fh * 0.6f, fc.x + flick * 4f, fc.y - fh)
                    quadraticTo(fc.x + fp.width * 0.1f, fc.y - fh * 0.6f, fc.x + fp.width * (0.22f - i * 0.05f), fc.y); close()
                }
                drawPath(p, listOf(Color(0xFFFF7043), Color(0xFFFFA726), Color(0xFFFFEE58))[i])
            }
            drawCircle(Brush.radialGradient(listOf(Color(0x55FF9800), Color.Transparent), fc, h * 0.5f), h * 0.5f, fc)
            drawRect(Color(0xFF4E4E4E), Offset(fp.left - w * 0.01f, fp.top - h * 0.03f), Size(fp.width + w * 0.02f, h * 0.035f))
        }
        "night_city" -> {
            // floor lamp
            val base = Offset(a.left + w * 0.64f, floorY + h * 0.02f)
            drawLine(Color(0xFF222222), base, base - Offset(0f, h * 0.48f), 4f)
            val shade = Path().apply { moveTo(base.x - w * 0.035f, base.y - h * 0.42f); lineTo(base.x + w * 0.035f, base.y - h * 0.42f); lineTo(base.x + w * 0.022f, base.y - h * 0.52f); lineTo(base.x - w * 0.022f, base.y - h * 0.52f); close() }
            drawPath(shade, if (lampOn) Color(0xFFFFE0A3) else Color(0xFF8A8172))
            // neon sign
            val sx = a.left + w * 0.56f; val sy = a.top + h * 0.15f
            drawCircle(Color(0x55FF4FD8), h * 0.08f, Offset(sx + w * 0.06f, sy + h * 0.05f))
            drawPath(heartPath(Offset(sx + w * 0.06f, sy + h * 0.06f), h * 0.05f), Color(0xFFFF4FD8), style = Stroke(3f))
        }
        "space_station" -> {
            val cx = a.left + w * 0.6f
            drawRoundRect(Color(0xFF2A303A), Offset(cx, a.top + h * 0.25f), Size(w * 0.16f, h * 0.2f), CornerRadius(8f))
            for (i in 0 until 6) {
                val on = ((phase * 8f + i * 0.37f) % 1f) > 0.4f
                drawCircle(listOf(Color(0xFF00E5FF), Color(0xFF76FF03), Color(0xFFFF5252))[i % 3].copy(alpha = if (on) 1f else 0.25f), h * 0.012f, Offset(cx + w * (0.025f + (i % 3) * 0.05f), a.top + h * (0.3f + (i / 3) * 0.06f)))
            }
            drawRect(Color(0xFF00E5FF).copy(alpha = 0.4f), Offset(cx + w * 0.02f, a.top + h * 0.41f), Size(w * 0.12f * ((phase * 3f) % 1f), h * 0.012f))
        }
    }
}

private fun DrawScope.plant(base: Offset, h: Float) {
    val pot = Path().apply { moveTo(base.x - h * 0.16f, base.y - h * 0.28f); lineTo(base.x + h * 0.16f, base.y - h * 0.28f); lineTo(base.x + h * 0.12f, base.y); lineTo(base.x - h * 0.12f, base.y); close() }
    for (i in 0 until 7) {
        val ang = (-PI * 0.85 + i * PI * 0.7 / 6).toFloat()
        val tip = Offset(base.x + cos(ang) * h * 0.45f, base.y - h * 0.3f + sin(ang) * h * 0.7f)
        val leaf = Path().apply {
            moveTo(base.x, base.y - h * 0.28f)
            quadraticTo((base.x + tip.x) / 2 + h * 0.08f, (base.y - h * 0.28f + tip.y) / 2, tip.x, tip.y)
            quadraticTo((base.x + tip.x) / 2 - h * 0.08f, (base.y - h * 0.28f + tip.y) / 2, base.x, base.y - h * 0.28f)
        }
        drawPath(leaf, listOf(Color(0xFF3E8E41), Color(0xFF57A85A), Color(0xFF2E7D32))[i % 3])
    }
    drawPath(pot, Brush.verticalGradient(listOf(Color(0xFFD9825B), Color(0xFFB0603D)), base.y - h * 0.28f, base.y))
}

// ----------------------------------------------------------------------------- beds, toys, bowl

fun DrawScope.drawBed(id: String, r: Rect) {
    when (id) {
        "cushion" -> {
            drawOval(Brush.radialGradient(listOf(Color(0xFF9C6ADE), Color(0xFF5E35B1)), r.center - Offset(0f, r.height * 0.2f), r.width * 0.6f), r.topLeft, r.size)
            for (i in -1..1) drawCircle(Color(0xFF4527A0), r.height * 0.04f, r.center + Offset(i * r.width * 0.22f, -r.height * 0.05f))
            drawOval(Color(0x33FFFFFF), r.topLeft + Offset(r.width * 0.15f, r.height * 0.1f), Size(r.width * 0.4f, r.height * 0.2f))
        }
        "cloud_bed" -> {
            val c = Color(0xFFF7FAFF)
            for (i in 0 until 5) drawCircle(Brush.radialGradient(listOf(Color.White, Color(0xFFDDE6F3)), r.center + Offset((i - 2) * r.width * 0.18f, -r.height * 0.1f), r.height * 0.6f),
                r.height * (0.38f + (i % 2) * 0.08f), Offset(r.left + r.width * (0.14f + i * 0.18f), r.center.y - (i % 2) * r.height * 0.1f))
            drawOval(c, r.topLeft + Offset(0f, r.height * 0.35f), Size(r.width, r.height * 0.6f))
        }
        "royal_bed" -> {
            drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFC62828), Color(0xFF8E0000))), Offset(r.left, r.top + r.height * 0.3f), Size(r.width, r.height * 0.7f), CornerRadius(r.height * 0.2f))
            drawRoundRect(Brush.horizontalGradient(Gold3), Offset(r.left, r.top + r.height * 0.25f), Size(r.width, r.height * 0.1f), CornerRadius(4f))
            drawOval(Color(0xFFFFF3E0), Offset(r.left + r.width * 0.06f, r.top + r.height * 0.1f), Size(r.width * 0.3f, r.height * 0.3f))
            for (i in 0..1) drawLine(Brush.verticalGradient(Gold3), Offset(r.left + i * r.width, r.top - r.height * 0.8f), Offset(r.left + i * r.width, r.bottom), 5f)
            val canopy = Path().apply { moveTo(r.left - 6f, r.top - r.height * 0.8f); quadraticTo(r.center.x, r.top - r.height * 0.4f, r.right + 6f, r.top - r.height * 0.8f); lineTo(r.right + 6f, r.top - r.height * 0.95f); lineTo(r.left - 6f, r.top - r.height * 0.95f); close() }
            drawPath(canopy, Color(0xFFB71C1C))
        }
        else -> { // wicker basket
            drawOval(Brush.verticalGradient(listOf(Color(0xFFD9A066), Color(0xFF9C6630)), r.top, r.bottom), r.topLeft, r.size)
            for (i in 1 until 10) {
                val x = r.left + r.width * i / 10f
                drawLine(Color(0x33000000), Offset(x, r.top + r.height * 0.3f), Offset(x, r.bottom - r.height * 0.1f), 1.5f)
            }
            drawOval(Color(0xFFE9D5C0), r.topLeft + Offset(r.width * 0.08f, r.height * 0.05f), Size(r.width * 0.84f, r.height * 0.45f))
            drawOval(Color(0xFFB07A44), r.topLeft, Size(r.width, r.height * 0.55f), style = Stroke(r.height * 0.1f))
        }
    }
}

private val Gold3 = listOf(Color(0xFFFFE58A), Color(0xFFE0A526), Color(0xFFA86F12))

fun DrawScope.drawToy(id: String, at: Offset, s: Float, phase: Float = 0f) {
    when (id) {
        "feather" -> rotate(-35f + 6f * sin(phase * 2 * PI.toFloat()), at) {
            drawLine(Color(0xFF8D6E63), at, at + Offset(0f, -s * 1.6f), s * 0.08f, StrokeCap.Round)
            for (i in 0 until 3) drawOval(listOf(Color(0xFF4DD0E1), Color(0xFFFF8A65), Color(0xFFBA68C8))[i], at + Offset(-s * 0.18f + i * s * 0.12f, -s * 2.4f), Size(s * 0.22f, s * 0.9f))
        }
        "plush_star" -> {
            val p = Path()
            for (i in 0 until 10) {
                val a = -PI / 2 + i * PI / 5
                val rr = if (i % 2 == 0) s else s * 0.48f
                val pt = Offset(at.x + cos(a).toFloat() * rr, at.y - s * 0.7f + sin(a).toFloat() * rr)
                if (i == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
            }
            p.close()
            drawPath(p, Brush.radialGradient(listOf(Color(0xFFFFF59D), Color(0xFFFBC02D)), at - Offset(0f, s), s * 1.4f))
            drawCircle(Color(0xFF3E2723), s * 0.07f, at + Offset(-s * 0.18f, -s * 0.75f)); drawCircle(Color(0xFF3E2723), s * 0.07f, at + Offset(s * 0.18f, -s * 0.75f))
        }
        "rocket" -> rotate(-20f, at) {
            drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFECEFF1), Color(0xFFB0BEC5)), at.x - s * 0.3f, at.x + s * 0.3f), Offset(at.x - s * 0.3f, at.y - s * 1.6f), Size(s * 0.6f, s * 1.4f), CornerRadius(s * 0.3f))
            drawCircle(Color(0xFF29B6F6), s * 0.15f, at + Offset(0f, -s * 1.1f))
            drawPath(Path().apply { moveTo(at.x - s * 0.3f, at.y - s * 0.5f); lineTo(at.x - s * 0.55f, at.y - s * 0.1f); lineTo(at.x - s * 0.3f, at.y - s * 0.2f); close() }, Color(0xFFE53935))
            drawPath(Path().apply { moveTo(at.x + s * 0.3f, at.y - s * 0.5f); lineTo(at.x + s * 0.55f, at.y - s * 0.1f); lineTo(at.x + s * 0.3f, at.y - s * 0.2f); close() }, Color(0xFFE53935))
        }
        else -> { // ball of yarn
            val c = Offset(at.x, at.y - s * 0.5f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFF6E6E), Color(0xFFC62828)), c - Offset(s * 0.2f, s * 0.2f), s * 0.8f), s * 0.5f, c)
            for (i in 0 until 4) drawArc(Color(0x55FFFFFF), 20f + i * 40f, 120f, false, c - Offset(s * 0.5f, s * (0.5f - i * 0.08f)), Size(s, s * 0.9f), style = Stroke(s * 0.04f))
            val thread = Path().apply { moveTo(c.x + s * 0.4f, c.y + s * 0.3f); cubicTo(c.x + s, c.y + s * 0.6f, c.x + s * 1.2f, c.y + s * 0.2f, c.x + s * 1.6f, c.y + s * 0.5f) }
            drawPath(thread, Color(0xFFC62828), style = Stroke(s * 0.05f, cap = StrokeCap.Round))
        }
    }
}

fun DrawScope.drawBowl(at: Offset, s: Float, full: Boolean) {
    if (full) for (i in 0 until 6) drawCircle(Color(0xFF8D5524), s * 0.12f, at + Offset(-s * 0.35f + i * s * 0.14f, -s * 0.32f - (i % 2) * s * 0.06f))
    val p = Path().apply { moveTo(at.x - s * 0.6f, at.y - s * 0.3f); lineTo(at.x + s * 0.6f, at.y - s * 0.3f); lineTo(at.x + s * 0.42f, at.y); lineTo(at.x - s * 0.42f, at.y); close() }
    drawPath(p, Brush.verticalGradient(listOf(Color(0xFF64B5F6), Color(0xFF1E88E5)), at.y - s * 0.3f, at.y))
    drawOval(Color(0xFF90CAF9), Offset(at.x - s * 0.6f, at.y - s * 0.38f), Size(s * 1.2f, s * 0.16f))
}

/** A small preview picture of any shop item. */
fun DrawScope.drawItemIcon(id: String, slot: com.deskling.core.Slot, r: Rect) {
    when (slot) {
        com.deskling.core.Slot.BED -> drawBed(id, Rect(r.left + r.width * 0.08f, r.top + r.height * 0.4f, r.right - r.width * 0.08f, r.bottom - r.height * 0.1f))
        com.deskling.core.Slot.TOY -> drawToy(id, Offset(r.center.x, r.bottom - r.height * 0.18f), r.height * 0.38f)
        com.deskling.core.Slot.BACKDROP -> drawRoom(id, SkyState(14f, Condition.PARTLY_CLOUDY), 0.3f, r)
        else -> {
            // a little mannequin head to show wearables
            val hr = r.height * 0.26f
            val c = Offset(r.center.x, r.center.y + r.height * 0.02f)
            drawCircle(Color(0xFFE7D7C6), hr, c)
            drawCircle(Color(0xFF3B2A25), hr * 0.12f, c + Offset(-hr * 0.42f, -hr * 0.05f)); drawCircle(Color(0xFF3B2A25), hr * 0.12f, c + Offset(hr * 0.42f, -hr * 0.05f))
            when (slot) {
                com.deskling.core.Slot.NECK -> drawNeckwear(id, Offset(c.x, c.y + hr * 1.05f), hr * 2.2f)
                com.deskling.core.Slot.HEAD -> drawHeadwearIcon(id, c, hr)
                else -> drawEyewearIcon(id, c, hr)
            }
        }
    }
}

private fun DrawScope.drawHeadwearIcon(id: String, c: Offset, hr: Float) = headwearAt(id, c.x, c.y, hr)

private fun DrawScope.drawEyewearIcon(id: String, c: Offset, hr: Float) = eyewearAt(id, c.x, c.y - hr * 0.05f, hr, hr * 0.24f)
