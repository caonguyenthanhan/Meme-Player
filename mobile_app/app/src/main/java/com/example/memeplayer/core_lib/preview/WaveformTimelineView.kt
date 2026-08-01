package com.example.memeplayer.core_lib.preview

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.example.memeplayer.R
import kotlin.math.max

class WaveformTimelineView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {
    private val inactivePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.outline_variant)
        alpha = 120
        strokeCap = Paint.Cap.ROUND
    }
    private val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.primary_container)
        strokeCap = Paint.Cap.ROUND
    }

    private var bars: List<Float> = emptyList()
    private var progressFraction: Float = 0f

    fun setBars(newBars: List<Float>) {
        bars = newBars
        invalidate()
    }

    fun setProgressFraction(progress: Float) {
        progressFraction = progress.coerceIn(0f, 1f)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (bars.isEmpty()) return

        val contentHeight = height.toFloat()
        val centerY = contentHeight / 2f
        val widthPerBar = width.toFloat() / max(bars.size, 1)
        val strokeWidth = max(2f, widthPerBar * 0.55f)
        inactivePaint.strokeWidth = strokeWidth
        activePaint.strokeWidth = strokeWidth

        bars.forEachIndexed { index, value ->
            val x = (index + 0.5f) * widthPerBar
            val normalized = value.coerceIn(0f, 1f)
            val halfHeight = max(contentHeight * 0.08f, normalized * contentHeight * 0.45f)
            val paint = if ((index + 1).toFloat() / bars.size <= progressFraction) activePaint else inactivePaint
            canvas.drawLine(x, centerY - halfHeight, x, centerY + halfHeight, paint)
        }
    }
}
