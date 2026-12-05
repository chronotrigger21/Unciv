package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class StickMathTest {
    private val epsilon = 1e-5f

    private fun outputLength(x: Float, y: Float, deadzone: Float = StickMath.DEFAULT_DEADZONE): Float {
        val scale = StickMath.stickScale(x, y, deadzone)
        return sqrt((x * scale) * (x * scale) + (y * scale) * (y * scale))
    }

    @Test
    fun centeredStickGivesZero() {
        assertEquals(0f, StickMath.stickScale(0f, 0f), 0f)
    }

    @Test
    fun insideDeadzoneGivesZero() {
        assertEquals(0f, StickMath.stickScale(0.2f, 0f), 0f)
        assertEquals(0f, StickMath.stickScale(0f, -0.25f), 0f)
        // 0.17 on both axes is inside a radial 0.25 deadzone (length 0.24), though each axis alone is small too
        assertEquals(0f, StickMath.stickScale(0.17f, 0.17f), 0f)
    }

    @Test
    fun deadzoneIsRadialNotPerAxis() {
        // Each axis is below the deadzone, but the vector is outside it: a per-axis deadzone would wrongly give zero
        assertTrue(outputLength(0.2f, 0.2f) > 0f)
    }

    @Test
    fun outputStartsAtZeroJustOutsideDeadzone() {
        assertTrue(outputLength(0.26f, 0f) < 0.001f)
    }

    @Test
    fun fullDeflectionGivesLengthOne() {
        assertEquals(1f, outputLength(1f, 0f), epsilon)
        assertEquals(1f, outputLength(0f, -1f), epsilon)
    }

    @Test
    fun squareGateDiagonalIsClampedToOne() {
        assertEquals(1f, outputLength(1f, 1f), epsilon)
    }

    @Test
    fun responseCurveIsSquared() {
        // Halfway between deadzone and edge -> 0.5² = 0.25
        assertEquals(0.25f, outputLength(0.625f, 0f), epsilon)
    }

    @Test
    fun directionIsPreserved() {
        val x = -0.6f
        val y = 0.3f
        val scale = StickMath.stickScale(x, y)
        assertTrue(scale > 0f)
        assertEquals(y / x, (y * scale) / (x * scale), epsilon)
    }

    @Test
    fun customDeadzoneIsRespected() {
        assertEquals(0f, StickMath.stickScale(0.4f, 0f, deadzone = 0.5f), 0f)
        assertTrue(StickMath.stickScale(0.4f, 0f, deadzone = 0.1f) > 0f)
    }

    @Test
    fun triggerPressesAtThresholdAndReleasesWithHysteresis() {
        assertFalse(StickMath.triggerPressed(0.49f, wasPressed = false))
        assertTrue(StickMath.triggerPressed(0.5f, wasPressed = false))
        // Between release and press thresholds the previous state holds, so it doesn't flicker
        assertTrue(StickMath.triggerPressed(0.4f, wasPressed = true))
        assertFalse(StickMath.triggerPressed(0.4f, wasPressed = false))
        assertFalse(StickMath.triggerPressed(0.35f, wasPressed = true))
    }
}
