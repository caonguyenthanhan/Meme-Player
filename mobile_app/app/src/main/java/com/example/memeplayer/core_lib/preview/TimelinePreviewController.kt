package com.example.memeplayer.core_lib.preview

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.File
import java.nio.ByteBuffer
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs

data class PreviewBitmapResult(
    val bitmap: Bitmap,
    val requestedPositionMs: Long,
    val resolvedPositionMs: Long,
    val sourceLabel: String
)

class TimelinePreviewController(
    context: Context
) {
    companion object {
        private val sceneSamplesCache = java.util.concurrent.ConcurrentHashMap<String, List<PreviewSceneSample>>()
        private val waveformCache = java.util.concurrent.ConcurrentHashMap<String, List<Float>>()
    }
    
    private val appContext = context.applicationContext
    private val config = PreviewConfigLoader(appContext).load()
    private val frameCache = PreviewFrameCache<String, Bitmap>(config.previewCacheEntries)
    private val storyboardSheetCache = PreviewFrameCache<String, Bitmap>(config.storyboardSheetCacheEntries)
    private val storyboardParser = WebVttStoryboardParser()
    private val waveformBucketer = WaveformBucketer(config.waveformBarCount)
    private val smartSelector = SmartPreviewSelector(config.smartPreviewSnapRadiusMs)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val previewExecutor = Executors.newSingleThreadExecutor()
    private val analysisExecutor = Executors.newSingleThreadExecutor()
    private val requestToken = AtomicLong(0L)

    @Volatile
    private var released = false

    @Volatile
    private var currentMediaUri: Uri? = null

    @Volatile
    private var storyboardUri: Uri? = null

    @Volatile
    private var durationMs: Long = 0L

    @Volatile
    private var storyboardCues: List<StoryboardCue> = emptyList()

    @Volatile
    private var sceneSamples: List<PreviewSceneSample> = emptyList()

    private var previewRetriever: MediaMetadataRetriever? = null
    private var waveformListener: ((List<Float>) -> Unit)? = null

    private fun getCacheKey(uri: Uri): String {
        return uri.toString()
    }

    fun attachMedia(
        mediaUri: Uri,
        initialDurationMs: Long = 0L,
        explicitStoryboardUri: Uri? = null,
        onWaveformReady: ((List<Float>) -> Unit)? = null
    ) {
        val cacheKey = getCacheKey(mediaUri)
        val cachedSceneSamples = sceneSamplesCache[cacheKey]
        val cachedWaveform = waveformCache[cacheKey]

        currentMediaUri = mediaUri
        storyboardUri = explicitStoryboardUri
        durationMs = initialDurationMs.coerceAtLeast(0L)
        waveformListener = onWaveformReady
        storyboardCues = emptyList()
        sceneSamples = cachedSceneSamples ?: emptyList()
        frameCache.clear()
        storyboardSheetCache.clear()
        releasePreviewRetriever()
        
        if (cachedWaveform != null) {
            onWaveformReady?.invoke(cachedWaveform)
        } else {
            onWaveformReady?.invoke(List(config.waveformBarCount) { 0f })
        }

        loadStoryboardAsync()
        
        if (onWaveformReady != null && cachedWaveform == null) {
            extractWaveformAsync(cacheKey)
        }
        if (cachedSceneSamples == null) {
            buildSmartPreviewIndexAsync(cacheKey)
        }
    }

    fun updateDuration(newDurationMs: Long) {
        if (newDurationMs > 0) {
            durationMs = newDurationMs
        }
    }

    fun requestPreview(
        requestedPositionMs: Long,
        onResult: (PreviewBitmapResult) -> Unit
    ) {
        val mediaUri = currentMediaUri ?: return
        val boundedPosition = requestedPositionMs.coerceAtLeast(0L)
        val token = requestToken.incrementAndGet()

        previewExecutor.execute {
            if (released) return@execute

            val cue = storyboardCues.firstOrNull { boundedPosition in it.startMs until it.endMs }
            val result = if (cue != null) {
                loadStoryboardPreview(mediaUri, cue, boundedPosition)
            } else {
                loadFramePreview(mediaUri, boundedPosition)
            }

            if (result != null && token == requestToken.get() && !released) {
                mainHandler.post {
                    if (!released && token == requestToken.get()) {
                        onResult(result)
                    }
                }
            }
        }
    }

    fun release() {
        released = true
        requestToken.incrementAndGet()
        releasePreviewRetriever()
        frameCache.clear()
        storyboardSheetCache.clear()
        previewExecutor.shutdownNow()
        analysisExecutor.shutdownNow()
    }

    private fun loadStoryboardAsync() {
        val mediaUri = currentMediaUri ?: return
        analysisExecutor.execute {
            val candidate = storyboardUri ?: locateStoryboardUri(mediaUri)
            if (candidate == null || released) return@execute

            val contents = readText(candidate) ?: return@execute
            val parsed = storyboardParser.parse(contents)
            if (!released) {
                storyboardUri = candidate
                storyboardCues = parsed
            }
        }
    }

    private fun extractWaveformAsync(cacheKey: String) {
        val mediaUri = currentMediaUri ?: return
        analysisExecutor.execute {
            if (released) return@execute

            val result = runCatching { extractWaveform(mediaUri) }.getOrNull()
                ?: List(config.waveformBarCount) { 0f }

            waveformCache[cacheKey] = result

            if (!released && currentMediaUri == mediaUri) {
                mainHandler.post {
                    if (!released && currentMediaUri == mediaUri) {
                        waveformListener?.invoke(result)
                    }
                }
            }
        }
    }

    private fun buildSmartPreviewIndexAsync(cacheKey: String) {
        val mediaUri = currentMediaUri ?: return
        analysisExecutor.execute {
            if (released) return@execute
            val result = buildSceneSamples(mediaUri)
            sceneSamplesCache[cacheKey] = result
            if (!released && currentMediaUri == mediaUri) {
                sceneSamples = result
            }
        }
    }

    private fun loadStoryboardPreview(
        mediaUri: Uri,
        cue: StoryboardCue,
        requestedPositionMs: Long
    ): PreviewBitmapResult? {
        val resolvedImageUri = resolveStoryboardImageUri(cue.imagePath) ?: return loadFramePreview(mediaUri, requestedPositionMs)
        val cacheKey = buildStoryboardCacheKey(resolvedImageUri, cue)
        frameCache.get(cacheKey)?.let {
            return PreviewBitmapResult(
                bitmap = it,
                requestedPositionMs = requestedPositionMs,
                resolvedPositionMs = cue.startMs,
                sourceLabel = "Storyboard"
            )
        }

        val spriteSheet = loadStoryboardSheet(resolvedImageUri) ?: return loadFramePreview(mediaUri, requestedPositionMs)
        val frameBitmap = cropStoryboardFrame(spriteSheet, cue.crop) ?: return loadFramePreview(mediaUri, requestedPositionMs)
        frameCache.put(cacheKey, frameBitmap)
        return PreviewBitmapResult(
            bitmap = frameBitmap,
            requestedPositionMs = requestedPositionMs,
            resolvedPositionMs = cue.startMs,
            sourceLabel = "Storyboard"
        )
    }

    private fun loadFramePreview(
        mediaUri: Uri,
        requestedPositionMs: Long
    ): PreviewBitmapResult? {
        val snappedTime = smartSelector.select(requestedPositionMs, sceneSamples)
        val bucketedTime = bucketTime(snappedTime)
        val cacheKey = buildFrameCacheKey(mediaUri, bucketedTime)
        frameCache.get(cacheKey)?.let {
            return PreviewBitmapResult(
                bitmap = it,
                requestedPositionMs = requestedPositionMs,
                resolvedPositionMs = bucketedTime,
                sourceLabel = if (bucketedTime == requestedPositionMs) "Frame" else "Smart"
            )
        }

        val retriever = ensurePreviewRetriever(mediaUri) ?: return null
        val bitmap = try {
            retriever.getFrameAtTime(bucketedTime * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Exception) {
            null
        } ?: return null

        frameCache.put(cacheKey, bitmap)
        return PreviewBitmapResult(
            bitmap = bitmap,
            requestedPositionMs = requestedPositionMs,
            resolvedPositionMs = bucketedTime,
            sourceLabel = if (bucketedTime == requestedPositionMs) "Frame" else "Smart"
        )
    }

    private fun ensurePreviewRetriever(mediaUri: Uri): MediaMetadataRetriever? {
        if (previewRetriever != null) {
            return previewRetriever
        }
        return try {
            MediaMetadataRetriever().apply {
                setDataSource(appContext, mediaUri)
                previewRetriever = this
            }
        } catch (_: Exception) {
            releasePreviewRetriever()
            null
        }
    }

    private fun releasePreviewRetriever() {
        try {
            previewRetriever?.release()
        } catch (_: Exception) {
        }
        previewRetriever = null
    }

    private fun locateStoryboardUri(mediaUri: Uri): Uri? {
        if (mediaUri.scheme?.lowercase(Locale.ROOT) != "file") {
            return null
        }
        val mediaPath = mediaUri.path ?: return null
        val mediaFile = File(mediaPath)
        val parent = mediaFile.parentFile ?: return null
        val baseName = mediaFile.nameWithoutExtension
        val candidates = listOf(
            "$baseName.storyboard.vtt",
            "$baseName.preview.vtt",
            "$baseName.thumbs.vtt",
            "$baseName.vtt"
        )
        return candidates
            .map { File(parent, it) }
            .firstOrNull { it.exists() && it.isFile }
            ?.let(Uri::fromFile)
    }

    private fun resolveStoryboardImageUri(imagePath: String): Uri? {
        if (imagePath.startsWith("content://", ignoreCase = true) ||
            imagePath.startsWith("file://", ignoreCase = true)
        ) {
            return Uri.parse(imagePath)
        }
        if (imagePath.startsWith("/")) {
            return Uri.fromFile(File(imagePath))
        }

        val baseUri = storyboardUri ?: return null
        return if (baseUri.scheme?.lowercase(Locale.ROOT) == "file") {
            val baseFile = File(baseUri.path ?: return null)
            Uri.fromFile(File(baseFile.parentFile, imagePath))
        } else {
            null
        }
    }

    private fun loadStoryboardSheet(imageUri: Uri): Bitmap? {
        val cacheKey = imageUri.toString()
        storyboardSheetCache.get(cacheKey)?.let { return it }
        val bitmap = decodeBitmap(imageUri) ?: return null
        storyboardSheetCache.put(cacheKey, bitmap)
        return bitmap
    }

    private fun cropStoryboardFrame(sheet: Bitmap, crop: StoryboardCrop?): Bitmap? {
        if (crop == null) {
            return sheet
        }
        val safeWidth = crop.width.coerceAtMost(sheet.width - crop.x)
        val safeHeight = crop.height.coerceAtMost(sheet.height - crop.y)
        if (crop.x < 0 || crop.y < 0 || safeWidth <= 0 || safeHeight <= 0) {
            return null
        }
        return Bitmap.createBitmap(sheet, crop.x, crop.y, safeWidth, safeHeight)
    }

    private fun decodeBitmap(uri: Uri): Bitmap? {
        return try {
            when (uri.scheme?.lowercase(Locale.ROOT)) {
                "file" -> BitmapFactory.decodeFile(uri.path)
                else -> appContext.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readText(uri: Uri): String? {
        return try {
            when (uri.scheme?.lowercase(Locale.ROOT)) {
                "file" -> File(uri.path ?: return null).readText()
                else -> appContext.contentResolver.openInputStream(uri)
                    ?.bufferedReader()
                    ?.use { it.readText() }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun extractWaveform(mediaUri: Uri): List<Float> {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(appContext, mediaUri, emptyMap())
            val trackIndex = selectWaveformTrackIndex(extractor) ?: return List(config.waveformBarCount) { 0f }
            extractor.selectTrack(trackIndex)

            val trackFormat = extractor.getTrackFormat(trackIndex)
            val maxInputSize = trackFormat.getIntegerSafely(MediaFormat.KEY_MAX_INPUT_SIZE)?.coerceAtLeast(8_192) ?: 65_536
            val buffer = ByteBuffer.allocate(maxInputSize)
            val sampleMagnitudes = mutableListOf<TimestampedMagnitude>()
            var sampleCounter = 0

            while (sampleMagnitudes.size < config.waveformMaxSamples) {
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime
                if (sampleTimeUs >= 0) {
                    if (sampleCounter % 2 == 0) {
                        sampleMagnitudes.add(
                            TimestampedMagnitude(
                                timeMs = sampleTimeUs / 1000,
                                magnitude = sampleSize.toFloat()
                            )
                        )
                    }
                    sampleCounter++
                }
                if (!extractor.advance()) break
            }

            val resolvedDuration = resolveDurationMs(mediaUri)
            waveformBucketer.bucket(resolvedDuration, sampleMagnitudes)
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun selectWaveformTrackIndex(extractor: MediaExtractor): Int? {
        var fallbackIndex: Int? = null
        for (index in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(index)
            val mimeType = format.getString(MediaFormat.KEY_MIME) ?: continue
            if (mimeType.startsWith("audio/")) {
                return index
            }
            if (fallbackIndex == null && mimeType.startsWith("video/")) {
                fallbackIndex = index
            }
        }
        return fallbackIndex
    }

    private fun buildSceneSamples(mediaUri: Uri): List<PreviewSceneSample> {
        val resolvedDuration = resolveDurationMs(mediaUri)
        if (resolvedDuration <= 0L) {
            return emptyList()
        }

        val retriever = try {
            MediaMetadataRetriever().apply {
                setDataSource(appContext, mediaUri)
            }
        } catch (_: Exception) {
            return emptyList()
        }

        return try {
            val results = mutableListOf<PreviewSceneSample>()
            var previousSignature: FloatArray? = null
            var currentTime = 0L
            var sampleCount = 0

            while (currentTime <= resolvedDuration && sampleCount < config.maxSceneSamples) {
                val bitmap = try {
                    retriever.getFrameAtTime(currentTime * 1000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } catch (_: Exception) {
                    null
                }
                val signature = bitmap?.let(::createLumaSignature)
                val lastSignature = previousSignature
                if (signature != null && lastSignature != null) {
                    val score = signature.indices.sumOf { index ->
                        abs(signature[index] - lastSignature[index]).toDouble()
                    }.toFloat()
                    results.add(PreviewSceneSample(timeMs = currentTime, score = score))
                }
                if (signature != null) {
                    previousSignature = signature
                }
                currentTime += config.shotSampleIntervalMs
                sampleCount++
            }

            results
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun createLumaSignature(bitmap: Bitmap): FloatArray {
        val scaled = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
        val signature = FloatArray(16)
        val pixels = IntArray(64)
        scaled.getPixels(pixels, 0, 8, 0, 0, 8, 8)
        for (blockIndex in 0 until 16) {
            val blockX = (blockIndex % 4) * 2
            val blockY = (blockIndex / 4) * 2
            var total = 0f
            for (y in blockY until blockY + 2) {
                for (x in blockX until blockX + 2) {
                    val color = pixels[(y * 8) + x]
                    val red = (color shr 16) and 0xFF
                    val green = (color shr 8) and 0xFF
                    val blue = color and 0xFF
                    total += (0.2126f * red) + (0.7152f * green) + (0.0722f * blue)
                }
            }
            signature[blockIndex] = total / 4f
        }
        if (scaled != bitmap) {
            scaled.recycle()
        }
        return signature
    }

    private fun resolveDurationMs(mediaUri: Uri): Long {
        if (durationMs > 0L) {
            return durationMs
        }
        val resolved = try {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(appContext, mediaUri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            }
        } catch (_: Exception) {
            0L
        }
        if (resolved > 0L) {
            durationMs = resolved
        }
        return resolved
    }

    private fun bucketTime(positionMs: Long): Long {
        val bucket = config.thumbnailBucketMs.coerceAtLeast(1L)
        return ((positionMs / bucket) * bucket).coerceAtLeast(0L)
    }

    private fun buildFrameCacheKey(mediaUri: Uri, bucketedTimeMs: Long): String {
        return "${mediaUri}|frame|$bucketedTimeMs"
    }

    private fun buildStoryboardCacheKey(imageUri: Uri, cue: StoryboardCue): String {
        return "${imageUri}|storyboard|${cue.startMs}|${cue.endMs}|${cue.crop?.x}|${cue.crop?.y}|${cue.crop?.width}|${cue.crop?.height}"
    }

    private fun MediaFormat.getIntegerSafely(key: String): Int? {
        return if (containsKey(key)) getInteger(key) else null
    }

    private inline fun <T : AutoCloseable?, R> T.use(block: (T) -> R): R {
        try {
            return block(this)
        } finally {
            this?.close()
        }
    }
}
