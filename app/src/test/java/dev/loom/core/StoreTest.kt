package dev.loom.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoreTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun profileIsIncompleteUntilGenreAndArtistChosen() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        val store = Store(app)
        assertFalse(store.profileComplete)
        store.profile = MusicProfile(genres = listOf("Pop"))
        assertFalse(store.profileComplete)
        store.profile = MusicProfile(artists = listOf("NIKI"))
        assertFalse(store.profileComplete)
        store.profile = MusicProfile(genres = listOf("Pop"), artists = listOf("NIKI"))
        assertTrue(store.profileComplete)
    }

    @Test
    fun profileRoundTripsOptionalFieldsAndSelections() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        val store = Store(app)
        val expected = MusicProfile("Woman", "18–24", listOf("Pop", "R&B"), listOf("NIKI", "Tulus"))
        store.profile = expected
        assertEquals(expected, Store(app).profile)
    }

    @Test
    fun resettingProfileDoesNotTouchListeningHistoryOrLikes() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        val store = Store(app)
        val track = Track("id", "title", "artist", "", Source.YT_MUSIC)
        store.addHistory(track)
        store.toggleLike(track)
        store.profile = MusicProfile(artists = listOf("NIKI"), genres = listOf("Pop"))
        store.profile = MusicProfile()
        assertEquals(listOf(track), store.history)
        assertEquals(listOf(track), store.liked)
    }

    @Test
    fun onboardingRequiredPersistsWithoutDependingOnProfileData() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        Store(app).onboardingRequired = true
        assertTrue(Store(app).onboardingRequired)
        Store(app).onboardingRequired = false
        assertFalse(Store(app).onboardingRequired)
    }

    @Test
    fun malformedProfileFallsBackToEmptyWithoutTouchingOtherData() {
        app.getSharedPreferences("loom", 0).edit()
            .putString("history", "[]")
            .putString("music_profile", "not json")
            .apply()
        val store = Store(app)
        assertEquals(MusicProfile(), store.profile)
        assertFalse(store.profileComplete)
        assertTrue(store.history.isEmpty())
    }
}
