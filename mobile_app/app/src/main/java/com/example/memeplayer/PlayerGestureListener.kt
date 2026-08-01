package com.example.memeplayer

import android.media.AudioManager
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.WindowManager
import kotlin.math.abs

class PlayerGestureListener(
    private val activity: VideoPlayerActivity,
    private val playerView: View,
    private val audioManager: AudioManager,
    private val onSeek: (Long) -> Unit,
    private val onToggleControls: () -> Unit,
    private val onBrightnessChanged: (Int) -> Unit,
    private val onVolumeChanged: (Int) -> Unit
) : GestureDetector.SimpleOnGestureListener(), ScaleGestureDetector.OnScaleGestureListener {

    private val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
    var videoScaleFactor: Float = 1.0f
    private val minZoom = 0.1f
    private val maxZoom = 5.0f

    private var startX = 0f
    private var startY = 0f
    private var isSwipeGesture = false

    fun onTouchDown(event: MotionEvent) {
        startX = event.x
        startY = event.y
        isSwipeGesture = false
    }

    fun onTouchMove(event: MotionEvent) {
        val dx = event.x - startX
        val dy = event.y - startY

        if (abs(dx) > 30 || abs(dy) > 30) {
            isSwipeGesture = true

            if (abs(dx) > abs(dy)) {
                // Horizontal seek
                onSeek((dx / playerView.width * 120_000).toLong())
            } else {
                // Vertical volume/brightness
                val isLeft = startX < playerView.width / 2
                if (isLeft) {
                    val lp = activity.window.attributes
                    val cur = if (lp.screenBrightness in 0f..1f) lp.screenBrightness else 0.5f
                    val newVal = (cur - dy / playerView.height).coerceIn(0.05f, 1.0f)
                    lp.screenBrightness = newVal
                    activity.window.attributes = lp
                    onBrightnessChanged((newVal * 100).toInt())
                } else {
                    val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    val newVal = (cur - dy / playerView.height * maxVolume).toInt().coerceIn(0, maxVolume)
                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVal, 0)
                    onVolumeChanged(newVal * 100 / maxVolume)
                }
            }
        }
    }

    override fun onDoubleTap(e: MotionEvent): Boolean {
        val isLeft = e.x < playerView.width / 2
        if (isLeft) onSeek(-10_000) else onSeek(10_000)
        return true
    }

    override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
        onToggleControls()
        return true
    }

    override fun onScale(detector: ScaleGestureDetector): Boolean {
        videoScaleFactor *= detector.scaleFactor
        videoScaleFactor = videoScaleFactor.coerceIn(minZoom, maxZoom)
        playerView.scaleX = videoScaleFactor
        playerView.scaleY = videoScaleFactor
        return true
    }

    override fun onScaleBegin(detector: ScaleGestureDetector): Boolean = true
    override fun onScaleEnd(detector: ScaleGestureDetector) {}
}
