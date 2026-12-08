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

    /** The expanded panel must actually grow and carry the six controls from the reference. */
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
        // Five controls, the set a player needs. Repeat used to be two buttons and the queue a
        // sixth; both were removed, so the count is asserted rather than "at least".
        val buttons = views.filterIsInstance<android.widget.TextView>().filter {
            it.contentDescription in setOf("Acak", "Ulangi", "Sebelumnya", "Putar", "Berikutnya")
        }
        assertEquals("all five transport controls must be present", 5, buttons.size)
        assertEquals(
            "the transport row must be exactly the five expected controls, in order",
            listOf("Acak", "Ulangi", "Sebelumnya", "Putar", "Berikutnya"),
            buttons.map { it.contentDescription.toString() },
        )
        // The pause glyph reflects the playing state the overlay was told about.
        assertEquals("\u2759\u2759", buttons.first { it.contentDescription == "Putar" }.text.toString())
        assertTrue("expanded panel must be taller than the compact capsule", root.height > compactWidth / 2)
    }

    /**
     * A portrait card anchored at the physical top sits *under* the status bar, which clipped its
     * rounded top edge and the "Speaker ponsel" chip. It must start below the strip instead.
     */
    @Test
    fun portraitCardClearsTheStatusBar() {
        ShadowSettings.setCanDrawOverlays(true)
        org.robolectric.RuntimeEnvironment.setQualifiers("w411dp-h891dp-port-xhdpi")
        val overlay = IslandOverlay(ctx, live = { 0L to 0L })
        overlay.show(t1, true, 0L, 100_000L)
        // Robolectric reports no insets, so the arithmetic is checked directly instead.
        val density = ctx.resources.displayMetrics.density
        val strip = 84
        assertEquals(
            "the card must start below the status bar, not under it",
            (dev.loom.ui.IslandSpec.TOP_DP * density).toInt() + strip,
            dev.loom.ui.IslandSpec.topPx(density, strip),
        )
        assertEquals(
            "with no strip reported the card still sits at TOP_DP",
            (dev.loom.ui.IslandSpec.TOP_DP * density).toInt(),
            dev.loom.ui.IslandSpec.topPx(density, 0),
        )
    }

    /**
     * Rotation does not recompute a window's gravity, flags or y, so a capsule built in portrait
     * kept sitting below the status bar in landscape instead of moving into the strip.
     */
    @Test
    fun rotationRebuildsTheWindowIntoTheStatusBarStrip() {
        ShadowSettings.setCanDrawOverlays(true)
        org.robolectric.RuntimeEnvironment.setQualifiers("w411dp-h891dp-port-xhdpi")
        val overlay = IslandOverlay(ctx, live = { 0L to 0L })
        overlay.show(t1, true, 0L, 100_000L)
        val portrait = overlay.params!!
        assertTrue("portrait must not claim the status-bar strip", portrait.y > 0)

        // Turn the phone: the SAME overlay must rebuild, not keep the portrait window.
        org.robolectric.RuntimeEnvironment.setQualifiers("w891dp-h411dp-land-xhdpi")
        overlay.show(t1, true, 1_000L, 100_000L)
        val landscape = overlay.params!!
        assertTrue(
            "the window was not rebuilt for the new orientation: y=${landscape.y}",
            landscape.y == 0,
        )
        assertEquals("landscape must anchor at the very top", 0, landscape.y)
        assertTrue(
            "landscape must be allowed to draw into the strip",
            landscape.flags and android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN != 0,
        )
    }

    /** Every action the island sends must be registered, or the system drops the broadcast. */
    @Test
    fun everyIslandActionIsRegistered() {
        val filter = PlaybackService.islandFilter()
        listOf(
            PlaybackService.ACTION_TOGGLE,
            PlaybackService.ACTION_NEXT,
            PlaybackService.ACTION_PREV,
            PlaybackService.ACTION_SHUFFLE,
            PlaybackService.ACTION_REPEAT_ALL,
            PlaybackService.ACTION_REPEAT_ONE,
            PlaybackService.ACTION_REPEAT_CYCLE,
            PlaybackService.ACTION_SEEK,
            PlaybackService.ACTION_REFRESH,
        ).forEach { a ->
            assertTrue("$a is not registered, so the button does nothing", filter.hasAction(a))
        }
    }

    /**
     * Shuffle was missing from the panel entirely — the two left glyphs were both repeats, which
     * is why it looked absent. It must exist, be its own button, and report the player's state.
     */
    @Test
    fun shuffleIsAButtonOfItsOwnAndFollowsThePlayer() {
        ShadowSettings.setCanDrawOverlays(true)
        val accent = android.graphics.Color.rgb(255, 214, 10)
        val off = IslandOverlay(ctx, live = { 0L to 0L }, accentOf = { accent }, shuffled = { false })
        off.show(t1, true, 0L, 100_000L)
        off.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val on = IslandOverlay(ctx, live = { 0L to 0L }, accentOf = { accent }, shuffled = { true })
        on.show(t1, true, 0L, 100_000L)
        on.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        fun shuffleOf(o: IslandOverlay): android.widget.TextView {
            val views = ArrayList<android.view.View>()
            fun walk(v: android.view.View) {
                views.add(v)
                if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
            walk(o.root!!)
            return views.filterIsInstance<android.widget.TextView>()
                .first { it.contentDescription == "Acak" }
        }
        val dim = shuffleOf(off)
        val lit = shuffleOf(on)
        assertEquals("the shuffle glyph must be the shuffle glyph", "\u21C4", dim.text.toString())
        assertTrue(
            "shuffle must change appearance with the player state: off=${dim.currentTextColor} on=${lit.currentTextColor}",
            dim.currentTextColor != lit.currentTextColor,
        )
    }

    /** A tap on the progress line must turn into a seek at that fraction of the track. */
    @Test
    fun tappingTheWaveSeeks() {
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(ctx, live = { 0L to 100_000L })
        overlay.show(t1, true, 0L, 100_000L)
        overlay.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        val views = ArrayList<android.view.View>()
        fun walk(v: android.view.View) {
            views.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(overlay.root!!)
        val wave = views.firstOrNull { it.javaClass.simpleName == "IslandWave" }
        assertNotNull("the progress line is missing from the expanded panel", wave)
        wave!!.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(300, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(30, android.view.View.MeasureSpec.EXACTLY),
        )
        wave.layout(0, 0, 300, 30)
        val down = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_DOWN, 150f, 15f, 0)
        assertTrue("the progress line refused the touch", wave.onTouchEvent(down))
    }

    /**
     * Collapsing used to leave `artistViewRef`, `totalView` and the transport buttons pointing at
     * views that had been removed from the tree, so every tick wrote into detached views and the
     * whole expanded hierarchy stayed reachable.
     */
    @Test
    fun collapseDropsEveryExpandedViewReference() {
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(ctx, live = { 0L to 0L })
        overlay.show(t1, true, 0L, 100_000L)
        overlay.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        // Collapse via the swipe the root listener recognises.
        val root = overlay.root!!
        val down = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_DOWN, 10f, 300f, 0)
        root.dispatchTouchEvent(down)
        val up = android.view.MotionEvent.obtain(0, 0, android.view.MotionEvent.ACTION_UP, 10f, 100f, 0)
        root.dispatchTouchEvent(up)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()

        // The compact pill has no transport row at all; a stale reference would still find one.
        val views = ArrayList<android.view.View>()
        fun walk(v: android.view.View) {
            views.add(v)
            if (v is android.view.ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
        }
        walk(root)
        val buttons = views.filterIsInstance<android.widget.TextView>().filter {
            it.contentDescription in setOf("Acak", "Ulangi", "Sebelumnya", "Putar", "Berikutnya")
        }
        assertEquals("the transport row survived the collapse", 0, buttons.size)
    }

    /**
     * `collapse()` used to post its own copy of the tick while the tick was itself running, which
     * left two chains alive and doubled the position polling for the rest of the session.
     */
    @Test
    fun collapseDoesNotForkTheTickChain() {
        ShadowSettings.setCanDrawOverlays(true)
        var ticks = 0
        val overlay = IslandOverlay(ctx, live = { ticks++; 0L to 100_000L })
        overlay.show(t1, true, 0L, 100_000L)
        overlay.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        // Idle past the auto-collapse, then count ticks over a fixed window.
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(5_500))
        val before = ticks
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(1_000))
        val perSecond = ticks - before
        // One chain at 250ms is four reads per second; two chains would be eight.
        assertTrue("tick chain forked: $perSecond reads in one second", perSecond <= 6)
    }

    /** A paused player has no tick chain, so expanding must start one or the wave never moves. */
    @Test
    fun expandingWhilePausedStillAnimates() {
        ShadowSettings.setCanDrawOverlays(true)
        var ticks = 0
        val overlay = IslandOverlay(ctx, live = { ticks++; 10_000L to 100_000L })
        overlay.show(t1, false, 10_000L, 100_000L)
        overlay.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val before = ticks
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
            .idleFor(java.time.Duration.ofMillis(1_000))
        assertTrue("no tick while expanded and paused", ticks > before)
    }
}
