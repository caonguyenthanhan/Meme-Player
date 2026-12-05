package com.example.memeplayer

import com.example.memeplayer.DefaultSubtitlePreferencesService.DefaultSubtitleSettings
import com.example.memeplayer.core_lib.playlist.PlaylistBackupPayload
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry
import com.example.memeplayer.core_lib.preview.PlayerPreviewConfig
import com.example.memeplayer.core_lib.streaming.StreamHistoryEntry
import com.example.memeplayer.models.Playlist
import com.example.memeplayer.models.PlaylistItem
import com.example.memeplayer.moment.SavedMoment
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * W1-04 Data Integrity & R8 ProGuard Verification Test.
 * Verifies Gson TypeToken generic serialization, ProGuard keep-rules coverage,
 * and backward compatibility when upgrading from 1.9.0 / older JSON payloads.
 */
class GsonProguardCompatibilityTest {

    private val gson = Gson()

    @Test
    fun proguardRules_keepSignatureTypeTokenAndAllGsonModels() {
        val proguardCandidates = listOf(
            File("proguard-rules.pro"),
            File("app/proguard-rules.pro")
        )
        val proguardFile = proguardCandidates.firstOrNull { it.exists() }
            ?: error("Could not locate proguard-rules.pro from ${File(".").absolutePath}")

        val rules = proguardFile.readText()
        assertTrue("Missing -keepattributes Signature", rules.contains("-keepattributes Signature"))
        assertTrue("Missing TypeToken keep rule", rules.contains("com.google.gson.reflect.TypeToken"))

        val requiredKeptClasses = listOf(
            "com.example.memeplayer.PlaybackHistory",
            "com.example.memeplayer.SubtitleSettings",
            "com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry",
            "com.example.memeplayer.core_lib.streaming.StreamHistoryEntry",
            "com.example.memeplayer.core_lib.preview.PlayerPreviewConfig",
            "com.example.memeplayer.DefaultSubtitlePreferencesService\$DefaultSubtitleSettings",
            "com.example.memeplayer.moment.SavedMoment",
            "com.example.memeplayer.core_lib.playlist.PlaylistBackupPayload",
            "com.example.memeplayer.models.Playlist",
            "com.example.memeplayer.models.PlaylistItem"
        )
        requiredKeptClasses.forEach { className ->
            assertTrue("Missing ProGuard -keep rule for $className", rules.contains(className))
        }
    }

    @Test
    fun legacySubtitleSettingsJson_withRemovedMlKitFields_deserializesSafely() {
        val legacyJson = """
            {
              "file:///sdcard/Movies/meme.mp4": {
                "subtitlePath": "content://sub/1.srt",
                "fontSize": 22.0,
                "textColor": -1,
                "backgroundColor": -16777216,
                "fontStyle": "serif",
                "opacity": 0.85,
                "isEnabled": true,
                "strokeColor": -16777216,
                "strokeWidth": 2.0,
                "subtitleDelayMs": -300,
                "translationEnabled": true,
                "translationTargetLanguage": "vi"
              }
            }
        """.trimIndent()

        val type = object : TypeToken<Map<String, SubtitleSettings>>() {}.type
        val parsed: Map<String, SubtitleSettings> = gson.fromJson(legacyJson, type)

        val settings = parsed["file:///sdcard/Movies/meme.mp4"]!!
        assertEquals("content://sub/1.srt", settings.subtitlePath)
        assertEquals(22.0f, settings.fontSize, 0.01f)
        assertEquals("serif", settings.fontStyle)
        assertEquals(-300L, settings.subtitleDelayMs)
        assertEquals(2.0f, settings.strokeWidth, 0.01f)
    }

    @Test
    fun legacyDefaultSubtitleSettingsJson_missingNewerFields_usesDefaultsSafely() {
        val legacyJson = """
            {
              "enabled": true,
              "fontSize": 20.0
            }
        """.trimIndent()

        val parsed = gson.fromJson(legacyJson, DefaultSubtitleSettings::class.java)
        assertTrue(parsed.enabled)
        assertEquals(20.0f, parsed.fontSize, 0.01f)
    }

    @Test
    fun allGsonModels_roundTripWithTypeTokens() {
        val historyList = listOf(PlaybackHistory("file:///a.mp4", "a.mp4", 4500L, 12000L, 123456L))
        val historyType = object : TypeToken<List<PlaybackHistory>>() {}.type
        assertEquals(historyList, gson.fromJson<List<PlaybackHistory>>(gson.toJson(historyList), historyType))

        val playlistEntries = listOf(PlayerPlaylistEntry("file:///a.mp4", "A", "00:12"))
        val playlistType = object : TypeToken<List<PlayerPlaylistEntry>>() {}.type
        assertEquals(playlistEntries, gson.fromJson<List<PlayerPlaylistEntry>>(gson.toJson(playlistEntries), playlistType))

        val streamEntries = listOf(StreamHistoryEntry("https://example.com/live.m3u8", "Live", 100L))
        val streamType = object : TypeToken<List<StreamHistoryEntry>>() {}.type
        assertEquals(streamEntries, gson.fromJson<List<StreamHistoryEntry>>(gson.toJson(streamEntries), streamType))

        val moments = listOf(SavedMoment("id1", "file:///a.mp4", "Funny", 1000L, 4000L, 999L))
        val momentType = object : TypeToken<List<SavedMoment>>() {}.type
        assertEquals(moments, gson.fromJson<List<SavedMoment>>(gson.toJson(moments), momentType))

        val backup = PlaylistBackupPayload(
            playlists = listOf(Playlist("pl1", "My Clips", 100L, listOf(PlaylistItem("file:///a.mp4", "a.mp4", "/a.mp4", 100L, 0)), listOf("#funny"))),
            tagsByVideo = mapOf("file:///a.mp4" to listOf("#funny"))
        )
        assertEquals(backup, gson.fromJson(gson.toJson(backup), PlaylistBackupPayload::class.java))

        val previewConfig = gson.fromJson("""{"thumbnailBucketMs": 2500}""", PlayerPreviewConfig::class.java)
        assertEquals(2500L, previewConfig.thumbnailBucketMs)
    }
}

