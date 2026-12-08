package dev.loom.ui

import java.util.Locale

/**
 * Shared numbers for the floating island, so the window, the touch area and the notification all
 * agree. The island itself is plain views in `dev.loom.player.IslandOverlay`.
 *
 * Shaped like iOS's Dynamic Island: a black pill that expands into a black card. Capped width and
 * fixed height keep it identical on a 360dp phone and a 480dp one.
 */
object IslandSpec {
    /** Ceiling for wide phones and tablets. */
    const val MAX_W_DP = 420
    /** Margin kept on each side, so the capsule never touches the screen edge. */
    const val EDGE_DP = 14
    /** Narrowest window worth drawing; a smaller floor than this would run off the screen. */
    private const val MIN_W_DP = 120

    /**
     * The cap for a given screen. A fixed 420dp was wider than a 360dp phone, so the capsule ran
     * off both edges there. Never wider than the screen minus the margins — and never wider than
     * the screen itself, which the old 200dp floor could violate on very small displays.
     */
    fun maxWidthDp(screenWidthDp: Int): Int =
        minOf(MAX_W_DP, screenWidthDp - 2 * EDGE_DP).coerceAtLeast(minOf(MIN_W_DP, screenWidthDp))

    const val HEIGHT_DP = 52
    /** The pill: a black capsule around the art and the waveform, no text. */
    const val COMPACT_WIDTH_DP = 152
    const val EXPANDED_WIDTH_DP = 320
    const val COMPACT_HEIGHT_DP = 40
    /**
     * Thumbnail and metadata, scrubber, lyric, timestamps and the 44dp transport row.
     *
     * Measured from the card's own content, not guessed: 184dp was shorter than the card needed,
     * so the transport row was clipped in half. The test that measures the content keeps this
     * honest, so it can never drift below what the card actually requires.
     */
    const val EXPANDED_HEIGHT_DP = 202

    /**
     * The panel is 202dp tall, which is more than a landscape phone has to spare. Cap it so the
     * card never runs off the bottom edge when the phone is turned sideways.
     */
    fun expandedHeightDp(screenHeightDp: Int): Int =
        minOf(EXPANDED_HEIGHT_DP, screenHeightDp - 2 * EDGE_DP).coerceAtLeast(minOf(120, screenHeightDp))

    /**
     * Clearance above the card, in dp, measured from the bottom of the status bar.
     *
     * 1dp put the card's top edge right against the strip, which read as cramped; 4dp keeps it
     * visually separate without pushing it into the middle of the screen.
     */
    const val TOP_DP = 4

    /**
     * Vertical offset of the card from the physical top of the screen.
     *
     * Anchoring at [TOP_DP] alone put the card underneath the status bar, which clipped its rounded
     * top edge, so the strip's height is added on top.
     */
    fun topPx(density: Float, statusBarInsetPx: Int): Int =
        (TOP_DP * density).toInt() + statusBarInsetPx

    /**
     * Make a one-line title scroll right-to-left instead of ending in an ellipsis.
     *
     * MARQUEE only animates a *selected* view, and nothing inside an overlay window is ever
     * focused, so the title sat truncated. Setting [TextView.isSelected] is what starts it; the
     * repeat limit of -1 keeps it looping instead of stopping after one pass.
     */
    fun marquee(view: android.widget.TextView) {
        view.isSingleLine = true
        view.ellipsize = android.text.TextUtils.TruncateAt.MARQUEE
        view.marqueeRepeatLimit = -1
        view.isSelected = true
    }

    /** The pill's corner radius: half its height, so it reads as a capsule. */
    const val RADIUS_DP = 26
    const val PAD_DP = 8

    /** Pure black, like the island on iOS. Never tinted by the cover. */
    const val CARD = 0xFF000000.toInt()

    /** Midnight Loom coral, used until the artwork's own colour has been read. */
    const val ACCENT_FALLBACK = 0xFFFF6B4A.toInt()

    fun clock(ms: Long): String {
        if (ms <= 0) return "0:00"
        val s = ms / 1000
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60)
    }
}
