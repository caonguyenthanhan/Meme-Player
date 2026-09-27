package com.example.memeplayer.memegrid

enum class MemeGridLayout(val id: String, val title: String, val requiredFrames: Int) {
    HORIZONTAL_3("3_horizontal", "3 Khung Ngang (1x3)", 3),
    VERTICAL_3("3_vertical", "3 Khung Dọc (3x1)", 3),
    VERTICAL_2("2_vertical", "2 Khung Dọc (2x1)", 2),
    GRID_4("4_grid", "4 Khung Lưới (2x2)", 4)
}

data class MemeGridDimensions(
    val slotWidth: Int,
    val slotHeight: Int,
    val gap: Int,
    val captionHeight: Int,
    val totalWidth: Int,
    val totalHeight: Int,
    val layout: MemeGridLayout = MemeGridLayout.HORIZONTAL_3
)

data class CropRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

data class SlotPosition(
    val index: Int,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
)

object MemeGridHelper {
    const val MAX_COMPOSITE_WIDTH = 1440
    const val DEFAULT_GAP = 12
    const val DEFAULT_CAPTION_HEIGHT = 80
    const val MAX_SOURCE_FRAME_DIM = 1280

    /**
     * Validates whether the required number of non-null frames for the given layout are available.
     */
    fun isReadyToCompose(frames: List<Any?>, layout: MemeGridLayout = MemeGridLayout.HORIZONTAL_3): Boolean {
        val required = layout.requiredFrames
        if (frames.size < required) return false
        for (i in 0 until required) {
            if (frames[i] == null) return false
        }
        return true
    }

    /**
     * Calculates composite dimensions for the default 3-frame horizontal layout.
     * Preserved for backward compatibility.
     */
    fun calculateDimensions(
        sourceFrameWidth: Int,
        sourceFrameHeight: Int,
        hasCaption: Boolean,
        maxCompositeWidth: Int = MAX_COMPOSITE_WIDTH,
        gap: Int = DEFAULT_GAP,
        captionHeight: Int = DEFAULT_CAPTION_HEIGHT
    ): MemeGridDimensions {
        return calculateDimensionsForLayout(
            sourceFrameWidth = sourceFrameWidth,
            sourceFrameHeight = sourceFrameHeight,
            hasCaption = hasCaption,
            layout = MemeGridLayout.HORIZONTAL_3,
            maxCompositeWidth = maxCompositeWidth,
            gap = gap,
            captionHeight = captionHeight
        )
    }

    /**
     * Calculates composite dimensions adapting to various multi-frame meme layouts.
     */
    fun calculateDimensionsForLayout(
        sourceFrameWidth: Int,
        sourceFrameHeight: Int,
        hasCaption: Boolean,
        layout: MemeGridLayout,
        maxCompositeWidth: Int = MAX_COMPOSITE_WIDTH,
        gap: Int = DEFAULT_GAP,
        captionHeight: Int = DEFAULT_CAPTION_HEIGHT
    ): MemeGridDimensions {
        val safeSrcWidth = sourceFrameWidth.coerceAtLeast(1)
        val safeSrcHeight = sourceFrameHeight.coerceAtLeast(1)
        val aspectRatio = safeSrcWidth.toFloat() / safeSrcHeight.toFloat()
        val actualCaptionHeight = if (hasCaption) captionHeight else 0
        val captionSpacing = if (hasCaption) gap else 0

        return when (layout) {
            MemeGridLayout.HORIZONTAL_3 -> {
                val totalSlotWidth = (maxCompositeWidth - (2 * gap)).coerceAtLeast(3)
                val slotWidth = totalSlotWidth / 3
                val slotHeight = ((slotWidth / aspectRatio).toInt()).coerceIn(100, 1080)
                val totalWidth = (slotWidth * 3) + (gap * 2)
                val totalHeight = slotHeight + actualCaptionHeight + captionSpacing
                MemeGridDimensions(slotWidth, slotHeight, gap, actualCaptionHeight, totalWidth, totalHeight, layout)
            }
            MemeGridLayout.VERTICAL_3 -> {
                val slotWidth = (maxCompositeWidth / 2).coerceIn(400, 960)
                val slotHeight = ((slotWidth / aspectRatio).toInt()).coerceIn(100, 720)
                val totalWidth = slotWidth
                val totalHeight = (slotHeight * 3) + (gap * 2) + actualCaptionHeight + captionSpacing
                MemeGridDimensions(slotWidth, slotHeight, gap, actualCaptionHeight, totalWidth, totalHeight, layout)
            }
            MemeGridLayout.VERTICAL_2 -> {
                val slotWidth = (maxCompositeWidth / 2).coerceIn(400, 960)
                val slotHeight = ((slotWidth / aspectRatio).toInt()).coerceIn(100, 720)
                val totalWidth = slotWidth
                val totalHeight = (slotHeight * 2) + gap + actualCaptionHeight + captionSpacing
                MemeGridDimensions(slotWidth, slotHeight, gap, actualCaptionHeight, totalWidth, totalHeight, layout)
            }
            MemeGridLayout.GRID_4 -> {
                val totalSlotWidth = (maxCompositeWidth - gap).coerceAtLeast(2)
                val slotWidth = totalSlotWidth / 2
                val slotHeight = ((slotWidth / aspectRatio).toInt()).coerceIn(100, 720)
                val totalWidth = (slotWidth * 2) + gap
                val totalHeight = (slotHeight * 2) + gap + actualCaptionHeight + captionSpacing
                MemeGridDimensions(slotWidth, slotHeight, gap, actualCaptionHeight, totalWidth, totalHeight, layout)
            }
        }
    }

    /**
     * Calculates the bounding rectangle for each slot on the canvas for the selected layout.
     */
    fun calculateSlotPositions(config: MemeGridDimensions): List<SlotPosition> {
        val result = mutableListOf<SlotPosition>()
        val w = config.slotWidth
        val h = config.slotHeight
        val g = config.gap

        when (config.layout) {
            MemeGridLayout.HORIZONTAL_3 -> {
                for (i in 0 until 3) {
                    val left = i * (w + g)
                    result.add(SlotPosition(i, left, 0, left + w, h))
                }
            }
            MemeGridLayout.VERTICAL_3 -> {
                for (i in 0 until 3) {
                    val top = i * (h + g)
                    result.add(SlotPosition(i, 0, top, w, top + h))
                }
            }
            MemeGridLayout.VERTICAL_2 -> {
                for (i in 0 until 2) {
                    val top = i * (h + g)
                    result.add(SlotPosition(i, 0, top, w, top + h))
                }
            }
            MemeGridLayout.GRID_4 -> {
                for (i in 0 until 4) {
                    val col = i % 2
                    val row = i / 2
                    val left = col * (w + g)
                    val top = row * (h + g)
                    result.add(SlotPosition(i, left, top, left + w, top + h))
                }
            }
        }
        return result
    }

    /**
     * Calculates source rect for center-crop mapping onto target slot.
     */
    fun calculateCenterCropRect(
        srcWidth: Int,
        srcHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): CropRect {
        if (srcWidth <= 0 || srcHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) {
            return CropRect(0, 0, srcWidth.coerceAtLeast(0), srcHeight.coerceAtLeast(0))
        }

        val srcRatio = srcWidth.toFloat() / srcHeight.toFloat()
        val targetRatio = targetWidth.toFloat() / targetHeight.toFloat()

        return if (srcRatio > targetRatio) {
            // Source is wider than target: crop left and right
            val cropWidth = (srcHeight * targetRatio).toInt()
            val left = (srcWidth - cropWidth) / 2
            CropRect(left, 0, left + cropWidth, srcHeight)
        } else {
            // Source is taller than target: crop top and bottom
            val cropHeight = (srcWidth / targetRatio).toInt()
            val top = (srcHeight - cropHeight) / 2
            CropRect(0, top, srcWidth, top + cropHeight)
        }
    }

    /**
     * Calculates scaling factor to keep high-res frames bounded under memory limits.
     */
    fun calculateDownscaleFactor(width: Int, height: Int, maxDim: Int = MAX_SOURCE_FRAME_DIM): Float {
        val maxSource = maxOf(width, height)
        if (maxSource <= maxDim || maxDim <= 0) return 1.0f
        return maxDim.toFloat() / maxSource.toFloat()
    }

    /**
     * Trims and sanitizes caption text.
     */
    fun sanitizeCaption(caption: String?): String {
        return caption?.trim() ?: ""
    }

    /**
     * Formats export filename for MediaStore.
     */
    fun generateFilename(timestamp: Long = System.currentTimeMillis()): String {
        return "MemePlayer_MemeGrid_$timestamp.png"
    }
}
