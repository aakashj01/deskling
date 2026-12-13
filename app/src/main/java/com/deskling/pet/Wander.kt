package com.deskling.pet

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Gentle start and stop, steady in the middle: how a small animal trots across a floor. */
private val TrotEasing = CubicBezierEasing(0.35f, 0f, 0.65f, 1f)

/**
 * Where a pet is along a line and whether it is on the move. [x] is in whatever unit the caller
 * picks (a fraction of a room's width, or pixels from the pet's spot); [walkTo] moves it there at
 * [unitsPerSecond], turning the pet to face the way it goes.
 */
class Walker(start: Float) {
    val x = Animatable(start)
    var walking by mutableStateOf(false)
        private set
    var facing by mutableFloatStateOf(0f)
        private set

    suspend fun walkTo(target: Float, unitsPerSecond: Float) {
        val d = target - x.value
        if (abs(d) < 1e-4f || unitsPerSecond <= 0f) return
        facing = sign(d)
        walking = true
        try {
            val ms = (abs(d) / unitsPerSecond * 1000f).roundToInt().coerceIn(300, 12_000)
            x.animateTo(target, tween(ms, easing = TrotEasing))
        } finally {
            walking = false
        }
    }

    /** Puts the pet somewhere at once, standing still. */
    suspend fun place(at: Float) {
        walking = false
        x.snapTo(at)
    }
}
