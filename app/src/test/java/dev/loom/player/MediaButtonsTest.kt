package dev.loom.player

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The lock-screen media widget is the system's own, and it only shows what the session reports.
 *
 * Media button preferences replace the default button set wholesale: listing the two seek buttons
 * without the transport ones left the widget with no previous/next, so a song played and shuffled
 * on with no way to skip.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MediaButtonsTest {

    @Test
    fun theWidgetKeepsPreviousAndNext() {
        val commands = PlaybackService.mediaButtons().mapNotNull { it.playerCommand }
        assertTrue(
            "the lock screen lost previous: $commands",
            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM in commands,
        )
        assertTrue(
            "the lock screen lost next: $commands",
            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM in commands,
        )
    }

    /**
     * Repeat and shuffle replaced the seek buttons. They are the two modes the lock screen cannot
     * reach otherwise, and both must be present or the widget silently shows fewer slots.
     */
    @Test
    fun theWidgetOffersRepeatAndShuffle() {
        val actions = PlaybackService.mediaButtons()
            .mapNotNull { it.sessionCommand?.customAction }
            .filter { it.isNotEmpty() }
        assertEquals(
            listOf(PlaybackService.ACTION_REPEAT_CYCLE, PlaybackService.ACTION_SHUFFLE),
            actions,
        )
    }

    /** Every button needs an icon, or the widget renders an empty slot. */
    @Test
    fun everyButtonHasAnIcon() {
        val ids = PlaybackService.mediaButtons().map { it.iconResId }
        assertTrue("a button has no icon: $ids", ids.all { it != 0 })
        assertEquals("duplicate icons would make two buttons look the same", ids.size, ids.toSet().size)
    }

    /**
     * One button cycles off -> all -> one -> off. A wrong step loses a mode with no visible error,
     * so the wrap is asserted rather than assumed.
     */
    @Test
    fun repeatCyclesThroughAllThreeModesAndWraps() {
        val off = Player.REPEAT_MODE_OFF
        val all = Player.REPEAT_MODE_ALL
        val one = Player.REPEAT_MODE_ONE
        assertEquals(all, PlaybackService.nextRepeatMode(off))
        assertEquals(one, PlaybackService.nextRepeatMode(all))
        assertEquals(off, PlaybackService.nextRepeatMode(one))
        // Back to the start: the cycle must close, not run off.
        assertEquals(all, PlaybackService.nextRepeatMode(PlaybackService.nextRepeatMode(one)))
    }
}
