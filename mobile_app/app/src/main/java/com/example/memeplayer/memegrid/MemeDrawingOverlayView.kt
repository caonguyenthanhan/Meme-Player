package com.example.memeplayer.memegrid

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View

class MemeDrawingOverlayView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    val annotations = mutableListOf<MemeAnnotation>()

    var currentTool: DrawingTool = DrawingTool.PEN
    var currentColor: Int = Color.parseColor("#F44336") // Default Vibrant Red
    var currentStrokeWidth: Float = 6f * resources.displayMetrics.density

    private var activePoints = mutableListOf<Pair<Float, Float>>()
    private var startX: Float = 0f
    private var startY: Float = 0f
    private var currentX: Float = 0f
    private var currentY: Float = 0f
    private var isDragging: Boolean = false

    var onAnnotationsChangedListener: (() -> Unit)? = null

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        // Draw established annotations
        for (item in annotations) {
            item.draw(canvas)
        }

        // Draw in-progress annotation if actively dragging
        if (isDragging) {
            when (currentTool) {
                DrawingTool.PEN -> {
                    if (activePoints.size >= 2) {
                        MemeAnnotation.Freehand(activePoints.toList(), currentColor, currentStrokeWidth).draw(canvas)
                    }
                }
                DrawingTool.ARROW -> {
                    MemeAnnotation.Arrow(startX, startY, currentX, currentY, currentColor, currentStrokeWidth).draw(canvas)
                }
                DrawingTool.RECTANGLE -> {
                    MemeAnnotation.Rect(startX, startY, currentX, currentY, currentColor, currentStrokeWidth).draw(canvas)
                }
                DrawingTool.CIRCLE -> {
                    MemeAnnotation.Circle(startX, startY, currentX, currentY, currentColor, currentStrokeWidth).draw(canvas)
                }
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isDragging = true
                startX = x
                startY = y
                currentX = x
                currentY = y
                if (currentTool == DrawingTool.PEN) {
                    activePoints.clear()
                    activePoints.add(Pair(x, y))
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isDragging) {
                    currentX = x
                    currentY = y
                    if (currentTool == DrawingTool.PEN) {
                        activePoints.add(Pair(x, y))
                    }
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (isDragging) {
                    isDragging = false
                    currentX = x
                    currentY = y
                    when (currentTool) {
                        DrawingTool.PEN -> {
                            activePoints.add(Pair(x, y))
                            if (activePoints.size >= 2) {
                                annotations.add(MemeAnnotation.Freehand(activePoints.toList(), currentColor, currentStrokeWidth))
                            }
                            activePoints.clear()
                        }
                        DrawingTool.ARROW -> {
                            annotations.add(MemeAnnotation.Arrow(startX, startY, currentX, currentY, currentColor, currentStrokeWidth))
                        }
                        DrawingTool.RECTANGLE -> {
                            annotations.add(MemeAnnotation.Rect(startX, startY, currentX, currentY, currentColor, currentStrokeWidth))
                        }
                        DrawingTool.CIRCLE -> {
                            annotations.add(MemeAnnotation.Circle(startX, startY, currentX, currentY, currentColor, currentStrokeWidth))
                        }
                    }
                    invalidate()
                    onAnnotationsChangedListener?.invoke()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isDragging = false
                activePoints.clear()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun undo() {
        if (annotations.isNotEmpty()) {
            annotations.removeAt(annotations.size - 1)
            invalidate()
            onAnnotationsChangedListener?.invoke()
        }
    }

    fun clear() {
        if (annotations.isNotEmpty()) {
            annotations.clear()
            invalidate()
            onAnnotationsChangedListener?.invoke()
        }
    }

    /**
     * Renders all annotations onto the base bitmap proportionally, producing a high-resolution annotated bitmap.
     */
    fun renderToBitmap(baseBitmap: Bitmap): Bitmap {
        if (baseBitmap.isRecycled) {
            return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }
        val output = baseBitmap.copy(Bitmap.Config.ARGB_8888, true)
        if (width <= 0 || height <= 0 || annotations.isEmpty()) {
            return output
        }

        val canvas = Canvas(output)
        val scaleX = baseBitmap.width.toFloat() / width.toFloat()
        val scaleY = baseBitmap.height.toFloat() / height.toFloat()

        canvas.save()
        canvas.scale(scaleX, scaleY)
        for (item in annotations) {
            item.draw(canvas)
        }
        canvas.restore()
        return output
    }
}
