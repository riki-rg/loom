package dev.loom.player

import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackErrorsTest {
    @Test
    fun networkFailuresSuggestRetryAndDecoderFailuresSuggestAnotherSource() {
        assertTrue(playbackErrorMessage("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED").contains("Coba lagi"))
        assertTrue(playbackErrorMessage("ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED").contains("sumber"))
        assertTrue(playbackErrorMessage(null).contains("jaringan"))
    }
}
