package com.example.memeplayer.core_lib.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformBucketerTest {
    @Test
    fun bucket_normalizes_magnitudes_into_requested_bar_count() {
        val bucketer = WaveformBucketer(bucketCount = 4)
        val samples = listOf(
            TimestampedMagnitude(0L, 10f),
            TimestampedMagnitude(250L, 20f),
            TimestampedMagnitude(500L, 40f),
            TimestampedMagnitude(750L, 5f)
        )

        val bars = bucketer.bucket(durationMs = 1_000L, samples = samples)

        assertEquals(4, bars.size)
        assertEquals(1f, bars.maxOrNull() ?: 0f, 0.0001f)
        assertTrue(bars[2] > bars[0])
    }
}
