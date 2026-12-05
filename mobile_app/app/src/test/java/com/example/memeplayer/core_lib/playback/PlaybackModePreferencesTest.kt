package com.example.memeplayer.core_lib.playback

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlaybackModePreferencesTest {

    private lateinit var context: Context
    private lateinit var prefs: PlaybackModePreferences

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("playback_mode_settings", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        prefs = PlaybackModePreferences(context)
    }

    @Test
    fun defaults_and_persistence_workForPinPitchAndAudioOnly() {
        assertFalse(prefs.isAudioOnlyEnabled())
        assertFalse(prefs.isControlsPinned())
        assertTrue(prefs.isPreservePitchEnabled())

        prefs.setAudioOnlyEnabled(true)
        prefs.setControlsPinned(true)
        prefs.setPreservePitchEnabled(false)

        val reloaded = PlaybackModePreferences(context)
        assertTrue(reloaded.isAudioOnlyEnabled())
        assertTrue(reloaded.isControlsPinned())
        assertFalse(reloaded.isPreservePitchEnabled())
    }

    @Test
    fun resolvePlaybackPitch_returnsOneWhenPreservedOrSpeedWhenDisabled() {
        assertEquals(1.0f, PlaybackModePreferences.resolvePlaybackPitch(2.5f, preservePitch = true), 0.0001f)
        assertEquals(2.5f, PlaybackModePreferences.resolvePlaybackPitch(2.5f, preservePitch = false), 0.0001f)
        assertEquals(0.5f, PlaybackModePreferences.resolvePlaybackPitch(0.1f, preservePitch = false), 0.0001f)
        assertEquals(16.0f, PlaybackModePreferences.resolvePlaybackPitch(20.0f, preservePitch = false), 0.0001f)
    }
}

