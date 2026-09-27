package com.example.memeplayer.moment

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * Lightweight custom view rendered over or alongside the timeline SeekBar.
 * Displays visual markers for saved moments and handles click-to-loop interactions.
 */
class TimelineMarkersOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var moments: List<SavedMoment> = emptyList()
        set(value) {
            field = value
            invalidate()
        }

    var durationMs: Long = 0L
        set(value) {
            field = value
            invalidate()
        }

    var onMarkerClick: ((SavedMoment) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val markerRadius = 5f * density
    private val touchSlop = 24f * density

    private val markerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFC107") // Vibrant Amber / Gold
        style = Paint.Style.FILL
    }

    private val markerStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
    }

    private val rangePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#4DFFC107") // Semi-transparent amber strip
        style = Paint.Style.FILL
    }

    private var touchedMoment: SavedMoment? = null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (durationMs <= 0L || moments.isEmpty()) return

        val availWidth = (width - paddingLeft - paddingRight).toFloat()
        if (availWidth <= 0f) return

        val centerY = height / 2f
        val stripHeight = 3f * density

        for (moment in moments) {
            val startRatio = moment.getProgressRatio(durationMs)
            val endRatio = (moment.endMs.toFloat() / durationMs).coerceIn(0f, 1f)

            val startX = paddingLeft + availWidth * startRatio
            val endX = paddingLeft + availWidth * endRatio

            // Draw highlight range strip between A and B
            if (endX > startX) {
                canvas.drawRect(
                    startX,
                    centerY - stripHeight / 2f,
                    endX,
                    centerY + stripHeight / 2f,
                    rangePaint
                )
            }

            // Draw marker head at start position
            canvas.drawCircle(startX, centerY, markerRadius, markerPaint)
            canvas.drawCircle(startX, centerY, markerRadius, markerStrokePaint)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (durationMs <= 0L || moments.isEmpty()) return false

        val availWidth = (width - paddingLeft - paddingRight).toFloat()
        if (availWidth <= 0f) return false

        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                touchedMoment = findMomentAt(event.x, availWidth)
                return touchedMoment != null
            }
            MotionEvent.ACTION_UP -> {
                val candidate = findMomentAt(event.x, availWidth)
                if (candidate != null && candidate == touchedMoment) {
                    onMarkerClick?.invoke(candidate)
                    touchedMoment = null
                    return true
                }
                touchedMoment = null
            }
            MotionEvent.ACTION_CANCEL -> {
                touchedMoment = null
            }
        }
        return false
    }

    private fun findMomentAt(touchX: Float, availWidth: Float): SavedMoment? {
        for (moment in moments) {
            val markerX = paddingLeft + availWidth * moment.getProgressRatio(durationMs)
            if (abs(touchX - markerX) <= touchSlop) {
                return moment
            }
        }
        return null
    }
}
