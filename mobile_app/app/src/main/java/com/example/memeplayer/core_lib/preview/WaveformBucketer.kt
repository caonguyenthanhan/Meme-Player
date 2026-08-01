package com.example.memeplayer.core_lib.preview

import kotlin.math.sqrt

class WaveformBucketer(
    private val bucketCount: Int
) {
    fun bucket(durationMs: Long, samples: List<TimestampedMagnitude>): List<Float> {
        if (bucketCount <= 0 || durationMs <= 0L) {
            return emptyList()
        }
        if (samples.isEmpty()) {
            return List(bucketCount) { 0f }
        }

        val buckets = FloatArray(bucketCount)
        samples.forEach { sample ->
            val clampedTime = sample.timeMs.coerceIn(0L, durationMs)
            val index = (((clampedTime.toDouble() / durationMs.toDouble()) * bucketCount).toInt())
                .coerceIn(0, bucketCount - 1)
            buckets[index] = maxOf(buckets[index], sample.magnitude)
        }

        val peak = buckets.maxOrNull()?.takeIf { it > 0f } ?: return List(bucketCount) { 0f }
        return buckets.map { magnitude ->
            sqrt((magnitude / peak).coerceIn(0f, 1f))
        }
    }
}
