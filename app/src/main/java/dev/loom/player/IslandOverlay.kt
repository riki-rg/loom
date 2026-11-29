package dev.loom.player

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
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
) {

    private val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = ctx.resources.displayMetrics.density
    private fun dp(v: Int) = (v * density).toInt()

    internal var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var disc: DiscView? = null
    private var title: TextView? = null
    private var time: TextView? = null
    private var lyric: TextView? = null
    private var bitrate: TextView? = null
    private var bars: BarsView? = null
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
        // Rebuilding an attached window would stack a second one on top and leak the first.
        if (root == null) build()
        push()
        val h = Handler(Looper.getMainLooper())
        h.removeCallbacks(tick)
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
        root.alpha = 0.82f
        morph?.cancel()
        Handler(Looper.getMainLooper()).removeCallbacks(tick)
        Handler(Looper.getMainLooper()).postDelayed(tick, 250)
        val startW = lp.width
        val startH = lp.height
        val endW = dp(minOf(IslandSpec.EXPANDED_WIDTH_DP, IslandSpec.maxWidthDp(ctx.resources.configuration.screenWidthDp)))
        val endH = dp(IslandSpec.EXPANDED_HEIGHT_DP)
        morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 280
            interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                lp.width = (startW + (endW - startW) * f).toInt()
                lp.height = (startH + (endH - startH) * f).toInt()
                root.background = capsuleBackground(26f - 4f * f)
                root.alpha = 0.82f + 0.18f * f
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
        root.removeAllViews()
        buildContent(root, false)
        root.alpha = 1f
        morph?.cancel()
        Handler(Looper.getMainLooper()).removeCallbacks(tick)
        if (playing) Handler(Looper.getMainLooper()).postDelayed(tick, 250)
        val startW = lp.width
        val startH = lp.height
        val endW = dp(minOf(IslandSpec.COMPACT_WIDTH_DP, IslandSpec.maxWidthDp(ctx.resources.configuration.screenWidthDp)))
        val endH = dp(IslandSpec.COMPACT_HEIGHT_DP)
        morph = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 300
            interpolator = DecelerateInterpolator()
            addUpdateListener { a ->
                val f = a.animatedValue as Float
                lp.width = (startW + (endW - startW) * f).toInt()
                lp.height = (startH + (endH - startH) * f).toInt()
                root.background = capsuleBackground(22f + 4f * f)
                root.alpha = 1f - 0.18f * f
                runCatching { wm.updateViewLayout(root, lp) }
            }
            start()
        }
        push()
    }

    private fun capsuleBackground(radiusDp: Float) = GradientDrawable().apply {
        cornerRadius = dp(radiusDp.toInt()).toFloat()
        setColor(Color.argb(242, 0, 0, 0))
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
        // A capsule hidden while expanded would come back unclickable: the click handler would
        // see expanded == true and only refresh the timer, while collapse() has no root to act on.
        expanded = false
    }

    private fun push() {
        val t = track ?: return
        title?.text = t.title
        time?.text = "${IslandSpec.clock(positionMs)} · ${IslandSpec.clock(durationMs)}"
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
            // Camera-aligned: anchor at the physical top, not below the status bar.
            y = dp(IslandSpec.TOP_DP)
        }
        runCatching { wm.addView(capsule, lp) }.onFailure { root = null; return }
        params = lp
    }

    private fun buildContent(capsule: LinearLayout, large: Boolean) {
        capsule.orientation = LinearLayout.HORIZONTAL
        capsule.gravity = Gravity.CENTER_VERTICAL
        capsule.setPadding(dp(if (large) 10 else 6), dp(if (large) 6 else 0), dp(if (large) 10 else 6), dp(if (large) 6 else 0))
        val discView = DiscView(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(dp(if (large) 34 else 24), dp(if (large) 34 else 24))
        }
        capsule.addView(discView)
        capsule.addView(spacer(dp(if (large) 6 else 4)))

        val text = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val titleView = TextView(ctx).apply {
            setTextColor(Color.WHITE); textSize = if (large) 13f else 12f
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        }
        val timeView = TextView(ctx).apply {
            setTextColor(Color.argb(170, 255, 255, 255)); textSize = 10f; maxLines = 1
        }
        val lyricView = TextView(ctx).apply {
            setTextColor(Color.WHITE); textSize = 12f; maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            visibility = if (large) View.VISIBLE else View.GONE
        }
        text.addView(titleView)
        if (large) {
            timeView.textSize = 9f
            text.addView(timeView)
            text.addView(lyricView)
        } else {
            val compactMeta = TextView(ctx).apply {
                this.text = bitrateText
                setTextColor(Color.argb(180, 255, 255, 255)); textSize = 9f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            text.addView(compactMeta)
            bitrate = compactMeta
        }
        capsule.addView(text)
        if (large) {
            val barsView = BarsView(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(22), dp(13)) }
            capsule.addView(spacer(dp(6))); capsule.addView(barsView)
            bars = barsView
        } else {
            bars = null
        }
        disc = discView; title = titleView; time = timeView; lyric = lyricView
        if (large) bitrate = null
        push()
    }

    private fun spacer(w: Int) = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(w, 1)
    }

    private fun send(action: String) {
        // A broadcast, not startService: the app is in the background while the island is up, and
        // startForegroundService would demand a startForeground() within 5s or crash.
        ctx.sendBroadcast(
            android.content.Intent(action).setPackage(ctx.packageName)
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
