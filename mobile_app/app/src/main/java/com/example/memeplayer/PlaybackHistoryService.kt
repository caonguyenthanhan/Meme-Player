package com.example.memeplayer

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class PlaybackHistory(
    val uri: String,
    val fileName: String,
    val position: Long,
    val duration: Long,
    val lastPlayed: Long
)

class PlaybackHistoryService(private val context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("playback_history", Context.MODE_PRIVATE)
    private val gson = Gson()
    
    companion object {
        private const val HISTORY_KEY = "video_history"
        private const val MAX_HISTORY_SIZE = 50
    }
    
    fun savePlaybackPosition(uri: Uri, fileName: String, position: Long, duration: Long) {
        val uriString = uri.toString()
        prefs.edit().putLong("position_$uriString", position).apply()
        
        val history = getHistory().toMutableList()
        
        // Remove existing entry if present
        history.removeAll { it.uri == uriString }
        
        // Add new entry at the beginning
        history.add(0, PlaybackHistory(
            uri = uriString,
            fileName = fileName,
            position = position,
            duration = duration,
            lastPlayed = System.currentTimeMillis()
        ))
        
        // Keep only the most recent entries
        if (history.size > MAX_HISTORY_SIZE) {
            history.subList(MAX_HISTORY_SIZE, history.size).clear()
        }
        
        saveHistory(history)
    }
    
    fun getPlaybackPosition(uri: Uri): Long {
        val uriString = uri.toString()
        val fastPosition = prefs.getLong("position_$uriString", -1L)
        if (fastPosition != -1L) return fastPosition
        return getHistory().find { it.uri == uriString }?.position ?: 0L
    }
    
    fun getHistory(): List<PlaybackHistory> {
        val json = prefs.getString(HISTORY_KEY, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<PlaybackHistory>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (e: Exception) {
            emptyList()
        }
    }
    
    private fun saveHistory(history: List<PlaybackHistory>) {
        val json = gson.toJson(history)
        prefs.edit().putString(HISTORY_KEY, json).apply()
    }
    
    fun removeHistoryEntry(uri: Uri) {
        val keys = buildCandidateUriKeys(uri)
        val editor = prefs.edit()
        keys.forEach { editor.remove("position_$it") }
        val history = getHistory().toMutableList()
        if (history.removeAll { it.uri in keys }) {
            editor.putString(HISTORY_KEY, gson.toJson(history))
        }
        editor.apply()
    }

    private fun buildCandidateUriKeys(uri: Uri): Set<String> {
        val keys = linkedSetOf(uri.toString())
        if (uri.scheme.equals("file", ignoreCase = true)) {
            uri.path?.takeIf { it.isNotBlank() }?.let { path ->
                keys.add(path)
                keys.add(Uri.fromFile(java.io.File(path)).toString())
            }
        } else if (uri.scheme.isNullOrBlank() && uri.toString().startsWith("/")) {
            keys.add(Uri.fromFile(java.io.File(uri.toString())).toString())
        }
        return keys
    }

    fun clearHistory() {
        val editor = prefs.edit()
        editor.remove(HISTORY_KEY)
        for (key in prefs.all.keys) {
            if (key.startsWith("position_")) {
                editor.remove(key)
            }
        }
        editor.apply()
    }
}