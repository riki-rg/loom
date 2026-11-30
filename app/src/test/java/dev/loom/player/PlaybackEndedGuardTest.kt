package dev.loom.player

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A track that never played must not advance the queue.
 *
 * The symptom: open a song, press play, and the app jumps straight to the next one. Media3
 * reports STATE_ENDED for an item that failed to open, with the position still at zero, and the
 * end-of-track handler advanced the queue from there.
 */
class PlaybackEndedGuardTest {

    /** The decision the listener makes: may this ENDED event advance the queue? */
    private fun mayAdvance(positionMs: Long, alreadyEnded: Boolean) =
        Playback.mayAdvance(positionMs, alreadyEnded)

    @Test
    fun anItemThatNeverPlayedDoesNotAdvance() {
        assertFalse(
            "a failed item reports ENDED at position 0; advancing there is the play bug",
            mayAdvance(positionMs = 0L, alreadyEnded = false),
        )
    }

    @Test
    fun aTrackThatActuallyPlayedAdvances() {
        assertTrue(mayAdvance(positionMs = 179_000L, alreadyEnded = false))
    }

    @Test
    fun aRepeatCallbackForTheSameItemDoesNotAdvanceTwice() {
        assertFalse(mayAdvance(positionMs = 179_000L, alreadyEnded = true))
    }
}
