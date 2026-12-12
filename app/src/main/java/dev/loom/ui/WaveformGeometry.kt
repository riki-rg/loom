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
        if (n == 0 || !width.isFinite() || width <= 0f || !mid.isFinite()) return emptyList()
        val safeMaxHalf = maxHalf.takeIf { it.isFinite() }?.coerceAtLeast(MIN_HALF) ?: MIN_HALF
        val safeSeam = seamFraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        val slot = width / n
        val seam = width * safeSeam
        return List(n) { i ->
            val centre = i * slot + slot / 2f
            val half = if (centre <= seam) {
                (safeMaxHalf * peaks[i].takeIf { it.isFinite() }?.coerceIn(0f, 1f).orZero()).coerceAtLeast(MIN_HALF)
            } else {
                FLAT_HALF
            }
            Span(mid - half, mid + half)
        }
    }

    private fun Float?.orZero(): Float = this ?: 0f

    /** Handle centre, kept far enough inside the track that the circle is never clipped. */
    fun handleX(fraction: Float, width: Float, radius: Float): Float {
        if (!width.isFinite() || width <= 0f || !radius.isFinite()) return 0f
        val safeRadius = radius.coerceIn(0f, width / 2f)
        val safeFraction = fraction.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        return (width * safeFraction).coerceIn(safeRadius, width - safeRadius)
    }
}
