package com.deskling.core

import com.deskling.core.AmbientMode.DAY
import com.deskling.core.AmbientMode.EVENING
import com.deskling.core.AmbientMode.NIGHT
import org.junit.Assert.assertEquals
import org.junit.Test

class ModeGateTest {
    @Test fun firstReadingAppliesAtOnce() {
        val g = ModeGate()
        assertEquals(NIGHT, g.update(NIGHT, nowMs = 0, lastTouchMs = 0))
    }

    @Test fun briefShadowDoesNotTriggerNight() {
        val g = ModeGate()
        g.update(DAY, 0, 0)
        assertEquals(DAY, g.update(NIGHT, 100_000, 0))
        assertEquals(DAY, g.update(NIGHT, 110_000, 0))
        assertEquals(DAY, g.update(DAY, 112_000, 0)) // hand moved away
        assertEquals(DAY, g.update(NIGHT, 125_000, 0)) // timer restarts
    }

    @Test fun darkRoomGoesNightAfterDelay() {
        val g = ModeGate(darkerDelayMs = 30_000, touchQuietMs = 30_000)
        g.update(DAY, 0, 0)
        assertEquals(DAY, g.update(NIGHT, 100_000, 0))
        assertEquals(DAY, g.update(NIGHT, 129_000, 0))
        assertEquals(NIGHT, g.update(NIGHT, 130_000, 0))
    }

    @Test fun recentTouchHoldsOffDarkening() {
        val g = ModeGate(darkerDelayMs = 30_000, touchQuietMs = 30_000)
        g.update(DAY, 0, 0)
        g.update(NIGHT, 100_000, 120_000)
        assertEquals(DAY, g.update(NIGHT, 140_000, lastTouchMs = 120_000))
        assertEquals(NIGHT, g.update(NIGHT, 150_000, lastTouchMs = 120_000))
    }

    @Test fun brighteningIsImmediate() {
        val g = ModeGate()
        g.update(NIGHT, 0, 0)
        assertEquals(DAY, g.update(DAY, 1_000, 1_000))
    }

    @Test fun eveningThenNightEachWait() {
        val g = ModeGate(darkerDelayMs = 30_000, touchQuietMs = 0)
        g.update(DAY, 0, 0)
        g.update(EVENING, 1_000, 0)
        assertEquals(EVENING, g.update(EVENING, 31_000, 0))
        assertEquals(EVENING, g.update(NIGHT, 32_000, 0))
        assertEquals(NIGHT, g.update(NIGHT, 62_000, 0))
    }
}
