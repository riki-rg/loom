package dev.loom.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.animation.ValueAnimator
import dev.loom.core.LyricLine
import dev.loom.core.Track
import dev.loom.ui.IslandSpec
import kotlin.math.sin

/**
 * The floating island over other apps: a black pill that grows into a black card, the way iOS
 * draws its Dynamic Island. One window, added and removed by [PlaybackService].
 *
 * Plain views on purpose: a `TYPE_APPLICATION_OVERLAY` window has no Activity, so Compose would
 * need a lifecycle owner and saved-state registry just to draw two rows.
 *
 * The card is always pure black with white ink, never a tint of the cover: that is what makes it
 * read as the island rather than as a music widget. The cover's colour is borrowed by the
 * waveform only.
 *
 * Lock screen: the window carries `FLAG_SHOW_WHEN_LOCKED`, which OEMs honour inconsistently. The
 * guaranteed lock-screen surface stays the media notification, which Android renders there itself.
 * `shortcut:` best-effort lock screen, replace with a media notification style when it must be exact.
 */
/**
 * Shuffle is the crossed arrows; a plain left arrow read as "back" and was mistaken for shuffle.
 * The repeat glyph carries its own mode so one button can serve all three states.
 */
internal const val SHUFFLE_GLYPH = "\u21C4"
internal const val REPEAT_OFF_GLYPH = "\u21BA"
internal const val REPEAT_ALL_GLYPH = "\u21BB"
internal const val REPEAT_ONE_GLYPH = "\u21A9"

class IslandOverlay(
    private val ctx: Context,
    /** Live (position, duration) in ms. Read on every tick, so the clock and wave actually move. */
    private val live: () -> Pair<Long, Long> = { 0L to 0L },
    /** 0 = off, 1 = repeat all, 2 = repeat one. Read on every tick, like [live]. */
    private val modeOf: () -> Int = { 0 },
    /** Whether the player is shuffling. Read per tick, like [modeOf]. */
    private val shuffled: () -> Boolean = { false },
    /** The cover's most vivid colour, or 0 while it is still being read. */
    private val accentOf: () -> Int = { 0 },
    /** The poster itself, drawn as the island's thumbnail. */
    private val coverOf: () -> android.graphics.Bitmap? = { null },
) {

    /** Falls back to the Midnight Loom coral until the cover's own colour arrives. */
    private var accent = IslandSpec.ACCENT_FALLBACK

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = ctx.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())

    private fun landscape() = ctx.resources.configuration.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE

    /**
     * Whether the status-bar strip the pill borrows in landscape is actually on screen.
     *
     * `shortcut:` the overlay has no view of the foreground app, so this reads the display's own
     * insets. It is the closest signal available without an accessibility service; when it is
     * wrong the pill merely sits over the app's top edge instead of disappearing.
     */
    /**
     * The orientation the window was built for. The layout params carry gravity, flags and y,
     * and none of them are recomputed by the system on rotation — so a pill built in portrait
     * kept sitting below the status bar in landscape and never moved into the strip.
     */
    private var builtLandscape: Boolean? = null

    /** Set once the strip has been seen. Hiding is only trusted as a change, never as a start. */
    private var sawStatusBar = false

    private fun statusBarVisible(): Boolean = runCatching {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) return@runCatching true
        val insets = wm.currentWindowMetrics.windowInsets
            .getInsets(android.view.WindowInsets.Type.statusBars())
        insets.top > 0
    }.getOrDefault(true)

    private fun dp(v: Int) = (v * density).toInt()

    /** Height of the status-bar strip, so a portrait card can sit below it instead of under it. */
    private fun statusBarInsetPx(): Int = runCatching {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            @Suppress("DEPRECATION")
            ctx.resources.getDimensionPixelSize(
                ctx.resources.getIdentifier("status_bar_height", "dimen", "android"),
            )
        } else {
            wm.currentWindowMetrics.windowInsets
                .getInsets(android.view.WindowInsets.Type.statusBars()).top
        }
    }.getOrDefault(0)

    internal var root: LinearLayout? = null
    /** Exposed so a test can assert the flags and position the window was built with. */
    internal var params: WindowManager.LayoutParams? = null

    private var artView: ArtView? = null
    private var title: TextView? = null
    private var time: TextView? = null
    private var lyric: TextView? = null
    private var waveView: IslandWave? = null
    private var artistViewRef: TextView? = null
    private var totalView: TextView? = null
    private var shuffleView: TextView? = null
    private var repeatView: TextView? = null
    private var playView: TextView? = null
    /** Every transport glyph, so the accent can be re-applied to all of them at once. */
    private var transportViews: List<TextView> = emptyList()

    private var expanded = false
    private var lyrics: List<LyricLine> = emptyList()
    private var bitrateText: String = ""
    private var lastInteraction = 0L
    private var morph: ValueAnimator? = null

    private var track: Track? = null
    private var playing = false
    private var positionMs = 0L
    private var durationMs = 0L

    private fun now() = android.os.SystemClock.uptimeMillis()

    /**
     * The only place the tick chain is rescheduled. Expand/collapse must not post their own copy:
     * doing that used to leave two chains running, which doubled the wave speed and the position
     * polling for the rest of the session.
     */
    private val tick = object : Runnable {
        override fun run() {
            live().let { (pos, dur) -> positionMs = pos; durationMs = dur }
            push()
            if (playing || expanded) handler.postDelayed(this, 250)
        }
    }

    /**
     * The idle timeout, on its own runnable. It used to be a condition inside [tick], which tied
     * the collapse to playback: with nothing playing there was no tick, so an expanded panel
     * never timed out, and every interaction had to remember to refresh a timestamp the tick read.
     */
    private val autoCollapse = Runnable { if (expanded) collapse() }

    /** Any interaction restarts the idle clock. */
    private fun touch() {
        lastInteraction = now()
        handler.removeCallbacks(autoCollapse)
        if (expanded) handler.postDelayed(autoCollapse, IDLE_COLLAPSE_MS)
    }

    /** True when the window is on screen, so the service does not add it twice. */
    val attached: Boolean get() = root != null

    fun show(t: Track, isPlaying: Boolean, pos: Long, dur: Long) {
        track = t; playing = isPlaying; positionMs = pos; durationMs = dur
        if (!Settings.canDrawOverlays(ctx)) return
        // Rotation changes gravity, flags and y, none of which the system recomputes. Rebuild once
        // when the orientation differs from the one this window was built for.
        if (root != null && builtLandscape != landscape()) {
            handler.removeCallbacks(tick)
            // A running morph would keep writing layout into the view being removed.
            morph?.cancel(); morph = null
            root?.let { runCatching { wm.removeView(it) } }
            root = null; params = null; expanded = false
        }
        // Rebuilding an attached window would stack a second one on top and leak the first.
        if (root == null) build()
        // The strip can change height without an orientation change (foldables, immersive apps),
        // and the layout params are not recomputed by the system.
        syncY()
        push()
        handler.removeCallbacks(tick)
        // Landscape borrows the status-bar strip. When the system hides that strip (full-screen
        // video, a game) the pill must leave with it instead of floating over the content.
        // A report of "hidden" is only believed after the strip has been seen: a device that
        // never reports insets must not lose its island.
        val barVisible = statusBarVisible()
        if (barVisible) sawStatusBar = true
        if (landscape() && sawStatusBar && !barVisible) { hide(); return }
        if (isPlaying || expanded) handler.postDelayed(tick, 250)
    }

    /** Re-anchors a portrait window when the status-bar height changed since it was built. */
    private fun syncY() {
        val lp = params ?: return
        val root = root ?: return
        if (landscape()) return
        val want = IslandSpec.topPx(density, statusBarInsetPx())
        if (lp.y == want) return
        lp.y = want
        runCatching { wm.updateViewLayout(root, lp) }
    }

    fun updateLyrics(lines: List<LyricLine>) {
        lyrics = lines
        push()
    }

    fun updateBitrate(bitsPerSecond: Int) {
        bitrateText = if (bitsPerSecond > 0) "${bitsPerSecond / 1000} kbps" else ""
        push()
    }

    private fun expand() {
        // The flag is set only once the window is known to exist: an early return used to leave
        // expanded == true with compact content, so the next tap never expanded again.
        val root = root ?: return
        val lp = params ?: return
        if (expanded) { touch(); return }
        expanded = true
        clearRefs()
        root.removeAllViews()
        buildContent(root, true)
        // The new content fades in while the window grows, so nothing snaps into place. The
        // start value is not 0: if the animator is cancelled or never gets a frame, a fully
        // transparent card is worse than no animation at all.
        root.alpha = 1f
        morph?.cancel()
        val startW = lp.width
        val startH = lp.height
        val endW = dp(minOf(IslandSpec.EXPANDED_WIDTH_DP, IslandSpec.maxWidthDp(ctx.resources.configuration.screenWidthDp)))
        val endH = dp(IslandSpec.expandedHeightDp(ctx.resources.configuration.screenHeightDp))
        // An overshoot spring: a plain decelerate tween stops dead, which is what read as stiff.
        // The slight overshoot is what makes the growth feel physical rather than mechanical.
        morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 340
            interpolator = android.view.animation.OvershootInterpolator(0.9f)
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                lp.width = (startW + (endW - startW) * f).toInt()
                lp.height = (startH + (endH - startH) * f).toInt()
                // The radius follows the growth, so the corners never look wrong mid-animation.
                root.background = capsuleBackground(IslandSpec.RADIUS_DP + (28 - IslandSpec.RADIUS_DP) * f)
                root.alpha = (0.35f + 0.65f * f).coerceIn(0f, 1f)
                runCatching { wm.updateViewLayout(root, lp) }
            }
            // Land exactly on the target even if the last frame was dropped.
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    lp.width = endW; lp.height = endH
                    root.background = capsuleBackground(28f)
                    root.alpha = 1f
                    runCatching { wm.updateViewLayout(root, lp) }
                }
            })
            start()
        }
        // A paused player has no tick chain, but the wave still has to animate while expanded.
        if (!playing) handler.postDelayed(tick, 250)
        touch()
        push()
    }

    internal fun isSwipeUp(deltaY: Float): Boolean = deltaY > dp(28)

    private fun collapse() {
        if (!expanded) return
        expanded = false
        handler.removeCallbacks(autoCollapse)
        val root = root ?: return
        val lp = params ?: return
        clearRefs()
        // Collapse is quicker than expand and never overshoots: leaving should feel decisive.
        root.removeAllViews()
        buildContent(root, false)
        morph?.cancel()
        val startW = lp.width
        val startH = lp.height
        val endW = dp(minOf(IslandSpec.COMPACT_WIDTH_DP, IslandSpec.maxWidthDp(ctx.resources.configuration.screenWidthDp)))
        val endH = dp(IslandSpec.COMPACT_HEIGHT_DP)
        root.alpha = 1f
        morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            interpolator = android.view.animation.AccelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                lp.width = (startW + (endW - startW) * f).toInt()
                lp.height = (startH + (endH - startH) * f).toInt()
                root.background = capsuleBackground(28f + (IslandSpec.RADIUS_DP - 28) * f)
                root.alpha = (0.35f + 0.65f * f).coerceIn(0f, 1f)
                runCatching { wm.updateViewLayout(root, lp) }
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    lp.width = endW; lp.height = endH
                    root.background = capsuleBackground(IslandSpec.RADIUS_DP.toFloat())
                    root.alpha = 1f
                    runCatching { wm.updateViewLayout(root, lp) }
                }
            })
            start()
        }
        // No reschedule here: [tick] owns the chain and keeps it alive while playing.
        push()
    }

    /**
     * Pure black, always. The island is a hole in the screen, not a coloured card, so it never
     * borrows the poster's colour — only the waveform does.
     */
    private fun capsuleBackground(radiusDp: Float): android.graphics.drawable.Drawable =
        GradientDrawable().apply {
            cornerRadius = dp(radiusDp.toInt()).toFloat()
            setColor(IslandSpec.CARD)
        }

    /** Drops every reference into the view tree that is about to be thrown away. */
    private fun clearRefs() {
        artView = null; title = null; time = null; lyric = null
        waveView = null; artistViewRef = null; totalView = null
        shuffleView = null; repeatView = null; playView = null
        transportViews = emptyList()
    }

    /** Detaches the view but keeps it, so a test can measure and draw it. */
    internal fun detachForTest() {
        handler.removeCallbacks(tick)
        root?.let { runCatching { wm.removeView(it) } }
    }

    fun hide() {
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoCollapse)
        // An in-flight morph would keep calling updateViewLayout on a removed view.
        morph?.cancel(); morph = null
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        params = null
        // Without this the queued tick kept writing into detached views.
        track = null
        builtLandscape = null
        // A pill hidden while expanded would come back unclickable: the click handler would
        // see expanded == true and only refresh the timer, while collapse() has no root to act on.
        expanded = false
        clearRefs()
    }

    private fun push() {
        val t = track ?: return
        title?.text = t.title
        // Bitrate rides along on the artist line: it is real information about the stream and
        // the card has no room for a third row.
        artistViewRef?.text = listOfNotNull(
            t.artist.takeIf { it.isNotBlank() },
            bitrateText.takeIf { it.isNotBlank() },
        ).joinToString("  \u00B7  ")
        // The reference writes the time with a dot, not a colon.
        time?.text = dotClock(positionMs)
        totalView?.text = dotClock(durationMs)
        val lyricIndex = lyrics.indexOfLast { it.start * 1000 <= positionMs }
        lyric?.text = lyrics.getOrNull(lyricIndex)?.text ?: "\u266A  Sedang diputar"
        // The accent must be refreshed before it is applied, or the wave lags one tick behind
        // the cover it belongs to. Lifted onto black, since the card is never tinted.
        accentOf().takeIf { it != 0 }?.let { accent = IslandContrast.onBlack(it) }
        // The thumbnail only changes when the track does; setting it every 250ms would re-upload
        // the bitmap to the GPU four times a second.
        coverOf()?.let { bmp -> artView?.takeIf { it.tag != t.id }?.let { it.setArt(bmp); it.tag = t.id } }
        waveView?.apply {
            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            phase = positionMs / 1000f
            active = playing
            tint = accent
            invalidate()
        }
        // The two repeat buttons mirror the player's real mode, so they cannot drift from it.
        val mode = modeOf()
        val onAccent = accent
        val ink = IslandContrast.textColor(IslandSpec.CARD)
        transportViews.forEach { it.setTextColor(ink) }
        shuffleView?.setTextColor(if (shuffled()) onAccent else ink)
        // One button, tinted when either repeat mode is on; the glyph carries which one.
        repeatView?.setTextColor(if (mode != 0) onAccent else ink)
        repeatView?.text = when (mode) {
            1 -> REPEAT_ALL_GLYPH
            2 -> REPEAT_ONE_GLYPH
            else -> REPEAT_OFF_GLYPH
        }
        playView?.text = if (playing) "\u2759\u2759" else "\u25B6"
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun build() {
        val capsule = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = capsuleBackground(IslandSpec.RADIUS_DP.toFloat())
            var downY = 0f
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downY = event.rawY
                        if (expanded) touch()
                        true
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        val swipe = isSwipeUp(downY - event.rawY)
                        if (expanded && swipe) collapse() else view.performClick()
                        true
                    }
                    // A cancelled gesture is not a tap, but the stream is still ours.
                    android.view.MotionEvent.ACTION_CANCEL -> true
                    else -> true
                }
            }
            setOnClickListener { if (expanded) touch() else expand() }
            // The expanded panel is taller than a comfortable swipe target, so the gesture is read
            // on the root and the children must not consume it.
            isClickable = true
        }
        root = capsule
        // Padding belongs to the content builder; setting it here too meant the compact row
        // silently overrode the value below.
        buildContent(capsule, false)
        val screenDp = ctx.resources.configuration.screenWidthDp
        val width = dp(minOf(IslandSpec.COMPACT_WIDTH_DP, IslandSpec.maxWidthDp(screenDp)))
        val lp = WindowManager.LayoutParams(
            width, dp(IslandSpec.COMPACT_HEIGHT_DP),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // Clear the status bar. Anchoring at the physical top put the card underneath it,
            // which clipped the rounded top edge and the "Speaker ponsel" chip.
            y = IslandSpec.topPx(density, statusBarInsetPx())
            // In landscape the status bar is gone, so its strip is dead space the pill can
            // live in — it stays out of the way until tapped, like a notification pulled down.
            // Reaching into that strip needs both flags; without them the window is pushed below.
            // shortcut: an overlay cannot dock inside the real notification shade, so this only
            // matches its position. Upgrade to a MediaStyle notification when it must be the shade.
            if (landscape()) {
                flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
                y = 0
            }
        }
        runCatching { wm.addView(capsule, lp) }.onFailure {
            root = null
            // A stale orientation flag would make the next show() take the rebuild path and
            // skip re-adding the window.
            builtLandscape = null
            return
        }
        params = lp
        builtLandscape = landscape()
    }

    /**
     * Two states, like the real island: a black pill carrying only the art and a live waveform,
     * and a black card that adds title, scrubber, lyric and transport.
     */
    private fun buildContent(capsule: LinearLayout, large: Boolean) {
        if (large) {
            buildExpanded(capsule)
            push()
            return
        }
        capsule.orientation = LinearLayout.HORIZONTAL
        capsule.gravity = Gravity.CENTER_VERTICAL
        // Symmetric, or the pill's content sits visibly off-centre.
        capsule.setPadding(dp(6), 0, dp(6), 0)

        val art = ArtView(ctx, dp(9).toFloat()).apply {
            layoutParams = LinearLayout.LayoutParams(dp(28), dp(28))
        }
        capsule.addView(art)
        capsule.addView(spacer(dp(9)))

        // No title in the pill: the real island shows state, not text. The waveform is the state.
        val wave = IslandWave(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(20), 1f)
            knob = false
            // No unplayed hairline in the pill: a 1dp grey line after the wave read as a broken
            // progress bar, and the real island shows state, not a scrubber.
            hairline = false
        }
        capsule.addView(wave)

        artView = art
        waveView = wave
        title = null; time = null; lyric = null
    }

    /**
     * The expanded panel: thumbnail and metadata, one scrubber, the lyric line, both timestamps
     * and five transport controls — on black, so the ink never depends on the artwork.
     *
     * `shortcut:` the wave is drawn from the playback position, not decoded from audio. An overlay
     * window has no app context to reach the download cache and a decode would stall the tick.
     * Upgrade by passing peaks down from the service, which does have the context.
     */
    private fun buildExpanded(capsule: LinearLayout) {
        val ink = IslandContrast.textColor(IslandSpec.CARD)
        val inkMuted = IslandContrast.mutedColor(IslandSpec.CARD)
        capsule.orientation = LinearLayout.VERTICAL
        capsule.gravity = Gravity.CENTER_HORIZONTAL
        capsule.setPadding(dp(16), dp(14), dp(16), dp(10))

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val art = ArtView(ctx, dp(14).toFloat()).apply {
            layoutParams = LinearLayout.LayoutParams(dp(52), dp(52))
        }
        head.addView(art)
        head.addView(spacer(dp(12)))

        val meta = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(ctx).apply {
            setTextColor(ink); textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        // Scrolling, not truncated: most titles do not fit the card's text column.
        IslandSpec.marquee(titleView)
        val artistView = TextView(ctx).apply {
            setTextColor(inkMuted); textSize = 12f
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        meta.addView(titleView)
        meta.addView(artistView)
        head.addView(meta)
        capsule.addView(head)

        val wave = IslandWave(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(30),
            ).apply { topMargin = dp(8) }
            onSeek = { f ->
                // Dragging the scrubber counts as interaction, or the 5s idle collapse would
                // pull the panel out from under the finger mid-seek.
                touch()
                send(PlaybackService.ACTION_SEEK, (f * durationMs).toLong())
            }
        }
        capsule.addView(wave)

        val lyricView = TextView(ctx).apply {
            setTextColor(ink); textSize = 11f
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(4), 0, 0)
        }
        capsule.addView(lyricView)

        // Both ends under the bar, in the reference's dot style (01.14, not 1:14).
        val times = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, 0)
        }
        val elapsed = TextView(ctx).apply {
            setTextColor(inkMuted); textSize = 10f
        }
        val total = TextView(ctx).apply {
            setTextColor(inkMuted); textSize = 10f
        }
        times.addView(elapsed)
        times.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        times.addView(total)
        capsule.addView(times)

        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44),
            ).apply { topMargin = dp(2) }
        }
        // Five controls, the set a player actually needs: shuffle, repeat, previous, play, next.
        val shuffle = actionButton(SHUFFLE_GLYPH, "Acak") { send(PlaybackService.ACTION_SHUFFLE) }
        val repeat = actionButton(REPEAT_OFF_GLYPH, "Ulangi") {
            send(PlaybackService.ACTION_REPEAT_CYCLE)
        }
        val prev = actionButton("\u25C0\u25C0", "Sebelumnya") { send(PlaybackService.ACTION_PREV) }
        val play = actionButton("\u2759\u2759", "Putar") { send(PlaybackService.ACTION_TOGGLE) }
        val next = actionButton("\u25B6\u25B6", "Berikutnya") { send(PlaybackService.ACTION_NEXT) }
        transportViews = listOf(shuffle, repeat, prev, play, next)
        transportViews.forEach { row.addView(it) }
        shuffleView = shuffle
        capsule.addView(row)

        artView = art
        title = titleView; time = elapsed; lyric = lyricView
        artistViewRef = artistView; totalView = total
        waveView = wave
        repeatView = repeat
        playView = play
    }

    /** One transport button; the icon is a glyph, so no drawable resources are needed. */
    private fun actionButton(glyph: String, label: String, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = glyph
            contentDescription = label
            // Colour is re-applied every push, so a late accent cannot leave a stale glyph.
            setTextColor(IslandContrast.textColor(IslandSpec.CARD))
            textSize = 19f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener {
                // Tapping a control is interaction too; without this the panel could collapse
                // immediately after the tap.
                touch()
                onClick()
            }
        }

    private fun dotClock(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return String.format(java.util.Locale.US, "%02d.%02d", s / 60, s % 60)
    }

    private fun spacer(w: Int) = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(w, 1)
    }

    private fun send(action: String, ms: Long = -1L) {
        // A broadcast, not startService: the app is in the background while the island is up, and
        // startForegroundService would demand a startForeground() within 5s or crash.
        ctx.sendBroadcast(
            android.content.Intent(action)
                .setPackage(ctx.packageName)
                .putExtra(PlaybackService.EXTRA_MS, ms)
        )
    }

    /**
     * The artwork thumbnail, centre-cropped and clipped to a rounded rect.
     *
     * Not an `ImageView` with `clipToOutline`: that flag is ignored in software rendering, so the
     * corners came out square against the black capsule on any path that draws without a GPU.
     * Clipping the bitmap into the path costs one extra bitmap per size change and always works.
     */
    private class ArtView(ctx: Context, private val radius: Float) : View(ctx) {
        private var src: android.graphics.Bitmap? = null
        private var scaled: android.graphics.Bitmap? = null
        private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        private val clip = Path()
        private val rect = RectF()

        fun setArt(bmp: android.graphics.Bitmap?) {
            if (src === bmp) return
            src = bmp
            scaled = null
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val bmp = src ?: return
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            // Re-crop only when the view size changed; the bitmap is a network image, not a frame.
            val target = scaled?.takeIf { it.width == w.toInt() && it.height == h.toInt() }
                ?: centreCrop(bmp, w.toInt(), h.toInt()).also { scaled = it }
            clip.reset()
            rect.set(0f, 0f, w, h)
            clip.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clip)
            canvas.drawBitmap(target, 0f, 0f, paint)
            canvas.restore()
        }

        private fun centreCrop(bmp: android.graphics.Bitmap, w: Int, h: Int): android.graphics.Bitmap {
            if (w <= 0 || h <= 0) return bmp
            val scale = maxOf(w.toFloat() / bmp.width, h.toFloat() / bmp.height)
            val sw = (bmp.width * scale).toInt().coerceAtLeast(1)
            val sh = (bmp.height * scale).toInt().coerceAtLeast(1)
            val full = android.graphics.Bitmap.createScaledBitmap(bmp, sw, sh, true)
            val x = ((sw - w) / 2).coerceAtLeast(0)
            val y = ((sh - h) / 2).coerceAtLeast(0)
            val out = android.graphics.Bitmap.createBitmap(
                full, x, y, minOf(w, sw), minOf(h, sh),
            )
            if (out !== full) full.recycle()
            return out
        }
    }

    /**
     * One progress line: a hairline track, the played part drawn as a thick soft wave, and a round
     * knob at the seam. The pill hides the knob and thins the wave.
     */
    private class IslandWave(ctx: Context) : View(ctx) {
        var progress = 0f
        var phase = 0f
        var active = false
        var knob = true
        /** Whether to draw the unplayed remainder. The pill does not: it is state, not a scrubber. */
        var hairline = true
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        private val path = Path()
        var tint = IslandSpec.ACCENT_FALLBACK
        /** Fired with a fraction of the track while the user drags, and again on release. */
        var onSeek: ((Float) -> Unit)? = null

        override fun onDraw(canvas: Canvas) {
            val mid = height / 2f
            val seam = (width * progress).coerceIn(0f, width.toFloat())

            if (hairline) {
                paint.strokeWidth = dp(1.2f)
                paint.color = Color.argb(70, 255, 255, 255)
                canvas.drawLine(seam, mid, width.toFloat(), mid, paint)
            }

            // In the pill the wave is a level meter, not a progress bar: it spans the full width
            // so the capsule never looks half-empty. In the card it stops at the play head.
            val span = if (hairline) seam else width.toFloat()
            if (span > 1f) {
                path.reset()
                // A travelling sine gives the soft hand-drawn wobble without any audio data.
                val step = dp(3f).coerceAtLeast(2f)
                var x = 0f
                path.moveTo(0f, mid)
                while (x <= span) {
                    val amp = if (knob) dp(if (active) 3.2f else 2.2f) else dp(if (active) 2.6f else 1.8f)
                    path.lineTo(x, mid + sin(x * 0.09f + phase * 2.4f) * amp)
                    x += step
                }
                paint.strokeWidth = dp(if (knob) 3.4f else 2.4f)
                paint.color = tint
                canvas.drawPath(path, paint)
            }

            if (knob) {
                val r = dp(4.5f)
                paint.style = Paint.Style.FILL
                paint.color = tint
                canvas.drawCircle(seam.coerceIn(r, width - r), mid, r, paint)
                paint.style = Paint.Style.STROKE
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
            // The pill is a tap target, not a scrubber; only the expanded card seeks.
            if (!knob) return false
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN,
                android.view.MotionEvent.ACTION_MOVE -> {
                    parent?.requestDisallowInterceptTouchEvent(true)
                    onSeek?.invoke((event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f))
                    true
                }
                android.view.MotionEvent.ACTION_UP -> {
                    onSeek?.invoke((event.x / width.coerceAtLeast(1)).coerceIn(0f, 1f))
                    parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                android.view.MotionEvent.ACTION_CANCEL -> {
                    parent?.requestDisallowInterceptTouchEvent(false)
                    true
                }
                else -> super.onTouchEvent(event)
            }
            return true
        }

        private fun dp(v: Float) = v * resources.displayMetrics.density
    }

    private companion object {
        /** How long an expanded panel stays up without interaction. */
        const val IDLE_COLLAPSE_MS = 5_000L
    }
}
