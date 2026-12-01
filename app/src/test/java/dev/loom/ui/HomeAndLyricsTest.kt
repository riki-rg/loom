package dev.loom.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The feed's block order, the lyric layout preference and the island's clearance from the status
 * bar are all decisions that are invisible until someone looks at the screen, so they are pinned
 * here instead.
 */
class HomeAndLyricsTest {

    /** The page must not draw the same five blocks in the same order every day. */
    @Test
    fun theFeedOrderChangesWithTheDay() {
        val days = (1..28).map { feedOrder(personal = false, dayOfYear = it) }
        assertTrue(
            "the order never changed across 28 days: the home page is monotonous",
            days.toSet().size > 1,
        )
        // But one day must be stable: a random order per recomposition would move blocks under
        // the user's finger while they scroll.
        assertEquals(feedOrder(personal = false, dayOfYear = 100), feedOrder(personal = false, dayOfYear = 100))
    }

    /** Every block must be placed exactly once, or a shelf silently disappears. */
    @Test
    fun everyBlockIsPlacedExactlyOnce() {
        (1..40).forEach { day ->
            val order = feedOrder(personal = false, dayOfYear = day)
            assertEquals("day $day: wrong number of blocks", 5, order.size)
            assertEquals("day $day: a block was dropped or duplicated", (0..4).toList(), order.sorted())
        }
    }

    /** Home and For You are different pages; they must not share one order. */
    @Test
    fun theTwoTabsDoNotShareAnOrder() {
        val same = (1..20).count { feedOrder(false, it) == feedOrder(true, it) }
        assertNotEquals("Home and For You always lay out identically", 20, same)
    }

    /** The card must sit clear of the status bar, not under it and not half a screen down. */
    @Test
    fun theIslandClearsTheStatusBarWithoutFloatingAway() {
        val density = 2.75f
        val inset = 100
        val y = IslandSpec.topPx(density, inset)
        assertTrue("the card starts under the status bar: y=$y inset=$inset", y >= inset)
        val gap = (y - inset) / density
        assertTrue("the card is glued to the strip: gap=${gap}dp", gap >= 2f)
        assertTrue("the card floats too far down: gap=${gap}dp", gap <= 8f)
    }
}
