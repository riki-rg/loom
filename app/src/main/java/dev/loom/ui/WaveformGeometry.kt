package dev.loom.ui

/**
 * Geometry of the waveform, pulled out of the drawing code so it can be checked without a canvas.
 * Every bar is mirrored around one centre line; that symmetry is the whole point of the shape.
 */
object WaveformGeometry {
    /** Height of a bar that has not been played yet: a hairline on the centre, still visible. */
    const val FLAT_HALF = 1.1f

    /** Smallest played bar, so a quiet passage never disappears entirely. */
    private const val MIN_HALF = 1.6f

    data class Span(val top: Float, val bottom: Float)

    /**
     * One span per peak. [seamFraction] is the played share of the width; bars whose centre is
     * past the seam draw flat.
     */
    fun bars(
        peaks: FloatArray,
        seamFraction: Float,
        width: Float,
        mid: Float,
        maxHalf: Float,
    ): List<Span> {
        val n = peaks.size
        if (n == 0) return emptyList()
        val slot = width / n
        val seam = width * seamFraction.coerceIn(0f, 1f)
        return List(n) { i ->
            val centre = i * slot + slot / 2f
            val half = if (centre <= seam) {
                (maxHalf * peaks[i]).coerceAtLeast(MIN_HALF)
            } else {
                FLAT_HALF
            }
            Span(mid - half, mid + half)
        }
    }

    /** Handle centre, kept far enough inside the track that the circle is never clipped. */
    fun handleX(fraction: Float, width: Float, radius: Float): Float =
        (width * fraction.coerceIn(0f, 1f)).coerceIn(radius, width - radius)
}
