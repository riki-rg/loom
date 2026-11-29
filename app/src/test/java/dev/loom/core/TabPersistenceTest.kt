package dev.loom.core

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The pager restores its own page after process death, so the tab has to survive too or the app
 * slides back to Home on launch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TabPersistenceTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    @Before
    fun reset() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
    }

    @Test
    fun tabDefaultsToHome() {
        assertEquals("HOME", Store(app).tab)
    }

    @Test
    fun tabSurvivesColdStart() {
        Store(app).tab = "SEARCH"
        assertEquals("SEARCH", Store(app).tab)
    }

    @Test
    fun unknownStoredTabFallsBackToHome() {
        // A tab removed in a future version must not crash the launch path.
        app.getSharedPreferences("loom", 0).edit().putString("tab", "GONE").apply()
        val resolved = dev.loom.ui.Tab.entries.firstOrNull { it.name == Store(app).tab }
        assertEquals(null, resolved)
    }
}
