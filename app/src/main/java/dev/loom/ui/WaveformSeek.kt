package dev.loom.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The seek control from the reference player: a symmetric bar waveform, played portion filled in
 * the artwork's own accent, the rest a thin translucent line, with a round handle on the seam.
 *
 * Bars are mirrored around the centre line and rounded, which is what makes the shape read as
 * audio rather than as a progress bar.
 *
 * [peaks] are 0..1. While the real decode has not landed the caller passes a flat array, so the
 * control is usable immediately and fills in when the shape arrives.
 */
@Composable
fun WaveformSeek(
    progress: Float,
    peaks: FloatArray?,
    accent: Color,
    modifier: Modifier = Modifier,
    height: Dp = 56.dp,
    onSeek: (Float) -> Unit,
) {
    // While a finger is down the handle must sit under it, not jump to the player's position.
    var dragging by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableFloatStateOf(0f) }
    val shown = if (isDragging > 0.5f) dragging else progress.coerceIn(0f, 1f)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(Unit) {
                detectTapGestures { o -> onSeek((o.x / size.width).coerceIn(0f, 1f)) }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        dragging = (o.x / size.width).coerceIn(0f, 1f)
                        isDragging = 1f
                    },
                    onDragEnd = { onSeek(dragging); isDragging = 0f },
                    onDragCancel = { isDragging = 0f },
                ) { change, _ ->
                    dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                }
            },
    ) {
        val n = peaks?.size?.takeIf { it > 0 } ?: 0
        if (n == 0) return@Canvas
        val mid = size.height / 2f
        val slot = size.width / n
        // 62% of the slot: any wider and the bars merge into a solid block at small sizes.
        val barW = (slot * 0.62f).coerceAtLeast(1.4f)
        val maxHalf = mid - 2f
        val spans = WaveformGeometry.bars(
            peaks = peaks!!,
            seamFraction = shown,
            width = size.width,
            mid = mid,
            maxHalf = maxHalf,
        )
        val seam = size.width * shown

        spans.forEachIndexed { i, span ->
            val left = i * slot + (slot - barW) / 2f
            val centre = left + barW / 2f
            val played = centre <= seam
            drawRoundRect(
                color = if (played) accent else Color.White.copy(alpha = 0.22f),
                topLeft = Offset(left, span.top),
                size = Size(barW, span.bottom - span.top),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f),
            )
        }

        // Handle: sits on the seam, slightly taller than the tallest bar so it stays grabbable.
        val r = (size.height * 0.16f).coerceAtLeast(5f)
        val hx = WaveformGeometry.handleX(shown, size.width, r)
        drawCircle(color = accent, radius = r, center = Offset(hx, mid))
        drawCircle(color = Color.Black.copy(alpha = 0.18f), radius = r * 0.34f, center = Offset(hx, mid))
    }
}
