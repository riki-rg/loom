package dev.loom.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    @Test fun supportedPresetsMapToMilliseconds() {
        assertEquals(15 * 60_000L, SleepTimer.delayMs(15))
        assertEquals(30 * 60_000L, SleepTimer.delayMs(30))
        assertEquals(45 * 60_000L, SleepTimer.delayMs(45))
        assertEquals(60 * 60_000L, SleepTimer.delayMs(60))
        assertEquals(90 * 60_000L, SleepTimer.delayMs(90))
    }

    @Test fun unsupportedDurationIsRejected() {
        assertNull(SleepTimer.delayMs(0))
        assertNull(SleepTimer.delayMs(-1))
        assertNull(SleepTimer.delayMs(120))
    }

    @Test fun countdownClampsAtExpiryAndUsesMonotonicDeadline() {
        assertEquals(2_500L, SleepTimer.remainingMs(12_500L, 10_000L))
        assertEquals(0L, SleepTimer.remainingMs(10_000L, 12_500L))
    }

    @Test fun expiryStopsOnlyForTheCurrentDeadline() {
        val deadline = java.util.concurrent.atomic.AtomicLong(90_000L)
        var stops = 0
        assertFalse(SleepTimer.expireIfCurrent(deadline, 85_000L) { stops++ })
        assertEquals(0, stops)
        assertEquals(90_000L, deadline.get())

        assertTrue(SleepTimer.expireIfCurrent(deadline, 90_000L) { stops++ })
        assertEquals(1, stops)
        assertEquals(0L, deadline.get())
    }

    @Test fun cancelledOrReplacedTimerCannotStopPlayback() {
        val deadline = java.util.concurrent.atomic.AtomicLong(0L)
        var stops = 0
        assertFalse(SleepTimer.expireIfCurrent(deadline, 15_000L) { stops++ })
        deadline.set(60_000L)
        assertFalse(SleepTimer.expireIfCurrent(deadline, 15_000L) { stops++ })
        assertEquals(60_000L, deadline.get())
        assertEquals(0, stops)
    }
}
