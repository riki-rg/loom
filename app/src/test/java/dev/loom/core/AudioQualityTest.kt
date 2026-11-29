package dev.loom.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AudioQualityTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Test
    fun qualityDefaultsToAutoAndSurvivesColdStart() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        assertEquals(0, Store(app).audioQuality)
        Store(app).audioQuality = 192
        assertEquals(192, Store(app).audioQuality)
    }

    @Test
    fun qualityIsClampedToTheOfferedRange() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        val store = Store(app)
        store.audioQuality = 5000
        assertEquals(320, store.audioQuality)
        store.audioQuality = -40
        assertEquals(0, store.audioQuality)
    }

    @Test
    fun eqGainsRoundTripAndFallBackToFlat() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        val store = Store(app)
        // Missing key must be a flat curve, not a crash or a short list.
        assertEquals(dev.loom.player.Eq.presets.getValue("Flat").toList(), store.eqGains)
        val bass = dev.loom.player.Eq.presets.getValue("Bass").toList()
        store.eqGains = bass
        assertEquals(bass, Store(app).eqGains)
        // A corrupt payload is ignored rather than half-applied.
        app.getSharedPreferences("loom", 0).edit().putString("eq_gains", "1,2").apply()
        assertEquals(dev.loom.player.Eq.presets.getValue("Flat").toList(), Store(app).eqGains)
    }

    @Test
    fun profileAndQualityAreIndependentKeys() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        val store = Store(app)
        store.profile = MusicProfile(genres = listOf("Pop"), artists = listOf("NIKI"))
        store.audioQuality = 256
        val reopened = Store(app)
        assertTrue(reopened.profileComplete)
        assertEquals(256, reopened.audioQuality)
    }
}
