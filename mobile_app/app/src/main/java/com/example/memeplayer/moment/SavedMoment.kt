package com.example.memeplayer.moment

/**
 * Data model representing a user-saved A-B loop moment for a video.
 */
data class SavedMoment(
    val id: String,
    val videoKey: String,
    val name: String,
    val startMs: Long,
    val endMs: Long,
    val createdAt: Long = System.currentTimeMillis()
) {
    /**
     * Validates that the moment has valid timing, non-empty name, and valid identifiers.
     */
    fun isValid(): Boolean {
        return id.isNotBlank() &&
                videoKey.isNotBlank() &&
                name.trim().isNotEmpty() &&
                startMs >= 0L &&
                endMs > startMs
    }

    /**
     * Calculates the fractional position on timeline [0.0..1.0] for a given duration.
     */
    fun getProgressRatio(durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (startMs.toFloat() / durationMs).coerceIn(0f, 1f)
    }
}
