package com.example.memeplayer

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface

class DefaultSubtitlePreferencesService(private val context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("default_subtitle_prefs", Context.MODE_PRIVATE)
    
    companion object {
        private const val KEY_ENABLED = "default_enabled"
        private const val KEY_FONT_SIZE = "default_font_size"
        private const val KEY_TEXT_COLOR = "default_text_color"
        private const val KEY_BACKGROUND_COLOR = "default_background_color"
        private const val KEY_BACKGROUND_OPACITY = "default_background_opacity"
        private const val KEY_FONT_FAMILY = "default_font_family"
        private const val KEY_STROKE_COLOR = "default_stroke_color"
        private const val KEY_STROKE_WIDTH = "default_stroke_width"
        private const val KEY_TRANSLATION_ENABLED = "default_translation_enabled"
        private const val KEY_TRANSLATION_LANGUAGE = "default_translation_language"
    }
    
    data class DefaultSubtitleSettings(
        val enabled: Boolean = true,
        val fontSize: Float = 18f,
        val textColor: Int = Color.WHITE,
        val backgroundColor: Int = Color.BLACK,
        val backgroundOpacity: Float = 0.7f,
        val fontFamily: String = "default",
        val strokeColor: Int = Color.BLACK,
        val strokeWidth: Float = 0f,
        val translationEnabled: Boolean = false,
        val translationLanguageTag: String = "en"
    )
    
    fun saveDefaultSettings(settings: DefaultSubtitleSettings) {
        prefs.edit().apply {
            putBoolean(KEY_ENABLED, settings.enabled)
            putFloat(KEY_FONT_SIZE, settings.fontSize)
            putInt(KEY_TEXT_COLOR, settings.textColor)
            putInt(KEY_BACKGROUND_COLOR, settings.backgroundColor)
            putFloat(KEY_BACKGROUND_OPACITY, settings.backgroundOpacity)
            putString(KEY_FONT_FAMILY, settings.fontFamily)
            putInt(KEY_STROKE_COLOR, settings.strokeColor)
            putFloat(KEY_STROKE_WIDTH, settings.strokeWidth)
            putBoolean(KEY_TRANSLATION_ENABLED, settings.translationEnabled)
            putString(KEY_TRANSLATION_LANGUAGE, settings.translationLanguageTag)
            apply()
        }
    }
    
    fun getDefaultSettings(): DefaultSubtitleSettings {
        return DefaultSubtitleSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, true),
            fontSize = prefs.getFloat(KEY_FONT_SIZE, 18f),
            textColor = prefs.getInt(KEY_TEXT_COLOR, Color.WHITE),
            backgroundColor = prefs.getInt(KEY_BACKGROUND_COLOR, Color.BLACK),
            backgroundOpacity = prefs.getFloat(KEY_BACKGROUND_OPACITY, 0.7f),
            fontFamily = prefs.getString(KEY_FONT_FAMILY, "default") ?: "default",
            strokeColor = prefs.getInt(KEY_STROKE_COLOR, Color.BLACK),
            strokeWidth = prefs.getFloat(KEY_STROKE_WIDTH, 0f),
            translationEnabled = prefs.getBoolean(KEY_TRANSLATION_ENABLED, false),
            translationLanguageTag = prefs.getString(KEY_TRANSLATION_LANGUAGE, "en") ?: "en"
        )
    }
    
    fun resetToDefaults() {
        saveDefaultSettings(DefaultSubtitleSettings())
    }
    
    fun isDefaultEnabled(): Boolean {
        return prefs.getBoolean(KEY_ENABLED, true)
    }
    
    fun getTypefaceFromFamily(fontFamily: String): Typeface {
        val key = fontFamily.trim().lowercase().replace('-', '_').replace(' ', '_')
        return when (key) {
            "serif" -> Typeface.SERIF
            "sans_serif" -> Typeface.SANS_SERIF
            "monospace" -> Typeface.MONOSPACE
            else -> Typeface.DEFAULT
        }
    }
}
