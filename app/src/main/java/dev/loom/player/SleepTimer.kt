package dev.loom.player

/** A small, dependency-free timer decision helper used by the playback service. */
internal object SleepTimer {
    const val CANCEL = -1L

    fun delayMs(minutes: Int): Long? = when (minutes) {
        15, 30, 45, 60, 90 -> minutes * 60_000L
        else -> null
    }

    fun remainingMs(endElapsedMs: Long, nowElapsedMs: Long): Long =
        (endElapsedMs - nowElapsedMs).coerceAtLeast(0L)

    fun expireIfCurrent(
        deadline: java.util.concurrent.atomic.AtomicLong,
        expectedEndElapsedMs: Long,
        stopPlayback: () -> Unit,
    ): Boolean {
        if (!deadline.compareAndSet(expectedEndElapsedMs, 0L)) return false
        stopPlayback()
        return true
    }
}
