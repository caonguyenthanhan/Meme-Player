package com.example.memeplayer.memegrid

import org.junit.Assert.*
import org.junit.Test

class MemeGridHelperTest {

    // ==========================================
    // 1. Frame Validation Tests
    // ==========================================

    @Test
    fun frameValidation_zeroFrames_returnsFalse() {
        val frames = emptyList<Any?>()
        assertFalse(MemeGridHelper.isReadyToCompose(frames))
    }

    @Test
    fun frameValidation_oneFrame_returnsFalse() {
        val frames = listOf("frame1", null, null)
        assertFalse(MemeGridHelper.isReadyToCompose(frames))
    }

    @Test
    fun frameValidation_twoFrames_returnsFalse() {
        val frames = listOf("frame1", "frame2", null)
        assertFalse(MemeGridHelper.isReadyToCompose(frames))
    }

    @Test
    fun frameValidation_threeValidFrames_returnsTrue() {
        val frames = listOf("frame1", "frame2", "frame3")
        assertTrue(MemeGridHelper.isReadyToCompose(frames, MemeGridLayout.HORIZONTAL_3))
        assertTrue(MemeGridHelper.isReadyToCompose(frames, MemeGridLayout.VERTICAL_3))
    }

    @Test
    fun frameValidation_fourFramesForGrid4_returnsTrue() {
        val frames = listOf("frame1", "frame2", "frame3", "frame4")
        assertTrue(MemeGridHelper.isReadyToCompose(frames, MemeGridLayout.GRID_4))
    }

    @Test
    fun frameValidation_twoFramesForVertical2_returnsTrue() {
        val frames = listOf("frame1", "frame2")
        assertTrue(MemeGridHelper.isReadyToCompose(frames, MemeGridLayout.VERTICAL_2))
    }

    @Test
    fun frameValidation_insufficientFramesForVertical2_returnsFalse() {
        val frames = listOf("frame1", null)
        assertFalse(MemeGridHelper.isReadyToCompose(frames, MemeGridLayout.VERTICAL_2))
    }

    @Test
    fun frameValidation_insufficientFramesForGrid4_returnsFalse() {
        val frames = listOf("frame1", "frame2", "frame3")
        assertFalse(MemeGridHelper.isReadyToCompose(frames, MemeGridLayout.GRID_4))
    }

    @Test
    fun frameValidation_nullOrInvalidEntry_returnsFalse() {
        val framesWithNullMiddle = listOf("frame1", null, "frame3")
        assertFalse(MemeGridHelper.isReadyToCompose(framesWithNullMiddle))
    }

    // ==========================================
    // 2. Dimension Calculation Tests
    // ==========================================

    @Test
    fun dimensionCalculation_normal16by9Resolution_calculatesEqualSlotsAndTotal() {
        // Standard 1080p source (1920x1080 -> 16:9)
        val dims = MemeGridHelper.calculateDimensions(
            sourceFrameWidth = 1920,
            sourceFrameHeight = 1080,
            hasCaption = false,
            maxCompositeWidth = 1440,
            gap = 12
        )

        // totalSlotWidth = 1440 - 2 * 12 = 1416
        // slotWidth = 1416 / 3 = 472
        assertEquals(472, dims.slotWidth)
        // aspectRatio = 16/9, slotHeight = 472 / (16/9) = 265
        assertTrue(dims.slotHeight in 264..266)
        assertEquals(12, dims.gap)
        assertEquals(0, dims.captionHeight)
        assertEquals((472 * 3) + (12 * 2), dims.totalWidth)
        assertEquals(dims.slotHeight, dims.totalHeight)
    }

    @Test
    fun dimensionCalculation_differentAspectRatios_preservesRatio() {
        // Square aspect ratio (1:1)
        val squareDims = MemeGridHelper.calculateDimensions(
            sourceFrameWidth = 1000,
            sourceFrameHeight = 1000,
            hasCaption = false,
            maxCompositeWidth = 1200,
            gap = 10
        )
        // slotWidth = (1200 - 20) / 3 = 393
        assertEquals(393, squareDims.slotWidth)
        assertEquals(393, squareDims.slotHeight)

        // Ultra-wide (21:9)
        val wideDims = MemeGridHelper.calculateDimensions(
            sourceFrameWidth = 2560,
            sourceFrameHeight = 1080,
            hasCaption = false,
            maxCompositeWidth = 1440,
            gap = 12
        )
        assertTrue(wideDims.slotHeight < wideDims.slotWidth)
    }

    @Test
    fun dimensionCalculation_withCaption_includesCaptionAndGapInHeight() {
        val dims = MemeGridHelper.calculateDimensions(
            sourceFrameWidth = 1920,
            sourceFrameHeight = 1080,
            hasCaption = true,
            maxCompositeWidth = 1440,
            gap = 12,
            captionHeight = 80
        )
        assertEquals(80, dims.captionHeight)
        assertEquals(dims.slotHeight + 80 + 12, dims.totalHeight)
    }

    @Test
    fun dimensionCalculation_zeroDimensions_fallsBackSafelyWithoutException() {
        val dims = MemeGridHelper.calculateDimensions(
            sourceFrameWidth = 0,
            sourceFrameHeight = 0,
            hasCaption = false
        )
        assertTrue(dims.slotWidth > 0)
        assertTrue(dims.slotHeight > 0)
        assertTrue(dims.totalWidth > 0)
        assertTrue(dims.totalHeight > 0)
    }

    // ==========================================
    // 3. Layout & Center-Crop Rect Tests
    // ==========================================

    @Test
    fun layout_widerSourceThanTarget_cropsLeftAndRightSymmetrically() {
        // Source 1920x1080 (16:9), target slot 400x400 (1:1)
        val crop = MemeGridHelper.calculateCenterCropRect(
            srcWidth = 1920,
            srcHeight = 1080,
            targetWidth = 400,
            targetHeight = 400
        )
        // Target ratio is 1:1, so cropWidth = 1080, cropHeight = 1080
        val expectedWidth = 1080
        val expectedLeft = (1920 - 1080) / 2 // 420
        assertEquals(expectedLeft, crop.left)
        assertEquals(0, crop.top)
        assertEquals(expectedLeft + expectedWidth, crop.right)
        assertEquals(1080, crop.bottom)
    }

    @Test
    fun layout_tallerSourceThanTarget_cropsTopAndBottomSymmetrically() {
        // Source 1080x1920 (9:16 vertical), target slot 400x225 (16:9)
        val crop = MemeGridHelper.calculateCenterCropRect(
            srcWidth = 1080,
            srcHeight = 1920,
            targetWidth = 400,
            targetHeight = 225
        )
        val targetRatio = 400f / 225f
        val expectedHeight = (1080 / targetRatio).toInt()
        val expectedTop = (1920 - expectedHeight) / 2
        assertEquals(0, crop.left)
        assertEquals(expectedTop, crop.top)
        assertEquals(1080, crop.right)
        assertEquals(expectedTop + expectedHeight, crop.bottom)
    }

    @Test
    fun layout_matchingAspectRatio_noCropping() {
        val crop = MemeGridHelper.calculateCenterCropRect(
            srcWidth = 1920,
            srcHeight = 1080,
            targetWidth = 960,
            targetHeight = 540
        )
        assertEquals(0, crop.left)
        assertEquals(0, crop.top)
        assertEquals(1920, crop.right)
        assertEquals(1080, crop.bottom)
    }

    // ==========================================
    // 4. Caption Sanitization Tests
    // ==========================================

    @Test
    fun caption_emptyOrNull_returnsEmptyString() {
        assertEquals("", MemeGridHelper.sanitizeCaption(null))
        assertEquals("", MemeGridHelper.sanitizeCaption(""))
        assertEquals("", MemeGridHelper.sanitizeCaption("   \t\n  "))
    }

    @Test
    fun caption_normalCaption_trimsWhitespace() {
        assertEquals("When the code compiles on first try", MemeGridHelper.sanitizeCaption("   When the code compiles on first try   "))
    }

    @Test
    fun caption_longCaption_preservedCleanly() {
        val longText = "This is a very detailed and dramatic story told in three frames that goes on and on."
        assertEquals(longText, MemeGridHelper.sanitizeCaption("  $longText  "))
    }

    // ==========================================
    // 5. Memory Bounding & Downscaling Tests
    // ==========================================

    @Test
    fun scaling_underMaxDim_factorIsOne() {
        val factor = MemeGridHelper.calculateDownscaleFactor(1280, 720, maxDim = 1280)
        assertEquals(1.0f, factor, 0.0001f)
    }

    @Test
    fun scaling_4kSource_scalesDownFactorCorrectly() {
        // 4K video: 3840x2160, max dimension 1280
        val factor = MemeGridHelper.calculateDownscaleFactor(3840, 2160, maxDim = 1280)
        assertEquals(1280f / 3840f, factor, 0.0001f)
        assertTrue(factor < 0.35f)
    }

    @Test
    fun scaling_tallVerticalVideo_scalesBasedOnHeight() {
        val factor = MemeGridHelper.calculateDownscaleFactor(1080, 2560, maxDim = 1280)
        assertEquals(1280f / 2560f, factor, 0.0001f)
        assertEquals(0.5f, factor, 0.0001f)
    }

    // ==========================================
    // 6. Filename Format Tests
    // ==========================================

    @Test
    fun filename_hasExpectedPrefixAndExtension() {
        val filename = MemeGridHelper.generateFilename(1727418900000L)
        assertEquals("MemePlayer_MemeGrid_1727418900000.png", filename)
        assertTrue(filename.endsWith(".png"))
        assertTrue(filename.startsWith("MemePlayer_MemeGrid_"))
    }

    // ==========================================
    // 7. Multi-Layout & Slot Geometry Tests
    // ==========================================

    @Test
    fun slotPositions_horizontal3_calculatesThreeAdjacentSlots() {
        val dims = MemeGridHelper.calculateDimensionsForLayout(
            sourceFrameWidth = 1920,
            sourceFrameHeight = 1080,
            hasCaption = false,
            layout = MemeGridLayout.HORIZONTAL_3,
            maxCompositeWidth = 1440,
            gap = 12
        )
        val slots = MemeGridHelper.calculateSlotPositions(dims)
        assertEquals(3, slots.size)
        assertEquals(0, slots[0].left)
        assertEquals(dims.slotWidth, slots[0].right)
        assertEquals(dims.slotWidth + dims.gap, slots[1].left)
    }

    @Test
    fun slotPositions_vertical2_calculatesTwoStackedSlots() {
        val dims = MemeGridHelper.calculateDimensionsForLayout(
            sourceFrameWidth = 1920,
            sourceFrameHeight = 1080,
            hasCaption = false,
            layout = MemeGridLayout.VERTICAL_2,
            maxCompositeWidth = 1440,
            gap = 12
        )
        val slots = MemeGridHelper.calculateSlotPositions(dims)
        assertEquals(2, slots.size)
        assertEquals(0, slots[0].top)
        assertEquals(dims.slotHeight, slots[0].bottom)
        assertEquals(dims.slotHeight + dims.gap, slots[1].top)
    }

    @Test
    fun slotPositions_grid4_calculatesFourQuadrants() {
        val dims = MemeGridHelper.calculateDimensionsForLayout(
            sourceFrameWidth = 1920,
            sourceFrameHeight = 1080,
            hasCaption = false,
            layout = MemeGridLayout.GRID_4,
            maxCompositeWidth = 1440,
            gap = 12
        )
        val slots = MemeGridHelper.calculateSlotPositions(dims)
        assertEquals(4, slots.size)
        // Top-left
        assertEquals(0, slots[0].left)
        assertEquals(0, slots[0].top)
        // Top-right
        assertEquals(dims.slotWidth + dims.gap, slots[1].left)
        assertEquals(0, slots[1].top)
        // Bottom-left
        assertEquals(0, slots[2].left)
        assertEquals(dims.slotHeight + dims.gap, slots[2].top)
        // Bottom-right
        assertEquals(dims.slotWidth + dims.gap, slots[3].left)
        assertEquals(dims.slotHeight + dims.gap, slots[3].top)
    }
}
