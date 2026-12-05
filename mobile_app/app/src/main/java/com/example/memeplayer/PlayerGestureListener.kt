package com.example.memeplayer

import android.media.AudioManager
import android.provider.Settings
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs
import kotlin.math.roundToInt

enum class GestureSide {
    LEFT,
    RIGHT
}

object PlayerGestureMath {
    fun resolveZone(x: Float, surfaceWidth: Int): GestureSide {
        return if (x < surfaceWidth / 2f) GestureSide.LEFT else GestureSide.RIGHT
    }

    fun computeBrightness(initialBrightness: Float, deltaY: Float, surfaceHeight: Int): Float {
        if (surfaceHeight <= 0) return initialBrightness.coerceIn(0.01f, 1.0f)
        val deltaFraction = -deltaY / surfaceHeight.toFloat()
        return (initialBrightness + deltaFraction).coerceIn(0.01f, 1.0f)
    }

    fun computeVolume(
        initialVolume: Float,
        maxVolume: Int,
        deltaY: Float,
        surfaceHeight: Int
    ): Int {
        if (maxVolume <= 0) return 0
        if (surfaceHeight <= 0) return initialVolume.roundToInt().coerceIn(0, maxVolume)
        val deltaVolume = (-deltaY / surfaceHeight.toFloat()) * maxVolume.toFloat()
        return (initialVolume + deltaVolume).roundToInt().coerceIn(0, maxVolume)
    }

    fun computeVolumePercentage(volume: Int, maxVolume: Int): Int {
        if (maxVolume <= 0) return 0
        return ((volume.coerceIn(0, maxVolume) * 100f) / maxVolume.toFloat()).roundToInt()
    }
}

class PlayerGestureListener(
    private val activity: VideoPlayerActivity,
    private val gestureSurface: View,
    private val zoomTargetView: View,
    private val audioManager: AudioManager,
    private val isBrightnessEnabled: () -> Boolean = { true },
    private val isVolumeEnabled: () -> Boolean = { true },
    private val onSeek: (Long) -> Unit,
    private val onToggleControls: () -> Unit,
    private val onBrightnessChanged: (Int) -> Unit,
    private val onVolumeChanged: (Int) -> Unit
) : GestureDetector.SimpleOnGestureListener(), ScaleGestureDetector.OnScaleGestureListener {

    private enum class ActiveMode {
        NONE,
        HORIZONTAL_SEEK,
        VERTICAL_BRIGHTNESS,
        VERTICAL_VOLUME
    }

    private val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    private val touchSlop = ViewConfiguration.get(activity).scaledTouchSlop.toFloat().coerceAtLeast(24f)

    var videoScaleFactor: Float = 1.0f
    private val minZoom = 0.1f
    private val maxZoom = 5.0f

    private var startX = 0f
    private var startY = 0f
    private var lastSeekX = 0f
    private var initialBrightness = 0.5f
    private var initialVolume = 0f
    private var activeMode = ActiveMode.NONE

    fun onTouchDown(event: MotionEvent) {
        onTouchDownAt(event.x, event.y)
    }

    fun onTouchDownAt(x: Float, y: Float) {
        startX = x
        startY = y
        lastSeekX = x
        activeMode = ActiveMode.NONE

        val lpBrightness = activity.window.attributes.screenBrightness
        initialBrightness = if (lpBrightness in 0f..1f) {
            lpBrightness
        } else {
            readSystemBrightnessNormalized()
        }
        initialVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
    }

    fun onVerticalMove(event: MotionEvent) {
        val dy = event.y - startY
        if (activeMode == ActiveMode.NONE) {
            if (abs(dy) <= touchSlop) return
            activeMode = when (PlayerGestureMath.resolveZone(startX, gestureSurface.width)) {
                GestureSide.LEFT -> if (isBrightnessEnabled()) ActiveMode.VERTICAL_BRIGHTNESS else ActiveMode.NONE
                GestureSide.RIGHT -> if (isVolumeEnabled()) ActiveMode.VERTICAL_VOLUME else ActiveMode.NONE
            }
        }
        applyVerticalAdjustment(dy)
    }

    fun onTouchMove(event: MotionEvent) {
        val dx = event.x - startX
        val dy = event.y - startY

        if (activeMode == ActiveMode.NONE) {
            if (abs(dx) <= touchSlop && abs(dy) <= touchSlop) return
            activeMode = if (abs(dx) > abs(dy)) {
                lastSeekX = event.x
                ActiveMode.HORIZONTAL_SEEK
            } else {
                when (PlayerGestureMath.resolveZone(startX, gestureSurface.width)) {
                    GestureSide.LEFT -> if (isBrightnessEnabled()) ActiveMode.VERTICAL_BRIGHTNESS else ActiveMode.NONE
                    GestureSide.RIGHT -> if (isVolumeEnabled()) ActiveMode.VERTICAL_VOLUME else ActiveMode.NONE
                }
            }
        }

        when (activeMode) {
            ActiveMode.HORIZONTAL_SEEK -> {
                val width = gestureSurface.width.coerceAtLeast(1)
                val stepDx = event.x - lastSeekX
                lastSeekX = event.x
                onSeek((stepDx / width * 120_000).toLong())
            }
            ActiveMode.VERTICAL_BRIGHTNESS,
            ActiveMode.VERTICAL_VOLUME -> applyVerticalAdjustment(dy)
            ActiveMode.NONE -> Unit
        }
    }

    fun onTouchEnd() {
        activeMode = ActiveMode.NONE
    }

    private fun applyVerticalAdjustment(dy: Float) {
        val height = gestureSurface.height.coerceAtLeast(1)
        when (activeMode) {
            ActiveMode.VERTICAL_BRIGHTNESS -> {
                val lp = activity.window.attributes
                val newVal = PlayerGestureMath.computeBrightness(initialBrightness, dy, height)
                lp.screenBrightness = newVal
                activity.window.attributes = lp
                onBrightnessChanged((newVal * 100f).roundToInt())
            }
            ActiveMode.VERTICAL_VOLUME -> {
                val newVol = PlayerGestureMath.computeVolume(initialVolume, maxVolume, dy, height)
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, newVol, 0)
                onVolumeChanged(PlayerGestureMath.computeVolumePercentage(newVol, maxVolume))
            }
            else -> Unit
        }
    }

    private fun readSystemBrightnessNormalized(): Float {
        return try {
            val sysVal = Settings.System.getInt(activity.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
            (sysVal / 255f).coerceIn(0.05f, 1.0f)
        } catch (_: Exception) {
            0.5f
        }
    }

    override fun onDoubleTap(e: MotionEvent): Boolean {
        val isLeft = PlayerGestureMath.resolveZone(e.x, gestureSurface.width) == GestureSide.LEFT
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
        zoomTargetView.scaleX = videoScaleFactor
        zoomTargetView.scaleY = videoScaleFactor
        return true
    }

    override fun onScaleBegin(detector: ScaleGestureDetector): Boolean = true
    override fun onScaleEnd(detector: ScaleGestureDetector) {}
}
