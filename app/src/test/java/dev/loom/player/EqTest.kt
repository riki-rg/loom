package dev.loom.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure logic only: the platform Equalizer needs a real audio session and is not exercised here. */
class EqTest {
    @Test
    fun faderPositionMapsToGainWithCentreAtZero() {
        // Top of the track is +10dB, middle is 0, bottom is -10.
        assertEquals(10, Eq.gainAt(0f, 100f))
        assertEquals(0, Eq.gainAt(50f, 100f))
        assertEquals(-10, Eq.gainAt(100f, 100f))
        // Out-of-range drags clamp instead of overflowing the fader.
        assertEquals(10, Eq.gainAt(-40f, 100f))
        assertEquals(-10, Eq.gainAt(180f, 100f))
    }

    @Test
    fun everyPresetHasOneGainPerFaderAndStaysInRange() {
        Eq.names.forEach { name ->
            val g = Eq.presets.getValue(name)
            assertEquals("$name band count", Eq.bands.size, g.size)
            assertTrue("$name out of range", g.all { it in -10..10 })
        }
    }

    @Test
    fun presetOfRecognisesTemplatesAndFallsBackToCustom() {
        Eq.names.forEach { name ->
            assertEquals(name, Eq.presetOf(Eq.presets.getValue(name)))
        }
        assertEquals("Custom", Eq.presetOf(intArrayOf(1, 2, 3, 4, 5)))
    }

    @Test
    fun faderLabelsAreOrderedLowToHigh() {
        val hz = Eq.bands.map { it.hz }
        assertEquals(hz.sorted(), hz)
        assertTrue(Eq.bands.first().label == "Low cut")
    }
}
