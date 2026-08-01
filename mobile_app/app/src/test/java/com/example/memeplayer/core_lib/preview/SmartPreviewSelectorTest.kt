package com.example.memeplayer.core_lib.preview

import org.junit.Assert.assertEquals
import org.junit.Test

class SmartPreviewSelectorTest {
    @Test
    fun select_prefers_highest_scene_change_inside_snap_radius() {
        val selector = SmartPreviewSelector(snapRadiusMs = 2_000L)
        val samples = listOf(
            PreviewSceneSample(timeMs = 9_000L, score = 0.2f),
            PreviewSceneSample(timeMs = 10_500L, score = 0.9f),
            PreviewSceneSample(timeMs = 11_000L, score = 0.5f)
        )

        val selected = selector.select(requestedPositionMs = 10_000L, sceneSamples = samples)

        assertEquals(10_500L, selected)
    }

    @Test
    fun select_returns_requested_time_when_no_scene_change_is_nearby() {
        val selector = SmartPreviewSelector(snapRadiusMs = 500L)
        val samples = listOf(PreviewSceneSample(timeMs = 2_000L, score = 1f))

        val selected = selector.select(requestedPositionMs = 10_000L, sceneSamples = samples)

        assertEquals(10_000L, selected)
    }
}
