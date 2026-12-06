package com.example.memeplayer.core_lib.discovery

import kotlin.math.abs
import kotlin.random.Random

/**
 * Pure calculator for safe random timestamp jumps inside a video.
 * Avoids intro/outro tails (default 10%..85%) and avoids landing right next to the current position.
 */
object RandomPositionCalculator {
    const val MIN_DURATION_MS = 15_000L
    const val DEFAULT_MIN_FRACTION = 0.10
    const val DEFAULT_MAX_FRACTION = 0.85

    fun computeRandomPosition(
        durationMs: Long,
        currentPositionMs: Long = 0L,
        minFraction: Double = DEFAULT_MIN_FRACTION,
        maxFraction: Double = DEFAULT_MAX_FRACTION,
        random: Random = Random.Default
    ): Long {
        if (durationMs < MIN_DURATION_MS) return 0L
        val safeMin = minFraction.coerceIn(0.0, 0.9)
        val safeMax = maxFraction.coerceIn(safeMin + 0.05, 0.98)
        val startMs = (durationMs * safeMin).toLong()
        val endMs = (durationMs * safeMax).toLong()
        if (endMs <= startMs) return startMs

        val minSeparation = (durationMs * 0.05).toLong().coerceAtLeast(2_000L)
        var chosen = startMs + random.nextLong(endMs - startMs)
        repeat(4) {
            if (abs(chosen - currentPositionMs) >= minSeparation) {
                return chosen
            }
            chosen = startMs + random.nextLong(endMs - startMs)
        }
        return chosen
    }
}
