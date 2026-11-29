package dev.loom.ui

import dev.loom.core.Source
import dev.loom.core.Track
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonalizationTest {
    @Test fun combineKeepsProfileThenHistoryOrderAndDeduplicatesByProviderAndId() {
        val a = Track("1", "one", "a", "", Source.YT_MUSIC)
        val b = Track("2", "two", "b", "", Source.YT_MUSIC)
        val duplicate = a.copy(title = "duplicate metadata")
        assertEquals(listOf(a, b), combineForYou(listOf(a, duplicate), listOf(b, a)))
    }
}
