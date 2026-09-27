package com.example.memeplayer.moment

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.JsonParser

/**
 * Manages persisting and loading Saved Moments into an isolated SharedPreferences file ("meme_moments").
 * Completely decoupled from PlaybackHistoryService and SQLite databases.
 */
class SavedMomentRepository(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    companion object {
        const val PREFS_NAME = "meme_moments"
        private const val KEY_PREFIX = "moments_"
        private val gson = Gson()

        fun getStorageKey(videoKey: String): String {
            return KEY_PREFIX + videoKey.trim()
        }

        /**
         * Defensive JSON parser: skips invalid or malformed entries without throwing.
         */
        fun parseMomentsJson(jsonString: String): List<SavedMoment> {
            if (jsonString.isBlank()) return emptyList()
            return try {
                val jsonElement = JsonParser.parseString(jsonString)
                if (!jsonElement.isJsonArray) return emptyList()

                val array = jsonElement.asJsonArray
                val result = mutableListOf<SavedMoment>()

                for (element in array) {
                    try {
                        val moment = gson.fromJson(element, SavedMoment::class.java)
                        if (moment != null && moment.isValid()) {
                            result.add(moment)
                        }
                    } catch (_: Exception) {
                        // Skip corrupt entry defensively
                    }
                }
                result
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    /**
     * Retrieves all saved moments for the given videoKey, skipping any corrupted entries.
     */
    fun getMoments(videoKey: String): List<SavedMoment> {
        val trimmedKey = videoKey.trim()
        if (trimmedKey.isEmpty()) return emptyList()

        val jsonString = prefs.getString(getStorageKey(trimmedKey), null) ?: return emptyList()
        return parseMomentsJson(jsonString)
    }

    /**
     * Persists a new moment for the video, validating fields beforehand.
     */
    fun saveMoment(moment: SavedMoment): Boolean {
        if (!moment.isValid()) return false

        val current = getMoments(moment.videoKey).toMutableList()
        current.add(moment)
        return persistMoments(moment.videoKey, current)
    }

    /**
     * Deletes a moment by id for the given videoKey.
     */
    fun deleteMoment(videoKey: String, momentId: String): Boolean {
        val current = getMoments(videoKey).toMutableList()
        val removed = current.removeAll { it.id == momentId }
        if (removed) {
            persistMoments(videoKey, current)
            return true
        }
        return false
    }

    fun parseMomentsJson(jsonString: String): List<SavedMoment> {
        return Companion.parseMomentsJson(jsonString)
    }

    private fun persistMoments(videoKey: String, moments: List<SavedMoment>): Boolean {
        return try {
            val validMoments = moments.filter { it.isValid() }
            val jsonString = gson.toJson(validMoments)
            prefs.edit().putString(getStorageKey(videoKey), jsonString).commit()
        } catch (_: Exception) {
            false
        }
    }
}
