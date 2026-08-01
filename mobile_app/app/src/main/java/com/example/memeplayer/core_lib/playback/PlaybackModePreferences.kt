package com.example.memeplayer.core_lib.playback

import android.content.Context

/**
 * Stores playback mode preferences that need to be shared between Settings and Player.
 *
 * Args:
 *     context: Any app context used to access SharedPreferences.
 *
 * Returns:
 *     A small preference service for playback-related toggles.
 */
class PlaybackModePreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /**
     * Reads whether audio-only playback is enabled.
     *
     * Returns:
     *     True when the player should keep audio and hide/release the video surface.
     */
    fun isAudioOnlyEnabled(): Boolean = prefs.getBoolean(KEY_AUDIO_ONLY, false)

    /**
     * Persists the audio-only playback toggle.
     *
     * Args:
     *     enabled: New persisted state for audio-only playback.
     *
     * Returns:
     *     Unit.
     */
    fun setAudioOnlyEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUDIO_ONLY, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "playback_mode_settings"
        private const val KEY_AUDIO_ONLY = "audio_only_enabled"
    }
}
