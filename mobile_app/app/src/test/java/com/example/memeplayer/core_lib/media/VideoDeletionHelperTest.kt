package com.example.memeplayer.core_lib.media

import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.test.core.app.ApplicationProvider
import com.example.memeplayer.PlaybackHistoryService
import com.example.memeplayer.core_lib.playlist.PlaylistDatabase
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.models.Playlist
import com.example.memeplayer.models.PlaylistItem
import com.example.memeplayer.playback.BackgroundPlaybackSnapshot
import com.example.memeplayer.playback.PlaybackService
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class VideoDeletionHelperTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        PlaylistRepository.resetInstanceForTest()
        context = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        PlaybackService.setLatestSnapshotForTest(null)
        PlaylistRepository.resetInstanceForTest()
    }

    @Test
    fun deleteVideo_removesExistingLocalFileAndFailsWhenMissing() = runBlocking {
        val tempFile = Files.createTempFile("meme-delete-test", ".mp4").toFile()
        tempFile.writeText("dummy video bytes")
        assertTrue(tempFile.exists())

        val result = VideoDeletionHelper.deleteVideo(
            context,
            VideoDeleteTarget(uri = Uri.fromFile(tempFile), file = tempFile, displayName = tempFile.name)
        )

        assertTrue(result is DeleteVideoResult.Deleted)
        assertFalse(tempFile.exists())

        val missingResult = VideoDeletionHelper.deleteVideo(
            context,
            VideoDeleteTarget(uri = Uri.fromFile(tempFile), file = tempFile, displayName = tempFile.name)
        )
        assertTrue(missingResult is DeleteVideoResult.Failed)
    }

    @Test
    fun removeVideoReferences_cleansPlaylistItemsTagsAndFtsIndex() = runBlocking {
        val dao = PlaylistDatabase.getInstance(context).playlistDao()
        dao.deleteAllPlaylistItems()
        dao.deleteAllVideoTags()
        dao.deleteAllPlaylistSearch()
        dao.deleteAllPlaylists()

        val repo = PlaylistRepository.getInstance(context)
        val deletedUri = "file:///storage/emulated/0/Movies/deleted_clip.mp4"
        val keptUri = "file:///storage/emulated/0/Movies/kept_clip.mp4"
        repo.savePlaylist(
            Playlist(
                id = "p1",
                name = "Test Mix",
                items = listOf(
                    PlaylistItem(deletedUri, "Deleted Clip", "/storage/emulated/0/Movies/deleted_clip.mp4", 1L, 0),
                    PlaylistItem(keptUri, "Kept Clip", "/storage/emulated/0/Movies/kept_clip.mp4", 2L, 1)
                )
            )
        )
        repo.saveTags(deletedUri, listOf("#deletedonly"))

        repo.removeVideoReferences(deletedUri)

        val updatedPlaylist = repo.getPlaylist("p1")!!
        assertEquals(1, updatedPlaylist.items.size)
        assertEquals(keptUri, updatedPlaylist.items.single().videoUri)
        assertTrue(repo.getTagsForVideo(deletedUri).isEmpty())
        assertTrue(repo.getPlaylistSummaries(query = "Deleted").isEmpty())
        assertEquals(1, repo.getPlaylistSummaries(query = "Kept").size)
    }

    @Test
    fun onVideoDeletedCleanup_synchronizesHistoryAndPlaylistsTogether() = runBlocking {
        val dao = PlaylistDatabase.getInstance(context).playlistDao()
        dao.deleteAllPlaylistItems()
        dao.deleteAllVideoTags()
        dao.deleteAllPlaylistSearch()
        dao.deleteAllPlaylists()

        val historyService = PlaybackHistoryService(context)
        historyService.clearHistory()

        val targetUri = Uri.parse("file:///storage/emulated/0/Movies/sync_deleted.mp4")
        historyService.savePlaybackPosition(targetUri, "sync_deleted.mp4", 3500L, 10000L)

        val repo = PlaylistRepository.getInstance(context)
        repo.savePlaylist(
            Playlist(
                id = "sync-pl",
                name = "Sync Mix",
                items = listOf(PlaylistItem(targetUri.toString(), "sync_deleted.mp4", "/sync_deleted.mp4", 1L, 0))
            )
        )

        VideoDeletionHelper.onVideoDeletedCleanup(context, targetUri)

        assertEquals(0L, historyService.getPlaybackPosition(targetUri))
        assertTrue(historyService.getHistory().isEmpty())
        assertTrue(repo.getPlaylist("sync-pl")!!.items.isEmpty())
    }

    @Test
    fun onVideoDeletedCleanup_canonicalizesFileUriRawPathContentAliasAndStopsPlaybackService() = runBlocking {
        val dao = PlaylistDatabase.getInstance(context).playlistDao()
        dao.deleteAllPlaylistItems()
        dao.deleteAllVideoTags()
        dao.deleteAllPlaylistSearch()
        dao.deleteAllPlaylists()

        val historyService = PlaybackHistoryService(context)
        historyService.clearHistory()

        val rawPath = "/storage/emulated/0/Movies/canon_clip.mp4"
        val fileUri = Uri.parse("file://$rawPath")
        val mediaStoreUri = "content://media/external/video/media/777"

        historyService.savePlaybackPosition(Uri.parse(mediaStoreUri), "canon_clip.mp4", 4200L, 12000L)
        val repo = PlaylistRepository.getInstance(context)
        repo.savePlaylist(
            Playlist(
                id = "canon-pl",
                name = "Alpha Mix",
                items = listOf(
                    PlaylistItem(mediaStoreUri, "target_unique_clip.mp4", rawPath, 1L, 0),
                    PlaylistItem("content://media/external/video/media/888", "keep_movie.mp4", "/storage/emulated/0/Movies/keep_movie.mp4", 2L, 1)
                )
            )
        )
        repo.saveTags(mediaStoreUri, listOf("#canon"))

        PlaybackService.setLatestSnapshotForTest(
            BackgroundPlaybackSnapshot(
                uriString = fileUri.toString(),
                title = "target_unique_clip.mp4",
                positionMs = 4200L,
                playbackSpeed = 1.25f,
                playWhenReady = true,
                preservePitch = true
            )
        )
        assertTrue(PlaybackService.matchesAnyUri(listOf(rawPath)))
        assertFalse(PlaybackService.matchesAnyUri(listOf("/storage/emulated/0/Movies/other.mp4")))

        val beforeRevision = VideoDeletionHelper.getDeletionRevision()
        VideoDeletionHelper.onVideoDeletedCleanup(
            context = context,
            uri = fileUri,
            file = null,
            aliasUris = listOf(mediaStoreUri, rawPath)
        )

        assertTrue(VideoDeletionHelper.getDeletionRevision() > beforeRevision)
        assertNull(PlaybackService.getLatestSnapshot())
        assertTrue(historyService.getHistory().isEmpty())
        assertEquals(0L, historyService.getPlaybackPosition(Uri.parse(mediaStoreUri)))
        val remaining = repo.getPlaylist("canon-pl")!!.items
        assertEquals(1, remaining.size)
        assertEquals("keep_movie.mp4", remaining.single().displayName)
        assertTrue(repo.getTagsForVideo(mediaStoreUri).isEmpty())
        assertTrue(repo.getPlaylistSummaries(query = "target_unique_clip").isEmpty())
        assertEquals(1, repo.getPlaylistSummaries(query = "keep_movie").size)
    }

    @Test
    fun deleteFlowController_saveAndRestoreState_survivesRecreationAndCleansUp() = runBlocking {
        val dao = PlaylistDatabase.getInstance(context).playlistDao()
        dao.deleteAllPlaylistItems()
        dao.deleteAllVideoTags()
        dao.deleteAllPlaylistSearch()
        dao.deleteAllPlaylists()

        val historyService = PlaybackHistoryService(context)
        historyService.clearHistory()

        val contentUri = Uri.parse("content://media/external/video/media/901")
        val rawPath = "/storage/emulated/0/Movies/recreate_deleted.mp4"
        historyService.savePlaybackPosition(contentUri, "recreate_deleted.mp4", 1500L, 5000L)
        val repo = PlaylistRepository.getInstance(context)
        repo.savePlaylist(
            Playlist(
                id = "recreate-pl",
                name = "Recreate Mix",
                items = listOf(PlaylistItem(contentUri.toString(), "recreate_deleted.mp4", rawPath, 1L, 0))
            )
        )

        val activityController = Robolectric.buildActivity(ComponentActivity::class.java).create()
        val activity = activityController.get()
        val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}
        activityController.start().resume()

        val controller1 = VideoDeleteFlowController(
            context = activity,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
            consentLauncher = launcher,
            onDeleted = {}
        )
        // Simulate saved pending state as before OS consent dialog recreation
        val savedBundle = Bundle().apply {
            putString("delete_pending_uri", contentUri.toString())
            putString("delete_pending_file", rawPath)
            putString("delete_pending_name", "recreate_deleted.mp4")
            putStringArrayList("delete_pending_aliases", arrayListOf(contentUri.toString(), rawPath))
            putBoolean("delete_pending_retry", false)
        }
        // Round-trip via saveState from a restored controller
        controller1.restoreState(savedBundle)
        val outgoingBundle = Bundle()
        controller1.saveState(outgoingBundle)

        val completed = CompletableDeferred<VideoDeleteTarget>()
        val controller2 = VideoDeleteFlowController(
            context = activity,
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Main),
            consentLauncher = launcher,
            onDeleted = { target -> completed.complete(target) }
        )
        controller2.restoreState(outgoingBundle)
        controller2.onConsentResult(Activity.RESULT_OK)

        val deadline = System.currentTimeMillis() + 5000L
        while (!completed.isCompleted && System.currentTimeMillis() < deadline) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }

        assertTrue("Expected onDeleted callback after restored consent result", completed.isCompleted)
        assertTrue(historyService.getHistory().isEmpty())
        assertTrue(repo.getPlaylist("recreate-pl")!!.items.isEmpty())
    }
}

