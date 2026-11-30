package dev.loom.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.graphics.Paint
import android.view.MotionEvent
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.animation.ValueAnimator
import android.view.animation.DecelerateInterpolator
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import dev.loom.core.LyricLine
import dev.loom.MainActivity
import dev.loom.core.Track
import dev.loom.ui.IslandSpec
import kotlin.math.sin

/**
 * The floating capsule over other apps. One window, added and removed by [PlaybackService].
 *
 * Plain views on purpose: a `TYPE_APPLICATION_OVERLAY` window has no Activity, so Compose would
 * need a lifecycle owner and saved-state registry just to draw one row.
 *
 * Lock screen: the window carries `FLAG_SHOW_WHEN_LOCKED`, which OEMs honour inconsistently. The
 * guaranteed lock-screen surface stays the media notification, which Android renders there itself.
 * `shortcut:` best-effort lock screen, replace with a media notification style when it must be exact.
 */
class IslandOverlay(
    private val ctx: Context,
    /** Live (position, duration) in ms. Read on every tick, so the clock and ring actually move. */
    private val live: () -> Pair<Long, Long> = { 0L to 0L },
    /** 0 = off, 1 = repeat all, 2 = repeat one. Read on every tick, like [live]. */
    private val modeOf: () -> Int = { 0 },
    /** Whether the player is shuffling. Read per tick, like [modeOf]. */
    private val shuffled: () -> Boolean = { false },
    /** The cover's most vivid colour, or 0 while it is still being read. */
    private val accentOf: () -> Int = { 0 },
    /** The poster itself, drawn behind the card so the island belongs to the song. */
    private val coverOf: () -> android.graphics.Bitmap? = { null },
) {

    /** Falls back to a neutral tint until the cover's own colour arrives. */
    private var accent = Color.rgb(120, 170, 255)

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = ctx.resources.displayMetrics.density
    private fun landscape() = ctx.resources.configuration.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE

    /**
     * Whether the status-bar strip the capsule borrows in landscape is actually on screen.
     *
     * `shortcut:` the overlay has no view of the foreground app, so this reads the display's own
     * insets. It is the closest signal available without an accessibility service; when it is
     * wrong the capsule merely sits over the app's top edge instead of disappearing.
     */
    /**
     * The orientation the window was built for. The layout params carry gravity, flags and y,
     * and none of them are recomputed by the system on rotation — so a capsule built in portrait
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
    private var disc: DiscView? = null
    private var title: TextView? = null
    private var time: TextView? = null
    private var lyric: TextView? = null
    private var bitrate: TextView? = null
    private var bars: BarsView? = null
    private var waveView: IslandWave? = null
    private var artistViewRef: TextView? = null
    private var totalView: TextView? = null
    private var shuffleView: TextView? = null
    private var repeatAllView: TextView? = null
    private var repeatOneView: TextView? = null
    private var playView: TextView? = null
    private var expanded = false
    private var lyrics: List<LyricLine> = emptyList()
    private var bitrateText: String = ""
    private var lastInteraction = 0L
    private var morph: ValueAnimator? = null

    private var track: Track? = null
    private var playing = false
    private var positionMs = 0L
    private var durationMs = 0L
    private var discRotation = 0f

    private val tick = object : Runnable {
        override fun run() {
            live().let { (pos, dur) -> positionMs = pos; durationMs = dur }
            if (playing) discRotation = (discRotation + 12f) % 360f
            if (expanded && android.os.SystemClock.uptimeMillis() - lastInteraction > 5_000) collapse()
            push()
            if (playing || expanded) Handler(Looper.getMainLooper()).postDelayed(this, 250)
        }
    }

    /** True when the window is on screen, so the service does not add it twice. */
    val attached: Boolean get() = root != null

    fun show(t: Track, isPlaying: Boolean, pos: Long, dur: Long) {
        track = t; playing = isPlaying; positionMs = pos; durationMs = dur
        if (!Settings.canDrawOverlays(ctx)) return
        // Rotation changes gravity, flags and y, none of which the system recomputes. Rebuild once
        // when the orientation differs from the one this window was built for.
        if (root != null && builtLandscape != landscape()) {
            Handler(Looper.getMainLooper()).removeCallbacks(tick)
            root?.let { runCatching { wm.removeView(it) } }
            root = null; params = null; expanded = false
        }
        // Rebuilding an attached window would stack a second one on top and leak the first.
        if (root == null) build()
        push()
        val h = Handler(Looper.getMainLooper())
        h.removeCallbacks(tick)
        // Landscape borrows the status-bar strip. When the system hides that strip (full-screen
        // video, a game) the capsule must leave with it instead of floating over the content.
        // A report of "hidden" is only believed after the strip has been seen: a device that
        // never reports insets must not lose its island.
        val barVisible = statusBarVisible()
        if (barVisible) sawStatusBar = true
        if (landscape() && sawStatusBar && !barVisible) { hide(); return }
        if (isPlaying || expanded) h.postDelayed(tick, 250)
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
        if (expanded) { lastInteraction = android.os.SystemClock.uptimeMillis(); return }
        expanded = true
        lastInteraction = android.os.SystemClock.uptimeMillis()
        val root = root ?: return
        val lp = params ?: return
        root.removeAllViews()
        buildContent(root, true)
        // The new content fades and lifts in while the window grows, so nothing snaps into place.
        root.alpha = 0f
        morph?.cancel()
        Handler(Looper.getMainLooper()).removeCallbacks(tick)
        Handler(Looper.getMainLooper()).postDelayed(tick, 250)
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
                root.background = capsuleBackground(26f - 10f * f)
                root.alpha = f
                runCatching { wm.updateViewLayout(root, lp) }
            }
            start()
        }
        push()
    }

    internal fun isSwipeUp(deltaY: Float): Boolean = deltaY > dp(28)

    private fun collapse() {
        if (!expanded) return
        expanded = false
        val root = root ?: return
        val lp = params ?: return
        // Collapse is quicker than expand and never overshoots: leaving should feel decisive.
        root.removeAllViews()
        buildContent(root, false)
        morph?.cancel()
        Handler(Looper.getMainLooper()).removeCallbacks(tick)
        if (playing) Handler(Looper.getMainLooper()).postDelayed(tick, 250)
        val startW = lp.width
        val startH = lp.height
        val endW = dp(minOf(IslandSpec.COMPACT_WIDTH_DP, IslandSpec.maxWidthDp(ctx.resources.configuration.screenWidthDp)))
        val endH = dp(IslandSpec.COMPACT_HEIGHT_DP)
        root.alpha = 0f
        morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 220
            interpolator = android.view.animation.AccelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                lp.width = (startW + (endW - startW) * f).toInt()
                lp.height = (startH + (endH - startH) * f).toInt()
                root.background = capsuleBackground(16f + 10f * f)
                root.alpha = f
                runCatching { wm.updateViewLayout(root, lp) }
            }
            start()
        }
        push()
    }

    /**
     * A dark tint of the cover's own colour, so the card belongs to the poster it is playing.
     * Kept dark enough that white text stays readable on any artwork.
     */
    /**
     * The poster as the card's background, under a scrim dark enough that the text survives.
     *
     * `shortcut:` no blur. An overlay window cannot blur what is behind it below API 31, and
     * RenderEffect on the cover would cost a full-size pass every repaint. The scrim is what
     * keeps the text readable, so a sharp poster is a deliberate trade.
     */
    /** Enough poster to recognise the song, dark enough that white text still clears 4.5:1. */
    private val SCRIM_ALPHA = 150

    private fun capsuleBackground(radiusDp: Float): android.graphics.drawable.Drawable {
        val card = IslandContrast.cardColor(accentOf())
        val cover = coverOf()
        val radius = dp(radiusDp.toInt()).toFloat()
        if (cover == null) return GradientDrawable().apply {
            cornerRadius = radius
            setColor(card)
        }
        // A LayerDrawable paints a bitmap square: the corners stayed sharp against the rounded
        // card. This draws the poster into the same rounded rect the card uses.
        return PosterCard(cover, radius, card, SCRIM_ALPHA)
    }

    /** The cover, centre-cropped into a rounded rect, with the card's scrim on top. */
    private class PosterCard(
        private val cover: android.graphics.Bitmap,
        private val radius: Float,
        private val card: Int,
        private val scrimAlpha: Int,
    ) : android.graphics.drawable.Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val rect = RectF()
        private val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(scrimAlpha, Color.red(card), Color.green(card), Color.blue(card))
        }

        override fun draw(canvas: Canvas) {
            rect.set(bounds)
            canvas.save()
            canvas.clipPath(Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) })
            // Centre-crop: the card is wider than tall, so the cover is scaled to fill, not stretch.
            val scale = maxOf(rect.width() / cover.width, rect.height() / cover.height)
            val dw = cover.width * scale
            val dh = cover.height * scale
            val dst = RectF(
                rect.centerX() - dw / 2f,
                rect.centerY() - dh / 2f,
                rect.centerX() + dw / 2f,
                rect.centerY() + dh / 2f,
            )
            canvas.drawBitmap(cover, null, dst, paint)
            canvas.drawRect(rect, scrimPaint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter }
        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    /** Detaches the view but keeps it, so a test can measure and draw it. */
    internal fun detachForTest() {
        Handler(Looper.getMainLooper()).removeCallbacks(tick)
        root?.let { runCatching { wm.removeView(it) } }
    }

    fun hide() {
        Handler(Looper.getMainLooper()).removeCallbacks(tick)
        root?.let { runCatching { wm.removeView(it) } }
        root = null
        params = null
        // Without this the queued tick kept writing into detached views.
        track = null
        builtLandscape = null
        // A capsule hidden while expanded would come back unclickable: the click handler would
        // see expanded == true and only refresh the timer, while collapse() has no root to act on.
        expanded = false
    }

    private fun push() {
        val t = track ?: return
        title?.text = t.title
        artistViewRef?.text = t.artist
        // The reference writes the time with a dot, not a colon.
        time?.text = dotClock(positionMs)
        totalView?.text = dotClock(durationMs)
        val lyricIndex = lyrics.indexOfLast { it.start * 1000 <= positionMs }
        lyric?.text = lyrics.getOrNull(lyricIndex)?.text ?: "♪  Sedang diputar"
        bitrate?.text = bitrateText
        disc?.apply {
            spinning = playing
            recordAngle = discRotation
            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            invalidate()
        }
        bars?.apply { active = playing; phase = positionMs / 1000f; invalidate() }
        waveView?.apply {
            progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
            phase = positionMs / 1000f
            active = playing
            tint = accent
            invalidate()
        }
        accentOf().takeIf { it != 0 }?.let { accent = it }
        // The two repeat buttons mirror the player's real mode, so they cannot drift from it.
        val mode = modeOf()
        shuffleView?.setTextColor(if (shuffled()) accent else Color.WHITE)
        repeatAllView?.setTextColor(if (mode == 1) accent else Color.WHITE)
        repeatOneView?.setTextColor(if (mode == 2) accent else Color.WHITE)
        playView?.text = if (playing) "\u2759\u2759" else "\u25B6"
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun build() {
        val capsule = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = capsuleBackground(26f)
            setPadding(dp(8), 0, dp(8), 0)
            var downY = 0f
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    android.view.MotionEvent.ACTION_DOWN -> {
                        downY = event.rawY
                        if (expanded) lastInteraction = android.os.SystemClock.uptimeMillis()
                        true
                    }
                    android.view.MotionEvent.ACTION_UP -> {
                        val swipe = isSwipeUp(downY - event.rawY)
                        if (expanded && swipe) collapse() else view.performClick()
                        true
                    }
                    android.view.MotionEvent.ACTION_CANCEL -> true
                    else -> expanded
                }
            }
            setOnClickListener { if (expanded) lastInteraction = android.os.SystemClock.uptimeMillis() else expand() }
            // The expanded panel is taller than a comfortable swipe target, so the gesture is read
            // on the root and the children must not consume it.
            isClickable = true
        }
        root = capsule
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
            // In landscape the status bar is gone, so its strip is dead space the capsule can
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
        runCatching { wm.addView(capsule, lp) }.onFailure { root = null; return }
        params = lp
        builtLandscape = landscape()
    }

    private fun buildContent(capsule: LinearLayout, large: Boolean) {
        if (large) {
            buildExpanded(capsule)
            push()
            return
        }
        capsule.orientation = LinearLayout.HORIZONTAL
        capsule.gravity = Gravity.CENTER_VERTICAL
        capsule.setPadding(dp(6), 0, dp(6), 0)
        val discView = DiscView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(24), dp(24))
        }
        capsule.addView(discView)
        capsule.addView(spacer(dp(4)))

        val text = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(ctx).apply {
            setTextColor(Color.WHITE); textSize = 12f
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val compactMeta = TextView(ctx).apply {
            this.text = bitrateText
            setTextColor(Color.argb(180, 255, 255, 255)); textSize = 9f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        text.addView(titleView)
        text.addView(compactMeta)
        capsule.addView(text)

        bitrate = compactMeta
        bars = null
        disc = discView; title = titleView; time = null; lyric = null
    }

    /**
     * The expanded panel, matched to the reference: frosted card, output chip, title, artist,
     * one wavy progress line with a knob, both timestamps, five transport controls.
     *
     * `shortcut:` the wave is drawn from the playback position, not decoded from audio. An overlay
     * window has no app context to reach the download cache and a decode would stall the tick.
     * Upgrade by passing peaks down from the service, which does have the context.
     */
    private fun buildExpanded(capsule: LinearLayout) {
        // Every text colour comes from the card, never hard-coded: a bright poster would
        // otherwise leave white text at ~2:1.
        val card = IslandContrast.cardColor(accentOf())
        val ink = IslandContrast.textColor(card)
        val inkMuted = IslandContrast.mutedColor(card)
        capsule.orientation = LinearLayout.VERTICAL
        capsule.gravity = Gravity.CENTER_HORIZONTAL
        capsule.setPadding(dp(18), dp(14), dp(18), dp(10))

        val head = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        // No block behind the chip: in the reference it floats on the card.
        val chip = LinearLayout(ctx).apply { gravity = Gravity.CENTER_VERTICAL }
        chip.addView(TextView(ctx).apply {
            text = "\u25CF"; setTextColor(inkMuted); textSize = 9f
            setPadding(0, 0, dp(5), 0)
        })
        chip.addView(TextView(ctx).apply {
            text = outputLabel(); setTextColor(ink); textSize = 11f
        })
        head.addView(chip)
        head.addView(View(ctx).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
        capsule.addView(head)

        val titleView = TextView(ctx).apply {
            setTextColor(ink); textSize = 17f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(6), 0, 0)
        }
        capsule.addView(titleView)

        val artistView = TextView(ctx).apply {
            setTextColor(inkMuted); textSize = 12f
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        capsule.addView(artistView)

        val wave = IslandWave(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(30),
            ).apply { topMargin = dp(6) }
            onSeek = { f -> send(PlaybackService.ACTION_SEEK, (f * durationMs).toLong()) }
        }
        capsule.addView(wave)

        val lyricView = TextView(ctx).apply {
            setTextColor(ink); textSize = 11f
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
            setPadding(0, dp(3), 0, 0)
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
        // Six controls: shuffle, repeat, previous, play, next, repeat-one. The two left-hand
        // glyphs used to be repeats, which is why shuffle looked missing — it was never there.
        val shuffle = actionButton("\u21C4", "Acak") { send(PlaybackService.ACTION_SHUFFLE) }
        val repeatAll = actionButton("\u21BA", "Ulangi semua") { send(PlaybackService.ACTION_REPEAT_ALL) }
        val prev = actionButton("\u25C0\u25C0", "Sebelumnya") { send(PlaybackService.ACTION_PREV) }
        val play = actionButton("\u2759\u2759", "Putar") { send(PlaybackService.ACTION_TOGGLE) }
        val next = actionButton("\u25B6\u25B6", "Berikutnya") { send(PlaybackService.ACTION_NEXT) }
        val repeatOne = actionButton("\u21BB", "Ulangi satu") { send(PlaybackService.ACTION_REPEAT_ONE) }
        listOf(shuffle, repeatAll, prev, play, next, repeatOne).forEach { row.addView(it) }
        shuffleView = shuffle
        capsule.addView(row)

        title = titleView; time = elapsed; lyric = lyricView; bars = null
        artistViewRef = artistView; totalView = total
        disc = null
        waveView = wave
        repeatAllView = repeatAll
        repeatOneView = repeatOne
        playView = play
    }

    /** One transport button; the icon is a glyph, so no drawable resources are needed. */
    private fun actionButton(glyph: String, label: String, onClick: () -> Unit): TextView =
        TextView(ctx).apply {
            text = glyph
            contentDescription = label
            setTextColor(IslandContrast.textColor(IslandContrast.cardColor(accentOf())))
            textSize = 19f
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
            setOnClickListener { onClick() }
        }

    private fun outputLabel(): String {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        val type = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
            .firstOrNull { it.isSink && it.type != android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?.type
        return when (type) {
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
            android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headphone"
            android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> "Headset USB"
            else -> "Speaker ponsel"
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

    /** Vinyl: grooves, label, and a progress ring on the rim so the island needs no bar. */
    private class DiscView(ctx: Context) : View(ctx) {
        var progress = 0f
        var spinning = false
        var recordAngle = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            val r = rect.apply { set(0f, 0f, width.toFloat(), height.toFloat()) }
            val c = width / 2f
            val radius = c - stroke()
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(28, 28, 32)
            canvas.drawCircle(c, c, radius, paint)
            paint.color = Color.rgb(16, 16, 19)
            canvas.drawCircle(c, c, radius * 0.68f, paint)
            paint.color = Color.rgb(70, 120, 220)
            canvas.drawCircle(c, c, radius * 0.30f, paint)
            paint.color = Color.BLACK
            canvas.drawCircle(c, c, radius * 0.08f, paint)
            // Center label follows the record: a music-note glyph, not a generic blue dot.
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = radius * 0.48f
            canvas.save()
            canvas.rotate(recordAngle, c, c)
            canvas.drawText("♫", c, c + paint.textSize * 0.34f, paint)
            canvas.restore()

            // Track ring, then the played arc.
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = stroke()
            paint.strokeCap = Paint.Cap.ROUND
            paint.color = Color.argb(60, 255, 255, 255)
            val inset = RectF(r)
            inset.inset(stroke() / 2, stroke() / 2)
            canvas.drawArc(inset, -90f, 360f, false, paint)
            if (progress > 0f) {
                paint.color = Color.WHITE
                canvas.drawArc(inset, -90f, 360f * progress, false, paint)
            }
        }

        private fun stroke() = resources.displayMetrics.density * 2.2f
    }

    /**
     * One progress line: a hairline track, the played part drawn as a thick soft wave, and a round
     * knob at the seam. Matches the reference, which is a wavy bar rather than separate bars.
     */
    private class IslandWave(ctx: Context) : View(ctx) {
        var progress = 0f
        var phase = 0f
        var active = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            style = Paint.Style.STROKE
        }
        private val path = Path()
        var tint = Color.rgb(245, 190, 205)
        /** Fired with a fraction of the track while the user drags, and again on release. */
        var onSeek: ((Float) -> Unit)? = null

        override fun onDraw(canvas: Canvas) {
            val mid = height / 2f
            val seam = (width * progress).coerceIn(0f, width.toFloat())

            paint.strokeWidth = dp(1.2f)
            paint.color = Color.argb(70, 255, 255, 255)
            canvas.drawLine(seam, mid, width.toFloat(), mid, paint)

            if (seam > 1f) {
                path.reset()
                // A travelling sine gives the soft hand-drawn wobble without any audio data.
                val step = dp(3f).coerceAtLeast(2f)
                var x = 0f
                path.moveTo(0f, mid)
                while (x <= seam) {
                    val y = mid + sin(x * 0.09f + phase * 2.4f) * dp(if (active) 3.2f else 2.2f)
                    path.lineTo(x, y)
                    x += step
                }
                paint.strokeWidth = dp(3.4f)
                paint.color = tint
                canvas.drawPath(path, paint)
            }

            val r = dp(4.5f)
            paint.style = Paint.Style.FILL
            paint.color = tint
            canvas.drawCircle(seam.coerceIn(r, width - r), mid, r, paint)
            paint.style = Paint.Style.STROKE
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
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

    /** Four bars, a deterministic function of position. Not an FFT, same as the in-app meter. */
    private class BarsView(ctx: Context) : View(ctx) {
        var active = false
        var phase = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }

        override fun onDraw(canvas: Canvas) {
            val n = 4
            val gap = width * 0.14f
            val bw = (width - gap * (n - 1)) / n
            for (i in 0 until n) {
                val h = if (active) {
                    (0.25f + 0.75f * ((sin(phase * 3.1f + i * 1.7f) + 1f) / 2f)) * height
                } else {
                    height * 0.22f
                }
                val left = i * (bw + gap)
                val top = height - h
                canvas.drawRoundRect(left, top, left + bw, height.toFloat(), bw / 2, bw / 2, paint)
            }
        }
    }
}
