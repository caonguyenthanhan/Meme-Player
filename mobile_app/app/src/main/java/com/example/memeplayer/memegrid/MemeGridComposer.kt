package com.example.memeplayer.memegrid

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect

object MemeGridComposer {

    /**
     * Downscales the source bitmap proportionally if any dimension exceeds MAX_SOURCE_FRAME_DIM.
     */
    fun downscaleIfNeeded(bitmap: Bitmap, maxDim: Int = MemeGridHelper.MAX_SOURCE_FRAME_DIM): Bitmap {
        if (bitmap.isRecycled) return bitmap
        val factor = MemeGridHelper.calculateDownscaleFactor(bitmap.width, bitmap.height, maxDim)
        if (factor >= 1.0f) return bitmap

        val targetW = (bitmap.width * factor).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * factor).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    /**
     * Stitches frames according to the specified layout with uniform gaps, center-crops them into slots,
     * and appends an optional styled caption bar below.
     */
    fun stitch(
        frames: List<Bitmap>,
        caption: String?,
        config: MemeGridDimensions
    ): Bitmap {
        val output = Bitmap.createBitmap(config.totalWidth, config.totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.BLACK)

        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

        // Draw slots according to layout geometry
        val slotPositions = MemeGridHelper.calculateSlotPositions(config)
        for (pos in slotPositions) {
            if (pos.index >= frames.size) break
            val frame = frames[pos.index]
            if (frame.isRecycled) continue

            val crop = MemeGridHelper.calculateCenterCropRect(
                frame.width, frame.height,
                config.slotWidth, config.slotHeight
            )
            val srcRect = Rect(crop.left, crop.top, crop.right, crop.bottom)
            val dstRect = Rect(pos.left, pos.top, pos.right, pos.bottom)
            canvas.drawBitmap(frame, srcRect, dstRect, paint)
        }

        // Draw caption if provided
        val sanitizedCaption = MemeGridHelper.sanitizeCaption(caption)
        if (sanitizedCaption.isNotEmpty() && config.captionHeight > 0) {
            val captionTop = config.totalHeight - config.captionHeight
            val captionBottom = config.totalHeight

            // Dark background bar for caption
            val bgPaint = Paint().apply {
                color = Color.parseColor("#181818")
                style = Paint.Style.FILL
            }
            canvas.drawRect(0f, captionTop.toFloat(), config.totalWidth.toFloat(), captionBottom.toFloat(), bgPaint)

            // Text paint: white text with shadow/stroke
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = (config.captionHeight * 0.42f).coerceIn(24f, 48f)
                textAlign = Paint.Align.CENTER
                setShadowLayer(4f, 2f, 2f, Color.BLACK)
            }

            val textX = config.totalWidth / 2f
            val fontMetrics = textPaint.fontMetrics
            val textY = captionTop + (config.captionHeight / 2f) - ((fontMetrics.ascent + fontMetrics.descent) / 2f)
            canvas.drawText(sanitizedCaption, textX, textY, textPaint)
        }

        return output
    }
}
