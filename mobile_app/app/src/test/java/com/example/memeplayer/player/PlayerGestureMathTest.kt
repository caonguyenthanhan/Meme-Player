package com.example.memeplayer.player

import com.example.memeplayer.GestureSide
import com.example.memeplayer.PlayerGestureMath
import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerGestureMathTest {

    @Test
    fun resolveZone_splitsLeftAndRightAcrossFullWidth() {
        assertEquals(GestureSide.LEFT, PlayerGestureMath.resolveZone(0f, 1080))
        assertEquals(GestureSide.LEFT, PlayerGestureMath.resolveZone(539f, 1080))
        assertEquals(GestureSide.RIGHT, PlayerGestureMath.resolveZone(540f, 1080))
        assertEquals(GestureSide.RIGHT, PlayerGestureMath.resolveZone(1080f, 1080))
    }

    @Test
    fun computeBrightness_mapsFullHeightSmoothlyAndClamps() {
        assertEquals(0.75f, PlayerGestureMath.computeBrightness(0.5f, -500f, 2000), 0.001f)
        assertEquals(0.25f, PlayerGestureMath.computeBrightness(0.5f, 500f, 2000), 0.001f)
        assertEquals(1.0f, PlayerGestureMath.computeBrightness(0.5f, -2000f, 2000), 0.001f)
        assertEquals(0.01f, PlayerGestureMath.computeBrightness(0.5f, 2000f, 2000), 0.001f)
    }

    @Test
    fun computeVolume_mapsFullHeightSmoothlyWithoutTruncationStall() {
        assertEquals(15, PlayerGestureMath.computeVolume(0f, 15, -2000f, 2000))
        assertEquals(8, PlayerGestureMath.computeVolume(5f, 15, -400f, 2000))
        assertEquals(0, PlayerGestureMath.computeVolume(5f, 15, 2000f, 2000))
        assertEquals(53, PlayerGestureMath.computeVolumePercentage(8, 15))
        assertEquals(100, PlayerGestureMath.computeVolumePercentage(15, 15))
    }
}

