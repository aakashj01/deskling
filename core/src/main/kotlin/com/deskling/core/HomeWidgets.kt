package com.deskling.core

import kotlinx.serialization.Serializable

/** The small cards that can sit on the home screen. */
enum class HomeWidget(val label: String, val blurb: String) {
    CLOCKS("World clocks", "Time in other cities"),
    COUNTDOWNS("Countdowns", "Days to trips and birthdays"),
    AIR("Air & UV", "Air quality and UV index"),
    SKY("Sky & time", "Moon, sunrise, sunset"),
    NOTE("Sticky note", "A note you draw"),
}

enum class WidgetLayout(val label: String) { ONE("One large"), TWO("Two side by side") }

/**
 * Which widgets show on the home screen and where. With [WidgetLayout.TWO] there are two spots
 * side by side ([left], [right]); with [WidgetLayout.ONE] a single wide spot ([single]). A spot
 * with several widgets turns through them. Each layout keeps its own lists, so switching back
 * and forth loses nothing. In the two-spot layout a widget lives in one spot at a time.
 */
@Serializable
data class HomeWidgets(
    val layout: WidgetLayout = WidgetLayout.TWO,
    val single: List<HomeWidget> = listOf(HomeWidget.CLOCKS, HomeWidget.COUNTDOWNS, HomeWidget.AIR, HomeWidget.SKY, HomeWidget.NOTE),
    val left: List<HomeWidget> = listOf(HomeWidget.CLOCKS, HomeWidget.COUNTDOWNS, HomeWidget.NOTE),
    val right: List<HomeWidget> = listOf(HomeWidget.AIR, HomeWidget.SKY),
) {
    /** The spots for the current layout, left to right. */
    val spots: List<List<HomeWidget>> get() = if (layout == WidgetLayout.ONE) listOf(single) else listOf(left, right)

    private fun withSpot(spot: Int, list: List<HomeWidget>): HomeWidgets = when {
        layout == WidgetLayout.ONE -> copy(single = list)
        spot == 0 -> copy(left = list)
        else -> copy(right = list)
    }

    /** Puts [w] at the end of [spot], taking it out of the other spot first. */
    fun add(spot: Int, w: HomeWidget): HomeWidgets {
        if (layout == WidgetLayout.ONE) return if (w in single) this else copy(single = single + w)
        val l = left - w
        val r = right - w
        return if (spot == 0) copy(left = l + w, right = r) else copy(left = l, right = r + w)
    }

    fun remove(spot: Int, w: HomeWidget): HomeWidgets = withSpot(spot, spots[spot] - w)

    /** Moves [w] one place earlier ([delta] -1) or later (+1) in its spot. */
    fun move(spot: Int, w: HomeWidget, delta: Int): HomeWidgets {
        val list = spots[spot].toMutableList()
        val i = list.indexOf(w)
        val j = i + delta
        if (i < 0 || j !in list.indices) return this
        list.removeAt(i); list.add(j, w)
        return withSpot(spot, list)
    }

    /** Widgets that could be added to [spot]. */
    fun addable(spot: Int): List<HomeWidget> = HomeWidget.entries.filter { it !in spots[spot] }
}
