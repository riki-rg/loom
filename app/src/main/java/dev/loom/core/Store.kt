package dev.loom.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Everything the app remembers between launches. SharedPreferences with JSON blobs: no new
 * dependency, and the payloads are small enough that a database would be overhead.
 */
data class MusicProfile(
    val gender: String? = null,
    val ageRange: String? = null,
    val genres: List<String> = emptyList(),
    val artists: List<String> = emptyList(),
)

/** A playlist cover picked from the gallery is stored as this prefix plus a file path. */
const val PLAYLIST_COVER_PREFIX = "file:"

class Store(private val ctx: Context) {
    private val p = ctx.getSharedPreferences("loom", Context.MODE_PRIVATE)

    private fun Track.toJson() = JSONObject()
        .put("id", id).put("title", title).put("artist", artist)
        .put("art", art).put("source", source.name).put("duration", durationMs)

    private fun trackOf(o: JSONObject) = Track(
        id = o.optString("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        art = o.optString("art"),
        source = runCatching { Source.valueOf(o.optString("source")) }.getOrDefault(Source.YT_MUSIC),
        durationMs = o.optLong("duration"),
    )

    private fun Collection.toJson() = JSONObject()
        .put("id", id).put("params", params).put("title", title)
        .put("subtitle", subtitle).put("art", art).put("kind", kind)

    private fun collectionOf(o: JSONObject) = Collection(
        id = o.optString("id"),
        params = o.optString("params"),
        title = o.optString("title"),
        subtitle = o.optString("subtitle"),
        art = o.optString("art"),
        kind = o.optString("kind", "playlist"),
    )

    private fun readTracks(key: String): List<Track> =
        runCatching {
            val a = JSONArray(p.getString(key, "[]"))
            (0 until a.length()).map { trackOf(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())

    private fun write(key: String, items: List<JSONObject>) =
        p.edit().putString(key, JSONArray(items).toString()).apply()

    /**
     * The chosen look. Only the mode is stored now: the palette is fixed, so there is nothing
     * else to persist.
     */
    var theme: dev.loom.theme.ThemeState
        get() = dev.loom.theme.ThemeState(
            mode = runCatching {
                dev.loom.theme.Mode.valueOf(p.getString("theme_mode", null) ?: "")
            }.getOrDefault(dev.loom.theme.Mode.DARK),
        )
        set(v) = p.edit()
            .putString("theme_mode", v.mode.name)
            .apply()

    /** User-selected profile, local to this install. Demographics are optional. */
    var profile: MusicProfile
        get() = runCatching {
            val o = JSONObject(p.getString("music_profile", "{}"))
            fun strings(key: String) = o.optJSONArray(key)?.let { a ->
                (0 until a.length()).mapNotNull { i -> a.optString(i).trim().takeIf(String::isNotEmpty) }.distinct().take(20)
            }.orEmpty()
            MusicProfile(
                gender = o.optString("gender").takeIf { it.isNotBlank() },
                ageRange = o.optString("age_range").takeIf { it.isNotBlank() },
                genres = strings("genres"),
                artists = strings("artists"),
            )
        }.getOrDefault(MusicProfile())
        set(v) {
            val o = JSONObject()
            v.gender?.takeIf { it in setOf("Woman", "Man", "Non-binary", "Prefer not to say") }?.let { o.put("gender", it) }
            v.ageRange?.takeIf { it in setOf("Under 18", "18–24", "25–34", "35–44", "45–54", "55+") }?.let { o.put("age_range", it) }
            o.put("genres", JSONArray(v.genres.map(String::trim).filter(String::isNotEmpty).distinct().take(20)))
            o.put("artists", JSONArray(v.artists.map(String::trim).filter(String::isNotEmpty).distinct().take(20)))
            p.edit().putString("music_profile", o.toString()).apply()
        }

    val profileComplete: Boolean get() = profile.genres.isNotEmpty() && profile.artists.isNotEmpty()

    var onboardingComplete: Boolean
        get() = p.getBoolean("onboarding_complete", false)
        set(v) { p.edit().putBoolean("onboarding_complete", v).apply() }

    val isFreshInstall: Boolean
        get() = runCatching {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)

    var onboardingRequired: Boolean
        get() = p.getBoolean("onboarding_required", !onboardingComplete && isFreshInstall)
        set(v) { p.edit().putBoolean("onboarding_required", v).apply() }

    init {
        restorePlaylistsIfMissing()
        if (!onboardingComplete && !isFreshInstall) onboardingComplete = true
    }

    /** Floating island over other apps. Off until the user grants the overlay permission. */
    var islandOn: Boolean
        get() = p.getBoolean("island_on", true)
        set(v) = p.edit().putBoolean("island_on", v).apply()

    /**
     * Preferred streaming quality in kbps; 0 means the best stream the provider offers.
     * A cap, not an exact match: the resolver picks the highest stream at or below it.
     */
    var audioQuality: Int
        get() = p.getInt("audio_quality", 0)
        set(v) = p.edit().putInt("audio_quality", v.coerceIn(0, 320)).apply()

    /**
     * Lyrics page layout: "scroll" is the existing full-width list, "split" puts the track facts
     * on the left, the bitrate under them, and the words on the right.
     */
    var lyricLayout: String
        get() = p.getString("lyric_layout", "scroll").orEmpty()
        set(v) = p.edit().putString("lyric_layout", v).apply()

    /**
     * Last tab the user was on. The pager restores its own page after process death, so without
     * this the two disagree and the app visibly slides back to Home on launch.
     */
    var tab: String
        get() = p.getString("tab", "HOME").orEmpty()
        set(v) = p.edit().putString("tab", v).apply()

    /** Equalizer fader gains in dB, stored as a comma list so a missing key falls back to flat. */
    var eqGains: List<Int>
        get() = p.getString("eq_gains", null)
            ?.split(',')?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == dev.loom.player.Eq.bands.size }
            ?: dev.loom.player.Eq.presets.getValue("Flat").toList()
        set(v) = p.edit().putString("eq_gains", v.joinToString(",")).apply()

    var history: List<Track>
        get() = readTracks("history")
        private set(v) = write("history", v.take(60).map { it.toJson() })

    var liked: List<Track>
        get() = readTracks("liked")
        private set(v) = write("liked", v.map { it.toJson() })

    var saved: List<Collection>
        get() = runCatching {
            val a = JSONArray(p.getString("saved", "[]"))
            (0 until a.length()).map { collectionOf(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
        private set(v) = write("saved", v.map { it.toJson() })

    val queries: List<String>
        get() = runCatching {
            val a = JSONArray(p.getString("queries", "[]"))
            (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList())

    fun addQuery(q: String) {
        p.edit().putString("queries", JSONArray((listOf(q) + queries.filter { it != q }).take(12)).toString()).apply()
    }

    fun removeQuery(q: String) {
        p.edit().putString("queries", JSONArray(queries.filter { it != q }).toString()).apply()
    }

    fun clearQueries() {
        p.edit().remove("queries").apply()
    }

    /** Newest first, no duplicate of the same track from the same source. */
    fun addHistory(t: Track) {
        history = listOf(t) + history.filterNot { it.id == t.id && it.source == t.source }
    }

    fun clearHistory(): List<Track> = history.also { history = emptyList() }

    fun restoreHistory(items: List<Track>) {
        history = items
    }

    /**
     * Tracks the user picked themselves from the Search tab. Kept apart from `history` so the
     * Search screen stops mirroring the library: autoplay must not grow this list, and it must
     * not clear when a track simply ends.
     */
    var searchPlayed: List<Track>
        get() = readTracks("search_played")
        private set(v) = write("search_played", v.take(12).map { it.toJson() })

    fun addSearchPlayed(t: Track) {
        searchPlayed = listOf(t) + searchPlayed.filterNot { it.id == t.id && it.source == t.source }
    }

    fun toggleLike(t: Track): Boolean {
        val on = liked.none { it.id == t.id && it.source == t.source }
        liked = if (on) listOf(t) + liked else liked.filterNot { it.id == t.id && it.source == t.source }
        return on
    }

    fun toggleSaved(c: Collection): Boolean {
        val on = saved.none { it.id == c.id }
        saved = if (on) listOf(c) + saved else saved.filterNot { it.id == c.id }
        return on
    }

    /** Custom playlists the user names themselves. */
    private fun playlistPreferencesJson(items: List<NamedPlaylist>): String = JSONArray(
        items.map { pl ->
            JSONObject().put("name", pl.name).put("icon", pl.icon)
                .put("tracks", JSONArray(pl.tracks.map { it.toJson() }))
        },
    ).toString()

    private fun playlistBackupJson(items: List<NamedPlaylist>): String = JSONObject()
        .put("version", 1)
        .put("playlists", JSONArray(items.map { pl ->
            JSONObject().put("name", pl.name).put("icon", pl.icon)
                .put("tracks", JSONArray(pl.tracks.map { it.toJson() }))
        }))
        .toString(2)

    private fun restorePlaylistsIfMissing() {
        if (p.contains("playlists") && playlists.isNotEmpty()) return
        val raw = Downloads.readPlaylistBackup(ctx)?.takeIf { it.length <= 2_000_000 } ?: return
        val restored = runCatching {
            val root = JSONObject(raw)
            require(root.optInt("version") == 1)
            val a = root.getJSONArray("playlists")
            (0 until minOf(a.length(), 100)).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val name = o.optString("name").trim().take(120)
                if (name.isBlank()) return@mapNotNull null
                val tracks = o.optJSONArray("tracks") ?: JSONArray()
                NamedPlaylist(name, (0 until minOf(tracks.length(), 500)).map { trackOf(tracks.getJSONObject(it)) }, o.optString("icon"))
            }
        }.getOrElse { android.util.Log.e("LoomStore", "Playlist backup restore failed", it); return }
        p.edit().putString("playlists", playlistPreferencesJson(restored)).commit()
    }

    var playlists: List<NamedPlaylist>
        get() = runCatching {
            val a = JSONArray(p.getString("playlists", "[]"))
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                val items = o.optJSONArray("tracks") ?: JSONArray()
                NamedPlaylist(
                    name = o.optString("name"),
                    tracks = (0 until items.length()).map { trackOf(items.getJSONObject(it)) },
                    icon = o.optString("icon", ""),
                )
            }
        }.getOrDefault(emptyList())
        private set(v) {
            p.edit().putString(
                "playlists",
                JSONArray(
                    v.map { pl ->
                        JSONObject()
                            .put("name", pl.name)
                            .put("icon", pl.icon)
                            .put("tracks", JSONArray(pl.tracks.map { it.toJson() }))
                    },
                ).toString(),
            ).apply()
            Downloads.savePlaylistBackup(ctx, playlistBackupJson(v))
        }

    fun createPlaylist(name: String): Boolean {
        if (name.isBlank() || playlists.any { it.name.equals(name, ignoreCase = true) }) return false
        playlists = playlists + NamedPlaylist(name.trim(), emptyList())
        return true
    }

    fun addToPlaylist(name: String, t: Track): Boolean {
        val target = playlists.firstOrNull { it.name == name } ?: return false
        if (target.tracks.any { it.id == t.id && it.source == t.source }) return false
        playlists = playlists.map { if (it.name == name) it.copy(tracks = it.tracks + t) else it }
        return true
    }

    /** Bulk add for imports: one write for the whole list instead of one per track. */
    fun addAllToPlaylist(name: String, tracks: List<Track>): Int {
        val target = playlists.firstOrNull { it.name == name } ?: return 0
        val seen = target.tracks.map { it.source.name + it.id }.toMutableSet()
        val added = tracks.filter { seen.add(it.source.name + it.id) }
        if (added.isEmpty()) return 0
        playlists = playlists.map {
            if (it.name == name) it.copy(tracks = it.tracks + added) else it
        }
        return added.size
    }

    fun removePlaylist(name: String) {
        // Deleting the playlist should not leave its picked photo orphaned on disk.
        playlists.firstOrNull { it.name == name }?.icon?.takeIf { it.startsWith(PLAYLIST_COVER_PREFIX) }
            ?.let { runCatching { java.io.File(it.removePrefix(PLAYLIST_COVER_PREFIX)).delete() } }
        playlists = playlists.filterNot { it.name == name }
    }

    /** Blank clears the icon and restores the artwork mosaic. */
    fun setPlaylistIcon(name: String, icon: String) {
        val old = playlists.firstOrNull { it.name == name }?.icon.orEmpty()
        playlists = playlists.map { if (it.name == name) it.copy(icon = icon) else it }
        // A replaced photo leaves a file behind nobody can reach again. Keep the one still in use.
        if (old.startsWith(PLAYLIST_COVER_PREFIX) && old != icon) {
            runCatching { java.io.File(old.removePrefix(PLAYLIST_COVER_PREFIX)).delete() }
        }
    }

    /**
     * Copies a picked gallery image into app storage and returns its `file:` key. The picker's
     * URI permission is temporary, so persisting the URI would leave a broken cover on restart.
     */
    fun importPlaylistPhoto(src: android.net.Uri, name: String): String? {
        val dir = java.io.File(ctx.filesDir, "playlist-covers").apply { mkdirs() }
        // Random name, not one derived from the playlist: a renamed playlist frees its old name,
        // and a new playlist taking that name would otherwise share — and later delete — the file.
        val out = java.io.File(dir, java.util.UUID.randomUUID().toString() + ".jpg")
        // Write beside the target first: opening the real file truncates the cover the playlist
        // still points at, so a failed copy would destroy a working image.
        val tmp = java.io.File(dir, out.name + ".tmp")
        val ok = runCatching {
            ctx.contentResolver.openInputStream(src)?.use { input ->
                tmp.outputStream().use { input.copyTo(it) }
            } ?: return null
            // A provider can report success while delivering nothing; an empty cover is worse
            // than no cover, because the mosaic fallback is then unreachable.
            tmp.length() > 0 && tmp.renameTo(out)
        }.getOrDefault(false)
        if (!ok) {
            tmp.delete()
            out.delete()
            return null
        }
        return PLAYLIST_COVER_PREFIX + out.absolutePath
    }

    fun renamePlaylist(old: String, new: String): Boolean {
        val clean = new.trim()
        if (clean.isBlank() || clean == old) return false
        if (playlists.any { it.name.equals(clean, ignoreCase = true) && it.name != old }) return false
        if (playlists.none { it.name == old }) return false
        playlists = playlists.map { if (it.name == old) it.copy(name = clean) else it }
        return true
    }

    fun removeFromPlaylist(name: String, t: Track): Boolean {
        val target = playlists.firstOrNull { it.name == name } ?: return false
        if (target.tracks.none { it.id == t.id && it.source == t.source }) return false
        playlists = playlists.map {
            if (it.name == name) it.copy(tracks = it.tracks.filterNot { x -> x.id == t.id && x.source == t.source })
            else it
        }
        return true
    }

    /** Weekly recommendation is computed once per ISO week and reused for the rest of it. */
    fun weekly(week: String): List<Track> = readTracks("weekly:$week")

    fun setWeekly(week: String, items: List<Track>) = write("weekly:$week", items.map { it.toJson() })

    /**
     * The queue survives a real app kill, so reopening the app shows the last track in the
     * now-playing card instead of an empty bar. Only the queue and the index — playback itself
     * is not resumed, because starting audio on launch would be a surprise.
     */
    var queue: List<Track>
        get() = readTracks("queue")
        private set(v) = write("queue", v.take(80).map { it.toJson() })

    var queueIndex: Int
        get() = p.getInt("queueIndex", -1)
        private set(v) = p.edit().putInt("queueIndex", v).apply()

    fun saveQueue(items: List<Track>, index: Int) {
        queue = items
        queueIndex = index
    }
}

/** A user-named playlist. */
/** `icon` is a name from [dev.loom.ui.PlaylistIcons]; blank means the artwork mosaic. */
data class NamedPlaylist(val name: String, val tracks: List<Track>, val icon: String = "")
