package com.example.memeplayer

import android.content.Context
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.memeplayer.core_lib.discovery.DiscoverySessionManager
import com.example.memeplayer.core_lib.discovery.RandomPositionCalculator
import com.example.memeplayer.core_lib.playback.PlaybackModePreferences
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.player.HoldSpeedController
import com.example.memeplayer.player.SeekHistoryTracker
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DiscoveryEngineV1110Test {

    private lateinit var context: Context

    @Before
    fun setUp() {
        PlaylistRepository.resetInstanceForTest()
        context = ApplicationProvider.getApplicationContext()
        listOf(
            DiscoverySessionManager.PREFS_NAME,
            "playback_mode_settings",
            "default_subtitle_prefs"
        ).forEach {
            context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit()
        }
        context.deleteDatabase("playlist_library.db")
    }

    @After
    fun tearDown() {
        PlaylistRepository.resetInstanceForTest()
    }

    @Test
    fun smartRandom_neverRepeatsWithinCycle_andResetsForNextCycleWithoutImmediateRepeat() {
        val prefs = context.getSharedPreferences(DiscoverySessionManager.PREFS_NAME, Context.MODE_PRIVATE)
        val manager = DiscoverySessionManager(prefs, Random(42))
        val pool = listOf("uri://1", "uri://2", "uri://3", "uri://4")

        val (queue1, prog1) = manager.buildSmartRandomQueue("/movies", pool)
        assertEquals(4, queue1.size)
        assertEquals(pool.toSet(), queue1.toSet())
        assertEquals(0, prog1.seenCount)
        assertEquals(1, prog1.cycleNumber)

        // Explore first 3 items
        queue1.take(3).forEach { manager.markExplored("/movies", it, pool.size) }

        val (queue2, prog2) = manager.buildSmartRandomQueue("/movies", pool)
        assertEquals(1, queue2.size)
        assertEquals(queue1.last(), queue2.single())
        assertEquals(3, prog2.seenCount)
        assertEquals(1, prog2.cycleNumber)

        // Explore the 4th (last) item -> cycle completes
        val lastItem = queue2.single()
        manager.markExplored("/movies", lastItem, pool.size)

        val (queue3, prog3) = manager.buildSmartRandomQueue("/movies", pool)
        assertEquals(4, queue3.size)
        assertEquals(2, prog3.cycleNumber)
        assertNotEquals("New cycle should not immediately repeat the last played item", lastItem, queue3.first())
    }

    @Test
    fun randomPositionCalculator_respectsDurationThresholdAndSafeBounds() {
        assertEquals(0L, RandomPositionCalculator.computeRandomPosition(10_000L))
        val rng = Random(7)
        repeat(25) {
            val pos = RandomPositionCalculator.computeRandomPosition(100_000L, currentPositionMs = 20_000L, random = rng)
            assertTrue("Expected pos >= 10_000, got $pos", pos >= 10_000L)
            assertTrue("Expected pos <= 85_000, got $pos", pos <= 85_000L)
        }
    }

    @Test
    fun holdSpeedController_handlesHoldToSlow_holdToBoost_centerZone_andQuickToggle() {
        val ctrl = HoldSpeedController()

        // High speed -> Hold to Slow drops to 1.0x and restores exact previous speed
        val slow = ctrl.beginHold(4.0f)!!
        assertEquals(HoldSpeedController.HoldMode.HOLD_TO_SLOW, slow.first)
        assertEquals(1.0f, slow.second, 0.001f)
        assertEquals(4.0f, ctrl.endHold()!!, 0.001f)
        assertFalse(ctrl.isActive())

        // Normal speed -> Hold to Boost jumps to 2.5x and restores 1.0x
        val boost = ctrl.beginHold(1.0f)!!
        assertEquals(HoldSpeedController.HoldMode.HOLD_TO_BOOST, boost.first)
        assertEquals(2.5f, boost.second, 0.001f)
        assertEquals(1.0f, ctrl.endHold()!!, 0.001f)

        // Center zone check
        assertFalse(HoldSpeedController.isCenterHoldZone(100f, 1000))
        assertTrue(HoldSpeedController.isCenterHoldZone(500f, 1000))
        assertFalse(HoldSpeedController.isCenterHoldZone(900f, 1000))

        // Quick speed toggle
        assertEquals(2.0f, HoldSpeedController.toggleQuickSpeed(1.0f, 1.0f, 2.0f), 0.001f)
        assertEquals(1.0f, HoldSpeedController.toggleQuickSpeed(2.0f, 1.0f, 2.0f), 0.001f)
        assertEquals(2.0f, HoldSpeedController.toggleQuickSpeed(4.0f, 1.0f, 2.0f), 0.001f)
    }

    @Test
    fun seekHistoryTracker_recordsSignificantJumps_popsLifo_andBoundsCapacity() {
        val tracker = SeekHistoryTracker(maxEntries = 3, minJumpDeltaMs = 1_500L)
        tracker.recordSeek(1_000L, 1_800L) // < 1500ms ignored
        assertFalse(tracker.canUndo())

        tracker.recordSeek(5_000L, 20_000L)
        tracker.recordSeek(20_000L, 50_000L)
        tracker.recordSeek(50_000L, 90_000L)
        tracker.recordSeek(90_000L, 120_000L) // evicts 5_000L

        assertEquals(3, tracker.size())
        assertEquals(90_000L, tracker.popUndoPosition())
        assertEquals(50_000L, tracker.popUndoPosition())
        assertEquals(20_000L, tracker.popUndoPosition())
        assertNull(tracker.popUndoPosition())
    }

    @Test
    fun playbackModePreferences_persistsV1110DiscoveryAndSpeedSettings() {
        val prefs = PlaybackModePreferences(context)
        prefs.setQuickSpeedB(3.0f)
        prefs.setRememberSpeedEnabled(false)
        prefs.setLastPlaybackSpeed(4.0f)
        prefs.setRandomStartPositionEnabled(true)
        prefs.setMinimalExplorerEnabled(true)

        val reloaded = PlaybackModePreferences(context)
        assertEquals(3.0f, reloaded.getQuickSpeedB(), 0.001f)
        assertFalse(reloaded.isRememberSpeedEnabled())
        assertEquals(4.0f, reloaded.getLastPlaybackSpeed(), 0.001f)
        assertTrue(reloaded.isRandomStartPositionEnabled())
        assertTrue(reloaded.isMinimalExplorerEnabled())
    }

    @Test
    fun defaultSubtitleSettings_unifiedWithDefaultSubtitlePreferencesService() {
        val service = DefaultSubtitlePreferencesService(context)
        service.saveDefaultSettings(
            DefaultSubtitlePreferencesService.DefaultSubtitleSettings(
                enabled = false,
                fontSize = 26f,
                textColor = Color.YELLOW,
                backgroundColor = Color.BLACK,
                backgroundOpacity = 0.4f,
                fontFamily = "monospace"
            )
        )
        val loaded = DefaultSubtitleSettingsActivity.getDefaultSettings(context)
        assertFalse(loaded.isEnabled)
        assertEquals(26f, loaded.fontSize, 0.001f)
        assertEquals(Color.YELLOW, loaded.textColor)
        assertEquals("monospace", loaded.fontStyle)
        assertEquals(0.4f, loaded.opacity, 0.001f)
    }

    @Test
    fun playlistExportJson_preservesStandaloneTagsOutsidePlaylists() = runBlocking {
        val repo = PlaylistRepository.getInstance(context)
        repo.saveTags("file:///movies/standalone.mp4", listOf("#meme", "#funny"))
        val json = repo.exportJson()

        PlaylistRepository.resetInstanceForTest()
        context.deleteDatabase("playlist_library.db")

        val restoredRepo = PlaylistRepository.getInstance(context)
        restoredRepo.importJson(json)
        assertEquals(listOf("#funny", "#meme"), restoredRepo.getTagsForVideo("file:///movies/standalone.mp4"))
    }

    @Test
    fun playlistImportJson_rejectsNullOrCorruptPayloadWithoutWipingExistingData() = runBlocking {
        val repo = PlaylistRepository.getInstance(context)
        repo.saveTags("file:///movies/keep.mp4", listOf("#keep"))

        var nullFailed = false
        try {
            repo.importJson("null")
        } catch (_: IllegalArgumentException) {
            nullFailed = true
        }
        assertTrue("Expected null payload to throw IllegalArgumentException", nullFailed)

        var emptyObjectFailed = false
        try {
            repo.importJson("{}")
        } catch (_: IllegalArgumentException) {
            emptyObjectFailed = true
        }
        assertTrue("Expected missing-fields payload to throw IllegalArgumentException", emptyObjectFailed)

        assertEquals(listOf("#keep"), repo.getTagsForVideo("file:///movies/keep.mp4"))
    }
}
