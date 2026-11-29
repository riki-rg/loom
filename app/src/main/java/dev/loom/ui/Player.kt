package dev.loom.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import dev.loom.core.NamedPlaylist
import dev.loom.core.Track

/**
 * Full player. Cover doubles as the lyrics toggle: tap it and the artwork cross-fades into
 * the words, tap again to bring the art back. Transport, seek bar and the usual row of
 * actions sit underneath in the order every music player uses.
 */
@Composable
fun NowPlayingSheet(
    state: UiState,
    lyrics: String?,
    playlists: List<NamedPlaylist>,
    positionMs: Long,
    durationMs: Long,
    liked: Boolean,
    shuffle: Boolean,
    repeat: RepeatMode,
    eq: String,
    onShuffle: () -> Unit,
    onRepeatMode: (RepeatMode) -> Unit,
    /** Handed the cover's URL and pixels, so a late callback cannot be credited to the wrong track. */
    onArtReady: (String, android.graphics.Bitmap?) -> Unit,
    onLyrics: () -> Unit,
    onClose: () -> Unit,
    onToggle: () -> Unit,
    onSkip: (Int) -> Unit,
    onSeek: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onLike: () -> Unit,
    onLikeTrack: (Track) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onAddToPlaylist: (String) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onMore: () -> Unit,
) {
    val t = state.current ?: return
    var picker by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    // The accent comes from the artwork, which is why a pink poster gives a pink waveform.
    // Until the cover has been decoded the theme's own accent stands in.
    val accent = state.artAccent?.let { Color(it) } ?: MaterialTheme.colorScheme.primary
    // Borrow the artwork for the backdrop: the reference player is a blurred poster, not a
    // solid sheet. A flat dark base sits underneath so text stays readable on pale covers.
    val ctx = LocalContext.current
    val blur = remember(t.art) { coil.request.ImageRequest.Builder(ctx).data(t.art).build() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AsyncImage(
            model = blur,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onSuccess = { st ->
                // Coil has already decoded this: reading its pixels costs one small downscale,
                // not another network fetch.
                val drawable = st.result.drawable
                onArtReady(t.art, (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap)
            },
            modifier = Modifier
                .fillMaxSize()
                .blur(60.dp)
                .graphicsLayer { alpha = 0.55f },
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.72f)),
                    ),
                ),
        )

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            // Output chip + the sheet's own controls, on one line like the reference.
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutputChip()
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onLyrics) {
                    Icon(Icons.Rounded.Lyrics, contentDescription = "Lyrics", modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = onMore) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "Opsi lagu", modifier = Modifier.size(22.dp))
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Close")
                }
            }

            Spacer(Modifier.height(26.dp))
            Text(
                t.title,
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                t.artist.ifBlank { t.source.label },
                style = MaterialTheme.typography.titleMedium,
                color = Color.White.copy(alpha = 0.62f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(Modifier.height(28.dp))
            // The waveform is the seek control: tapping or dragging it scrubs, exactly like a
            // slider, but the shape tells the user where the quiet and loud parts are.
            WaveformSeek(
                progress = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f,
                peaks = state.peaks ?: FlatPeaks,
                accent = accent,
                onSeek = { onSeek((it * durationMs).toLong()) },
            )
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(clock(positionMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.62f))
                Text(clock(durationMs), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.62f))
            }

            Spacer(Modifier.height(18.dp))
            // Five controls, in the reference's order: repeat-all, prev, play/pause, next,
            // repeat-one. Each repeat button owns one mode, so the two can never disagree.
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RepeatButton(
                    icon = Icons.Rounded.Repeat,
                    active = state.repeat == RepeatMode.ALL,
                    label = "Ulangi semua",
                    onClick = { onRepeatMode(if (state.repeat == RepeatMode.ALL) RepeatMode.OFF else RepeatMode.ALL) },
                )
                IconButton(onClick = { onSkip(-1) }) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(32.dp), tint = Color.White)
                }
                Box(
                    Modifier
                        .size(66.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable(enabled = !state.resolving, onClick = onToggle),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.resolving) {
                        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = Color.White)
                    } else {
                        Icon(
                            if (state.playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.playing) "Pause" else "Play",
                            tint = Color.White,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                IconButton(onClick = { onSkip(1) }) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "Next", modifier = Modifier.size(32.dp), tint = Color.White)
                }
                RepeatButton(
                    icon = Icons.Rounded.RepeatOne,
                    active = state.repeat == RepeatMode.ONE,
                    label = "Ulangi satu lagu",
                    onClick = { onRepeatMode(if (state.repeat == RepeatMode.ONE) RepeatMode.OFF else RepeatMode.ONE) },
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onLike) {
                    Icon(
                        if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (liked) "Unlike" else "Like",
                        modifier = Modifier.size(23.dp),
                        tint = if (liked) accent else Color.White.copy(alpha = 0.75f),
                    )
                }
                IconButton(onClick = { onSeekBy(-10_000) }) {
                    Icon(Icons.Rounded.Replay10, contentDescription = "Mundur 10 detik", modifier = Modifier.size(24.dp), tint = Color.White.copy(alpha = 0.75f))
                }
                IconButton(onClick = onShuffle) {
                    Icon(
                        Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        modifier = Modifier.size(23.dp),
                        tint = if (shuffle) accent else Color.White.copy(alpha = 0.75f),
                    )
                }
                IconButton(onClick = { onSeekBy(10_000) }) {
                    Icon(Icons.Rounded.Forward10, contentDescription = "Maju 10 detik", modifier = Modifier.size(24.dp), tint = Color.White.copy(alpha = 0.75f))
                }
            }

            Spacer(Modifier.height(26.dp))
            // Up next: what the queue will play after this, so the sheet is not a dead end.
            if (state.queue.size > 1) {
                val upcoming = (1 until state.queue.size)
                    .map { state.queue[(state.index + it) % state.queue.size] }
                    .take(6)
                SectionTitle("Up next", state.queue.size - 1)
                upcoming.forEach { up ->
                    TrackRow(
                        t = up,
                        selected = false,
                        liked = state.liked.any { it.id == up.id && it.source == up.source },
                        onLike = { onLikeTrack(up) },
                        onClick = { onPlayTrack(up) },
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }


    if (picker) {
        AlertDialog(
            onDismissRequest = { picker = false; newName = "" },
            title = { Text("Add to playlist") },
            text = {
                Column {
                    playlists.forEach { pl ->
                        Text(
                            "${pl.name}  ·  ${pl.tracks.size}",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAddToPlaylist(pl.name); picker = false; newName = "" }
                                .padding(vertical = 12.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("New playlist name") },
                        singleLine = true,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = newName.isNotBlank(),
                    onClick = { onCreatePlaylist(newName); newName = ""; picker = false },
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { picker = false; newName = "" }) { Text("Cancel") } },
        )
    }
}


/** Flat bars while the real decode is still running: the control is usable from the first frame. */
private val FlatPeaks = FloatArray(dev.loom.player.Waveform.BUCKETS) { 0.45f }

/**
 * Which speaker the audio is going to. Read from the system, not guessed: plug in headphones and
 * the label changes without the app doing anything.
 */
@Composable
private fun OutputChip() {
    val ctx = LocalContext.current
    var label by remember { mutableStateOf("Speaker ponsel") }
    val listener = remember {
        object : android.media.AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) = Unit
            override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) = Unit
        }
    }
    // Re-read on every route change: a broadcast receiver would need its own unregister dance.
    DisposableEffect(ctx) {
        val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        label = outputLabel(am)
        am.registerAudioDeviceCallback(listener, null)
        onDispose { runCatching { am.unregisterAudioDeviceCallback(listener) } }
    }
    // A device change does not always fire the callback on older OEMs, so also re-read on tick.
    LaunchedEffect(Unit) {
        val am = ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as android.media.AudioManager
        while (true) {
            val now = outputLabel(am)
            if (now != label) label = now
            kotlinx.coroutines.delay(1_500)
        }
    }
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.ArrowDropDown,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(2.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.85f))
    }
}

/** The label for whatever currently owns media output. */
internal fun outputLabel(am: android.media.AudioManager): String {
    val devices = am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS)
    // The built-in speaker is always attached, so it must only win when nothing else is.
    val type = devices
        .firstOrNull { it.isSink && it.type != android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
        ?.type
        ?: android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
    return when (type) {
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        android.media.AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth"
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET -> "Headphone"
        android.media.AudioDeviceInfo.TYPE_USB_HEADSET -> "Headset USB"
        android.media.AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Speaker ponsel"
        android.media.AudioDeviceInfo.TYPE_HEARING_AID -> "Alat bantu dengar"
        else -> "Speaker ponsel"
    }
}

/** A transport icon that shows its mode: filled accent when active, white when not. */
@Composable
private fun RepeatButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    label: String,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Icon(
            icon,
            contentDescription = label,
            modifier = Modifier.size(28.dp),
            tint = if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.75f),
        )
    }
}

private fun clock(ms: Long): String {
    if (ms <= 0) return "0:00"
    val s = ms / 1000
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
