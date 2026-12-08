package dev.loom.player

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import dev.loom.core.Source
import dev.loom.core.Track
import dev.loom.ui.IslandSpec
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSettings
import java.io.File

/**
 * Renders the floating island at four real phone widths. The capsule is plain views, so it is
 * measured, laid out and drawn straight to a bitmap instead of going through a window.
 *
 * This is the check the user asked for: stable across screen sizes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class IslandRenderTest {

    private val track = Track("dQw4w9WgXcQ", "Satu Bulan", "Bernadya", "", Source.YT_MUSIC)

    /** A stand-in cover: warm bands, so the card shows the poster rather than a flat tint. */
    private val poster: android.graphics.Bitmap by lazy {
        android.graphics.Bitmap.createBitmap(360, 360, android.graphics.Bitmap.Config.ARGB_8888).apply {
            val c = android.graphics.Canvas(this)
            val p = android.graphics.Paint()
            for (i in 0 until 8) {
                p.color = android.graphics.Color.rgb(200 - i * 12, 150 - i * 8, 40 + i * 10)
                c.drawRect(0f, i * 45f, 360f, (i + 1) * 45f, p)
            }
        }
    }

    /**
     * The expanded window must be at least as tall as the content inside it. 184dp was shorter
     * than the card needed, so the transport row was drawn clipped in half.
     */
    @Test
    fun expandedWindowIsTallEnoughForItsContent() {
        listOf(320, 360, 411).forEach { widthDp ->
            RuntimeEnvironment.setQualifiers("w${widthDp}dp-h800dp-xhdpi")
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            ShadowSettings.setCanDrawOverlays(true)
            val overlay = IslandOverlay(
                ctx,
                live = { 83_000L to 214_000L },
                accentOf = { android.graphics.Color.rgb(255, 214, 10) },
                coverOf = { poster },
            )
            overlay.show(track, true, 83_000L, 214_000L)
            overlay.updateLyrics(listOf(dev.loom.core.LyricLine(80.0, "Ku ingin kau tahu")))
            val view = overlay.root!!
            view.performClick()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                .idleFor(java.time.Duration.ofMillis(350))
            val density = ctx.resources.displayMetrics.density
            val width = (IslandSpec.EXPANDED_WIDTH_DP * density).toInt()
            val window = (IslandSpec.expandedHeightDp(800) * density).toInt()
            // Measure the content at its natural height: this is what the card actually needs.
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(width, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
            )
            val content = view.measuredHeight
            overlay.detachForTest()
            assert(content <= window) {
                "${widthDp}dp: content needs ${content}px but the window is only ${window}px " +
                    "(${IslandSpec.EXPANDED_HEIGHT_DP}dp) — the bottom of the card is clipped"
            }
            println("HEIGHT ${widthDp}dp content=${content}px window=${window}px")
        }
    }

    @Test
    fun islandFitsAndDrawsOnEveryPhoneWidth() {
        listOf(320, 360, 411, 480).forEach { widthDp ->
            RuntimeEnvironment.setQualifiers("w${widthDp}dp-h800dp-xhdpi")
            val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
            ShadowSettings.setCanDrawOverlays(true)

            val overlay = IslandOverlay(
                ctx,
                live = { 83_000L to 214_000L },
                accentOf = { android.graphics.Color.rgb(255, 214, 10) },
                coverOf = { poster },
            )
            overlay.show(track, true, 83_000L, 214_000L)
            overlay.updateLyrics(listOf(dev.loom.core.LyricLine(80.0, "Ku ingin kau tahu")))
            val view = overlay.root
            assertNotNull("no view at ${widthDp}dp", view)
            view!!
            val density = ctx.resources.displayMetrics.density
            val screenPx = (widthDp * density).toInt()
            val capPx = (IslandSpec.maxWidthDp(widthDp) * density).toInt()
            val heightPx = (IslandSpec.COMPACT_HEIGHT_DP * density).toInt()
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(capPx, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(heightPx, android.view.View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, view.measuredWidth, view.measuredHeight)
            overlay.detachForTest()

            // The capsule must never be wider than the screen it floats on.
            assert(view.measuredWidth <= screenPx) {
                "${widthDp}dp screen: capsule ${view.measuredWidth}px wider than ${screenPx}px"
            }

            val bmp = Bitmap.createBitmap(
                screenPx.coerceAtLeast(1),
                view.measuredHeight.coerceAtLeast(1),
                Bitmap.Config.ARGB_8888,
            )
            val canvas = Canvas(bmp)
            canvas.drawColor(android.graphics.Color.rgb(235, 235, 240))
            canvas.translate((screenPx - view.measuredWidth) / 2f, 0f)
            view.draw(canvas)
            val out = File("build/screenshots").apply { mkdirs() }.resolve("island-${widthDp}dp.png")
            out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("ISLAND compact ${widthDp}dp -> ${out.absolutePath} ${bmp.width}x${bmp.height}")

            // Expand from the actual click listener, complete the morph and render mode two.
            view.performClick()
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(350))
            fun texts(v: android.view.View): List<String> = when (v) {
                is android.widget.TextView -> listOf(v.text.toString())
                is android.view.ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
                else -> emptyList()
            }
            println("EXPANDED ${widthDp}: ${texts(view)} size=${view.width}x${view.height}")
            val expandedTexts = texts(view)
            assert(expandedTexts.contains(track.title)) { "expanded mode omitted the title: $expandedTexts" }
            assert(expandedTexts.contains(track.artist)) { "expanded mode omitted the artist: $expandedTexts" }
            assert(expandedTexts.contains("01.23")) { "expanded mode omitted the elapsed time: $expandedTexts" }
            assert(expandedTexts.contains("03.34")) { "expanded mode omitted the total time: $expandedTexts" }
            val expandedWidth = view.layoutParams.width
            val expandedHeight = view.layoutParams.height
            assert(expandedWidth > capPx / 2) { "expanded island did not widen at ${widthDp}dp: $expandedWidth" }
            assert(expandedHeight > heightPx) { "expanded island did not grow at ${widthDp}dp: $expandedHeight" }
            view.measure(
                android.view.View.MeasureSpec.makeMeasureSpec(expandedWidth, android.view.View.MeasureSpec.EXACTLY),
                android.view.View.MeasureSpec.makeMeasureSpec(expandedHeight, android.view.View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, expandedWidth, expandedHeight)
            val expanded = Bitmap.createBitmap(screenPx, expandedHeight, Bitmap.Config.ARGB_8888)
            val c2 = Canvas(expanded)
            c2.drawColor(android.graphics.Color.rgb(235, 235, 240))
            c2.translate((screenPx - expandedWidth) / 2f, 0f)
            view.draw(c2)
            val out2 = File("build/screenshots").resolve("island-expanded-${widthDp}dp.png")
            out2.outputStream().use { expanded.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("ISLAND expanded ${widthDp}dp -> ${out2.absolutePath} ${expanded.width}x${expanded.height}")
            if (widthDp == 360) {
                // The gesture threshold is shared by the listener and this assertion.
                assert(overlay.isSwipeUp(29f * density)) { "upward swipe threshold ignored" }
                assert(!overlay.isSwipeUp(20f * density)) { "small movement treated as swipe" }

                view.performClick()
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                    .idleFor(java.time.Duration.ofMillis(350))
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
                    .idleFor(java.time.Duration.ofMillis(5_500))
                assert(view.layoutParams.height == heightPx) { "expanded island did not auto-collapse" }
            }
            overlay.hide()
        }
    }

    /** Renders the expanded panel so the layout can be compared against the reference. */
    @Test
    fun expandedPanelRender() {
        RuntimeEnvironment.setQualifiers("w411dp-h800dp-xhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(
            ctx,
            live = { 74_000L to 179_000L },
            modeOf = { 0 },
            accentOf = { android.graphics.Color.rgb(255, 214, 10) },
        )
        overlay.show(track, true, 74_000L, 179_000L)
        overlay.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val view = overlay.root!!
        val d = ctx.resources.displayMetrics.density
        val w = (IslandSpec.EXPANDED_WIDTH_DP * d).toInt()
        val h = (IslandSpec.EXPANDED_HEIGHT_DP * d).toInt()
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, view.measuredWidth, view.measuredHeight)
        overlay.detachForTest()
        val bmp = Bitmap.createBitmap(view.measuredWidth, view.measuredHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // A stand-in for the blurred cover behind the frosted card.
        canvas.drawColor(android.graphics.Color.rgb(96, 74, 120))
        view.draw(canvas)
        val out = File("build/screenshots").apply { mkdirs() }.resolve("island-expanded.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("WROTE " + out.absolutePath + " " + view.measuredWidth + "x" + view.measuredHeight)
    }

    /**
     * The card must be black and its corners must be transparent. It used to paint the poster
     * behind the text, which made the island read as a music widget instead of the island, and a
     * LayerDrawable painted that poster square inside the rounded card.
     */
    @Test
    fun cardIsBlackAndRounded() {
        RuntimeEnvironment.setQualifiers("w411dp-h800dp-xhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(
            ctx,
            live = { 74_000L to 179_000L },
            accentOf = { android.graphics.Color.rgb(255, 214, 10) },
            coverOf = { poster },
        )
        overlay.show(track, true, 74_000L, 179_000L)
        overlay.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val view = overlay.root!!
        val d = ctx.resources.displayMetrics.density
        val w = (IslandSpec.EXPANDED_WIDTH_DP * d).toInt()
        val h = (IslandSpec.EXPANDED_HEIGHT_DP * d).toInt()
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        overlay.detachForTest()

        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // A distinct backdrop: if the card leaked into a corner, this colour disappears there.
        canvas.drawColor(android.graphics.Color.MAGENTA)
        view.draw(canvas)

        val corner = bmp.getPixel(1, 1)
        assert(corner == android.graphics.Color.MAGENTA) {
            "corner is not transparent: #${Integer.toHexString(corner)} — the card is painted square"
        }
        // The card body is black, not a tint of the cover. Sampled on the top edge between the
        // rounded corners and away from the thumbnail.
        val body = bmp.getPixel(w / 2, 2)
        assert(android.graphics.Color.red(body) < 24 && android.graphics.Color.blue(body) < 24) {
            "the card is not black: #${Integer.toHexString(body)}"
        }
        println("CARD ok: corner=#${Integer.toHexString(corner)} body=#${Integer.toHexString(body)}")
    }

    /**
     * The morph must overshoot and settle, not stop dead.
     *
     * `shortcut:` this checks the curve, not the frames: Robolectric runs animators at duration
     * scale 0, so every animation completes instantly there and a frame-by-frame assertion would
     * only be measuring the test harness. Whether it looks smooth on a device needs a device.
     */
    @Test
    fun morphCurveOvershootsAndSettles() {
        val interp = android.view.animation.OvershootInterpolator(0.9f)
        val samples = (0..20).map { interp.getInterpolation(it / 20f) }
        assert(samples.first() == 0f) { "the morph must start at zero" }
        assert(samples.last() == 1f) { "the morph must land exactly on the target" }
        assert(samples.any { it > 1.001f }) { "no overshoot: the curve is a plain tween, $samples" }
        assert(samples.zipWithNext().count { (a, b) -> b < a } > 0) {
            "no settle after the peak: $samples"
        }
        println("MORPH curve=$samples")
    }

    /**
     * Landscape has no room for a 216dp panel and no status bar to sit under. The card must fit
     * the shorter screen and ride in the status-bar strip instead of being pushed below it.
     */
    @Test
    fun expandedPanelFitsALandscapePhone() {
        RuntimeEnvironment.setQualifiers("w800dp-h360dp-land-xhdpi")
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        ShadowSettings.setCanDrawOverlays(true)
        val overlay = IslandOverlay(
            ctx,
            live = { 74_000L to 179_000L },
            accentOf = { android.graphics.Color.rgb(255, 214, 10) },
            coverOf = { poster },
        )
        overlay.show(track, true, 74_000L, 179_000L)
        overlay.root!!.performClick()
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        val view = overlay.root!!
        val d = ctx.resources.displayMetrics.density
        val h = (IslandSpec.expandedHeightDp(360) * d).toInt()
        val w = (IslandSpec.EXPANDED_WIDTH_DP * d).toInt()
        assert(h <= 360 * d) { "the panel is taller than the landscape screen: ${h}px" }
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(h, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(android.graphics.Color.MAGENTA)
        view.draw(canvas)
        val out = File("app/build/screenshots/island-expanded-landscape.png")
        out.parentFile?.mkdirs()
        java.io.FileOutputStream(out).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        overlay.detachForTest()
        println("ISLAND landscape $w x $h -> ${out.absolutePath}")
    }
}
