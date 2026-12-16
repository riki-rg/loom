package dev.loom.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
