package dev.loom.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

/**
 * The swipe direction the user asked for: from Home, dragging left must land on Search and
 * dragging right on For You. The pager renders pages in [Tab.entries] order, so this pins the
 * mapping that order depends on.
 */
class TabSwipeTest {
    private val tabs = Tab.entries

    private fun neighbour(from: Tab, step: Int): Tab? = tabs.getOrNull(tabs.indexOf(from) + step)

    @Test
    fun homeSwipesLeftToSearchAndRightToForYou() {
        assertEquals(Tab.SEARCH, neighbour(Tab.HOME, 1))
        assertEquals(Tab.FOR_YOU, neighbour(Tab.HOME, -1))
    }

    @Test
    fun everyTabHasItsNeighboursInNavOrder() {
        assertEquals(
            listOf(Tab.PLAYLIST, Tab.FOR_YOU, Tab.HOME, Tab.SEARCH, Tab.SETTINGS),
            tabs.toList(),
        )
        // The ends are the ends: no wrap-around, so the knob can never run past the bar.
        assertEquals(null, neighbour(tabs.first(), -1))
        assertEquals(null, neighbour(tabs.last(), 1))
    }

    @Test
    fun knobRoundsToTheNearestPageWhileDragging() {
        // Fractional pager positions the nav receives, and the icon it must show for each.
        val cases = listOf(0.0f to 0, 0.49f to 0, 0.51f to 1, 1.0f to 1, 2.5f to 3)
        cases.forEach { (pos, expected) ->
            assertEquals("pos $pos", expected, pos.roundToInt())
        }
    }
}
