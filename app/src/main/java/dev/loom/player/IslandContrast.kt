package dev.loom.player

import android.graphics.Color
import dev.loom.ui.IslandSpec

/**
 * The island is a black pill, so the ink is fixed — but a poster can be any colour and the
 * waveform borrows it. A deep purple cover gave a wave that vanished into the card, so the accent
 * is lifted until it reads on black.
 */
internal object IslandContrast {

    /** WCAG AA for normal text. Below this, the pair is not usable. */
    private const val MIN_RATIO = 4.5

    /** White on black clears AA by a wide margin; the check is kept so the constant is real. */
    fun textColor(card: Int = IslandSpec.CARD): Int =
        if (ratio(Color.WHITE, card) >= MIN_RATIO) Color.WHITE else Color.rgb(16, 16, 18)

    /** A dimmed variant that still clears the floor, for the secondary lines. */
    fun mutedColor(card: Int = IslandSpec.CARD): Int {
        val base = textColor(card)
        val dim = if (base == Color.WHITE) Color.rgb(178, 178, 184) else Color.rgb(70, 70, 76)
        return if (ratio(dim, card) >= MIN_RATIO) dim else base
    }

    /**
     * Lifts an artwork accent until it reads on black. The hue is kept; only the brightness and a
     * floor on saturation change, so a muddy or near-black cover still yields a visible wave.
     */
    fun onBlack(accent: Int): Int {
        if (accent == 0) return IslandSpec.ACCENT_FALLBACK
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        hsv[1] = hsv[1].coerceIn(0.35f, 0.9f)
        hsv[2] = hsv[2].coerceAtLeast(0.75f)
        val lifted = Color.HSVToColor(hsv)
        return if (ratio(lifted, IslandSpec.CARD) >= MIN_RATIO) lifted else IslandSpec.ACCENT_FALLBACK
    }

    /** WCAG 2.1 contrast ratio between two opaque colours. */
    fun ratio(fg: Int, bg: Int): Float {
        val a = luminance(fg)
        val b = luminance(bg)
        val hi = maxOf(a, b)
        val lo = minOf(a, b)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun luminance(c: Int): Float {
        fun channel(v: Int): Float {
            val s = v / 255f
            return if (s <= 0.03928f) s / 12.92f else Math.pow(((s + 0.055) / 1.055).toDouble(), 2.4).toFloat()
        }
        return 0.2126f * channel(Color.red(c)) + 0.7152f * channel(Color.green(c)) + 0.0722f * channel(Color.blue(c))
    }
}
