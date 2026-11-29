package dev.loom.player

import android.media.audiofx.Equalizer
import kotlin.math.ln

/**
 * Five faders mapped onto whatever bands the device reports. `android.media.audiofx.Equalizer`
 * is part of the platform, so no dependency is added; gains are dB, converted to millibels.
 *
 * A phone speaker distorts fast, so ±10dB is the useful range and every preset stays inside it.
 */
object Eq {
    /** Faders, lowest first. `hz` is the centre each fader targets on the device curve. */
    data class Band(val label: String, val hz: Int)

    val bands = listOf(
        Band("Low cut", 60),
        Band("Low", 230),
        Band("Mid", 910),
        Band("High mid", 3600),
        Band("High", 14000),
    )

    val presets: Map<String, IntArray> = mapOf(
        "Flat" to intArrayOf(0, 0, 0, 0, 0),
        "Bass" to intArrayOf(4, 6, 2, -1, -2),
        "Vocal" to intArrayOf(-6, -2, 4, 6, 2),
        "Treble" to intArrayOf(-4, -2, 0, 4, 7),
        "Loud" to intArrayOf(5, 4, 1, 3, 5),
        "Acoustic" to intArrayOf(-2, 1, 3, 4, 2),
        "Electronic" to intArrayOf(6, 4, -1, 2, 5),
    )

    val names: List<String> get() = presets.keys.toList()

    private var eq: Equalizer? = null
    private var session = 0

    /** Gains in dB, one per [bands] entry. Survives rebinding to a new audio session. */
    @Volatile
    var gains: IntArray = presets.getValue("Flat").copyOf()
        private set

    /** Rebind to a new audio session id; ExoPlayer hands out a fresh one per player instance. */
    fun bind(sessionId: Int) {
        if (sessionId == session && eq != null) return
        release()
        session = sessionId
        eq = runCatching { Equalizer(0, sessionId) }.getOrNull()?.also {
            it.enabled = true
            applyToDevice()
        }
    }

    fun setGains(values: IntArray) {
        val next = IntArray(bands.size) { i -> (values.getOrElse(i) { 0 }).coerceIn(-10, 10) }
        gains = next
        applyToDevice()
    }

    fun applyPreset(name: String) = setGains(presets[name] ?: presets.getValue("Flat"))

    /** Preset whose curve equals the current gains, else "Custom". */
    fun presetOf(values: IntArray = gains): String =
        presets.entries.firstOrNull { (_, g) -> g.contentEquals(values) }?.key ?: "Custom"

    /** Fader position -> dB. `y` is px from the top of a `height`-tall track, centre = 0dB. */
    fun gainAt(y: Float, height: Float): Int {
        if (height <= 0f) return 0
        val f = (y / height).coerceIn(0f, 1f)
        return Math.round(10f - f * 20f).coerceIn(-10, 10)
    }

    /**
     * Device band centres are log-spaced, so interpolate the fader curve in log-Hz space: a
     * three-band device gets a sensible curve instead of the first three faders.
     */
    private fun applyToDevice() {
        val e = eq ?: return
        val count = runCatching { e.numberOfBands.toInt() }.getOrDefault(0)
        if (count <= 0) return
        val range = runCatching { e.bandLevelRange }.getOrNull() ?: shortArrayOf(-1500, 1500)
        val faderLog = bands.map { ln(it.hz.toFloat()) }
        val g = gains
        runCatching {
            for (b in 0 until count) {
                val hz = runCatching { e.getCenterFreq(b.toShort()) / 1000f }.getOrDefault(1000f)
                    .coerceAtLeast(20f)
                val x = ln(hz)
                val db = when {
                    x <= faderLog.first() -> g.first().toFloat()
                    x >= faderLog.last() -> g.last().toFloat()
                    else -> {
                        val i = faderLog.indexOfLast { it <= x }
                        val span = faderLog[i + 1] - faderLog[i]
                        val t = if (span <= 0f) 0f else (x - faderLog[i]) / span
                        g[i] + (g[i + 1] - g[i]) * t
                    }
                }
                // Clamp by hand: coerceIn over a ShortArray element does not resolve cleanly here.
                val level = (db * 100).toInt()
                val lo = range[0].toInt()
                val hi = range[1].toInt()
                val clamped = if (level < lo) lo else if (level > hi) hi else level
                e.setBandLevel(b.toShort(), clamped.toShort())
            }
        }
    }

    /** Bands this device exposes; 0 when no audio session is bound yet. */
    fun deviceBands(): Int = runCatching { eq?.numberOfBands?.toInt() ?: 0 }.getOrDefault(0)

    fun release() {
        runCatching { eq?.release() }
        eq = null
    }
}
