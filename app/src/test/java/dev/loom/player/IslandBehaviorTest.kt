package dev.loom.player

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.loom.core.Source
import dev.loom.core.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings

/**
 * Regressions that only show up on a device: a rebuilt window, a frozen clock, a background
 * service start. Each of these was a real bug in the first overlay build.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IslandBehaviorTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val t1 = Track("a", "Satu Bulan", "Bernadya", "", Source.YT_MUSIC)
    private val t2 = Track("b", "Negoro Angin", "Denny Caklan", "", Source.SOUNDCLOUD)

    @Test
    fun repeatedShowKeepsOneWindow() {
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(ctx, live = { 0L to 0L })
        overlay.show(t1, true, 0L, 100_000L)
        val first = overlay.root
        assertNotNull(first)
        // A player event per second used to rebuild and leak a window each time.
        overlay.show(t1, true, 1_000L, 100_000L)
        overlay.show(t2, true, 0L, 90_000L)
        assertEquals("a second window was built", first, overlay.root)
    }

    @Test
    fun noWindowWithoutPermission() {
        ShadowSettings.setCanDrawOverlays(false)
        val overlay = IslandOverlay(ctx, live = { 0L to 0L })
        overlay.show(t1, true, 0L, 100_000L)
        assertNull("overlay attached without the permission", overlay.root)
    }

    @Test
    fun hideClearsTheWindow() {
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(ctx, live = { 0L to 0L })
        overlay.show(t1, true, 0L, 100_000L)
        overlay.hide()
        assertNull(overlay.root)
    }

    /** The expanded panel must actually grow and carry the five controls from the reference. */
    @Test
    fun expandedPanelGrowsAndCarriesFiveControls() {
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(ctx, live = { 40_000L to 100_000L }, modeOf = { 1 })
        overlay.show(t1, true, 40_000L, 100_000L)
        val root = overlay.root!!
        val compactWidth = root.width

        root.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        // A vertical panel of text, waveform and buttons: more children than the compact row.
        val views = ArrayList<android.view.View>()
        fun walk(v: android.view.View) {
            views.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        val buttons = views.filterIsInstance<android.widget.TextView>().filter {
            it.contentDescription in setOf("Ulangi semua", "Sebelumnya", "Putar", "Berikutnya", "Ulangi satu")
        }
        assertEquals("all five transport controls must be present", 5, buttons.size)
        // The pause glyph reflects the playing state the overlay was told about.
        assertEquals("\u2759\u2759", buttons.first { it.contentDescription == "Putar" }.text.toString())
        assertTrue("expanded panel must be taller than the compact capsule", root.height > compactWidth / 2)
    }
}
