package com.example.memeplayer.core_lib.playback

import android.content.Context

/**
 * Stores playback mode preferences that need to be shared between Settings and Player.
 */
class PlaybackModePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isAudioOnlyEnabled(): Boolean = prefs.getBoolean(KEY_AUDIO_ONLY, false)

    fun setAudioOnlyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_ONLY, enabled).apply()
    }

    fun isControlsPinned(): Boolean = prefs.getBoolean(KEY_CONTROLS_PINNED, false)

    fun setControlsPinned(pinned: Boolean) {
        prefs.edit().putBoolean(KEY_CONTROLS_PINNED, pinned).apply()
    }

    fun isPreservePitchEnabled(): Boolean = prefs.getBoolean(KEY_PRESERVE_PITCH, true)

    fun setPreservePitchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_PRESERVE_PITCH, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "playback_mode_settings"
        private const val KEY_AUDIO_ONLY = "audio_only_enabled"
        private const val KEY_CONTROLS_PINNED = "controls_pinned"
        private const val KEY_PRESERVE_PITCH = "preserve_pitch_enabled"

        fun resolvePlaybackPitch(speed: Float, preservePitch: Boolean): Float {
            return if (preservePitch) 1.0f else speed.coerceIn(0.5f, 16.0f)
        }
    }
}
