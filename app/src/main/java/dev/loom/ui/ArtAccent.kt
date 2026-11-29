package dev.loom.ui

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * The accent the waveform uses: the most vivid colour in the artwork, which is why a pink poster
 * gives a pink line. Falls back to the theme accent when the cover cannot be read.
 *
 * Deliberately not `androidx.palette`: this is one pass over a downscaled bitmap, and a new
 * dependency for it would buy nothing.
 */
object ArtAccent {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** Cached per artwork URL so scrolling the queue does not re-decode covers. */
    fun of(key: String, bitmap: Bitmap?): Int? {
        if (bitmap == null) return null
        cache[key]?.let { return it }
        val out = runCatching { pick(bitmap) }.getOrNull() ?: return null
        cache[key] = out
        return out
    }

    /**
     * Scores every colour by saturation x lightness, so a muddy grey never wins over a small but
     * vivid patch. Brightness is clamped into a readable band: an almost-black or almost-white
     * winner would be invisible on the waveform.
     */
    internal fun pick(bitmap: Bitmap): Int? {
        // 24x24 is enough to find a dominant hue and cheap enough to do while drawing.
        val small = Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        val hsv = FloatArray(3)
        var best = -1f
        var bestColor = 0
        for (y in 0 until small.height) {
            for (x in 0 until small.width) {
                val c = small.getPixel(x, y)
                if (Color.alpha(c) < 200) continue
                Color.colorToHSV(c, hsv)
                // Skip near-white and near-black: they carry no hue to borrow.
                if (hsv[2] < 0.12f || hsv[2] > 0.96f || hsv[1] < 0.15f) continue
                val score = hsv[1] * (1f - kotlin.math.abs(hsv[2] - 0.6f))
                if (score > best) {
                    best = score
                    bestColor = c
                }
            }
        }
        if (bestColor == 0) return null
        Color.colorToHSV(bestColor, hsv)
        // Keep the hue, lift it into a band that reads on a dark sheet.
        hsv[1] = hsv[1].coerceIn(0.35f, 0.85f)
        hsv[2] = hsv[2].coerceIn(0.55f, 0.92f)
        return Color.HSVToColor(hsv)
    }

    fun compose(color: Int): ComposeColor = ComposeColor(color)
}
