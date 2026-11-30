package dev.loom.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.loom.core.LyricLine
import dev.loom.core.Source
import dev.loom.core.Track
import dev.loom.theme.LoomTheme
import dev.loom.theme.Mode
import dev.loom.theme.ThemeState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File

/**
 * Renders the screens that changed this round. Robolectric's NATIVE graphics mode runs real
 * Skia, so these are actual rasterisations of the Compose tree.
 *
 * The view hierarchy is drawn into a Bitmap directly: captureToImage() blocks on the Compose
 * test clock and Haze asks for a new frame every frame, so idle is never reached.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class ScreenShotsTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun shoot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            LoomTheme(ThemeState()) {
                Box(Modifier.fillMaxSize().background(Color.White)) { content() }
            }
        }
        capture(name)
    }

    private fun capture(name: String) {
        repeat(6) {
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
        }
        val view = compose.activity.window.decorView
        val bmp = Bitmap.createBitmap(
            view.width.coerceAtLeast(1),
            view.height.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        ShadowLooper.idleMainLooper()
        view.draw(Canvas(bmp))
        val out = File("build/screenshots").apply { mkdirs() }.resolve("$name.png")
        out.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("SHOT ${out.absolutePath} ${bmp.width}x${bmp.height}")
    }

    private val track = Track("dQw4w9WgXcQ", "Satu Bulan", "Bernadya", "", Source.YT_MUSIC, 200_000)

    @Test
    fun onboardingGenres() {
        compose.setContent {
            LoomTheme(ThemeState()) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    OnboardingScreen(UiState(), {}, {}, null)
                }
            }
        }
        compose.onNodeWithText("Let’s start").performClick()
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        Thread.sleep(400)
        capture("onboarding-genres")
    }

    @Test
    fun onboardingArtists() {
        compose.setContent {
            LoomTheme(ThemeState()) {
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    OnboardingScreen(
                        UiState(
                            profile = dev.loom.core.MusicProfile(genres = listOf("Pop", "Indie")),
                            artistSuggestions = listOf(
                                track,
                                Track("2", "Wildflower", "Billie Eilish", "", Source.YT_MUSIC),
                                Track("3", "La La Lost You", "NIKI", "", Source.YT_MUSIC),
                            ),
                        ),
                        {}, {}, null,
                    )
                }
            }
        }
        // Welcome → page 0 → page 1: drive it like a user instead of poking internal state.
        compose.onNodeWithText("Let’s start").performClick()
        compose.onNodeWithText("Pop").performClick()
        compose.onNodeWithText("Continue").performClick()
        // The page swap is animated; idle before capturing or the frame is the old page.
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        Thread.sleep(400)
        capture("onboarding-artists")
    }

    @Test
    fun eqFloatingDialog() {
        // A Dialog is a separate window, so the decorView never contains it. Render the body
        // inside the activity instead: this checks the layout, which is what the shot is for.
        compose.setContent {
            LoomTheme(ThemeState()) {
                Box(Modifier.fillMaxSize().background(Color(0xFF101014))) {
                    EqDialogBody(
                        gains = dev.loom.player.Eq.presets.getValue("Bass").toList(),
                        preset = "Bass",
                        onGains = {},
                        onPreset = {},
                        onDismiss = {},
                    )
                }
            }
        }
        capture("eq-dialog")
    }

    @Test
    fun onboardingProfileForm() = shoot("onboarding-profile") {
        OnboardingScreen(UiState(artistSearch = "NIKI", artistResults = listOf(track)), {}, {}, {})
    }

    /**
     * Drives a real swipe: the pager must follow the finger and land on the next tab. Captured
     * mid-drag so the knob position is visible, not just the final state.
     */
    @Test
    fun swipeFromHomeToSearch() {
        var settled = -1
        compose.setContent {
            LoomTheme(ThemeState()) {
                val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = 2) { Tab.entries.size }
                val scope = androidx.compose.runtime.rememberCoroutineScope()
                settled = pager.settledPage
                Box(Modifier.fillMaxSize().background(Color.White)) {
                    androidx.compose.foundation.pager.HorizontalPager(state = pager) { i ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(Tab.entries[i].label, style = MaterialTheme.typography.headlineMedium)
                        }
                    }
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        FloatingNav(
                            Tab.entries[pager.currentPage],
                            HazeState(),
                            swipe = pager.currentPage + pager.currentPageOffsetFraction,
                        ) { t -> scope.launch { pager.animateScrollToPage(Tab.entries.indexOf(t)) } }
                    }
                }
            }
        }
        // Start on Home (index 2), swipe left: the pager must settle on Search (index 3).
        compose.onRoot().performTouchInput { swipeLeft() }
        compose.waitForIdle()
        ShadowLooper.idleMainLooper()
        Thread.sleep(400)
        capture("swipe-home-to-search")
        assertEquals("swipe left from Home must settle on Search", 3, compose.runOnIdle { settled })
    }

    @Test
    fun navDetached() = shoot("nav-detached") {
        val haze = HazeState()
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            Box(Modifier.fillMaxSize().background(Color(0xFFEAF2FF)))
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                FloatingNav(Tab.FOR_YOU, haze) {}
            }
        }
    }

    @Test
    fun pillWithProgress() = shoot("pill-progress") {
        val haze = HazeState()
        Box(Modifier.fillMaxSize().hazeSource(haze)) {
            Box(Modifier.fillMaxSize().background(Color(0xFFEAF2FF)))
            Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                NowPlayingPill(
                    state = UiState(queue = listOf(track), index = 0, playing = true),
                    haze = haze,
                    progress = 0.42f,
                    onToggle = {},
                    onSkip = {},
                    onClick = {},
                )
            }
        }
    }

    @Test
    fun lyricsPage() = shoot("lyrics") {
        LyricsScreen(
            track = track,
            lines = listOf(
                LyricLine(0.0, "Belum ada satu bulan"),
                LyricLine(4.2, "Ku yakin masih ada sisa wangiku"),
                LyricLine(9.1, "Namun kau tampak baik saja"),
                LyricLine(13.4, "Bahkan senyummu lebih lepas"),
                LyricLine(18.0, "Sedang aku di sini hampir gila"),
            ),
            plain = null,
            positionMs = 9_500,
            durationMs = 200_000,
            playing = true,
            onClose = {},
            onToggle = {},
            onSkip = {},
        )
    }

    /** Grey row placeholders in the final row geometry, shown while a collection loads. */
    @Test
    fun skeletonDetail() = shoot("skeleton") {
        Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
            Text(
                "Kompilasi Lagu Pop",
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
            )
            TrackSkeleton()
        }
    }

    /** Home with ranked track rows before the card shelves. */
    @Test
    fun homeWithTrackRows() = shoot("home-tracks") {
        val rows = List(6) { i ->
            Track("v$i", "Lagu Contoh ${i + 1}", "Artis ${i + 1}", "", Source.YT_MUSIC, 200_000)
        }
        LazyColumn(Modifier.fillMaxSize().padding(top = 20.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Mix lagu", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    Text("Putar semua", color = MaterialTheme.colorScheme.primary)
                }
            }
            itemsIndexed(rows) { i, t ->
                NumberedTrackRow(i + 1, t, false, onPlay = {}, onLike = {}, onMenu = {})
            }
        }
    }

    /** The three-dot action sheet. */
    @Test
    fun trackActionsSheet() = shoot("actions-sheet") {
        TrackActionsBody(
            track = Track("v1", "Negoro Angin", "Denny Caknan", "", Source.YT_MUSIC, 200_000),
            liked = false,
            playlists = listOf("Favorit", "Nostalgia"),
            onDismiss = {},
            onPlayNext = {},
            onQueue = {},
            onLike = {},
            onSaveTo = {},
            onCreate = {},
            onShare = {},
            onArtist = {},
            onDownload = {},
        )
    }

    /** A user playlist page: mosaic cover, name, count, play button, ranked rows. */
    @Test
    fun localPlaylistPage() = shoot("playlist-page") {
        val rows = List(5) { i ->
            Track("v$i", "Lagu ${i + 1}", "Artis ${i + 1}", "", Source.YT_MUSIC, 200_000)
        }
        Column(Modifier.fillMaxSize().padding(top = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                MosaicCover(rows, 104.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text("Latihan", style = MaterialTheme.typography.headlineMedium)
                    Text("5 lagu", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            rows.forEachIndexed { i, t ->
                NumberedTrackRow(i + 1, t, false, onPlay = {}, onLike = {}, onMenu = {}, onRemove = {})
            }
        }
    }

    /** The rebuilt player: output chip, artwork backdrop, waveform seek, five controls. */
    @Test
    fun playerWaveformSheet() {
        // Peaks are supplied directly: this checks the layout, not the decoder.
        val peaks = FloatArray(64) { i ->
            val t = i / 63f
            (0.35f + 0.55f * kotlin.math.abs(kotlin.math.sin(t * 9f))).coerceIn(0.1f, 1f)
        }
        compose.setContent {
            LoomTheme(ThemeState()) {
                NowPlayingSheet(
                    state = UiState(
                        queue = listOf(track),
                        index = 0,
                        playing = true,
                        peaks = peaks,
                        artAccent = android.graphics.Color.rgb(232, 150, 190),
                    ),
                    lyrics = null,
                    playlists = emptyList(),
                    positionMs = 74_000,
                    durationMs = 179_000,
                    liked = true,
                    shuffle = false,
                    repeat = RepeatMode.ALL,
                    eq = "Flat",
                    onShuffle = {},
                    onRepeatMode = {},
                    onArtReady = { _, _ -> },
                    onLyrics = {},
                    onClose = {},
                    onToggle = {},
                    onSkip = {},
                    onSeek = {},
                    onSeekBy = {},
                    onLike = {},
                    onLikeTrack = {},
                    onPlayTrack = {},
                    onAddToPlaylist = {},
                    onCreatePlaylist = {},
                    onMore = {},
                )
            }
        }
        capture("player-waveform")
    }

    /** The download tab while a queue runs: live bar plus the cancel button. */
    @Test
    fun downloadsRunning() {
        compose.setContent {
            LoomTheme(ThemeState()) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface).padding(top = 24.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Unduhan", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(12.dp))
                    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Satu Bulan", style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.weight(1f))
                            TextButton(onClick = {}) { Text("Batal") }
                        }
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { 0.42f },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "42% · 1,2 MB / 2,9 MB · 320 KB/s · sisa 5 dtk",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    SectionTitle("Latihan", 2)
                    listOf("Satu Bulan" to 3_100_000L, "Rumah" to 2_800_000L).forEach { (n, b) ->
                        DownloadedRow(
                            f = dev.loom.core.Downloaded(
                                uri = android.net.Uri.parse("x://$n"),
                                name = "$n.m4a",
                                sizeBytes = b,
                                folder = "Latihan",
                            ),
                            onPlay = {},
                            onRemove = {},
                        )
                    }
                }
            }
        }
        capture("downloads-running")
    }

    /** The default theme must actually be light: a light surface with a blue accent. */
    @Test
    fun defaultThemeIsLightBlue() {
        val s = ThemeState()
        assertTrue("default mode must be light", s.mode == Mode.LIGHT)
        assertTrue("default accent must be blue", s.palette.label == "Cobalt")
    }

    /** The player's single three-dot entry, plus the extras it now carries. */
    @Test
    fun actionsSheetWithPlayerExtras() = shoot("actions-sheet-player") {
        TrackActionsBody(
            track = track,
            liked = true,
            playlists = listOf("Favorit"),
            onDismiss = {},
            onPlayNext = {},
            onQueue = {},
            onLike = {},
            onSaveTo = {},
            onCreate = {},
            onShare = {},
            onArtist = {},
            onDownload = {},
            player = PlayerActions(
                shuffle = true,
                repeat = false,
                eq = "Bass",
                onShuffle = {},
                onRepeat = {},
                onEq = {},
            ),
        )
    }

    /** Live download row: percent, bytes, speed and the estimate on one line. */
    @Test
    fun downloadProgressRow() = shoot("download-live") {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Text("Negoro Angin", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            androidx.compose.material3.LinearProgressIndicator(
                progress = { 0.42f },
                modifier = Modifier.fillMaxWidth().height(6.dp),
            )
            Spacer(Modifier.height(6.dp))
            Text("42% · 1.9 MB / 4.5 MB · 820 KB/s · sisa 4 dtk", style = MaterialTheme.typography.bodySmall)
        }
    }

    /** The feed rhythm: a track shelf must draw rows, a playlist shelf must draw covers. */
    @Test
    fun feedAlternatesShapes() = shoot("feed-alternating") {
        Column(Modifier.fillMaxSize()) {
            ShelfRow(
                title = "Trending sekarang",
                kind = "tracks",
                onOpen = {},
                items = List(4) { i ->
                    dev.loom.core.Collection(
                        id = "v$i",
                        params = "",
                        title = "Lagu ${i + 1}",
                        subtitle = "Artis ${i + 1} · 143 jt pemutaran",
                        art = "",
                        kind = "track",
                    )
                },
            )
            ShelfRow(
                title = "Playlist trending komunitas",
                kind = "playlists",
                onOpen = {},
                items = List(4) { i ->
                    dev.loom.core.Collection(
                        id = "VL$i",
                        params = "",
                        title = "Playlist ${i + 1}",
                        subtitle = "Komunitas",
                        art = "",
                        kind = "playlist",
                    )
                },
            )
        }
    }

    /** Genre rows must show a grey skeleton while the sources answer, not an empty page. */
    @Test
    fun genreLoadingSkeleton() = shoot("genre-skeleton") {
        Column(Modifier.fillMaxSize()) {
            Text("Dangdut", style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(20.dp))
            TrackSkeleton()
        }
    }

    /** The save picker: one search box, a short list, and a way to create. */
    @Test
    fun saveToPlaylistPicker() = shoot("save-to-playlist") {
        SaveToPlaylistSheet(
            track = track,
            playlists = listOf("Rain + Feels", "Dangdut Koplo", "Kerja Fokus"),
            onDismiss = {},
            onPick = {},
            onCreate = {},
        )
    }

    /** A pinned icon must read at 60dp without any artwork behind it. */
    @Test
    fun playlistIconCover() = shoot("playlist-icon") {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            listOf("chill", "fire", "night").forEach { name ->
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    dev.loom.ui.MosaicCover(emptyList(), 60.dp, name)
                    Spacer(Modifier.width(14.dp))
                    Text(name, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

    /** The Library tab, to see where the download and like controls actually sit. */
    @Test
    fun libraryLikedAndDownloads() = shoot("library-liked") {
        LazyColumn {
            item { BrandHeaderPreview() }
            listOf("Satu Bulan", "Rumah", "What If I Call").forEach { n ->
                item {
                    TrackRow(
                        t = Track(n, "Bernadya", "", "", Source.YT_MUSIC),
                        selected = n == "Rumah",
                        liked = n == "Satu Bulan",
                        onLike = {},
                    ) {}
                }
            }
            item { Spacer(Modifier.height(10.dp)) }
            item { SectionTitle("Latihan", 1) }
            item {
                DownloadedRow(
                    f = dev.loom.core.Downloaded(
                        uri = android.net.Uri.parse("x://s"),
                        name = "Satu Bulan.m4a",
                        sizeBytes = 3_100_000L,
                        folder = "Latihan",
                    ),
                    onPlay = {},
                    onRemove = {},
                )
            }
        }
    }

    @Composable
    private fun BrandHeaderPreview() {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 12.dp)) {
            Text("Library", style = MaterialTheme.typography.displaySmall)
            Text(
                "Yours, kept on this device",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
