package com.example.memeplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.example.memeplayer.core_lib.discovery.DiscoverySessionManager
import com.example.memeplayer.core_lib.discovery.RandomPositionCalculator
import com.example.memeplayer.core_lib.playback.PlaybackModePreferences
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.player.HoldSpeedController
import com.example.memeplayer.player.SeekHistoryTracker
import com.google.android.material.button.MaterialButton
import java.io.File
import java.io.FileOutputStream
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
import org.robolectric.annotation.GraphicsMode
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

    @Test
    fun playlistImportJson_rollsBackTransactionAtomicallyOnMidImportFailure() = runBlocking {
        val repo = PlaylistRepository.getInstance(context)
        val original = com.example.memeplayer.models.Playlist(
            id = "pl-original",
            name = "Original Favorites",
            items = listOf(
                com.example.memeplayer.models.PlaylistItem(
                    videoUri = "file:///movies/orig.mp4",
                    displayName = "orig.mp4",
                    filePath = "/movies/orig.mp4",
                    addedAt = 1_000L,
                    sortOrder = 0
                )
            ),
            createdAt = 1_000L
        )
        repo.savePlaylist(original)
        repo.saveTags("file:///movies/orig.mp4", listOf("#keep"))

        // Second playlist entry is malformed (null fields) -> throws AFTER wipe & 1st playlist insert inside transaction
        val partialBadJson = """
            {
              "playlists": [
                {"id":"pl-new","name":"Should Rollback","items":[],"createdAt":2000},
                {"id":null,"name":null,"items":null,"createdAt":2000}
              ],
              "tagsByVideo": {}
            }
        """.trimIndent()

        var failed = false
        try {
            repo.importJson(partialBadJson)
        } catch (_: IllegalArgumentException) {
            failed = true
        }
        assertTrue("Expected mid-import failure to throw IllegalArgumentException", failed)

        // Verify Room rolled back the entire transaction: original playlist & tags remain intact, pl-new absent
        val restored = repo.getPlaylist("pl-original")
        assertTrue("Expected original playlist to survive rollback", restored != null)
        assertEquals("Original Favorites", restored!!.name)
        assertEquals(1, restored.items.size)
        assertNull("Expected partial pl-new to be rolled back", repo.getPlaylist("pl-new"))
        assertEquals(listOf("#keep"), repo.getTagsForVideo("file:///movies/orig.mp4"))
    }

    @Test
    fun holdToSlow_separatesCenterZoneFromEdgeGestures_andPreventsNestedOverwrite() {
        val width = 1080
        // Left 30% (edge hold -3s / left brightness) -> NOT center zone
        assertFalse(HoldSpeedController.isCenterHoldZone(0f, width))
        assertFalse(HoldSpeedController.isCenterHoldZone(323f, width))
        // Center 40% (0.30..0.70) -> center zone
        assertTrue(HoldSpeedController.isCenterHoldZone(324f, width))
        assertTrue(HoldSpeedController.isCenterHoldZone(540f, width))
        assertTrue(HoldSpeedController.isCenterHoldZone(756f, width))
        // Right 30% (edge hold +3s / right volume) -> NOT center zone
        assertFalse(HoldSpeedController.isCenterHoldZone(757f, width))
        assertFalse(HoldSpeedController.isCenterHoldZone(1080f, width))

        val ctrl = HoldSpeedController()
        // High speed (16x) -> Hold to Slow drops to 1.0x
        val first = ctrl.beginHold(16.0f)!!
        assertEquals(HoldSpeedController.HoldMode.HOLD_TO_SLOW, first.first)
        assertEquals(1.0f, first.second, 0.001f)
        // Re-entrant beginHold while active must be ignored so 16x is never overwritten
        assertNull(ctrl.beginHold(1.0f))
        assertEquals(16.0f, ctrl.endHold()!!, 0.001f)
        // Second endHold when inactive is a safe no-op
        assertNull(ctrl.endHold())
    }

    @Test
    fun crossVideoTransitions_preserveSmartRandomAndSpeedMemory_andClearSeekUndo() {
        val discoveryPrefs = context.getSharedPreferences(DiscoverySessionManager.PREFS_NAME, Context.MODE_PRIVATE)
        val manager = DiscoverySessionManager(discoveryPrefs, Random(99))
        val modePrefs = PlaybackModePreferences(context)
        val seekTracker = SeekHistoryTracker()
        val pool = listOf("uri://v1", "uri://v2", "uri://v3")

        // Start Cycle 1 at 4.0x with Speed Memory enabled
        modePrefs.setRememberSpeedEnabled(true)
        modePrefs.setLastPlaybackSpeed(4.0f)
        val (queue1, _) = manager.buildSmartRandomQueue("/folder", pool)
        assertEquals(3, queue1.size)

        // Video 1: mark explored, perform seeks, verify Undo works within Video 1
        val p1 = manager.markExplored("/folder", queue1[0], pool.size)
        assertEquals(1, p1.seenCount)
        seekTracker.recordSeek(10_000L, 70_000L)
        seekTracker.recordSeek(70_000L, 130_000L)
        assertEquals(70_000L, seekTracker.popUndoPosition())
        assertTrue(seekTracker.canUndo())

        // Transition to Video 2: Seek Undo MUST be cleared; Speed Memory retains 4.0x
        seekTracker.clear()
        assertFalse(seekTracker.canUndo())
        assertNull(seekTracker.popUndoPosition())
        assertEquals(4.0f, modePrefs.getLastPlaybackSpeed(), 0.001f)
        val p2 = manager.markExplored("/folder", queue1[1], pool.size)
        assertEquals(2, p2.seenCount)

        // Transition to Video 3 (completes Cycle 1)
        val p3 = manager.markExplored("/folder", queue1[2], pool.size)
        assertEquals(3, p3.seenCount)

        // Start Cycle 2: must not immediately repeat queue1[2]
        val (queue2, prog2) = manager.buildSmartRandomQueue("/folder", pool)
        assertEquals(2, prog2.cycleNumber)
        assertNotEquals(queue1[2], queue2.first())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(sdk = [34], qualifiers = "w360dp-h640dp-xxhdpi")
    fun minimalExplorerMode_keepsAllCoreControlsVisibleAndWithinViewport() {
        val themed = ContextThemeWrapper(context, R.style.Theme_MemePlayer)
        val root = LayoutInflater.from(themed).inflate(R.layout.activity_video_player, null, false)

        // Populate realistic discovery metadata for visual check
        root.findViewById<TextView>(R.id.video_title).text = "Discovery Clip 04"
        root.findViewById<TextView>(R.id.video_meta).text = "1080x1920 • Discovery 4/12"
        root.findViewById<TextView>(R.id.txt_current).text = "02:14"
        root.findViewById<TextView>(R.id.txt_duration).text = "14:30"
        root.findViewById<MaterialButton>(R.id.btn_speed_trigger).text = "2x"

        // Apply exact Minimal Explorer Mode visibility state
        root.findViewById<View>(R.id.controls_container).visibility = View.VISIBLE
        root.findViewById<View>(R.id.video_dimmer).visibility = View.VISIBLE
        root.findViewById<View>(R.id.minimal_explorer_bar).visibility = View.VISIBLE
        root.findViewById<View>(R.id.quick_seek_card).visibility = View.VISIBLE
        listOf(
            R.id.btn_pin_controls,
            R.id.btn_playlist,
            R.id.btn_previous,
            R.id.btn_next,
            R.id.timeline_markers_overlay,
            R.id.screen_lock_container,
            R.id.precision_tools_bar
        ).forEach { root.findViewById<View>(it).visibility = View.GONE }

        // Measure & layout at 360dp x 640dp @ xxhdpi (1080x1920 px)
        val widthPx = 1080
        val heightPx = 1920
        root.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, widthPx, heightPx)

        // Verify ALL core discovery controls are VISIBLE and have positive dimensions inside viewport
        val requiredCoreIds = listOf(
            R.id.btn_min_random,
            R.id.btn_min_random_pos,
            R.id.btn_min_undo,
            R.id.btn_min_exit,
            R.id.btn_play_pause,
            R.id.btn_back_10m,
            R.id.btn_back_1m,
            R.id.btn_back_10s,
            R.id.btn_forward_10s,
            R.id.btn_forward_1m,
            R.id.btn_forward_10m,
            R.id.seek_timeline,
            R.id.txt_current,
            R.id.txt_duration,
            R.id.btn_speed_trigger
        )
        for (id in requiredCoreIds) {
            val v = root.findViewById<View>(id)
            assertEquals("Expected core view $id to be VISIBLE", View.VISIBLE, v.visibility)
            assertTrue("Expected core view $id width > 0", v.width > 0)
            assertTrue("Expected core view $id height > 0", v.height > 0)
        }

        // Render Minimal Explorer Mode preview PNG for visual inspection (build/outputs only)
        val outDir = File("build/outputs/v1110-screenshots").apply { mkdirs() }
        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#18201C"))
        root.draw(canvas)
        FileOutputStream(File(outDir, "minimal-explorer-portrait.png")).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bmp.recycle()

        // Also render Precision Tools Mode preview PNG
        root.findViewById<View>(R.id.minimal_explorer_bar).visibility = View.GONE
        root.findViewById<View>(R.id.precision_tools_bar).visibility = View.VISIBLE
        listOf(
            R.id.btn_pin_controls,
            R.id.btn_playlist,
            R.id.btn_previous,
            R.id.btn_next,
            R.id.screen_lock_container
        ).forEach { root.findViewById<View>(it).visibility = View.VISIBLE }
        root.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, widthPx, heightPx)
        val bmp2 = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas2 = Canvas(bmp2)
        canvas2.drawColor(Color.parseColor("#18201C"))
        root.draw(canvas2)
        FileOutputStream(File(outDir, "precision-tools-portrait.png")).use {
            bmp2.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bmp2.recycle()
    }
}
