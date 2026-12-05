package com.example.memeplayer

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackHistoryServiceTest {

    private lateinit var context: Context
    private lateinit var service: PlaybackHistoryService

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        service = PlaybackHistoryService(context)
        service.clearHistory()
    }

    @Test
    fun savePlaybackPosition_thenGetPlaybackPosition_returnsCorrectPosition() {
        val uri = Uri.parse("file:///test.mp4")
        service.savePlaybackPosition(uri, "test.mp4", 12345L, 60000L)
        
        val pos = service.getPlaybackPosition(uri)
        assertEquals(12345L, pos)
    }

    @Test
    fun getPlaybackPosition_withFallbackJsonOnly_returnsPositionFromJson() {
        // Ghi trực tiếp JSON cũ, giả lập việc mất/chưa có key position_
        val prefs = context.getSharedPreferences("playback_history", Context.MODE_PRIVATE)
        val historyList = listOf(
            PlaybackHistory("file:///old.mp4", "old.mp4", 9999L, 100000L, System.currentTimeMillis())
        )
        prefs.edit().putString("video_history", Gson().toJson(historyList)).apply()
        
        val uri = Uri.parse("file:///old.mp4")
        val pos = service.getPlaybackPosition(uri)
        
        assertEquals(9999L, pos)
    }

    @Test
    fun getPlaybackPosition_whenBothFastKeyAndJsonExist_fastKeyWins() {
        // Ghi JSON
        val prefs = context.getSharedPreferences("playback_history", Context.MODE_PRIVATE)
        val historyList = listOf(
            PlaybackHistory("file:///conflict.mp4", "conflict.mp4", 100L, 1000L, System.currentTimeMillis())
        )
        prefs.edit().putString("video_history", Gson().toJson(historyList)).apply()
        
        // Ghi key nhanh
        prefs.edit().putLong("position_file:///conflict.mp4", 500L).apply()
        
        val uri = Uri.parse("file:///conflict.mp4")
        val pos = service.getPlaybackPosition(uri)
        
        // Key nhanh phải thắng
        assertEquals(500L, pos)
    }

    @Test
    fun getPlaybackPosition_withUnsavedUri_returnsZero() {
        val uri = Uri.parse("file:///unknown.mp4")
        val pos = service.getPlaybackPosition(uri)
        assertEquals(0L, pos)
    }

    @Test
    fun save55Videos_historyIsCappedAt50AndMostRecentIsFirst() {
        for (i in 1..55) {
            val uri = Uri.parse("file:///vid$i.mp4")
            service.savePlaybackPosition(uri, "vid$i.mp4", i * 10L, 1000L)
        }
        
        val history = service.getHistory()
        assertEquals(50, history.size)
        // Video 55 là mới nhất
        assertEquals("file:///vid55.mp4", history.first().uri)
        // Video 6 là cũ nhất được giữ lại (vì vid1 -> vid5 đã bị evict)
        assertEquals("file:///vid6.mp4", history.last().uri)
    }

    @Test
    fun saveSameUriTwice_deduplicatesAndMovesToFront() {
        val uri1 = Uri.parse("file:///vid1.mp4")
        val uri2 = Uri.parse("file:///vid2.mp4")
        
        service.savePlaybackPosition(uri1, "vid1.mp4", 100L, 1000L)
        service.savePlaybackPosition(uri2, "vid2.mp4", 200L, 1000L)
        
        // Lưu lại uri1
        service.savePlaybackPosition(uri1, "vid1.mp4", 150L, 1000L)
        
        val history = service.getHistory()
        assertEquals(2, history.size)
        // vid1 phải nằm đầu
        assertEquals("file:///vid1.mp4", history[0].uri)
        assertEquals(150L, history[0].position)
        // vid2 nằm thứ 2
        assertEquals("file:///vid2.mp4", history[1].uri)
    }

    @Test
    fun clearHistory_removesBothJsonAndFastKeys() {
        val uri = Uri.parse("file:///test.mp4")
        service.savePlaybackPosition(uri, "test.mp4", 5000L, 10000L)
        
        service.clearHistory()
        
        val pos = service.getPlaybackPosition(uri)
        assertEquals(0L, pos)
        
        val history = service.getHistory()
        assertEquals(0, history.size)
    }

    @Test
    fun removeHistoryEntry_removesMatchingJsonAndPositionKeyOnly() {
        val uri1 = Uri.parse("file:///vid1.mp4")
        val uri2 = Uri.parse("file:///vid2.mp4")
        service.savePlaybackPosition(uri1, "vid1.mp4", 1200L, 5000L)
        service.savePlaybackPosition(uri2, "vid2.mp4", 2400L, 6000L)

        service.removeHistoryEntry(uri1)

        assertEquals(0L, service.getPlaybackPosition(uri1))
        assertEquals(2400L, service.getPlaybackPosition(uri2))
        val history = service.getHistory()
        assertEquals(1, history.size)
        assertEquals("file:///vid2.mp4", history.single().uri)
    }
}
