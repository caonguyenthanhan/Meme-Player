package com.example.memeplayer.core_lib.preview

import android.content.Context
import com.google.gson.Gson

class PreviewConfigLoader(
    private val context: Context
) {
    fun load(): PlayerPreviewConfig {
        return try {
            context.assets.open(CONFIG_FILE_NAME).use { input ->
                val json = input.bufferedReader().use { it.readText() }
                Gson().fromJson(json, PlayerPreviewConfig::class.java) ?: PlayerPreviewConfig()
            }
        } catch (_: Exception) {
            PlayerPreviewConfig()
        }
    }

    companion object {
        private const val CONFIG_FILE_NAME = "player_preview_config.json"
    }
}
