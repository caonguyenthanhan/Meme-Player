package com.example.memeplayer.core_lib.preview

data class PlayerPreviewConfig(
    val thumbnailBucketMs: Long = 250L,
    val previewCacheEntries: Int = 48,
    val storyboardSheetCacheEntries: Int = 6,
    val waveformBarCount: Int = 96,
    val waveformMaxSamples: Int = 20_000,
    val shotSampleIntervalMs: Long = 2_000L,
    val maxSceneSamples: Int = 180,
    val smartPreviewSnapRadiusMs: Long = 2_000L
)

data class StoryboardCrop(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int
)

data class StoryboardCue(
    val startMs: Long,
    val endMs: Long,
    val imagePath: String,
    val crop: StoryboardCrop? = null
)

data class TimestampedMagnitude(
    val timeMs: Long,
    val magnitude: Float
)

data class PreviewSceneSample(
    val timeMs: Long,
    val score: Float
)
