package dev.loom.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Button
import androidx.compose.foundation.layout.fillMaxHeight
import dev.loom.core.NamedPlaylist
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.background
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Text
import dev.loom.core.Music
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import kotlinx.coroutines.launch
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.loom.player.Playback
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.loom.core.Collection
import dev.loom.core.Source
import dev.loom.core.Track
import dev.loom.theme.Mode
import dev.loom.theme.Radius
import dev.loom.theme.ThemeState

@Composable
fun Root(vm: LoomViewModel) {
    val state by vm.state.collectAsState()
    val theme by vm.theme.collectAsState()
    val accent = MaterialTheme.colorScheme.primary
    val accent2 = MaterialTheme.colorScheme.secondary
    val haze = remember { HazeState() }

    // Media3 has no position callback, so the position is polled. This used to run only while the
    // sheet was open, which froze the pill's progress line until the user expanded it.
    var position by remember { mutableStateOf(0L to 0L) }
    LaunchedEffect(state.current?.id, state.playing, state.openPlayer, state.lyricsFull, state.sleepTimerEndElapsedMs) {
        while (state.current != null && (state.playing || state.openPlayer || state.lyricsFull || state.sleepTimerEndElapsedMs > android.os.SystemClock.elapsedRealtime())) {
            position = Playback.position()
            vm.syncSleepTimer(Playback.sleepTimerEndElapsedMs())
            kotlinx.coroutines.delay(500)
        }
        // Paused with everything closed: one last read so the line lands where playback stopped.
        position = Playback.position()
    }

    // Opening the sheet is also when lyrics are worth fetching.
    LaunchedEffect(state.openPlayer, state.lyricsFull, state.current?.id) {
        if (state.openPlayer || state.lyricsFull) vm.loadLyrics()
    }

    // The waveform belongs to the current track, so decode it whenever that changes and the
    // player is on screen. Cheap when cached, backgrounded when not.
    LaunchedEffect(state.current?.id, state.openPlayer, state.playing) {
        if (state.openPlayer) vm.loadPeaks(state.current)
    }

    // Hardware back must unwind the same stack the UI shows, in this order: lyrics page,
    // player sheet, detail page, and only then leave the app.
    BackHandler(enabled = state.lyricsFull) { vm.closeLyrics() }
    BackHandler(enabled = !state.lyricsFull && state.openPlayer) { vm.closePlayer() }
    BackHandler(enabled = !state.lyricsFull && !state.openPlayer && state.openHere != null) {
        vm.closePlaylist()
    }
    // The search page is a page, not a tab: back returns to the search landing page.
    BackHandler(enabled = state.searchOpen) { vm.closeSearch() }

    // One SaveableStateHolder keeps each tab's scroll offset, search text and expanded rows
    // alive while it is off screen, so returning to a tab resumes where it was.
    val tabStates = rememberSaveableStateHolder()

    // One pager for the whole tab strip. Declared out here, not inside the content Box, so the
    // floating nav can read its live position instead of only the settled tab.
    val tabs = Tab.entries
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState(
        initialPage = tabs.indexOf(state.tab).coerceAtLeast(0),
    ) { tabs.size }

    Box(Modifier.fillMaxSize().background(ambientBrush(accent, accent2))) {
        // hazeSource marks this subtree as the thing the glass chrome blurs.
        Box(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .hazeSource(haze),
        ) {
            if (state.onboardingRequired) {
                OnboardingScreen(
                    state = state,
                    onSearchArtists = vm::searchArtists,
                    onSave = vm::saveProfile,
                    onCancel = null,
                    onSuggestArtists = vm::loadArtistSuggestions,
                    )
            } else {
                // Tabs live in a pager so a horizontal drag moves between them by hand, and the
                // nav knob tracks the finger instead of jumping. The order is the nav order, so
                // swiping left from Home reaches Search and swiping right reaches For You.
                // Nav tap → glide to that page. Swipe → report only once the page settles, so a
                // half-finished drag never changes the selected tab.
                LaunchedEffect(state.tab) {
                    val target = tabs.indexOf(state.tab).coerceAtLeast(0)
                    if (pager.currentPage != target) pager.animateScrollToPage(target)
                }
                LaunchedEffect(pager.settledPage) {
                    val tab = tabs[pager.settledPage]
                    if (tab != state.tab) vm.setTab(tab)
                }

                HorizontalPager(
                    state = pager,
                    beyondViewportPageCount = 1,
                    // A detail page or an open search page is a focused surface; swiping out of it
                    // would leave a Back handler pointing at something no longer on screen.
                    userScrollEnabled = state.openHere == null && !state.searchOpen,
                    key = { tabs[it].name },
                ) { i ->
                    val tab = tabs[i]
                    tabStates.SaveableStateProvider(tab.name) {
                        val open = state.openPlaylist[tab]
                        if (open != null) {
                            PlaylistDetail(
                                open = open,
                                state = state,
                                onBack = vm::closePlaylist,
                                onPlay = vm::play,
                                onLike = vm::toggleLike,
                                onMenu = vm::openMenu,
                                onRemoveTrack = vm::removeFromPlaylist,
                                onRename = { vm.renamePlaylist(open.title, it) },
                                onDelete = { vm.removePlaylist(open.title); vm.closePlaylist() },
                                onSave = { open.collection?.let(vm::toggleSaved) },
                                onDownloadAll = { vm.downloadPlaylist(open.title, open.tracks) },
                            )
                        } else when (tab) {
                            Tab.HOME -> HomeScreen(state, vm::openCollection, vm::play, vm::toggleLike, vm::openMenu, vm::loadRotatingBlocks)
                            Tab.FOR_YOU -> ForYouScreen(state, vm::openCollection, vm::play, vm::toggleLike, vm::openMenu, vm::loadRotatingBlocks)
                            Tab.PLAYLIST -> {
                                val imp by vm.importing.collectAsState()
                                QueueScreen(
                                    state,
                                    vm::setLib,
                                    vm::openCollection,
                                    { t, q -> vm.play(t, q) },
                                    vm::toggleLike,
                                    vm::playQuery,
                                    vm::createPlaylist,
                                    vm::removePlaylist,
                                    vm::setPlaylistIcon,
                                    vm::importPlaylistPhoto,
                                    vm::photoFailed,
                                    vm::openLocal,
                                    imp,
                                    vm::setImportSource,
                                    vm::setImportInput,
                                    vm::runImport,
                                    vm::closeImport,
                                    vm::playFile,
                                    vm::removeDownloadFile,
                                    vm::cancelDownload,
                                    vm::clearHistory,
                                )
                            }
                            Tab.SEARCH -> SearchScreen(
                                state,
                                vm::setQuery,
                                vm::search,
                                vm::playQuery,
                                { t -> vm.play(t) },
                                vm::toggleLike,
                                vm::removeQuery,
                                vm::clearQueries,
                                vm::openSearch,
                                vm::closeSearch,
                                vm::openGenre,
                            )
                            Tab.SETTINGS -> SettingsScreen(vm, theme, state)
                        }
                    }
                }
            }
        }

        // Setup is a focused first-run surface; app navigation starts only after the profile saves.
        if (!state.onboardingRequired) Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            (state.playbackError ?: state.error)?.let { msg ->
                Row(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().glass(haze, corner = Radius.Card)
                        .padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(msg, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error,
                        maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(vertical = 6.dp))
                    if (state.playbackError != null) {
                        TextButton(onClick = { state.current?.let { vm.play(it, state.queue) } }) { Text("Coba lagi") }
                        TextButton(onClick = vm::dismissPlaybackFailure) { Text("Tutup") }
                    }
                }
            }
            NowPlayingPill(
                state = state,
                haze = haze,
                progress = if (position.second > 0) position.first.toFloat() / position.second else 0f,
                onToggle = vm::togglePlay,
                onSkip = vm::skip,
            ) { vm.openPlayer() }
            FloatingNav(
                state.tab,
                haze,
                // Live fractional page, so the knob follows the swipe instead of snapping.
                swipe = pager.currentPage + pager.currentPageOffsetFraction,
            ) { t ->
                vm.setTab(t)
                // Cancels any in-flight fling: the tap wins, not the momentum.
                scope.launch { pager.animateScrollToPage(tabs.indexOf(t).coerceAtLeast(0)) }
            }
        }

        // Full player slides over everything, including the nav.
        AnimatedVisibility(
            visible = state.openPlayer && !state.lyricsFull,
            enter = slideInVertically(tween(320)) { it } + fadeIn(tween(200)),
            exit = slideOutVertically(tween(280)) { it } + fadeOut(tween(180)),
        ) {
            NowPlayingSheet(
                state = state,
                lyrics = state.lyrics,
                playlists = state.playlists,
                positionMs = position.first,
                durationMs = position.second,
                liked = state.current?.let { vm.isLiked(it) } ?: false,
                shuffle = state.shuffle,
                repeat = state.repeat,
                eq = state.eq,
                onShuffle = vm::toggleShuffle,
                onRepeatMode = vm::setRepeatMode,
                // No waveform in this layout, so the accent has no consumer.
                onArtReady = { _, _ -> },
                onLyrics = vm::openLyrics,
                onClose = vm::closePlayer,
                onToggle = vm::togglePlay,
                onSkip = vm::skip,
                onSeek = { Playback.seek(it) },
                onSeekBy = { Playback.seekBy(it) },
                onLike = { state.current?.let { vm.toggleLike(it) } },
                onLikeTrack = { vm.toggleLike(it) },
                onPlayTrack = { vm.play(it, state.queue) },
                onAddToPlaylist = { name -> state.current?.let { vm.addToPlaylist(name, it) } },
                // The player's own three-dot opens the same sheet every other row uses.
                onMore = { state.current?.let { c -> vm.openMenu(c) } },
                onSleepTimer = vm::setSleepTimer,
                onCreatePlaylist = { name ->
                    vm.createPlaylist(name)
                    state.current?.let { vm.addToPlaylist(name, it) }
                },
            )
        }

        // Track actions, opened from any three-dot button.
        val menu by vm.menuTrack.collectAsState()
        // Floating EQ: reachable from Settings and from the player's action sheet.
        if (state.eqOpen) EqDialog(
            gains = state.eqGains,
            preset = state.eq,
            onGains = vm::setEqGains,
            onPreset = vm::setEq,
            onDismiss = vm::closeEq,
        )
        // Set when "Buat playlist baru" is tapped: the track waiting for a new home.
        var newPl by remember { mutableStateOf<Track?>(null) }
        // The track waiting for a destination playlist; non-null while the picker page is open.
        var pickFor by remember { mutableStateOf<Track?>(null) }
        var dlTrack by remember { mutableStateOf<Track?>(null) }
        var newPlName by remember { mutableStateOf("") }
        menu?.let { t ->
            val ctx = LocalContext.current
            TrackActionsSheet(
                track = t,
                liked = vm.isLiked(t),
                playlists = state.playlists.map { it.name },
                onDismiss = vm::closeMenu,
                onPlayNext = { vm.playNext(t) },
                onQueue = { vm.enqueue(t) },
                onLike = { vm.toggleLike(t); vm.closeMenu() },
                onSaveTo = { vm.closeMenu(); pickFor = t },
                onCreate = { newPl = t },
                onShare = {
                    val i = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, vm.shareLink(t))
                    }
                    ctx.startActivity(Intent.createChooser(i, "Bagikan"))
                    vm.closeMenu()
                },
                onArtist = { vm.openArtist(t) },
                onDownload = { vm.closeMenu(); dlTrack = t },
                // Only when the sheet was opened from the player: the extras act on playback.
                player = if (state.openPlayer) PlayerActions(
                    shuffle = state.shuffle,
                    repeat = state.repeat != dev.loom.ui.RepeatMode.OFF,
                    eq = state.eq,
                    onShuffle = { vm.toggleShuffle() },
                    // A labelled on/off row must not cycle through ALL->ONE, which leaves the
                    // label saying "aktif" while the tap appears to do nothing.
                    onRepeat = {
                        vm.setRepeatMode(
                            if (state.repeat == dev.loom.ui.RepeatMode.OFF) dev.loom.ui.RepeatMode.ALL
                            else dev.loom.ui.RepeatMode.OFF,
                        )
                    },
                    onEq = { vm.openEq(); vm.closeMenu() },
                ) else null,
            )
        }

        dlTrack?.let { t ->
        var startM by remember(t.id) { mutableStateOf("0") }
        var startS by remember(t.id) { mutableStateOf("0") }
        val totalMin = (t.durationMs / 60000).toInt()
        val totalSec = ((t.durationMs / 1000) % 60).toInt()
        var endM by remember(t.id) { mutableStateOf(totalMin.toString()) }
        var endS by remember(t.id) { mutableStateOf(totalSec.toString()) }
        AlertDialog(
            onDismissRequest = { dlTrack = null },
            title = { Text("Unduh lagu") },
            text = {
                Column {
                    Text(t.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        "Kosongkan atau samakan dengan durasi untuk mengunduh utuh.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Dari", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(48.dp))
                        MinuteSecondField(startM, startS) { m, s -> startM = m; startS = s }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Sampai", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(48.dp))
                        MinuteSecondField(endM, endS) { m, s -> endM = m; endS = s }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val a = (startM.toLongOrNull() ?: 0L) * 60_000 + (startS.toLongOrNull() ?: 0L) * 1000
                    val b = (endM.toLongOrNull() ?: 0L) * 60_000 + (endS.toLongOrNull() ?: 0L) * 1000
                    // A trim that covers the whole track is just a normal download.
                    val trimmed = b > a && b < t.durationMs
                    vm.downloadTrack(t, playlist = null, startMs = if (trimmed) a else 0L, endMs = if (trimmed) b else 0L)
                    dlTrack = null
                }) { Text("Unduh") }
            },
            dismissButton = { TextButton(onClick = { dlTrack = null }) { Text("Batal") } },
        )
    }

    pickFor?.let { t ->
        @OptIn(ExperimentalMaterial3Api::class)
        ModalBottomSheet(onDismissRequest = { pickFor = null }) {
            SaveToPlaylistSheet(
                track = t,
                playlists = state.playlists.map { it.name },
                onDismiss = { pickFor = null },
                onPick = { name -> vm.saveToPlaylist(name, t); pickFor = null },
                onCreate = { newPl = t; pickFor = null },
            )
        }
    }

    newPl?.let { t ->
            AlertDialog(
                onDismissRequest = { newPl = null; newPlName = "" },
                title = { Text("Playlist baru") },
                text = {
                    OutlinedTextField(
                        value = newPlName,
                        onValueChange = { newPlName = it },
                        singleLine = true,
                        placeholder = { Text("Nama playlist") },
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.createPlaylistWith(newPlName, t)
                        newPl = null
                        newPlName = ""
                    }) { Text("Buat") }
                },
                dismissButton = {
                    TextButton(onClick = { newPl = null; newPlName = "" }) { Text("Batal") }
                },
            )
        }

        // Lyrics get their own page, above the player, with the same back behaviour.
        AnimatedVisibility(
            visible = state.lyricsFull,
            enter = slideInVertically(tween(300)) { it / 3 } + fadeIn(tween(220)),
            exit = slideOutVertically(tween(260)) { it / 3 } + fadeOut(tween(160)),
        ) {
            state.current?.let { t ->
                LyricsScreen(
                    track = t,
                    lines = state.syncedLyrics,
                    plain = state.lyrics,
                    positionMs = position.first,
                    durationMs = position.second,
                    playing = state.playing,
                    onClose = vm::closeLyrics,
                    onToggle = vm::togglePlay,
                    onSkip = vm::skip,
                    offset = state.lyricOffsets[t.id] ?: 0.0,
                    onOffset = vm::setLyricOffset,
                    layout = state.lyricLayout,
                )
            }
        }
    }
}

@Composable
private fun HomeScreen(
    state: UiState,
    onOpen: (Collection) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onLike: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onRefresh: (Tab) -> Unit,
) {
    when {
        state.loading && state.shelves.isEmpty() -> CenterSpinner()
        state.shelves.isEmpty() && state.topTracks.isEmpty() ->
            EmptyState("Nothing to show", "Could not reach YouTube Music.")
        else -> LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 190.dp)) {
            item { BrandHeader("Loom", "Home") }
            feed(state, personal = false, onOpen, onPlay, onLike, onMenu, onRefresh = { onRefresh(Tab.HOME) })
        }
    }
}

/** Community playlists as a plain cover grid: no numbers, no rows, just the artwork. */
@Composable
private fun CommunityPlaylists(title: String, items: List<Collection>, onOpen: (Collection) -> Unit) {
    if (items.isEmpty()) return
    Column(Modifier.padding(bottom = 18.dp)) {
        SectionTitle(title, items.size)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(items.take(10), key = { it.id }) { c -> CollectionCard(c, { onOpen(c) }) }
        }
    }
}

/**
 * Header for a block that rerolls. The refresh icon sits on the header so the user does not have
 * to hunt for a control, and the label says what will change.
 */
@Composable
private fun RotatingHeader(name: String, loading: Boolean, onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Genre pilihan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onRefresh, enabled = !loading) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = "Ganti genre",
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/** Same shape as [RotatingHeader]; the label differs because the block is a mood, not a genre. */
@Composable
private fun MoodHeader(name: String, loading: Boolean, onRefresh: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Suasana", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(name, style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onRefresh, enabled = !loading) {
            Icon(
                Icons.Rounded.Refresh,
                contentDescription = "Ganti suasana",
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * Block order for a tab on a given day. Seeded by tab and day so the page looks different
 * tomorrow but does not reshuffle while the user is scrolling it — a random order per
 * recomposition would move blocks under their finger.
 */
internal fun feedOrder(personal: Boolean, dayOfYear: Int): List<Int> =
    (0..4).shuffled(kotlin.random.Random((if (personal) 2 else 1) * 1000 + dayOfYear))

/**
 * The feed both tabs draw: three vertical track rows, then a horizontal carousel, then the
 * community playlists, then a rotating genre block and a rotating mood block.
 *
 * One composable for both tabs keeps the rhythm identical. The *order* of the blocks is shuffled
 * per tab and per day: a fixed order meant every launch drew the same page top to bottom, which
 * read as monotonous, and always put the heaviest block (community covers) first.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.feed(
    state: UiState,
    personal: Boolean,
    onOpen: (Collection) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onLike: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onRefresh: (Tab) -> Unit,
) {
    // No cross-tab fallback: Home reads the charts, For You reads the personal radio. Borrowing
    // the other tab's list when one is empty is what made both pages show the same songs.
    val homeIds = state.topTracks.map { it.source.name + it.id }.toSet()
    val top = (if (personal) state.forYouTracks.filterNot { it.source.name + it.id in homeIds } else state.topTracks)
        .take(3)
    val shown = (top.map { it.source.name + it.id }).toMutableSet()
    if (top.isNotEmpty()) {
        itemsIndexed(top, key = { _, t -> "ft" + t.id }) { i, t ->
            NumberedTrackRow(
                i + 1, t, state.current?.id == t.id,
                liked = state.liked.any { it.id == t.id && it.source == t.source },
                onPlay = { onPlay(t, top) }, onLike = { onLike(t) }, onMenu = { onMenu(t) },
            )
        }
    }

    // Quick picks: two compact song rows per column, sourced only from this tab's real feed.
    val sourceTracks = if (personal) state.forYouTracks else state.topTracks
    val quickPicks = sourceTracks.filter { shown.add(it.source.name + it.id) }.take(8)
    if (quickPicks.isNotEmpty()) {
        item { SectionTitle("Quick picks", quickPicks.size) }
        items(quickPicks.chunked(2), key = { group -> "quick-" + group.first().id }) { group ->
            Column(Modifier.fillMaxWidth()) {
                group.forEach { t ->
                    QuickPickRow(
                        t = t,
                        selected = state.current?.id == t.id,
                        onClick = { onPlay(t, quickPicks) },
                    )
                }
            }
        }
    }

    // The five remaining blocks are emitted in a shuffled order, seeded by tab and day, so the
    // page is laid out differently each day instead of always in the same top-to-bottom rhythm.
    // A fixed order also always put the heaviest block (ten community covers) at the top, which
    // is what made the first paint slow.
    val order = feedOrder(personal, java.time.LocalDate.now().dayOfYear)
    order.forEach { slot ->
        when (slot) {
            // One carousel. Two of them pushed the genre and mood blocks two screens down.
            0 -> {
                val shelves = if (personal) state.forYou else state.shelves
                val carousel = shelves.firstOrNull { it.kind != "playlists" } ?: shelves.firstOrNull()
                if (carousel != null) {
                    item { ShelfRow(carousel.title, carousel.items, carousel.kind, onOpen) }
                }
            }
            // Community playlists: covers only, the shape the user pointed at in their screenshot.
            1 -> {
                val shelves = if (personal) state.forYou else state.shelves
                val carousel = shelves.firstOrNull { it.kind != "playlists" } ?: shelves.firstOrNull()
                val community = shelves.firstOrNull { it.kind == "playlists" && it !== carousel }
                if (community != null) {
                    item { CommunityPlaylists(community.title, community.items, onOpen) }
                }
            }
            // Rotating genre block: a carousel, so it costs one row of height instead of three.
            2 -> {
                (if (personal) state.genreBlocks[Tab.FOR_YOU] else state.genreBlocks[Tab.HOME])
                    ?.let { block ->
                        item {
                            RotatingHeader(block.name, block.loading) {
                                onRefresh(if (personal) Tab.FOR_YOU else Tab.HOME)
                            }
                        }
                        item { TrackCarousel(block.tracks, block.loading, state, onPlay, onLike, onMenu) }
                    }
            }
            // Rotating mood block: "Rain + Feels" is only one of six, and it changes on refresh.
            3 -> {
                (if (personal) state.moodBlocks[Tab.FOR_YOU] else state.moodBlocks[Tab.HOME])
                    ?.let { block ->
                        item {
                            MoodHeader(block.name, block.loading) {
                                onRefresh(if (personal) Tab.FOR_YOU else Tab.HOME)
                            }
                        }
                        item { TrackCarousel(block.tracks, block.loading, state, onPlay, onLike, onMenu) }
                    }
            }
            // A second shelf, so a shuffled page still has something to show when the first two
            // blocks are both empty on a cold start.
            else -> {
                val shelves = if (personal) state.forYou else state.shelves
                val used = shelves.firstOrNull { it.kind != "playlists" } ?: shelves.firstOrNull()
                val extra = shelves.firstOrNull { it !== used && it.kind != "playlists" }
                if (extra != null) {
                    item { ShelfRow(extra.title, extra.items, extra.kind, onOpen) }
                }
            }
        }
    }
}

/**
 * Compact horizontal track row for the rotating blocks: artwork, title, artist. Tapping plays, the
 * three-dot opens the same sheet as everywhere else.
 */
@Composable
private fun QuickPickRow(t: Track, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(64.dp).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = t.art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun TrackCarousel(
    tracks: List<Track>,
    loading: Boolean,
    state: UiState,
    onPlay: (Track, List<Track>) -> Unit,
    onLike: (Track) -> Unit,
    onMenu: (Track) -> Unit,
) {
    if (loading) {
        // Three grey cards, the same footprint as a loaded row, so nothing jumps.
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp)) {
            repeat(3) {
                Box(
                    Modifier
                        .padding(end = 12.dp)
                        .size(132.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                )
            }
        }
        return
    }
    if (tracks.isEmpty()) return
    LazyRow(
        contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(tracks) { _, t ->
            Column(
                Modifier
                    .width(132.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onPlay(t, tracks) },
            ) {
                AsyncImage(
                    model = t.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(132.dp).clip(RoundedCornerShape(18.dp)),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    t.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    t.artist.ifBlank { t.source.label },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun ForYouScreen(
    state: UiState,
    onOpen: (Collection) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onLike: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onRefresh: (Tab) -> Unit,
) {
    if (state.forYou.isEmpty() && state.forYouTracks.isEmpty()) {
        if (state.forYouLoading) CenterSpinner()
        else EmptyState("For You is empty", "Could not load provider recommendations. Check your connection, or update your music profile.")
        return
    }
    // Same feed, same rhythm as Home. "For you today" is the header, and the personal tracks
    // lead because the feed takes `forYouTracks` first.
    LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 190.dp)) {
        item { BrandHeader("For You", "For you today · built from what you listen to") }
        feed(state, personal = true, onOpen, onPlay, onLike, onMenu, onRefresh = { onRefresh(Tab.FOR_YOU) })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QueueScreen(
    state: UiState,
    onLib: (Lib) -> Unit,
    onOpen: (Collection) -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onLike: (Track) -> Unit,
    onPlayQuery: (String) -> Unit,
    onCreatePlaylist: (String) -> Boolean,
    onRemovePlaylist: (String) -> Unit,
    onPlaylistIcon: (String, String) -> Unit,
    onImportPlaylistPhoto: suspend (android.net.Uri, String) -> String?,
    onPhotoFailed: () -> Unit,
    onOpenLocal: (String) -> Unit,
    importState: LoomViewModel.Importing,
    onImportSource: (Source) -> Unit,
    onImportInput: (String) -> Unit,
    onImportRun: (String) -> Unit,
    onImportClose: () -> Unit,
    onPlayFile: (dev.loom.core.Downloaded) -> Unit,
    onRemoveFile: (dev.loom.core.Downloaded) -> Unit,
    onCancelDownload: () -> Unit,
    onClearHistory: () -> Unit,
) {
    var naming by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var confirmClearHistory by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    // Which playlist is choosing an icon; null closes the dialog. Only the name is saveable, and
    // that is enough: a pick survives the process being killed while the picker is in front.
    var iconName by rememberSaveable { mutableStateOf<String?>(null) }
    val iconFor = iconName?.let { n -> state.playlists.firstOrNull { it.name == n } }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        val pl = iconFor ?: return@rememberLauncherForActivityResult
        // Copy now: the picker's read grant dies with the dialog, the copy lives on.
        uri?.let { u ->
            scope.launch {
                val key = onImportPlaylistPhoto(u, pl.name)
                if (key != null) { onPlaylistIcon(pl.name, key); iconName = null }
                else onPhotoFailed()
            }
        }
    }

    iconFor?.let { pl ->
        // Floating, not an AlertDialog: the mosaic preview needs room, and a dialog that shows
        // what the cover will look like is the point of picking an icon.
        Dialog(
            onDismissRequest = { iconName = null },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Column(
                Modifier
                    .padding(horizontal = 18.dp)
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(20.dp),
            ) {
                Text("Ikon playlist", style = MaterialTheme.typography.headlineSmall)
                Text(
                    pl.name,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MosaicCover(pl.tracks, 84.dp, pl.icon)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (pl.icon.isBlank()) "Automatic cover" else "Pinned icon",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            if (pl.icon.isBlank()) "Uses up to four tracks from this playlist."
                            else "Tap a mark below, or switch back to the artwork.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                // Four per row: twelve marks fit without scrolling.
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PlaylistIcons.all.forEach { (name, icon) ->
                        IconButton(
                            onClick = { onPlaylistIcon(pl.name, name); iconName = null },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (pl.icon == name) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                    else Color.Transparent,
                                ),
                        ) {
                            Icon(
                                icon,
                                contentDescription = name,
                                modifier = Modifier.size(24.dp),
                                tint = if (pl.icon == name) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    // Gallery photo: the most personal option, so it sits before the reset.
                    TextButton(onClick = { picker.launch("image/*") }) { Text("Dari galeri") }
                    TextButton(onClick = { onPlaylistIcon(pl.name, ""); iconName = null }) { Text("Pakai sampul") }
                    TextButton(onClick = { iconName = null }) { Text("Batal") }
                }
            }
        }
    }
    var importName by remember { mutableStateOf("") }
    var draft by remember { mutableStateOf("") }
    LazyColumn(contentPadding = PaddingValues(top = 8.dp, bottom = 190.dp)) {
        item { BrandHeader("Library", "Yours, kept on this device") }
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(Lib.entries) { l -> Chip(l.label, l == state.lib, onClick = { onLib(l) }) }
            }
        }
        item { Spacer(Modifier.height(16.dp)) }
        when (state.lib) {
            Lib.PLAYLISTS -> {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("My playlists", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                        IconButton(onClick = { importing = true }) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "Import playlist")
                        }
                        IconButton(onClick = { naming = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = "New playlist")
                        }
                    }
                }
                if (state.playlists.isEmpty()) {
                    item { EmptyState("Belum ada playlist", "Tap + untuk membuat, atau ikon unduh untuk impor.") }
                } else {
                    items(state.playlists, key = { "p" + it.name }) { pl ->
                        LocalPlaylistCard(
                            pl,
                            onOpen = { onOpenLocal(pl.name) },
                            onPlay = { pl.tracks.firstOrNull()?.let { t -> onPlay(t, pl.tracks) } },
                            onDelete = { onRemovePlaylist(pl.name) },
                            onIcon = { iconName = pl.name },
                        )
                    }
                }
                if (state.saved.isNotEmpty()) {
                    item { Spacer(Modifier.height(18.dp)) }
                    item { SectionTitle("Saved from Home", state.saved.size) }
                    // Two per row: these are square cards, and one per row wasted the width.
                    // chunked rows instead of a nested LazyVerticalGrid, which would fight the
                    // parent list for scrolling.
                    items(state.saved.chunked(2), key = { row -> "s" + row.first().id }) { row ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                            row.forEach { c ->
                                Box(Modifier.weight(1f)) { CollectionCard(c, { onOpen(c) }, fillWidth = true) }
                            }
                            if (row.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            }
            Lib.HISTORY -> if (state.history.isEmpty()) {
                item { EmptyState("Nothing played yet", "Anything you play lands here.") }
            } else {
                item {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { confirmClearHistory = true }) { Text("Clear history") }
                    }
                }
                items(state.history, key = { "h" + it.source.name + it.id }) { t ->
                    TrackRow(t, state.current?.id == t.id, liked = state.liked.any { it.id == t.id && it.source == t.source }, onLike = { onLike(t) }) { onPlay(t, state.history) }
                }
            }
            Lib.LIKED -> if (state.liked.isEmpty()) {
                item { EmptyState("No likes yet", "Tap the heart on any row.") }
            } else {
                items(state.liked, key = { "l" + it.source.name + it.id }) { t ->
                    TrackRow(t, state.current?.id == t.id, liked = state.liked.any { it.id == t.id && it.source == t.source }, onLike = { onLike(t) }) { onPlay(t, state.liked) }
                }
            }
            Lib.WEEKLY -> if (state.weekly.isEmpty()) {
                item { CenterSpinner() }
            } else {
                item { Caption("Built from the artists you played this week") }
                items(state.weekly, key = { "w" + it.source.name + it.id }) { t ->
                    TrackRow(t, state.current?.id == t.id, liked = state.liked.any { it.id == t.id && it.source == t.source }, onLike = { onLike(t) }) { onPlay(t, state.weekly) }
                }
            }
            Lib.DOWNLOADS -> if (state.downloads.isEmpty() && state.downloading == null) {
                item { EmptyState("Belum ada unduhan", "Unduh satu lagu dari menu titik tiga, atau satu playlist dari halaman playlist.") }
            } else {
                // Live row: percentage, bytes, speed and the estimate, all from one sample.
                state.downloading?.let { label ->
                    item {
                        val pct = ((state.downloadProgress ?: 0f) * 100).toInt()
                        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                // Cancelling mid-queue has to be reachable while it runs, not
                                // only after it finishes.
                                TextButton(onClick = onCancelDownload) { Text("Batal") }
                            }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { state.downloadProgress ?: 0f },
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                buildString {
                                    append("$pct%")
                                    state.downloadSample?.let { s ->
                                        if (s.total > 0) append(" · ${sizeText(s.bytes)} / ${sizeText(s.total)}")
                                        if (s.bytesPerSecond > 0) append(" · ${sizeText(s.bytesPerSecond)}/s")
                                        s.etaSeconds?.let { append(" · sisa ${if (it < 60) "$it dtk" else "${it / 60} mnt"}") }
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                state.downloads.forEach { (folder, files) ->
                    item {
                        SectionTitle(folder ?: "Lagu lepas", files.size)
                    }
                    items(files, key = { "dl" + it.uri }) { f ->
                        // Offline rows are plain files; the title comes from the filename, which
                        // was written from the track at download time.
                        DownloadedRow(f, onPlay = { onPlayFile(f) }, onRemove = { onRemoveFile(f) })
                    }
                }
            }
            Lib.QUEUE -> if (state.queue.isEmpty()) {
                item { EmptyState("No queue yet", "Open a playlist from Home, or play a search result.") }
            } else {
                items(state.queue, key = { "q" + it.source.name + it.id }) { t ->
                    TrackRow(t, state.current?.id == t.id, liked = state.liked.any { it.id == t.id && it.source == t.source }, onLike = { onLike(t) }) { onPlay(t, state.queue) }
                }
            }
        }
    }

    if (importing) {
        AlertDialog(
            onDismissRequest = { importing = false; importName = ""; onImportClose() },
            title = { Text("Import playlist") },
            text = {
                Column {
                    Text(
                        "Paste a playlist link. Spotify, YouTube Music, Deezer and SoundCloud all work.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(14.dp))
                    // Four providers no longer fit one row on a narrow screen; wrap instead of
                    // shrinking the labels.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Music.importable.forEach { s ->
                            Chip(s.label, s == importState.source, onClick = { onImportSource(s) })
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = importState.input,
                        onValueChange = onImportInput,
                        placeholder = {
                            Text(
                                when (importState.source) {
                                    Source.SPOTIFY -> "open.spotify.com/playlist/…"
                                    Source.DEEZER -> "deezer.com/playlist/…"
                                    Source.SOUNDCLOUD -> "soundcloud.com/artist/sets/…"
                                    else -> "music.youtube.com/playlist?list=…"
                                },
                            )
                        },
                        singleLine = true,
                        enabled = !importState.busy,
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = importName,
                        onValueChange = { importName = it },
                        placeholder = { Text("Name (optional)") },
                        singleLine = true,
                        enabled = !importState.busy,
                    )
                    importState.error?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                    }
                    importState.done?.let {
                        Spacer(Modifier.height(10.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = importState.input.isNotBlank() && !importState.busy,
                    onClick = { onImportRun(importName) },
                ) {
                    if (importState.busy) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Import")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { importing = false; importName = ""; onImportClose() }) { Text("Close") }
            },
        )
    }

    if (confirmClearHistory) {
        AlertDialog(
            onDismissRequest = { confirmClearHistory = false },
            title = { Text("Clear listening history?") },
            text = { Text("This removes recent plays from this device. It does not affect likes or playlists.") },
            confirmButton = {
                TextButton(onClick = { onClearHistory(); confirmClearHistory = false }) { Text("Clear history") }
            },
            dismissButton = { TextButton(onClick = { confirmClearHistory = false }) { Text("Cancel") } },
        )
    }

    if (naming) {
        AlertDialog(
            onDismissRequest = { naming = false; draft = "" },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("Name it anything") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(enabled = draft.isNotBlank(), onClick = {
                    onCreatePlaylist(draft)
                    draft = ""
                    naming = false
                }) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { naming = false; draft = "" }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun PlaylistDetail(
    open: OpenPlaylist,
    state: UiState,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>) -> Unit,
    onLike: (Track) -> Unit,
    onMenu: (Track) -> Unit,
    onRemoveTrack: (Track) -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
    onSave: () -> Unit,
    onDownloadAll: () -> Unit,
) {
    val title = open.title
    val tracks = open.tracks
    val saved = open.collection?.let { c -> state.saved.any { it.id == c.id } } == true
    var renaming by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(title) }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
            Spacer(Modifier.weight(1f))
            if (open.local) {
                IconButton(onClick = { draft = title; renaming = true }) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Rename playlist")
                }
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Delete playlist")
                }
            } else if (open.collection != null) {
                // Provider playlists opened from Home / For You can be kept in the library.
                IconButton(onClick = onSave) {
                    Icon(
                        if (saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        contentDescription = if (saved) "Hapus dari koleksi" else "Simpan playlist",
                        tint = if (saved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // Any playlist with tracks can be taken offline, local or provider.
            if (tracks.isNotEmpty()) {
                IconButton(onClick = onDownloadAll) {
                    Icon(Icons.Rounded.Download, contentDescription = "Unduh playlist")
                }
            }
        }
        if (state.loading && tracks.isEmpty()) {
            // Title already known from the tapped card, so the header is real, not a placeholder.
            PlaylistHero(title, tracks, null, state.playlists.firstOrNull { it.name == title }?.icon ?: "")
            TrackSkeleton()
        } else {
            LazyColumn(contentPadding = PaddingValues(bottom = 190.dp)) {
                item {
                    PlaylistHero(title, tracks, { onPlay(tracks.first(), tracks) }, state.playlists.firstOrNull { it.name == title }?.icon ?: "")
                }
                if (tracks.isEmpty()) {
                    item {
                        EmptyState(
                            if (open.local) "Playlist masih kosong" else "No tracks",
                            if (open.local) "Tambahkan lagu lewat menu titik tiga di tiap lagu."
                            else "This playlist returned nothing.",
                        )
                    }
                }
                itemsIndexed(tracks, key = { _, t -> t.source.name + t.id }) { i, t ->
                    NumberedTrackRow(
                        rank = i + 1,
                        t = t,
                        selected = state.current?.id == t.id,
                        liked = state.liked.any { it.id == t.id && it.source == t.source },
                        onPlay = { onPlay(t, tracks) },
                        onLike = { onLike(t) },
                        onMenu = { onMenu(t) },
                        // Only a playlist the user owns can lose a track.
                        onRemove = if (open.local) ({ onRemoveTrack(t) }) else null,
                    )
                }
            }
        }
    }

    if (renaming) {
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Ganti nama playlist") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    singleLine = true,
                    placeholder = { Text("Nama playlist") },
                )
            },
            confirmButton = {
                TextButton(onClick = { onRename(draft); renaming = false }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Batal") } },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus \"$title\"?") },
            text = { Text("Playlist dan ${tracks.size} lagu di dalamnya akan hilang.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text("Hapus", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Batal") } },
        )
    }
}

/**
 * Header for a playlist page: a 2x2 mosaic of the first four covers, the name, the count and a
 * play button. A bare title line gave no sense of what was inside.
 */
@Composable
private fun PlaylistHero(title: String, tracks: List<Track>, onPlayAll: (() -> Unit)?, icon: String = "") {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        MosaicCover(tracks, 104.dp, icon)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (tracks.isEmpty()) "Kosong" else "${tracks.size} lagu",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (onPlayAll != null && tracks.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onPlayAll,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Putar")
                }
            }
        }
    }
}

/**
 * One cover when there is one, a 2x2 grid of the first four when there are more. A pinned [icon]
 * replaces the artwork entirely — a user-chosen mark is more recognisable than a mosaic.
 */
@Composable
fun MosaicCover(tracks: List<Track>, size: androidx.compose.ui.unit.Dp, icon: String = "") {
    val arts = tracks.mapNotNull { it.art.takeIf(String::isNotBlank) }.distinct().take(4)
    val shape = RoundedCornerShape(18.dp)
    val pinned = PlaylistIcons.of(icon)
    // A picked photo wins over both the mark and the mosaic: it is the most specific choice.
    // The file is checked, not trusted: a key can outlive its file (cleared storage, restored
    // prefs), and a missing file would otherwise render an empty box with no way back.
    val photo = icon.removePrefix(dev.loom.core.PLAYLIST_COVER_PREFIX).takeIf {
        icon.startsWith(dev.loom.core.PLAYLIST_COVER_PREFIX) && java.io.File(it).exists()
    }
    Box(Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (photo != null) {
            AsyncImage(
                model = photo,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            return@Box
        }
        if (pinned != null) {
            Icon(
                pinned,
                contentDescription = null,
                modifier = Modifier.align(Alignment.Center).size(size / 2.2f),
                tint = MaterialTheme.colorScheme.primary,
            )
            return@Box
        }
        when (arts.size) {
            0 -> Icon(
                Icons.Rounded.QueueMusic,
                contentDescription = null,
                modifier = Modifier.align(Alignment.Center).size(size / 3),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            1, 2, 3 -> AsyncImage(
                model = arts.first(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            else -> Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f)) {
                    arts.take(2).forEach { a ->
                        AsyncImage(
                            model = a,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
                Row(Modifier.weight(1f)) {
                    arts.drop(2).forEach { a ->
                        AsyncImage(
                            model = a,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

/**
 * A playlist row in the library: cover, name, count and a play button. Tapping the body opens the
 * playlist so its tracks are visible; the old row jumped straight to playback with no preview.
 */
@Composable
private fun LocalPlaylistCard(
    pl: NamedPlaylist,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onIcon: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MosaicCover(pl.tracks, 60.dp, pl.icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                pl.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (pl.tracks.isEmpty()) "Kosong" else "${pl.tracks.size} lagu",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (pl.tracks.isNotEmpty()) {
            IconButton(onClick = onPlay, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Rounded.PlayCircle,
                    contentDescription = "Putar ${pl.name}",
                    modifier = Modifier.size(28.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Box {
            IconButton(onClick = { menu = true }, modifier = Modifier.size(40.dp)) {
                Icon(
                    Icons.Rounded.MoreVert,
                    contentDescription = "Playlist menu",
                    modifier = Modifier.size(19.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Buka") },
                    onClick = { menu = false; onOpen() },
                )
                DropdownMenuItem(
                    text = { Text("Ubah ikon") },
                    onClick = { menu = false; onIcon() },
                )
                DropdownMenuItem(
                    text = { Text("Hapus playlist") },
                    onClick = { menu = false; onDelete() },
                )
            }
        }
    }
}

/**
 * Row-shaped placeholders shown while a detail page loads. Grey blocks in the real row geometry
 * beat a centred spinner: the screen answers the tap immediately and nothing jumps when the
 * data lands, because the placeholder already occupies the final layout.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackSkeleton(rows: Int = 7) {
    val alpha by rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.35f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "skeletonPulse",
    )
    val block = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f * (alpha / 0.5f))
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        // Artwork + two text lines: exactly the TrackRow footprint.
        repeat(rows) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(52.dp).background(block, RoundedCornerShape(12.dp)))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth(0.62f).height(13.dp).background(block, RoundedCornerShape(6.dp)))
                    Spacer(Modifier.height(8.dp))
                    Box(Modifier.fillMaxWidth(0.38f).height(11.dp).background(block, RoundedCornerShape(6.dp)))
                }
            }
        }
    }
}

/** Two small number fields for mm / ss, used by the download trim dialog. */
@Composable
private fun MinuteSecondField(minute: String, second: String, onChange: (String, String) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = minute,
            onValueChange = { v -> if (v.length <= 3 && v.all { it.isDigit() }) onChange(v, second) },
            label = { Text("menit") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(96.dp),
        )
        Text(" : ", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            value = second,
            onValueChange = { v -> if (v.length <= 2 && v.all { it.isDigit() }) onChange(minute, v) },
            label = { Text("detik") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.width(96.dp),
        )
    }
}

/** A file on disk: no track metadata survives a download, so the filename is the title. */
@Composable
internal fun DownloadedRow(f: dev.loom.core.Downloaded, onPlay: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPlay)
            .padding(start = 10.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.DownloadDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                f.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "Offline · " + dev.loom.core.Downloads.sizeText(f.sizeBytes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(40.dp)) {
            Icon(Icons.Rounded.Delete, contentDescription = "Hapus unduhan", modifier = Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A track row with a rank number and a three-dot menu, for the playable lists on Home/For You. */
@Composable
fun NumberedTrackRow(
    rank: Int,
    t: Track,
    selected: Boolean,
    liked: Boolean = false,
    onPlay: () -> Unit,
    onLike: () -> Unit,
    onMenu: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onPlay)
            .padding(start = 6.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$rank",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(22.dp),
        )
        Spacer(Modifier.width(8.dp))
        AsyncImage(
            model = t.art,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                t.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                listOfNotNull(t.artist.takeIf { it.isNotBlank() }, t.source.label).joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onLike, modifier = Modifier.size(38.dp)) {
            Icon(
                if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (liked) "Unlike" else "Like",
                modifier = Modifier.size(18.dp),
                tint = if (liked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onMenu, modifier = Modifier.size(38.dp)) {
            Icon(
                Icons.Rounded.MoreVert,
                contentDescription = "More",
                modifier = Modifier.size(19.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(38.dp)) {
                Icon(
                    Icons.Rounded.RemoveCircleOutline,
                    contentDescription = "Remove from playlist",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Track actions. Covers what the app can actually do — play next, queue, save to a playlist,
 * like, share, open the artist — instead of mirroring YouTube's menu, whose Download and
 * Credits rows would be dead ends here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackActionsSheet(
    track: Track,
    liked: Boolean,
    playlists: List<String>,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onQueue: () -> Unit,
    onLike: () -> Unit,
    onSaveTo: () -> Unit,
    onCreate: () -> Unit,
    onShare: () -> Unit,
    onArtist: () -> Unit,
    onDownload: () -> Unit,
    /** Player-only extras; null hides the section so the plain track sheet stays as it was. */
    player: PlayerActions? = null,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        TrackActionsBody(track, liked, playlists, onDismiss, onPlayNext, onQueue, onLike, onSaveTo, onCreate, onShare, onArtist, onDownload, player)
    }
}

/**
 * The controls that used to sit as five separate icons under the cover. They live in the sheet now:
 * one entry point, larger targets, and the artwork keeps its space.
 */
data class PlayerActions(
    val shuffle: Boolean,
    val repeat: Boolean,
    val eq: String,
    val onShuffle: () -> Unit,
    val onRepeat: () -> Unit,
    val onEq: () -> Unit,
)

/** Sheet contents without the sheet chrome, so it can be rendered in a test without a window. */
@Composable
fun TrackActionsBody(
    track: Track,
    liked: Boolean,
    playlists: List<String>,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onQueue: () -> Unit,
    onLike: () -> Unit,
    onSaveTo: () -> Unit,
    onCreate: () -> Unit,
    onShare: () -> Unit,
    onArtist: () -> Unit,
    onDownload: () -> Unit,
    player: PlayerActions? = null,
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                AsyncImage(
                    model = track.art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(track.artist.takeIf { it.isNotBlank() }, track.source.label).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Music.playbackLimitNotice(track.source)?.let { notice ->
                        Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
                IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
            }
            Spacer(Modifier.height(8.dp))
            // Weighted, not fixed width: three 104dp tiles overflow a 300dp phone.
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                ActionTile("Putar setelah ini", Icons.Rounded.PlaylistPlay, onPlayNext, Modifier.weight(1f))
                ActionTile("Tambahkan ke antrean", Icons.Rounded.QueueMusic, onQueue, Modifier.weight(1f))
                ActionTile("Bagikan", Icons.Rounded.Share, onShare, Modifier.weight(1f))
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SheetRow(if (liked) "Hapus dari suka" else "Suka", Icons.Rounded.FavoriteBorder, onLike)
            // One entry, always: with 100 playlists the old inline list was unusable. The picker
            // has a search box, which is what makes a long list navigable.
            SheetRow("Simpan ke playlist", Icons.Rounded.PlaylistAdd, onSaveTo)
            // The menu is where a user decides a track belongs somewhere; creating the target here
            // avoids backing out to the library first.
            SheetRow("Buat playlist baru", Icons.Rounded.Add) { onCreate() }
            SheetRow("Unduh lagu", Icons.Rounded.Download) { onDownload() }
            SheetRow("Buka halaman artis", Icons.Rounded.Person) { onArtist() }
            if (player != null) {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                SheetRow(if (player.shuffle) "Acak: aktif" else "Acak: mati", Icons.Rounded.Shuffle) { player.onShuffle() }
                SheetRow(if (player.repeat) "Ulangi: aktif" else "Ulangi: mati", Icons.Rounded.Repeat) { player.onRepeat() }
                SheetRow("Equalizer · ${player.eq}", Icons.Rounded.Equalizer) { player.onEq() }
            }
        }
}

/**
 * "Simpan ke playlist" as its own page: a search box over the user's playlists, plus a way to make
 * a new one. With one entry in the sheet the track is never buried under a hundred playlist rows.
 */
@Composable
fun SaveToPlaylistSheet(
    track: Track,
    playlists: List<String>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    onCreate: () -> Unit,
) {
    var q by remember { mutableStateOf("") }
    val shown = remember(q, playlists) {
        if (q.isBlank()) playlists else playlists.filter { it.contains(q, ignoreCase = true) }
    }
    Column(Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Simpan ke playlist", style = MaterialTheme.typography.titleLarge)
                Text(
                    track.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, contentDescription = "Close") }
        }
        OutlinedTextField(
            value = q,
            onValueChange = { q = it },
            singleLine = true,
            placeholder = { Text("Cari playlist") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            shape = RoundedCornerShape(50),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        )
        // Capped height: the sheet must not try to lay out a hundred rows at once.
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
            if (shown.isEmpty()) {
                item {
                    Text(
                        if (playlists.isEmpty()) "Belum ada playlist." else "Tidak ada playlist yang cocok.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    )
                }
            }
            items(shown, key = { it }) { name ->
                SheetRow(name, Icons.Rounded.QueueMusic) { onPick(name) }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 6.dp))
        SheetRow("Buat playlist baru", Icons.Rounded.Add) { onCreate() }
    }
}

@Composable
private fun ActionTile(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
        )
    }
}

@Composable
private fun SheetRow(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(21.dp),
            tint = if (onClick != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
        )
        Spacer(Modifier.width(16.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (onClick != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
/**
 * Two pages, one box.
 *
 * Landing: a tap target that looks like a search bar, the genres people actually start from, then
 * what the user searched and played before. Tapping it opens [SearchPage], which is only the box,
 * the title history and live title suggestions — nothing else competes with typing.
 */
@Composable
private fun SearchScreen(
    state: UiState,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onPlayQuery: (String) -> Unit,
    onPlay: (Track) -> Unit,
    onLike: (Track) -> Unit,
    onRemoveQuery: (String) -> Unit,
    onClearQueries: () -> Unit,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    onGenre: (String) -> Unit,
) {
    if (state.searchOpen) {
        SearchPage(state, onQuery, onSearch, onPlayQuery, onPlay, onLike, onRemoveQuery, onClose)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 190.dp)) {
        item { BrandHeader("Search", "All sources at once") }
        item {
            // Not a real field: it only opens the page, so the landing page never fights the IME.
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text("Lagu, artis, album", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (state.queries.isNotEmpty()) {
            item {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionTitle("Riwayat pencarian", modifier = Modifier.weight(1f))
                    TextButton(onClick = onClearQueries) { Text("Hapus semua", style = MaterialTheme.typography.labelMedium) }
                }
            }
            item {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.queries.forEach { q -> Chip(q, false, onClick = { onPlayQuery(q) }, onRemove = { onRemoveQuery(q) }) }
                }
            }
        }
        // Six genres: enough to browse, few enough to scan without scrolling.
        item { SectionTitle("Telusuri genre") }
        items(Genres.take(6), key = { "g" + it }) { g ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onGenre(g) }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(g, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Icon(Icons.Rounded.ChevronRight, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Capped: this list grows with every search result ever played and made the page heavy
        // to lay out. Ten is enough to pick up where the user left off.
        val recent = state.searchPlayed.take(10)
        if (recent.isNotEmpty()) {
            item { SectionTitle("Terakhir diputar", recent.size) }
            items(recent, key = { "sp" + it.source.name + it.id }) { t ->
                TrackRow(t, selected = state.current?.id == t.id, liked = state.liked.any { it.id == t.id && it.source == t.source }, onLike = { onLike(t) }) { onPlay(t) }
            }
        }
    }
}

/** Genres the app can actually answer for: each one is a plain search query. */
private val Genres = listOf(
    "Pop Indonesia", "Dangdut", "Rock", "Hip hop", "Lo-fi", "K-pop", "Jazz", "Akustik",
)

/** The typing page: box, title history, live suggestions. Results replace the suggestions. */
@Composable
private fun SearchPage(
    state: UiState,
    onQuery: (String) -> Unit,
    onSearch: () -> Unit,
    onPlayQuery: (String) -> Unit,
    onPlay: (Track) -> Unit,
    onLike: (Track) -> Unit,
    onRemoveQuery: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) { Icon(Icons.Rounded.ArrowBack, contentDescription = "Back") }
            TextField(
                value = state.query,
                onValueChange = onQuery,
                modifier = Modifier.weight(1f).focusRequester(focus),
                placeholder = { Text("Lagu, artis, album") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.White.copy(alpha = 0.08f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.08f),
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        }
        Spacer(Modifier.height(10.dp))
        when {
            state.loading -> CenterSpinner()
            state.searched && state.results.isNotEmpty() -> LazyColumn(contentPadding = PaddingValues(bottom = 190.dp)) {
                item { SectionTitle("Hasil", state.results.size) }
                items(state.results, key = { it.source.name + it.id }) { t ->
                    TrackRow(t, selected = state.current?.id == t.id, liked = state.liked.any { it.id == t.id && it.source == t.source }, onLike = { onLike(t) }) { onPlay(t) }
                }
            }
            state.searched -> EmptyState("Tidak ada hasil", state.error ?: "Coba ejaan lain.")
            // While typing: suggested titles first, then the user's own title history.
            state.query.isNotBlank() -> LazyColumn(contentPadding = PaddingValues(bottom = 190.dp)) {
                if (state.suggest.isNotEmpty()) {
                    item { SectionTitle("Saran") }
                    items(state.suggest, key = { "sg" + it }) { s ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPlayQuery(s) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(17.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(12.dp))
                            Text(s, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            else -> LazyColumn(contentPadding = PaddingValues(bottom = 190.dp)) {
                if (state.queries.isNotEmpty()) {
                    item { SectionTitle("Riwayat pencarian") }
                    items(state.queries, key = { "q" + it }) { q ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onPlayQuery(q) }
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(q, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            IconButton(onClick = { onRemoveQuery(q) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                } else {
                    item { EmptyState("Cari lagu", "Ketik judul, artis atau album. Semua sumber menjawab sekaligus.") }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnboardingScreen(
    state: UiState,
    onSearchArtists: (String) -> Unit,
    onSave: (dev.loom.core.MusicProfile) -> Unit,
    onCancel: (() -> Unit)?,
    onSuggestArtists: (List<String>) -> Unit = {},
) {
    val current = state.profile
    var gender by remember(current) { mutableStateOf(current.gender.orEmpty()) }
    var age by remember(current) { mutableStateOf(current.ageRange.orEmpty()) }
    var genres by remember(current) { mutableStateOf(current.genres) }
    var artists by remember(current) { mutableStateOf(current.artists) }
    var started by rememberSaveable { mutableStateOf(onCancel != null) }
    // 0 = genres, 1 = artists, 2 = optional demographics. Welcome sits before page 0.
    var page by rememberSaveable { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val genresAvailable = listOf("Pop", "R&B", "Hip-Hop", "Rock", "Indie", "K-Pop", "Jazz", "Electronic", "Dangdut", "Classical")
    val ctx = LocalContext.current

    if (!started) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                androidx.compose.ui.res.painterResource(dev.loom.R.drawable.ic_launcher_foreground),
                contentDescription = "Loom",
                modifier = Modifier.size(104.dp),
            )
            Text("Loom", style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(28.dp))
            Button(onClick = { started = true }, modifier = Modifier.fillMaxWidth()) { Text("Let’s start") }
            Spacer(Modifier.height(14.dp))
            Text(
                "Developed by Rizqy",
                modifier = Modifier.clickable {
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://rizqymaulanahakim.my.id"))) }
                },
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }

    // Page 2 is the artist grid; ask for suggestions the moment genres are known.
    LaunchedEffect(page, genres) {
        if (page == 1) onSuggestArtists(genres)
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onCancel != null) IconButton(onClick = onCancel) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.weight(1f))
            Text("${page + 1}/3", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(4.dp))
        // Progress dots: the whole flow is visible, so a page never feels like a dead end.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(3) { i ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            if (i <= page) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
                        ),
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        Box(Modifier.weight(1f)) {
            when (page) {
                0 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { BrandHeader("Pick genres", "Choose at least one. This shapes For You.") }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            genresAvailable.forEach { value ->
                                Chip(value, value in genres, onClick = { genres = if (value in genres) genres - value else genres + value })
                            }
                        }
                    }
                }
                1 -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { BrandHeader("Pick artists", "Recommended from your genres, or search your own.") }
                    if (state.artistSuggestions.isNotEmpty()) item {
                        Text("Recommended", style = MaterialTheme.typography.titleSmall)
                    }
                    if (state.artistSuggestions.isNotEmpty()) item {
                        ArtistGrid(
                            tracks = state.artistSuggestions,
                            selected = artists,
                            onToggle = { name -> artists = if (name in artists) artists - name else artists + name },
                        )
                    }
                    item {
                        OutlinedTextField(
                            value = state.artistSearch,
                            onValueChange = onSearchArtists,
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("Search artists") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                        )
                    }
                    item {
                        if (state.artistSearching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else if (state.artistSearch.isNotBlank()) ArtistGrid(
                            tracks = state.artistResults,
                            selected = artists,
                            onToggle = { name -> artists = if (name in artists) artists - name else artists + name },
                        )
                    }
                    if (artists.isNotEmpty()) item {
                        Text("Selected: ${artists.joinToString(", ")}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { BrandHeader("About you", "Optional. Skipping changes nothing.") }
                    item { Text("Gender · optional", style = MaterialTheme.typography.titleSmall) }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Woman", "Man", "Non-binary", "Prefer not to say").forEach { value ->
                                Chip(value, gender == value, onClick = { gender = if (gender == value) "" else value })
                            }
                        }
                    }
                    item { Text("Age range · optional", style = MaterialTheme.typography.titleSmall) }
                    item {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Under 18", "18–24", "25–34", "35–44", "45–54", "55+").forEach { value ->
                                Chip(value, age == value, onClick = { age = if (age == value) "" else value })
                            }
                        }
                    }
                    item {
                        Text(
                            "Genres and artists drive recommendations. Gender and age stay on this device and are never sent to YouTube Music, which has no such parameter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (page > 0) OutlinedButton(onClick = { page -= 1 }, modifier = Modifier.weight(1f)) { Text("Back") }
            Button(
                onClick = {
                    when (page) {
                        0 -> if (genres.isEmpty()) error = "Pick at least one genre." else { error = null; page = 1 }
                        1 -> if (artists.isEmpty()) error = "Pick at least one artist." else { error = null; page = 2 }
                        else -> onSave(dev.loom.core.MusicProfile(gender.ifBlank { null }, age.ifBlank { null }, genres, artists))
                    }
                },
                modifier = Modifier.weight(if (page > 0) 1f else 2f),
            ) { Text(if (page < 2) "Continue" else "Finish") }
        }
    }
}

/** Artist chips with artwork: a wall of names reads as a list, covers read as artists. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ArtistGrid(tracks: List<Track>, selected: List<String>, onToggle: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tracks.forEach { track ->
            val name = track.artist.ifBlank { track.title }
            if (name.isBlank()) return@forEach
            val on = name in selected
            Column(
                Modifier
                    .width(88.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onToggle(name) }
                    .padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    if (track.art.isNotBlank()) AsyncImage(
                        model = track.art,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    ) else Icon(Icons.Rounded.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (on) Box(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = MaterialTheme.colorScheme.onPrimary) }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    name,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** Settings sections. Lyrics is its own tab because it now has real options, not one switch. */
private val SettingsTabs = listOf("Personalize", "Display", "Playback", "Lyrics")

@Composable
private fun SettingsScreen(vm: LoomViewModel, theme: ThemeState, state: UiState) {
    if (state.editingProfile) {
        OnboardingScreen(state, vm::searchArtists, vm::saveProfile, vm::cancelProfileEdit, vm::loadArtistSuggestions)
        return
    }
    var resetProfile by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    if (resetProfile) AlertDialog(
        onDismissRequest = { resetProfile = false },
        title = { Text("Reset music profile?") },
        text = { Text("Only your selected genres, artists and optional demographics will be cleared. Listening history and library stay intact.") },
        confirmButton = { TextButton(onClick = { vm.restartOnboarding(); resetProfile = false }) { Text("Reset profile") } },
        dismissButton = { TextButton(onClick = { resetProfile = false }) { Text("Cancel") } },
    )
    Column(Modifier.fillMaxSize()) {
        BrandHeader("Settings", "Personalize, display and playback")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SettingsTabs) { label ->
                Chip(label, tab == SettingsTabs.indexOf(label), onClick = { tab = SettingsTabs.indexOf(label) })
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(contentPadding = PaddingValues(bottom = 190.dp)) {
            when (tab) {
                0 -> {
                    item { Caption("Music preferences") }
                    item {
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.editProfile() }.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Genres and artists", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${state.profile.genres.size} genres · ${state.profile.artists.size} artists · stored on this device",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Edit personalization")
                        }
                    }
                    item {
                        TextButton(onClick = { resetProfile = true }, modifier = Modifier.padding(horizontal = 12.dp)) {
                            Text("Restart profile setup")
                        }
                    }
                }
                1 -> {
                    item { Caption("Mode") }
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Mode.entries.forEach { m ->
                                Chip(m.name.lowercase().replaceFirstChar { it.uppercase() }, theme.mode == m, onClick = { vm.setMode(m) })
                            }
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                    item { Caption("Floating island") }
                    item { IslandSwitch(vm) }
                }
                2 -> {
                    item { Caption("Audio quality") }
                    item { QualityPicker(state.audioQuality, vm::setAudioQuality) }
                    item { Spacer(Modifier.height(20.dp)) }
                    item { Caption("Equalizer") }
                    item {
                        Row(
                            Modifier.fillMaxWidth().clickable { vm.openEq() }.padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Faders and presets", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${state.eq} · ${dev.loom.player.Eq.bands.size} bands",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Open equalizer")
                        }
                    }
                    item { Spacer(Modifier.height(24.dp)) }
                    item {
                        Text(
                            "Spotify tracks are matched to the same recording on YouTube Music and play in full; " +
                                "the 30-second preview is only the fallback when no match is found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
                3 -> {
                    item { Caption("Lyric page") }
                    item {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            listOf(
                                "scroll" to "Penuh" to "Lirik selebar layar, satu baris menyala.",
                                "split" to "Terbagi" to "Info lagu dan bitrate di kiri, lirik di kanan.",
                            ).forEach { (pair, body) ->
                                val (value, label) = pair
                                val sel = state.lyricLayout == value
                                Row(
                                    Modifier.fillMaxWidth().clickable { vm.setLyricLayout(value) }
                                        .padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = sel, onClick = { vm.setLyricLayout(value) })
                                    Column(Modifier.weight(1f).padding(start = 4.dp)) {
                                        Text(label, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            body,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item { Caption("Bitrate") }
                    item {
                        // The lyric page shows the bitrate of the stream actually playing, so the
                        // only setting that can change it is the stream cap.
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Text(
                                "Angka di halaman lirik diambil dari stream yang sedang diputar. " +
                                    "Batas kualitas di bawah ini yang menentukan angkanya.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(8.dp))
                            QualityPicker(state.audioQuality, vm::setAudioQuality)
                        }
                    }
                    item { Caption("Intro") }
                    item {
                        Text(
                            "Lagu yang dibuka dengan percakapan sering punya timestamp lirik yang " +
                                "tidak cocok. Pakai geser lirik di halaman lirik (-0.5s / +0.5s) untuk " +
                                "menyamakan, dan offset itu tersimpan per lagu.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandSwitch(vm: LoomViewModel) {
    val ctx = LocalContext.current
    val granted = remember { android.provider.Settings.canDrawOverlays(ctx) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Show over other apps", style = MaterialTheme.typography.titleSmall)
            Text(
                if (granted) "Granted. Tap the island to open lyrics."
                else "Needs the draw-over-apps permission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = vm.islandOn && granted,
            onCheckedChange = { on ->
                if (granted) {
                    vm.islandOn = on
                } else {
                    // Only the system can grant this; send the user to the right page.
                    runCatching {
                        ctx.startActivity(
                            android.content.Intent(
                                android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                android.net.Uri.parse("package:" + ctx.packageName),
                            )
                        )
                    }
                }
            },
        )
    }
}

/** Quality cap in kbps. 0 keeps whatever the provider considers best. */
@Composable
private fun QualityPicker(selected: Int, onPick: (Int) -> Unit) {
    val options = listOf(0 to "Auto", 128 to "128 kbps", 192 to "192 kbps", 256 to "256 kbps", 320 to "320 kbps")
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { (kbps, label) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onPick(kbps) }
                    .padding(vertical = 12.dp, horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = selected == kbps, onClick = { onPick(kbps) })
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    if (kbps == 0) Text(
                        "Highest the provider offers",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun BrandHeader(title: String, subtitle: String) {
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp)) {
        Text(title, style = MaterialTheme.typography.displaySmall)
        Text(
            subtitle,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Same unit switch as the download notification, so both readouts agree. */
private fun sizeText(b: Long): String = when {
    b >= 1_048_576 -> String.format(java.util.Locale.US, "%.1f MB", b / 1048576.0)
    b >= 1024 -> "${b / 1024} KB"
    else -> "$b B"
}

@Composable
private fun Caption(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, bottom = 10.dp),
    )
}

@Composable
private fun CenterSpinner() {
    Box(Modifier.fillMaxWidth().padding(vertical = 60.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 2.dp)
    }
}
