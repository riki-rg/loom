package dev.loom.core

import android.app.Application
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaylistPhotoTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun reset() {
        app.getSharedPreferences("loom", 0).edit().clear().apply()
        File(app.filesDir, "playlist-covers").deleteRecursively()
    }

    @After
    fun tearDown() = reset()

    /** A real file behind a file:// URI, so the copy path is exercised end to end. */
    private fun source(name: String = "src.jpg"): Uri {
        val f = File(app.cacheDir, name)
        f.writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        return Uri.fromFile(f)
    }

    @Test
    fun pickedPhotoIsCopiedIntoAppStorageAndKeyedWithPrefix() {
        reset()
        val store = Store(app)
        assertTrue(store.createPlaylist("Road Trip"))
        val key = store.importPlaylistPhoto(source(), "Road Trip")
        assertNotNull(key)
        assertTrue(key!!.startsWith(PLAYLIST_COVER_PREFIX))
        // The copy must outlive the picker: the source can be deleted immediately after.
        val copied = File(key.removePrefix(PLAYLIST_COVER_PREFIX))
        assertTrue(copied.exists())
        assertEquals(5L, copied.length())
        store.setPlaylistIcon("Road Trip", key)
        assertEquals(key, Store(app).playlists.single().icon)
    }

    @Test
    fun unreadableSourceReturnsNullAndLeavesNoFile() {
        reset()
        val store = Store(app)
        store.createPlaylist("Broken")
        assertNull(store.importPlaylistPhoto(Uri.parse("file:///nonexistent/nope.jpg"), "Broken"))
        val dir = File(app.filesDir, "playlist-covers")
        assertTrue(dir.listFiles().isNullOrEmpty())
    }

    @Test
    fun replacingAPhotoDeletesTheOldFileButKeepsTheNewOne() {
        reset()
        val store = Store(app)
        store.createPlaylist("Mix")
        val first = store.importPlaylistPhoto(source("a.jpg"), "Mix")!!
        store.setPlaylistIcon("Mix", first)
        val firstFile = File(first.removePrefix(PLAYLIST_COVER_PREFIX))
        assertTrue(firstFile.exists())

        val second = store.importPlaylistPhoto(source("b.jpg"), "Mix")!!
        store.setPlaylistIcon("Mix", second)
        // One cover per playlist: the superseded copy must not linger.
        assertTrue(!firstFile.exists() || firstFile.absolutePath == File(second.removePrefix(PLAYLIST_COVER_PREFIX)).absolutePath)
    }

    @Test
    fun switchingBackToMosaicDeletesThePhoto() {
        reset()
        val store = Store(app)
        store.createPlaylist("Temp")
        val key = store.importPlaylistPhoto(source(), "Temp")!!
        store.setPlaylistIcon("Temp", key)
        store.setPlaylistIcon("Temp", "")
        assertTrue(!File(key.removePrefix(PLAYLIST_COVER_PREFIX)).exists())
        assertEquals("", Store(app).playlists.single().icon)
    }

    @Test
    fun deletingThePlaylistDeletesItsPhoto() {
        reset()
        val store = Store(app)
        store.createPlaylist("Gone")
        val key = store.importPlaylistPhoto(source(), "Gone")!!
        store.setPlaylistIcon("Gone", key)
        store.removePlaylist("Gone")
        assertTrue(!File(key.removePrefix(PLAYLIST_COVER_PREFIX)).exists())
        assertTrue(Store(app).playlists.isEmpty())
    }

    @Test
    fun playlistsWhoseNamesSanitiseTheSameDoNotOverwriteEachOther() {
        reset()
        val store = Store(app)
        store.createPlaylist("Mix!")
        store.createPlaylist("Mix?")
        val a = store.importPlaylistPhoto(source("a.jpg"), "Mix!")!!
        val b = store.importPlaylistPhoto(source("b.jpg"), "Mix?")!!
        // "Mix!" and "Mix?" both sanitise to Mix_; the keys must still differ.
        assertTrue("keys collided: $a", a != b)
        assertTrue(File(a.removePrefix(PLAYLIST_COVER_PREFIX)).exists())
        assertTrue(File(b.removePrefix(PLAYLIST_COVER_PREFIX)).exists())
    }

    @Test
    fun repickingLeavesExactlyOneFileForThatPlaylist() {
        reset()
        val store = Store(app)
        store.createPlaylist("Same")
        val first = store.importPlaylistPhoto(source("a.jpg"), "Same")!!
        store.setPlaylistIcon("Same", first)
        val second = store.importPlaylistPhoto(source("b.jpg"), "Same")!!
        store.setPlaylistIcon("Same", second)
        // New key each time, and the superseded file is gone: one cover per playlist.
        assertTrue(first != second)
        assertTrue(!File(first.removePrefix(PLAYLIST_COVER_PREFIX)).exists())
        assertEquals(1, File(app.filesDir, "playlist-covers").listFiles()!!.size)
    }

    @Test
    fun failedCopyDoesNotTouchTheExistingCover() {
        reset()
        val store = Store(app)
        store.createPlaylist("Keep")
        val good = store.importPlaylistPhoto(source("a.jpg"), "Keep")!!
        store.setPlaylistIcon("Keep", good)
        // A pick that cannot be read must leave the working cover intact, not truncate it.
        assertNull(store.importPlaylistPhoto(Uri.parse("file:///nonexistent/x.jpg"), "Keep"))
        assertTrue(File(good.removePrefix(PLAYLIST_COVER_PREFIX)).exists())
        assertEquals(good, Store(app).playlists.single().icon)
    }

    @Test
    fun renamingAPlaylistKeepsItsPhotoAndAFreedNameCannotStealIt() {
        reset()
        val store = Store(app)
        store.createPlaylist("A")
        val key = store.importPlaylistPhoto(source(), "A")!!
        store.setPlaylistIcon("A", key)
        assertTrue(store.renamePlaylist("A", "B"))
        // The old name is free again; a new playlist taking it must not share B's file.
        store.createPlaylist("A")
        val other = store.importPlaylistPhoto(source("other.jpg"), "A")!!
        assertTrue(key != other)
        store.setPlaylistIcon("A", other)
        store.removePlaylist("A")
        // Deleting the new "A" must not delete what "B" is still showing.
        assertTrue(File(key.removePrefix(PLAYLIST_COVER_PREFIX)).exists())
        assertEquals(key, Store(app).playlists.single().icon)
    }

    @Test
    fun namedIconStillWorksAndIsNotTreatedAsAPhoto() {
        reset()
        val store = Store(app)
        store.createPlaylist("Marks")
        store.setPlaylistIcon("Marks", "fire")
        assertEquals("fire", Store(app).playlists.single().icon)
        // Renaming must not break a photo, because the key holds an absolute path, not the name.
        val key = store.importPlaylistPhoto(source(), "Marks")!!
        store.setPlaylistIcon("Marks", key)
        assertTrue(store.renamePlaylist("Marks", "Marks 2"))
        assertEquals(key, Store(app).playlists.single().icon)
    }
}
