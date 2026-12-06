package com.example.memeplayer.core_lib.discovery

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlin.random.Random

data class DiscoveryProgress(
    val seenCount: Int,
    val totalCount: Int,
    val cycleNumber: Int
)

/**
 * Manages non-repeating random video discovery cycles ("Smart Random") per source key
 * (e.g., folder path or MediaStore library). Persists seen URIs and cycle count so
 * discovery sessions can resume across app restarts without repeating videos in a cycle.
 */
class DiscoverySessionManager(
    private val prefs: SharedPreferences,
    private val random: Random = Random.Default
) {
    constructor(context: Context) : this(
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val gson = Gson()
    private val stringListType = object : TypeToken<List<String>>() {}.type

    fun buildSmartRandomQueue(
        sourceKey: String,
        candidateUris: List<String>
    ): Pair<List<String>, DiscoveryProgress> {
        val uniqueCandidates = candidateUris.filter { it.isNotBlank() }.distinct()
        if (uniqueCandidates.isEmpty()) {
            return emptyList<String>() to DiscoveryProgress(0, 0, getCycleNumber(sourceKey))
        }

        val candidateSet = uniqueCandidates.toSet()
        val seen = getSeenUris(sourceKey).filter { it in candidateSet }.toMutableSet()
        var cycle = getCycleNumber(sourceKey)
        val lastPlayed = getLastPlayedUri(sourceKey)

        var unseen = uniqueCandidates.filter { it !in seen }
        if (unseen.isEmpty()) {
            // Full cycle completed: start a fresh cycle without repeating lastPlayed first
            seen.clear()
            cycle += 1
            saveSeenUris(sourceKey, emptySet())
            saveCycleNumber(sourceKey, cycle)
            unseen = uniqueCandidates
        }

        val shuffled = unseen.shuffled(random).toMutableList()
        if (shuffled.size > 1 && lastPlayed != null && shuffled.first() == lastPlayed) {
            val swapIndex = 1 + random.nextInt(shuffled.size - 1)
            val tmp = shuffled[0]
            shuffled[0] = shuffled[swapIndex]
            shuffled[swapIndex] = tmp
        }

        val progress = DiscoveryProgress(
            seenCount = seen.size,
            totalCount = uniqueCandidates.size,
            cycleNumber = cycle
        )
        return shuffled to progress
    }

    fun markExplored(sourceKey: String, uri: String, totalCount: Int = 0): DiscoveryProgress {
        if (sourceKey.isBlank() || uri.isBlank()) {
            return DiscoveryProgress(0, totalCount, 1)
        }
        val seen = getSeenUris(sourceKey).toMutableSet()
        seen.add(uri)
        saveSeenUris(sourceKey, seen)
        prefs.edit().putString(keyLast(sourceKey), uri).apply()
        val history = getHistory(sourceKey).toMutableList()
        if (history.lastOrNull() != uri) {
            history.add(uri)
            while (history.size > MAX_HISTORY) {
                history.removeAt(0)
            }
            saveHistory(sourceKey, history)
        }
        return DiscoveryProgress(
            seenCount = seen.size,
            totalCount = maxOf(totalCount, seen.size),
            cycleNumber = getCycleNumber(sourceKey)
        )
    }

    fun getProgress(sourceKey: String, candidateUris: List<String>): DiscoveryProgress {
        val unique = candidateUris.filter { it.isNotBlank() }.distinct()
        if (unique.isEmpty()) return DiscoveryProgress(0, 0, getCycleNumber(sourceKey))
        val candidateSet = unique.toSet()
        val seenCount = getSeenUris(sourceKey).count { it in candidateSet }
        return DiscoveryProgress(seenCount, unique.size, getCycleNumber(sourceKey))
    }

    fun getHistory(sourceKey: String): List<String> {
        val raw = prefs.getString(keyHistory(sourceKey), null) ?: return emptyList()
        return runCatching {
            gson.fromJson<List<String>>(raw, stringListType) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun resetSession(sourceKey: String) {
        prefs.edit()
            .remove(keySeen(sourceKey))
            .remove(keyCycle(sourceKey))
            .remove(keyLast(sourceKey))
            .remove(keyHistory(sourceKey))
            .apply()
    }

    private fun getSeenUris(sourceKey: String): Set<String> {
        val raw = prefs.getString(keySeen(sourceKey), null) ?: return emptySet()
        return runCatching {
            (gson.fromJson<List<String>>(raw, stringListType) ?: emptyList()).toSet()
        }.getOrDefault(emptySet())
    }

    private fun saveSeenUris(sourceKey: String, uris: Set<String>) {
        prefs.edit().putString(keySeen(sourceKey), gson.toJson(uris.toList())).apply()
    }

    private fun saveHistory(sourceKey: String, uris: List<String>) {
        prefs.edit().putString(keyHistory(sourceKey), gson.toJson(uris)).apply()
    }

    private fun getCycleNumber(sourceKey: String): Int = prefs.getInt(keyCycle(sourceKey), 1).coerceAtLeast(1)

    private fun saveCycleNumber(sourceKey: String, cycle: Int) {
        prefs.edit().putInt(keyCycle(sourceKey), cycle.coerceAtLeast(1)).apply()
    }

    private fun getLastPlayedUri(sourceKey: String): String? = prefs.getString(keyLast(sourceKey), null)

    private fun normalizeKey(sourceKey: String): String = sourceKey.trim().hashCode().toString()
    private fun keySeen(sourceKey: String) = "seen_${normalizeKey(sourceKey)}"
    private fun keyCycle(sourceKey: String) = "cycle_${normalizeKey(sourceKey)}"
    private fun keyLast(sourceKey: String) = "last_${normalizeKey(sourceKey)}"
    private fun keyHistory(sourceKey: String) = "hist_${normalizeKey(sourceKey)}"

    companion object {
        const val PREFS_NAME = "discovery_session"
        private const val MAX_HISTORY = 100
    }
}
