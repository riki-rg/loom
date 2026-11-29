package dev.loom.player

import android.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A poster can be any colour. These are the cases that made the lyric unreadable: a pale cover
 * behind white text, and a dark one behind black text.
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

    /** Whatever the poster, every line of text must clear the AA floor. */
    @Test
    fun textIsReadableOnEveryPoster() {
        posters.forEach { (name, poster) ->
            val card = IslandContrast.cardColor(poster)
            val text = IslandContrast.textColor(card)
            val ratio = IslandContrast.ratio(text, card)
            assertTrue("$name: text ratio $ratio is below 4.5", ratio >= 4.5f)

            val muted = IslandContrast.mutedColor(card)
            val mutedRatio = IslandContrast.ratio(muted, card)
            assertTrue("$name: muted ratio $mutedRatio is below 4.5", mutedRatio >= 4.5f)
        }
    }

    /** The card still carries the poster's hue, or the feature is pointless. */
    @Test
    fun cardKeepsThePostersHue() {
        val poster = Color.rgb(255, 214, 10) // bright yellow, the worst case
        val card = IslandContrast.cardColor(poster)
        assertTrue("yellow poster must give a warm card", Color.red(card) > Color.blue(card))
        val purple = IslandContrast.cardColor(Color.rgb(70, 30, 110))
        assertTrue("purple poster must give a cool card", Color.blue(purple) > Color.green(purple))
    }

    /** No cover yet: the card falls back to black and text to white. */
    @Test
    fun noPosterFallsBackToBlackAndWhite() {
        val card = IslandContrast.cardColor(0)
        assertTrue(IslandContrast.ratio(Color.WHITE, card) >= 4.5f)
    }
}
