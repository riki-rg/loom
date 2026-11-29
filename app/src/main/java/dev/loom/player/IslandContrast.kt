package dev.loom.player

import android.graphics.Color

/**
 * Picks the text colour that stays readable on a tinted card.
 *
 * A poster can be any colour, and a dark tint of a bright yellow cover leaves white text at
 * roughly 2:1 — below the 4.5:1 floor. So the tint is chosen to keep white readable, and only
 * when the poster is too bright for that does the text flip to near-black.
 */
internal object IslandContrast {

    /** WCAG AA for normal text. Below this, the pair is not usable. */
    private const val MIN_RATIO = 4.5

    /** How much of the poster colour survives into the card. Dark by default, so white reads. */
    private const val TINT = 0.22f

    /** The card colour: a dark tint of the cover, so it belongs to the poster being played. */
    fun cardColor(accent: Int): Int {
        if (accent == 0) return Color.argb(242, 0, 0, 0)
        val r = (Color.red(accent) * TINT).toInt()
        val g = (Color.green(accent) * TINT).toInt()
        val b = (Color.blue(accent) * TINT).toInt()
        // If the tinted card is still too bright for white text, darken it until white fits.
        var out = Color.rgb(r, g, b)
        var factor = TINT
        while (ratio(Color.WHITE, out) < MIN_RATIO && factor > 0.02f) {
            factor -= 0.02f
            out = Color.rgb(
                (Color.red(accent) * factor).toInt(),
                (Color.green(accent) * factor).toInt(),
                (Color.blue(accent) * factor).toInt(),
            )
        }
        return out
    }

    /** White on a dark card, near-black on a light one. Whichever the card actually allows. */
    fun textColor(card: Int): Int =
        if (ratio(Color.WHITE, card) >= MIN_RATIO) Color.WHITE else Color.rgb(16, 16, 18)

    /** A dimmed variant that still clears the floor, for the secondary lines. */
    fun mutedColor(card: Int): Int {
        val base = textColor(card)
        val dim = if (base == Color.WHITE) Color.argb(255, 210, 210, 214) else Color.argb(255, 70, 70, 76)
        return if (ratio(dim, card) >= MIN_RATIO) dim else base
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
