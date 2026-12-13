package com.deskling.core

import com.deskling.core.HomeWidget.AIR
import com.deskling.core.HomeWidget.CLOCKS
import com.deskling.core.HomeWidget.COUNTDOWNS
import com.deskling.core.HomeWidget.NOTE
import com.deskling.core.HomeWidget.SKY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class HomeWidgetsTest {
    private val two = HomeWidgets(WidgetLayout.TWO, single = listOf(CLOCKS), left = listOf(CLOCKS, NOTE), right = listOf(AIR))

    @Test fun defaultsToTwoSpotsWithEveryWidgetPlacedOnce() {
        val d = HomeWidgets()
        assertEquals(2, d.spots.size)
        assertEquals(HomeWidget.entries.toSet(), (d.left + d.right).toSet())
        assertEquals(HomeWidget.entries.size, d.left.size + d.right.size)
        assertEquals(HomeWidget.entries.toSet(), d.single.toSet())
    }

    @Test fun addingMovesAWidgetBetweenSpots() {
        val w = two.add(1, CLOCKS)
        assertEquals(listOf(NOTE), w.left)
        assertEquals(listOf(AIR, CLOCKS), w.right)
        assertEquals(listOf(CLOCKS, NOTE, SKY), two.add(0, SKY).left)
    }

    @Test fun removeAndMoveWorkWithinASpot() {
        assertEquals(listOf(NOTE), two.remove(0, CLOCKS).left)
        assertEquals(listOf(NOTE, CLOCKS), two.move(0, CLOCKS, +1).left)
        assertSame(two, two.move(0, CLOCKS, -1)) // already first
        assertSame(two, two.move(1, CLOCKS, +1)) // not in that spot
    }

    @Test fun oneLargeSpotHasItsOwnList() {
        val one = two.copy(layout = WidgetLayout.ONE)
        assertEquals(listOf(listOf(CLOCKS)), one.spots)
        val added = one.add(0, AIR).add(0, AIR)
        assertEquals(listOf(CLOCKS, AIR), added.single)
        assertEquals(two.left, added.left) // the two-spot lists are untouched
        assertEquals(listOf(AIR, CLOCKS), added.move(0, AIR, -1).single)
        assertEquals(listOf(COUNTDOWNS, AIR, SKY, NOTE), one.addable(0))
    }
}
