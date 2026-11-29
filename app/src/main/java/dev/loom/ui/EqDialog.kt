package dev.loom.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.loom.player.Eq

/**
 * Floating equalizer: five faders plus templates. Its own window rather than a page, because a
 * user tuning the EQ wants the player still visible behind it.
 *
 * `shortcut:` faders drive the platform `Equalizer` on the live audio session only; there is no
 * per-app DSP chain, so effects stop when playback stops.
 */
@Composable
fun EqDialog(
    gains: List<Int>,
    preset: String,
    onGains: (List<Int>) -> Unit,
    onPreset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        EqDialogBody(gains, preset, onGains, onPreset, onDismiss)
    }
}

/** The dialog's content, split out so a screenshot test can render it inside an activity. */
@Composable
internal fun EqDialogBody(
    gains: List<Int>,
    preset: String,
    onGains: (List<Int>) -> Unit,
    onPreset: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // Local copy while dragging: the platform call is cheap but a state write per pixel is not.
    var draft by remember(gains) { mutableStateOf(gains) }
    Column(
            Modifier
                .padding(horizontal = 18.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 18.dp, vertical = 18.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Equalizer", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        if (preset == "Custom") "Custom curve" else "$preset template",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { draft = Eq.presets.getValue("Flat").toList(); onGains(draft) }) {
                    Text("Reset")
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().height(180.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                Eq.bands.forEachIndexed { i, band ->
                    Fader(
                        label = band.label,
                        hz = band.hz,
                        gain = draft.getOrElse(i) { 0 },
                        onChange = { db ->
                            draft = draft.toMutableList().also { it[i] = db }
                            onGains(draft)
                        },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("Templates", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            // Two per row: seven templates stay readable instead of shrinking to fit one line.
            Eq.names.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { name ->
                        Button(
                            onClick = { onPreset(name); draft = Eq.presets.getValue(name).toList() },
                            modifier = Modifier.weight(1f).padding(vertical = 3.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                name,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (name == preset) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(12.dp))
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Done") }
    }
}

/** One vertical fader: track, centre line, and a knob draggable by tap or drag. */
@Composable
private fun Fader(label: String, hz: Int, gain: Int, onChange: (Int) -> Unit) {
    var trackH by remember { mutableStateOf(0f) }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(56.dp)) {
        Text(
            if (gain > 0) "+$gain" else "$gain",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .width(44.dp)
                .height(118.dp)
                .onSizeChanged { trackH = it.height.toFloat() }
                .pointerInput(trackH) {
                    detectTapGestures { o -> if (trackH > 0f) onChange(Eq.gainAt(o.y, trackH)) }
                }
                .pointerInput(trackH) {
                    detectDragGestures { change, _ ->
                        change.consume()
                        if (trackH > 0f) onChange(Eq.gainAt(change.position.y, trackH))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            // Track
            Box(
                Modifier.width(5.dp).height(118.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
            )
            // Centre (0 dB) tick
            Box(
                Modifier.width(20.dp).height(1.dp)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.30f)),
            )
            // Filled part from centre to the knob, so the direction is readable at a glance.
            val f = ((10 - gain) / 20f).coerceIn(0f, 1f)
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .width(5.dp)
                    .height((118.dp * f).coerceAtLeast(1.dp))
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
            )
            // Knob
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = (118.dp * f - 9.dp).coerceAtLeast(0.dp))
                    .size(18.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1)
        Text(
            if (hz >= 1000) "${hz / 1000}k" else "$hz",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        )
    }
}
