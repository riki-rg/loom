package dev.loom.player

import android.graphics.Color
import dev.loom.ui.IslandSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The island is a black pill, so the ink is fixed — but a poster can be any colour and the
 * waveform borrows it. These are the cases that made the wave vanish into the card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IslandContrastTest {

    private val posters = listOf(
        "near-white" to Color.rgb(250, 250, 252),
        "bright yellow" to Color.rgb(255, 214, 10),
        "pale pink" to Color.rgb(255, 205, 220),
        "vivid cyan" to Color.rgb(0, 220, 230),
        "royal blue" to Color.rgb(40, 60, 200),
        "deep purple" to Color.rgb(70, 30, 110),
        "near-black" to Color.rgb(8, 8, 10),
        "mid grey" to Color.rgb(128, 128, 128),
    )

    /** The card is black, so both text colours must clear AA on it. */
    @Test
    fun textIsReadableOnTheBlackCard() {
        val card = IslandSpec.CARD
        assertTrue(IslandContrast.ratio(IslandContrast.textColor(card), card) >= 4.5f)
        assertTrue(IslandContrast.ratio(IslandContrast.mutedColor(card), card) >= 4.5f)
    }

    /** Whatever the cover, the waveform must stay visible against black. */
    @Test
    fun accentStaysVisibleOnBlackWhateverThePoster() {
        posters.forEach { (name, poster) ->
            val lifted = IslandContrast.onBlack(poster)
            val ratio = IslandContrast.ratio(lifted, IslandSpec.CARD)
            assertTrue("$name: accent ratio $ratio is below 4.5", ratio >= 4.5f)
        }
    }

    /** A cover with no colour yet falls back to the Midnight Loom coral. */
    @Test
    fun noPosterFallsBackToTheThemeAccent() {
        assertEquals(IslandSpec.ACCENT_FALLBACK, IslandContrast.onBlack(0))
    }
}
