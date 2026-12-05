package com.example.memeplayer.player

import android.content.Context
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Root player container that expands vertical brightness/volume drag zones across 100% of screen height,
 * even when the playback controls panel is pinned or the inner PlayerView is zoomed/scaled.
 */
class PlayerGestureRootLayout @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var isExcluded = false
    private var isTrackingVertical = false

    var isGestureEnabled: () -> Boolean = { true }
    var isLeftVerticalEnabled: () -> Boolean = { true }
    var isRightVerticalEnabled: () -> Boolean = { true }
    var excludedViewIds: List<Int> = emptyList()

    var onVerticalGestureStart: ((MotionEvent) -> Unit)? = null
    var onVerticalGestureMove: ((MotionEvent) -> Unit)? = null
    var onVerticalGestureEnd: (() -> Unit)? = null
    var onPointerReanchor: ((Float, Float) -> Unit)? = null

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (!isGestureEnabled()) {
            resetTracking()
            return false
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = ev.x
                downY = ev.y
                isTrackingVertical = false
                isExcluded = isPointInExcludedViews(ev.rawX, ev.rawY)
                if (!isExcluded) {
                    onVerticalGestureStart?.invoke(ev)
                }
                return false
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                resetTracking()
                return false
            }

            MotionEvent.ACTION_POINTER_UP -> {
                resetTracking()
                if (ev.pointerCount <= 2) {
                    val remaining = if (ev.actionIndex == 0) 1 else 0
                    if (remaining < ev.pointerCount) {
                        downX = ev.getX(remaining)
                        downY = ev.getY(remaining)
                        isExcluded = isPointInExcludedViews(ev.rawX, ev.rawY)
                        onPointerReanchor?.invoke(downX, downY)
                    }
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                if (isExcluded || ev.pointerCount != 1) return false
                if (isTrackingVertical) return true

                val dx = ev.x - downX
                val dy = ev.y - downY
                if (abs(dy) > touchSlop && abs(dy) > abs(dx)) {
                    val isLeft = downX < width / 2f
                    val allowed = if (isLeft) isLeftVerticalEnabled() else isRightVerticalEnabled()
                    if (allowed) {
                        isTrackingVertical = true
                        return true
                    }
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                resetTracking()
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isTrackingVertical) {
            return super.onTouchEvent(event)
        }

        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                onVerticalGestureMove?.invoke(event)
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> {
                resetTracking()
                return true
            }
        }
        return true
    }

    private fun resetTracking() {
        val wasTracking = isTrackingVertical
        isTrackingVertical = false
        isExcluded = false
        if (wasTracking) {
            onVerticalGestureEnd?.invoke()
        }
    }

    private fun isPointInExcludedViews(rawX: Float, rawY: Float): Boolean {
        if (excludedViewIds.isEmpty()) return false
        val location = IntArray(2)
        for (viewId in excludedViewIds) {
            val view = findViewById<View>(viewId) ?: continue
            if (!view.isShown || view.width <= 0 || view.height <= 0) continue
            view.getLocationOnScreen(location)
            val left = location[0].toFloat()
            val top = location[1].toFloat()
            val right = left + view.width
            val bottom = top + view.height
            if (rawX in left..right && rawY in top..bottom) {
                return true
            }
        }
        return false
    }
}
