package dev.loom.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The waveform must mirror around the centre line: that is what makes it read as audio instead of
 * as a progress bar. Geometry is checked here rather than by eye on a screenshot.
 */
class WaveformGeometryTest {
    private val peaks = floatArrayOf(0.2f, 0.5f, 1.0f, 0.5f)

    @Test
    fun everyBarIsMirroredAroundTheCentreLine() {
        val mid = 50f
        val spans = WaveformGeometry.bars(peaks, seamFraction = 1f, width = 400f, mid = mid, maxHalf = 40f)
        assertEquals(peaks.size, spans.size)
        spans.forEachIndexed { i, s ->
            val half = 40f * peaks[i]
            assertEquals("bar $i top", mid - half, s.top, 0.001f)
            assertEquals("bar $i bottom", mid + half, s.bottom, 0.001f)
        }
    }

    @Test
    fun unplayedBarsCollapseToAHairlineOnTheCentre() {
        val mid = 50f
        val spans = WaveformGeometry.bars(peaks, seamFraction = 0.5f, width = 400f, mid = mid, maxHalf = 40f)
        // Half the width is played: the last two of four bars are still ahead of the seam.
        assertTrue("first bar must be tall", spans[0].bottom - spans[0].top > 5f)
        assertEquals("last bar top", mid - 1.1f, spans[3].top, 0.001f)
        assertEquals("last bar bottom", mid + 1.1f, spans[3].bottom, 0.001f)
    }

    @Test
    fun zeroProgressLeavesEveryBarFlatButVisible() {
        val mid = 50f
        val spans = WaveformGeometry.bars(peaks, seamFraction = 0f, width = 400f, mid = mid, maxHalf = 40f)
        spans.forEach { s -> assertTrue(s.bottom - s.top >= 2f) }
    }

    @Test
    fun invalidGeometryNeverProducesNanOrInvertedBounds() {
        assertTrue(WaveformGeometry.bars(peaks, 0.5f, 0f, 50f, 40f).isEmpty())
        assertTrue(WaveformGeometry.bars(peaks, 0.5f, Float.NaN, 50f, 40f).isEmpty())
        val spans = WaveformGeometry.bars(
            floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, -1f, 2f),
            seamFraction = Float.NaN,
            width = 400f,
            mid = 50f,
            maxHalf = Float.POSITIVE_INFINITY,
        )
        spans.forEach { span ->
            assertTrue(span.top.isFinite())
            assertTrue(span.bottom.isFinite())
            assertTrue(span.top < span.bottom)
        }
    }

    @Test
    fun handleStaysInsideTheTrackAtBothEnds() {
        assertEquals(5f, WaveformGeometry.handleX(Float.NaN, 400f, 5f), 0.001f)
        assertEquals(0f, WaveformGeometry.handleX(0.5f, 0f, 5f), 0.001f)
        assertEquals(5f, WaveformGeometry.handleX(0f, width = 400f, radius = 5f), 0.001f)
        assertEquals(395f, WaveformGeometry.handleX(1f, width = 400f, radius = 5f), 0.001f)
        assertEquals(200f, WaveformGeometry.handleX(0.5f, width = 400f, radius = 5f), 0.001f)
    }
}
