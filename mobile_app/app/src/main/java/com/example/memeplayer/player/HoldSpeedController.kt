package com.example.memeplayer.player

import kotlin.math.abs

/**
 * Pure state machine for Hold-to-Slow (when playing > 1.0x, drops temporarily to 1.0x)
 * and Hold-to-Boost (when playing <= 1.0x, boosts temporarily to 2.5x).
 */
class HoldSpeedController(
    private val normalSpeed: Float = 1.0f,
    private val boostSpeed: Float = 2.5f
) {
    enum class HoldMode { NONE, HOLD_TO_SLOW, HOLD_TO_BOOST }

    var activeMode: HoldMode = HoldMode.NONE
        private set

    var savedSpeed: Float? = null
        private set

    fun isActive(): Boolean = activeMode != HoldMode.NONE

    /**
     * Begins a hold speed override based on [currentSpeed].
     * Returns the new speed to apply, or null if already active.
     */
    fun beginHold(currentSpeed: Float, forceBoost: Boolean = false): Pair<HoldMode, Float>? {
        if (isActive()) return null
        savedSpeed = currentSpeed
        return if (!forceBoost && currentSpeed > normalSpeed + 0.01f) {
            activeMode = HoldMode.HOLD_TO_SLOW
            activeMode to normalSpeed
        } else {
            activeMode = HoldMode.HOLD_TO_BOOST
            activeMode to boostSpeed
        }
    }

    /**
     * Ends an active hold override and returns the exact speed to restore, or null if inactive.
     */
    fun endHold(): Float? {
        if (!isActive()) return null
        val restore = savedSpeed ?: normalSpeed
        activeMode = HoldMode.NONE
        savedSpeed = null
        return restore
    }

    /**
     * Resets state without emitting a restore speed (e.g., on video switch).
     */
    fun reset() {
        activeMode = HoldMode.NONE
        savedSpeed = null
    }

    companion object {
        fun isCenterHoldZone(x: Float, width: Int): Boolean {
            if (width <= 0) return false
            val ratio = x / width.toFloat()
            return ratio in 0.30f..0.70f
        }

        fun toggleQuickSpeed(currentSpeed: Float, speedA: Float, speedB: Float): Float {
            return if (abs(currentSpeed - speedB) < 0.01f) speedA else speedB
        }
    }
}
