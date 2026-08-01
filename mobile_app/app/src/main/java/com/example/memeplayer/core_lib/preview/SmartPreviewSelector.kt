package com.example.memeplayer.core_lib.preview

import kotlin.math.abs

class SmartPreviewSelector(
    private val snapRadiusMs: Long
) {
    fun select(requestedPositionMs: Long, sceneSamples: List<PreviewSceneSample>): Long {
        if (sceneSamples.isEmpty()) {
            return requestedPositionMs
        }

        val candidates = sceneSamples.filter { abs(it.timeMs - requestedPositionMs) <= snapRadiusMs }
        if (candidates.isEmpty()) {
            return requestedPositionMs
        }

        return candidates.maxWithOrNull(
            compareBy<PreviewSceneSample> { it.score }
                .thenByDescending { -abs(it.timeMs - requestedPositionMs) }
        )?.timeMs ?: requestedPositionMs
    }
}
