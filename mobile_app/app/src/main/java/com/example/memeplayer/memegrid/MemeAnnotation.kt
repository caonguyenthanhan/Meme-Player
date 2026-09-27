package com.example.memeplayer.memegrid

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

enum class DrawingTool {
    PEN,
    ARROW,
    RECTANGLE,
    CIRCLE
}

sealed class MemeAnnotation(val color: Int, val strokeWidth: Float) {

    abstract fun draw(canvas: Canvas)

    class Freehand(
        val points: List<Pair<Float, Float>>,
        color: Int,
        strokeWidth: Float
    ) : MemeAnnotation(color, strokeWidth) {
        override fun draw(canvas: Canvas) {
            if (points.size < 2) return
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = this@Freehand.color
                this.strokeWidth = this@Freehand.strokeWidth
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            val path = Path()
            path.moveTo(points[0].first, points[0].second)
            for (i in 1 until points.size) {
                path.lineTo(points[i].first, points[i].second)
            }
            canvas.drawPath(path, paint)
        }
    }

    class Arrow(
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        color: Int,
        strokeWidth: Float
    ) : MemeAnnotation(color, strokeWidth) {
        override fun draw(canvas: Canvas) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = this@Arrow.color
                this.strokeWidth = this@Arrow.strokeWidth
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
            // Draw main shaft
            canvas.drawLine(startX, startY, endX, endY, paint)

            // Draw arrow head
            val angle = atan2((endY - startY).toDouble(), (endX - startX).toDouble())
            val headLength = (strokeWidth * 3.5f).coerceIn(24f, 48f)
            val headAngle = Math.PI / 6.0 // 30 degrees

            val x1 = (endX - headLength * cos(angle - headAngle)).toFloat()
            val y1 = (endY - headLength * sin(angle - headAngle)).toFloat()

            val x2 = (endX - headLength * cos(angle + headAngle)).toFloat()
            val y2 = (endY - headLength * sin(angle + headAngle)).toFloat()

            val headPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = this@Arrow.color
                style = Paint.Style.FILL
            }
            val headPath = Path().apply {
                moveTo(endX, endY)
                lineTo(x1, y1)
                lineTo(x2, y2)
                close()
            }
            canvas.drawPath(headPath, headPaint)
        }
    }

    class Rect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        color: Int,
        strokeWidth: Float
    ) : MemeAnnotation(color, strokeWidth) {
        override fun draw(canvas: Canvas) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = this@Rect.color
                this.strokeWidth = this@Rect.strokeWidth
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.MITER
            }
            val l = minOf(left, right)
            val r = maxOf(left, right)
            val t = minOf(top, bottom)
            val b = maxOf(top, bottom)
            canvas.drawRect(l, t, r, b, paint)
        }
    }

    class Circle(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        color: Int,
        strokeWidth: Float
    ) : MemeAnnotation(color, strokeWidth) {
        override fun draw(canvas: Canvas) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = this@Circle.color
                this.strokeWidth = this@Circle.strokeWidth
                style = Paint.Style.STROKE
            }
            val l = minOf(left, right)
            val r = maxOf(left, right)
            val t = minOf(top, bottom)
            val b = maxOf(top, bottom)
            canvas.drawOval(RectF(l, t, r, b), paint)
        }
    }
}
