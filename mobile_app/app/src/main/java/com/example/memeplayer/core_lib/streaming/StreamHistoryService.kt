package com.example.memeplayer.core_lib.streaming

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class StreamHistoryEntry(
    val url: String,
    val label: String,
    val lastOpenedAt: Long
)

class StreamHistoryService(context: Context) {
    private val prefs = context.getSharedPreferences("stream_history", Context.MODE_PRIVATE)
    private val gson = Gson()

    companion object {
        private const val STREAM_HISTORY_KEY = "stream_history_entries"
        private const val MAX_STREAM_HISTORY_SIZE = 20
    }

    fun save(url: String, label: String = url) {
        val items = getAll().toMutableList()
        items.removeAll { it.url == url }
        items.add(
            0,
            StreamHistoryEntry(
                url = url,
                label = label,
                lastOpenedAt = System.currentTimeMillis()
            )
        )
        if (items.size > MAX_STREAM_HISTORY_SIZE) {
            items.subList(MAX_STREAM_HISTORY_SIZE, items.size).clear()
        }
        prefs.edit().putString(STREAM_HISTORY_KEY, gson.toJson(items)).apply()
    }

    fun getAll(): List<StreamHistoryEntry> {
        val json = prefs.getString(STREAM_HISTORY_KEY, null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<StreamHistoryEntry>>() {}.type
            gson.fromJson<List<StreamHistoryEntry>>(json, type).orEmpty()
        }.getOrDefault(emptyList())
    }

    fun clear() {
        prefs.edit().remove(STREAM_HISTORY_KEY).apply()
    }
}
