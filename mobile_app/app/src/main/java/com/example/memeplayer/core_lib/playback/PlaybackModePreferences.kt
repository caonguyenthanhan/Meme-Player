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

    fun getQuickSpeedA(): Float = prefs.getFloat(KEY_QUICK_SPEED_A, 1.0f).coerceIn(0.5f, 16.0f)

    fun getQuickSpeedB(): Float = prefs.getFloat(KEY_QUICK_SPEED_B, 2.0f).coerceIn(0.5f, 16.0f)

    fun setQuickSpeedB(speed: Float) {
        prefs.edit().putFloat(KEY_QUICK_SPEED_B, speed.coerceIn(0.5f, 16.0f)).apply()
    }

    fun isRememberSpeedEnabled(): Boolean = prefs.getBoolean(KEY_REMEMBER_SPEED, true)

    fun setRememberSpeedEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_REMEMBER_SPEED, enabled).apply()
    }

    fun getLastPlaybackSpeed(): Float = prefs.getFloat(KEY_LAST_SPEED, 1.0f).coerceIn(0.5f, 16.0f)

    fun setLastPlaybackSpeed(speed: Float) {
        prefs.edit().putFloat(KEY_LAST_SPEED, speed.coerceIn(0.5f, 16.0f)).apply()
    }

    fun isRandomStartPositionEnabled(): Boolean = prefs.getBoolean(KEY_RANDOM_START_POS, false)

    fun setRandomStartPositionEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_RANDOM_START_POS, enabled).apply()
    }

    fun isMinimalExplorerEnabled(): Boolean = prefs.getBoolean(KEY_MINIMAL_EXPLORER, false)

    fun setMinimalExplorerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MINIMAL_EXPLORER, enabled).apply()
    }

    companion object {
        private const val PREFS_NAME = "playback_mode_settings"
        private const val KEY_AUDIO_ONLY = "audio_only_enabled"
        private const val KEY_CONTROLS_PINNED = "controls_pinned"
        private const val KEY_PRESERVE_PITCH = "preserve_pitch_enabled"
        private const val KEY_QUICK_SPEED_A = "quick_speed_a"
        private const val KEY_QUICK_SPEED_B = "quick_speed_b"
        private const val KEY_REMEMBER_SPEED = "remember_speed_enabled"
        private const val KEY_LAST_SPEED = "last_playback_speed"
        private const val KEY_RANDOM_START_POS = "random_start_position_enabled"
        private const val KEY_MINIMAL_EXPLORER = "minimal_explorer_enabled"

        fun resolvePlaybackPitch(speed: Float, preservePitch: Boolean): Float {
            return if (preservePitch) 1.0f else speed.coerceIn(0.5f, 16.0f)
        }
    }
}
