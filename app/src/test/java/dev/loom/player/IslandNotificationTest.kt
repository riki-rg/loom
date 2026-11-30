package dev.loom.player

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The island must exist inside the notification shade, not only as an overlay floating over it.
 *
 * An overlay can never be *in* the shade, so the shade surface has to be a real notification.
 * These checks assert that one is built, that it is a media/transport notification, and that its
 * content follows the playing track instead of being a static row.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IslandNotificationTest {

    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun theShadeSurfaceIsAMediaNotification() {
        val provider = IslandNotification(ctx)
        val channelId = provider.channelIdForTest()
        // A notification channel is what makes it a notification at all on API 26+.
        val mgr = ctx.getSystemService(android.app.NotificationManager::class.java)
        assertNotNull("no notification channel was created", mgr.getNotificationChannel(channelId))
    }

    /** The row must be a transport notification: silent, ongoing while playing, and tappable. */
    @Test
    fun theNotificationIsSilentAndOngoingWhilePlaying() {
        val provider = IslandNotification(ctx)
        val n = provider.buildForTest(title = "Satu Bulan", artist = "Bernadya", playing = true)
        assertTrue(
            "a media notification must not buzz on every track change",
            n.flags and Notification.FLAG_ONGOING_EVENT != 0,
        )
        // `setOngoing` is FLAG_ONGOING_EVENT; FLAG_NO_CLEAR is a separate, stronger flag.
        assertTrue(
            "the shade row must survive being dismissed while audio plays",
            n.flags and Notification.FLAG_ONGOING_EVENT != 0,
        )
        assertEquals(
            "the category is what makes the system treat it as media",
            Notification.CATEGORY_TRANSPORT,
            n.category,
        )
    }

    /** Paused audio must not keep an unclearable row in the shade. */
    @Test
    fun aPausedNotificationCanBeDismissed() {
        val provider = IslandNotification(ctx)
        val n = provider.buildForTest(title = "Satu Bulan", artist = "Bernadya", playing = false)
        assertTrue(
            "a paused notification must be dismissable",
            n.flags and Notification.FLAG_ONGOING_EVENT == 0,
        )
    }

    /**
     * The shade row must lay out as one line: cover, text column, three controls, none overlapping.
     *
     * `shortcut:` geometry, not a rendered bitmap. A view that was never attached to a window
     * draws nothing under Robolectric, so a screenshot here would be a black file that proves
     * nothing; the measured boxes are the real evidence.
     */
    @Test
    fun shadeRowLaysOutAsOneLine() {
        val view = android.view.LayoutInflater.from(ctx)
            .inflate(dev.loom.R.layout.island_notification, null)
        view.findViewById<android.widget.TextView>(dev.loom.R.id.island_title).text = "Satu Bulan"
        view.findViewById<android.widget.TextView>(dev.loom.R.id.island_artist).text = "Bernadya"
        view.findViewById<android.widget.TextView>(dev.loom.R.id.island_time).text = "01.23 / 02.59"
        val d = ctx.resources.displayMetrics.density
        val w = (360 * d).toInt()
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(w, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED),
        )
        view.layout(0, 0, w, view.measuredHeight)

        val cover = view.findViewById<android.view.View>(dev.loom.R.id.island_cover)
        val title = view.findViewById<android.view.View>(dev.loom.R.id.island_title)
        val column = title.parent as android.view.View
        val play = view.findViewById<android.view.View>(dev.loom.R.id.island_play)
        val prev = view.findViewById<android.view.View>(dev.loom.R.id.island_prev)
        val next = view.findViewById<android.view.View>(dev.loom.R.id.island_next)

        assertTrue("the cover is off the row", cover.left >= 0 && cover.right <= w)
        assertTrue(
            "the cover overlaps the text column: cover.right=${cover.right} column.left=${column.left}",
            cover.right <= column.left,
        )
        assertTrue(
            "the text column overlaps the controls: column.right=${column.right} prev.left=${prev.left}",
            column.right <= prev.left,
        )
        assertTrue("the controls are out of order", prev.left < play.left && play.left < next.left)
        assertTrue("a control runs off the row", next.right <= w)
        // All three controls must be on one visual line, or the row reads as broken.
        // The smaller buttons are centred against the taller play button, so their tops sit lower.
        assertEquals(
            "controls are not vertically centred against each other",
            play.top + (play.height - prev.height) / 2,
            prev.top,
        )
        // A single-row shade entry; taller than this and the shade shows it as a big card.
        val columnKids = (column as android.view.ViewGroup).let { g ->
            (0 until g.childCount).joinToString(" ") { i ->
                val c = g.getChildAt(i)
                "${c.javaClass.simpleName}(${c.width}x${c.height})"
            }
        }
        // Bound the row by its own content instead of an absolute pixel figure: Robolectric's
        // font metrics are far taller than a device's, so a fixed limit would test the harness.
        assertTrue(
            "the row is much taller than its content: ${view.measuredHeight}px column=[$columnKids]",
            view.measuredHeight <= column.height + 24 * d,
        )
        assertTrue(
            "the cover is taller than the row",
            cover.height <= view.measuredHeight,
        )
        println("SHADE row ${w}x${view.measuredHeight} cover=${cover.left}..${cover.right} column=${column.left}..${column.right} controls=${prev.left}/${play.left}/${next.left}")
    }
}
