package com.example.memeplayer.transcript

/**
 * Pure Kotlin helper for Transcript filtering and cue selection logic.
 * Ensures 100% testability with zero Android framework dependencies.
 */
object TranscriptHelper {

    fun filterCues(
        cues: List<Triple<Long, Long, String>>,
        query: String
    ): List<Triple<Long, Long, String>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return cues
        return cues.filter { (_, _, text) ->
            text.contains(trimmed, ignoreCase = true)
        }
    }

    fun findActiveCueIndex(
        cues: List<Triple<Long, Long, String>>,
        positionMs: Long
    ): Int {
        return cues.indexOfFirst { (start, end, _) ->
            positionMs in start..end
        }
    }

    fun isValidLoopRange(startMs: Long, endMs: Long): Boolean {
        return startMs >= 0L && endMs > startMs
    }
}
