package com.example.memeplayer.core_lib.playlist

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlayerPlaylistResolverTest {

    private lateinit var context: Context
    private lateinit var resolver: PlayerPlaylistResolver

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        resolver = PlayerPlaylistResolver(context)
    }

    private fun createEntry(uri: String) = PlayerPlaylistEntry(uri, "Title", "Subtitle")

    @Test
    fun resolve_withValidJson_returnsCorrectSessionAndTitle() {
        val intent = Intent()
        val entries = listOf(
            createEntry("uri1"),
            createEntry("uri2"),
            createEntry("uri3")
        )
        PlayerPlaylistResolver.attachPlaylist(intent, "My Playlist", entries)
        
        val currentUri = Uri.parse("uri2")
        val session = resolver.resolve(intent, currentUri, true)
        
        assertEquals("My Playlist", session?.title)
        assertEquals(3, session?.items?.size)
    }

    @Test
    fun resolve_withDuplicateUriStrings_deduplicatesEntries() {
        val intent = Intent()
        val entries = listOf(
            createEntry("uri1"),
            createEntry("uri1"),
            createEntry("uri2")
        )
        PlayerPlaylistResolver.attachPlaylist(intent, "My Playlist", entries)
        
        val session = resolver.resolve(intent, Uri.parse("uri1"), true)
        
        assertEquals(2, session?.items?.size)
        assertEquals("uri1", session?.items?.get(0)?.uriString)
        assertEquals("uri2", session?.items?.get(1)?.uriString)
    }

    @Test
    fun resolve_withEmptyOrBlankUriString_filtersThemOut() {
        val intent = Intent()
        val entries = listOf(
            createEntry("uri1"),
            createEntry(""),
            createEntry("   ")
        )
        PlayerPlaylistResolver.attachPlaylist(intent, "My Playlist", entries)
        
        val session = resolver.resolve(intent, Uri.parse("uri1"), true)
        
        assertEquals(1, session?.items?.size)
        assertEquals("uri1", session?.items?.get(0)?.uriString)
    }

    @Test
    fun resolve_setsCurrentIndexToMatchCurrentUri() {
        val intent = Intent()
        val entries = listOf(
            createEntry("uri1"),
            createEntry("uri2"),
            createEntry("uri3")
        )
        PlayerPlaylistResolver.attachPlaylist(intent, "My Playlist", entries)
        
        val session = resolver.resolve(intent, Uri.parse("uri3"), true)
        
        assertEquals(2, session?.currentIndex)
    }

    @Test
    fun resolve_whenCurrentUriNotInList_defaultsCurrentIndexToZero() {
        val intent = Intent()
        val entries = listOf(
            createEntry("uri1"),
            createEntry("uri2")
        )
        PlayerPlaylistResolver.attachPlaylist(intent, "My Playlist", entries)
        
        val session = resolver.resolve(intent, Uri.parse("uri_unknown"), true)
        
        assertEquals(0, session?.currentIndex)
    }

    @Test
    fun resolve_withMissingExtra_returnsNull() {
        val intent = Intent()
        // No extra attached
        val session = resolver.resolve(intent, Uri.parse("unknown:scheme"), true)
        
        assertNull(session)
    }

    @Test
    fun resolve_withEmptyJsonArray_returnsNull() {
        val intent = Intent()
        intent.putExtra(PlayerPlaylistResolver.EXTRA_PLAYLIST_JSON, "[]")
        
        // Since fallback doesn't trigger for these test URIs, it will return null
        val session = resolver.resolve(intent, Uri.parse("unknown:scheme"), true)
        
        assertNull(session)
    }

    @Test
    fun resolve_withInvalidJson_returnsNullAndDoesNotCrash() {
        val intent = Intent()
        intent.putExtra(PlayerPlaylistResolver.EXTRA_PLAYLIST_JSON, "{ invalid json ]")
        
        val session = resolver.resolve(intent, Uri.parse("unknown:scheme"), true)
        
        assertNull(session)
    }

    @Test
    fun resolve_propagatesAutoplayEnabledCorrectly() {
        val intent = Intent()
        PlayerPlaylistResolver.attachPlaylist(intent, "My Playlist", listOf(createEntry("uri1")))
        
        val session1 = resolver.resolve(intent, Uri.parse("uri1"), true)
        assertEquals(true, session1?.autoplayEnabled)
        
        val session2 = resolver.resolve(intent, Uri.parse("uri1"), false)
        assertEquals(false, session2?.autoplayEnabled)
    }
}
