package com.example.memeplayer.core_lib.subtitle

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

class StrokeSubtitleTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private var strokeColor: Int = Color.BLACK
    private var strokeWidthPx: Float = 0f

    fun setStrokeColor(color: Int) {
        strokeColor = color
        invalidate()
    }

    fun setStrokeWidthPx(widthPx: Float) {
        strokeWidthPx = widthPx.coerceAtLeast(0f)
        invalidate()
    }

    fun getStrokeColor(): Int = strokeColor

    fun getStrokeWidthPx(): Float = strokeWidthPx

    override fun onDraw(canvas: android.graphics.Canvas) {
        if (strokeWidthPx > 0f && text.isNotEmpty()) {
            val fillColor = currentTextColor
            val savedStyle = paint.style
            val savedStrokeWidth = paint.strokeWidth
            val savedPaintColor = paint.color

            paint.style = Paint.Style.STROKE
            paint.strokeWidth = strokeWidthPx
            paint.color = strokeColor
            super.onDraw(canvas)

            paint.style = Paint.Style.FILL
            paint.strokeWidth = savedStrokeWidth
            paint.color = fillColor
            super.onDraw(canvas)

            paint.style = savedStyle
            paint.color = savedPaintColor
            return
        }

        super.onDraw(canvas)
    }
}
