package dev.loom.player

import android.content.Intent
import android.os.Bundle
import androidx.media3.session.CommandButton
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dev.loom.R
import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.loom.core.Music
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Chrome UA: googlevideo and SoundCloud CDN both reject the ExoPlayer default. */
private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
    "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"


class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var island: IslandOverlay? = null
    private val islandScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    /**
     * The last item that actually began playing. An error is the only reason to jump back here:
     * Media3 may already have moved to a neighbouring item when the failure lands, and returning
     * the user to a song they never chose is worse than stopping.
     */
    @Volatile
    private var stableIndex: Int = -1

    private var lyricsJob: kotlinx.coroutines.Job? = null

    /**
     * Writes the playing item's position into the saved queue, but only when the queue on disk is
     * the same one the player is walking. Otherwise a stale index would point into a different list.
     */
    private fun persistIndex() {
        val p = session?.player ?: return
        val item = p.currentMediaItem ?: return
        val track = Music.trackOfUri(item.localConfiguration?.uri?.toString() ?: return) ?: return
        val store = dev.loom.core.Store(this)
        val saved = store.queue
        val idx = saved.indexOfFirst { it.id == track.id && it.source == track.source }
        if (idx >= 0) store.saveQueue(saved, idx)
    }
    private var lyricsTrackId: String? = null
    private var sleepTimerJob: kotlinx.coroutines.Job? = null

    private fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        sleepTimerEnd.set(0L)
        if (minutes == 0) {
            sleepTimerEnd.set(0L)
            return
        }
        val delayMs = SleepTimer.delayMs(minutes) ?: return
        val end = android.os.SystemClock.elapsedRealtime() + delayMs
        sleepTimerEnd.set(end)
        sleepTimerJob = islandScope.launch {
            kotlinx.coroutines.delay(delayMs)
            SleepTimer.expireIfCurrent(sleepTimerEnd, end) {
                // Stop this item in place: expiry must not trigger the queue's next-track behavior.
                session?.player?.pause()
                syncIsland()
            }
            if (sleepTimerEnd.get() == 0L) sleepTimerJob = null
        }
    }

    fun sleepTimerRemainingMs(): Long =
        (sleepTimerEnd.get() - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)

    fun sleepTimerEndElapsedMs(): Long = sleepTimerEnd.get()

    /**
     * Mirrors the player into the floating island. One listener, so the island can never drift
     * from what is actually playing; it is only created while the overlay permission is granted.
     */
    private val islandListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = syncIsland()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            // Only a real transition counts; the failure path sets this back deliberately.
            if (mediaItem != null) {
                stableIndex = session?.player?.currentMediaItemIndex ?: stableIndex
                // The queue index lives in Store, but the only writer used to be the ViewModel's
                // listener — dead once the app is closed. Prev/next from the island then moved
                // playback while the saved index stayed behind, so reopening the app showed the
                // song that was playing before. The service owns playback; it writes the index.
                persistIndex()
            }
            syncIsland()
        }
        override fun onPlaybackStateChanged(playbackState: Int) = syncIsland()

        /**
         * A track that cannot be resolved makes Media3 skip to the next item when repeat or
         * shuffle is on, which looked like the app jumping to a different song on its own.
         * Rewind to the item that was really playing and stop there.
         */
        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
            val p = session?.player ?: return
            p.pause()
            val back = stableIndex
            if (back >= 0 && back != p.currentMediaItemIndex) p.seekTo(back, 0L)
            android.util.Log.e("LoomPlayback", "Playback failed: ${error.errorCodeName}", error)
            Playback.reportPlaybackFailure(error.errorCodeName)
            syncIsland()
        }
        override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
            val p = session?.player ?: return
            // Same source the island reads: the resolved stream first, decoder metadata second.
            island?.updateBitrate(streamBitrate(p))
        }
    }

    /**
     * The island leaves the screen when nothing is playing. A pause gets a grace period, so
     * pausing to read a message does not snatch it away, but it never lingers as clutter.
     */
    private var idleJob: kotlinx.coroutines.Job? = null

    private fun scheduleIdleHide(paused: Boolean) {
        idleJob?.cancel()
        if (!paused) return
        idleJob = islandScope.launch {
            kotlinx.coroutines.delay(IDLE_HIDE_MS)
            // Re-check: the user may have pressed play during the wait. Buffering is still
            // playback — a slow network must not make the island vanish mid-track.
            val p = session?.player
            if (p?.isPlaying != true && p?.playbackState != androidx.media3.common.Player.STATE_BUFFERING) {
                island?.hide()
            }
        }
    }

    private fun syncIsland() {
        val p = session?.player ?: return
        // The permission can be granted after the service started, and the switch lives in
        // Settings, so both are checked here rather than once in onCreate.
        // Also hidden while Loom is in front: the in-app pill already covers now-playing there.
        if (!dev.loom.core.Store(this).islandOn ||
            !android.provider.Settings.canDrawOverlays(this) ||
            dev.loom.LoomApp.Foreground.visible
        ) {
            island?.hide()
            return
        }
        val overlay = island ?: IslandOverlay(
            this,
            live = {
                (session?.player?.currentPosition ?: 0L).coerceAtLeast(0L) to
                    (session?.player?.duration ?: 0L).coerceAtLeast(0L)
            },
            accentOf = { accentFor() },
            coverOf = { coverOf()?.bitmap },
            shuffled = { session?.player?.shuffleModeEnabled == true },
            modeOf = {
                when (session?.player?.repeatMode) {
                    androidx.media3.common.Player.REPEAT_MODE_ALL -> 1
                    androidx.media3.common.Player.REPEAT_MODE_ONE -> 2
                    else -> 0
                }
            },
        ).also { island = it }
        val item = p.currentMediaItem
        if (item == null) {
            overlay.hide()
            return
        }
        val meta = item.mediaMetadata
        // The source lives in the item's loom:// URI, not in the media id; guessing YT_MUSIC
        // mislabelled every Spotify and SoundCloud track.
        val uri = item.localConfiguration?.uri?.toString().orEmpty()
        val track = dev.loom.core.Track(
            id = item.mediaId,
            source = dev.loom.core.Music.trackOfUri(uri)?.source ?: dev.loom.core.Source.YT_MUSIC,
            title = meta.title?.toString().orEmpty(),
            artist = meta.artist?.toString().orEmpty(),
            art = meta.artworkUri?.toString().orEmpty(),
        )
        overlay.show(
            track,
            p.isPlaying,
            p.currentPosition.coerceAtLeast(0L),
            p.duration.coerceAtLeast(0L),
        )
        overlay.updateBitrate(streamBitrate(p))
        scheduleIdleHide(paused = !p.isPlaying)
        if (lyricsTrackId != track.id) {
            lyricsTrackId = track.id
            lyricsJob?.cancel()
            overlay.updateLyrics(emptyList())
            lyricsJob = islandScope.launch {
                val lines = withContext(Dispatchers.IO) {
                    runCatching { Music.lyrics(track).second }.getOrDefault(emptyList())
                }
                if (session?.player?.currentMediaItem?.mediaId == track.id) island?.updateLyrics(lines)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        // Tapping the notification body (not the buttons, which keep their own commands) must land
        // in the app on the current track, not on whatever tab was last open.
        val open = android.app.PendingIntent.getActivity(
            this,
            0,
            android.content.Intent(this, dev.loom.MainActivity::class.java)
                .setAction(dev.loom.MainActivity.ACTION_OPEN_PLAYER)
                .addFlags(android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        session = MediaSession.Builder(this, buildPlayer(this))
            .setSessionActivity(open)
            // The notification's -10s/+10s buttons are custom commands, because the standard
            // media layout only offers prev/play/next. Sent as a relative seek in milliseconds.
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                ): MediaSession.ConnectionResult {
                    val buttons = mediaButtons()
                    val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon()
                        .addSessionCommands(
                            listOf(
                                SessionCommand(ACTION_REPEAT_CYCLE, Bundle.EMPTY),
                                SessionCommand(ACTION_SHUFFLE, Bundle.EMPTY),
                                SessionCommand(ACTION_SLEEP_TIMER, Bundle.EMPTY),
                            ),
                        )
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(commands)
                        .setMediaButtonPreferences(buttons)
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle,
                ): ListenableFuture<SessionResult> {
                    val p = session.player
                    when (customCommand.customAction) {
                        ACTION_REPEAT_CYCLE -> p.repeatMode = nextRepeatMode(p.repeatMode)
                        ACTION_SHUFFLE -> p.shuffleModeEnabled = !p.shuffleModeEnabled
                        ACTION_SLEEP_TIMER -> {
                            val minutes = args.getInt(EXTRA_MINUTES, 0)
                            setSleepTimer(minutes)
                        }
                        else -> return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED),
                        )
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
        session?.player?.addListener(islandListener)
        // RECEIVER_NOT_EXPORTED only exists from API 33; on 26-32 the two-arg overload keeps the
        // receiver private to this app anyway, since these actions are never broadcast publicly.
        val filter = islandFilter()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(islandReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(islandReceiver, filter)
        }
        // The EQ needs a live audio session id, which only ExoPlayer itself exposes.
        session?.player?.let { p ->
            p.addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying) (p as? ExoPlayer)?.audioSessionId?.takeIf { it != 0 }?.let(Eq::bind)
                }
            })
        }
    }

    /** Cached per artwork URL: the island repaints four times a second and must not re-decode. */
    private class Cover(val color: Int, val bitmap: android.graphics.Bitmap?)
    private val covers = java.util.concurrent.ConcurrentHashMap<String, Cover>()
    private val loadingCovers = java.util.Collections.newSetFromMap(
        java.util.concurrent.ConcurrentHashMap<String, Boolean>(),
    )

    /**
     * The most vivid colour in the current cover, so the island's background and progress line
     * follow the poster the way the reference does. Read from cache only on the tick; the decode
     * happens once, off the main thread.
     */
    private fun accentFor(): Int = coverOf()?.color ?: 0

    /** The current cover, or null while it is still being read. */
    private fun coverOf(): Cover? {
        val art = (session?.player?.currentMediaItem?.mediaMetadata?.artworkUri?.toString())
            ?.takeIf { it.isNotBlank() } ?: return null
        covers[art]?.let { return it }
        if (!loadingCovers.add(art)) return null
        islandScope.launch {
            val bmp = withContext(Dispatchers.IO) {
                runCatching {
                    coil.Coil.imageLoader(this@PlaybackService).execute(
                        coil.request.ImageRequest.Builder(this@PlaybackService)
                            .data(art)
                            // Big enough to fill the card without a second fetch.
                            .size(360, 360)
                            .allowHardware(false)
                            .build(),
                    ).drawable?.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap }
                }.getOrNull()
            }
            val color = bmp?.let { dev.loom.ui.ArtAccent.of(art, it) } ?: 0
            covers[art] = Cover(color, bmp)
            syncIsland()
        }
        return null
    }

    /**
     * Buttons on the floating island arrive here. A local broadcast rather than startService: the
     * app is in the background while the island is visible, and startForegroundService would
     * demand a startForeground() within five seconds or kill the process.
     */
    private val islandReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            val p = session?.player ?: return
            when (intent.action) {
                ACTION_TOGGLE -> if (p.isPlaying) p.pause() else p.play()
                ACTION_NEXT -> p.seekToNextMediaItem()
                ACTION_PREV -> p.seekToPreviousMediaItem()
                ACTION_REPEAT_CYCLE -> p.repeatMode = nextRepeatMode(p.repeatMode)
                // Tapping the active mode turns it off, the way the in-app buttons behave.
                ACTION_REPEAT_ALL -> p.repeatMode =
                    if (p.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ALL) {
                        androidx.media3.common.Player.REPEAT_MODE_OFF
                    } else {
                        androidx.media3.common.Player.REPEAT_MODE_ALL
                    }
                ACTION_REPEAT_ONE -> p.repeatMode =
                    if (p.repeatMode == androidx.media3.common.Player.REPEAT_MODE_ONE) {
                        androidx.media3.common.Player.REPEAT_MODE_OFF
                    } else {
                        androidx.media3.common.Player.REPEAT_MODE_ONE
                    }
                // Loom left the foreground: no player event fires, so the island has to be asked.
                ACTION_SEEK -> intent.getLongExtra(EXTRA_MS, -1L)
                    .takeIf { it >= 0 }?.let { p.seekTo(it) }
                // The island has no shuffle button of its own; the app's shuffle switch owns the
                // player, and the island only reports it. See [ACTION_SHUFFLE] for the reverse.
                ACTION_SHUFFLE -> p.shuffleModeEnabled = !p.shuffleModeEnabled
                ACTION_REFRESH -> syncIsland()
            }
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        runCatching { unregisterReceiver(islandReceiver) }
        islandScope.cancel()
        sleepTimerJob?.cancel()
        sleepTimerEnd.set(0L)
        lyricsJob?.cancel()
        island?.hide()
        island = null
        session?.player?.removeListener(islandListener)
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_TOGGLE = "dev.loom.TOGGLE"
        const val ACTION_NEXT = "dev.loom.NEXT"
        const val ACTION_PREV = "dev.loom.PREV"
        const val ACTION_REPEAT_ALL = "dev.loom.REPEAT_ALL"
        /** One button cycling off -> all -> one, which is what the island now shows. */
        const val ACTION_REPEAT_CYCLE = "dev.loom.REPEAT_CYCLE"
        const val ACTION_REPEAT_ONE = "dev.loom.REPEAT_ONE"
        const val ACTION_SHUFFLE = "dev.loom.SHUFFLE"
        const val ACTION_SEEK = "dev.loom.SEEK"
        const val ACTION_REFRESH = "dev.loom.REFRESH"
        const val EXTRA_MS = "dev.loom.MS"
        const val EXTRA_MINUTES = "dev.loom.SLEEP_MINUTES"
        const val ACTION_SLEEP_TIMER = "dev.loom.SLEEP_TIMER"
        private val sleepTimerEnd = java.util.concurrent.atomic.AtomicLong(0L)
        fun sleepTimerEndElapsedMs(): Long = sleepTimerEnd.get()

        /**
         * One button has to serve three states, so each tap advances the cycle and wraps around.
         * Extracted so the wrap can be tested; a wrong step here silently loses a mode.
         */
        internal fun nextRepeatMode(current: Int): Int = when (current) {
            androidx.media3.common.Player.REPEAT_MODE_OFF ->
                androidx.media3.common.Player.REPEAT_MODE_ALL
            androidx.media3.common.Player.REPEAT_MODE_ALL ->
                androidx.media3.common.Player.REPEAT_MODE_ONE
            else -> androidx.media3.common.Player.REPEAT_MODE_OFF
        }

        /**
         * The buttons the system's media widget shows. Media button preferences replace the
         * default set wholesale, so previous and next must be listed here or the lock screen loses
         * them and only the two seek buttons remain.
         */
        internal fun mediaButtons(): List<CommandButton> = listOf(
            CommandButton.Builder()
                .setDisplayName("Sebelumnya")
                .setIconResId(R.drawable.ic_prev)
                .setPlayerCommand(androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .build(),
            CommandButton.Builder()
                .setDisplayName("Berikutnya")
                .setIconResId(R.drawable.ic_next)
                .setPlayerCommand(androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .build(),
            // Seek back/forward used to sit here. Repeat and shuffle are the two the user cannot
            // reach any other way from the lock screen, so they take the slots instead.
            CommandButton.Builder()
                .setDisplayName("Ulangi")
                .setIconResId(R.drawable.ic_repeat)
                .setSessionCommand(SessionCommand(ACTION_REPEAT_CYCLE, Bundle.EMPTY))
                .build(),
            CommandButton.Builder()
                .setDisplayName("Acak")
                .setIconResId(R.drawable.ic_shuffle)
                .setSessionCommand(SessionCommand(ACTION_SHUFFLE, Bundle.EMPTY))
                .build(),
        )

        /** Every action the island sends. A missing entry means a dead button, silently. */
        fun islandFilter(): android.content.IntentFilter = android.content.IntentFilter().apply {
            addAction(ACTION_TOGGLE)
            addAction(ACTION_NEXT)
            addAction(ACTION_PREV)
            addAction(ACTION_REPEAT_ALL)
            addAction(ACTION_REPEAT_CYCLE)
            addAction(ACTION_REPEAT_ONE)
            addAction(ACTION_SHUFFLE)
            addAction(ACTION_SEEK)
            addAction(ACTION_REFRESH)
        }

        /** Grace period after a pause before the island leaves the screen. */
        const val IDLE_HIDE_MS = 12_000L

        /**
         * Bitrate of the stream the resolver actually opened, per track id. ExoPlayer reports 0
         * for a bare progressive URL, so `currentTracks` is not a usable source for this.
         */
        private val resolvedBitrates = java.util.concurrent.ConcurrentHashMap<String, Long>()

        /** The URL and headers that actually play, kept for the waveform decode. */
        private val resolvedUrls = java.util.concurrent.ConcurrentHashMap<String, String>()
        private val resolvedHeaders = java.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()

        /** What the waveform should decode for [trackId]; null until the track has been resolved. */
        fun streamSource(trackId: String): Pair<String, Map<String, String>>? {
            val url = resolvedUrls[trackId] ?: return null
            return url to (resolvedHeaders[trackId] ?: emptyMap())
        }

        /** Last bitrate handed to the player, in kbps; 0 until something is resolved. */
        @Volatile
        var currentKbps: Int = 0
            private set

        private fun streamBitrate(p: Player): Int {
            val id = p.currentMediaItem?.mediaId
            val known = id?.let { resolvedBitrates[it] } ?: 0L
            // Fall back to whatever the decoder was told, so a track started outside our resolver
            // still shows a number instead of going blank.
            val fromTracks = p.currentTracks.groups.asSequence()
                .filter { it.type == C.TRACK_TYPE_AUDIO }
                .flatMap { g -> (0 until g.length).asSequence().map { g.getTrackFormat(it) } }
                .firstOrNull { it.bitrate > 0 }?.bitrate?.toLong() ?: 0L
            val bits = if (known > 0) known else fromTracks
            currentKbps = (bits / 1000).toInt()
            return bits.toInt()
        }

        @OptIn(UnstableApi::class)
        fun buildPlayer(ctx: Context): ExoPlayer {
            val http = DefaultHttpDataSource.Factory()
                .setUserAgent(UA)
                .setAllowCrossProtocolRedirects(true)
                .setConnectTimeoutMs(20_000)
                .setReadTimeoutMs(20_000)
            // Queue items carry no stream URL: resolving 50 tracks up front would be 50 network
            // calls and a stale URL by the time the user reaches track 40. The resolver fills in
            // the URL at the moment a track is actually opened, keyed by the item's mediaId.
            val lazy = ResolvingDataSource.Factory(DefaultDataSource.Factory(ctx, http)) { spec ->
                val track = Music.trackOfUri(spec.uri.toString()) ?: return@Factory spec
                // resolveDataSpec is synchronous and runs on the loading thread, so blocking here
                // is correct: it is the network fetch for this track and nothing else.
                val stream = runBlocking {
                    runCatching { Music.bestStream(track, dev.loom.core.Store(ctx).audioQuality * 1000L) }
                        .getOrNull()
                } ?: throw java.io.IOException("cannot resolve ${spec.uri}")
                // The island and the lyrics header read this, so it has to be the stream that
                // actually plays, not a second resolve with a different cap.
                if (stream.bitrate > 0) resolvedBitrates[track.id] = stream.bitrate
                // The waveform decodes this exact URL, so it describes the audio being heard.
                resolvedUrls[track.id] = stream.url
                val headers = if (stream.userAgent.isBlank()) emptyMap() else mapOf("User-Agent" to stream.userAgent)
                resolvedHeaders[track.id] = headers
                spec.withUri(android.net.Uri.parse(stream.url)).withRequestHeaders(headers)
            }
            return ExoPlayer.Builder(ctx)
                .setMediaSourceFactory(DefaultMediaSourceFactory(lazy))
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA)
                        .build(),
                    true,
                )
                .setHandleAudioBecomingNoisy(true)
                .build()
        }

        fun mediaItem(id: String, url: String, title: String, artist: String, art: String) =
            MediaItem.Builder()
                .setUri(url)
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .setArtworkUri(art.takeIf { it.isNotBlank() }?.let { android.net.Uri.parse(it) })
                        .build(),
                )
                .build()
    }
}
