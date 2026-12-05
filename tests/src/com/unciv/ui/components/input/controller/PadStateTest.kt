package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PadStateTest {
    private val device = "Test pad"
    private val state = PadState()

    @Test
    fun buttonDownAndUpTrackPressedState() {
        state.apply(PadEvent.ButtonDown(device, PadButton.A, 96))
        assertTrue(state.isPressed(PadButton.A))
        assertFalse(state.isPressed(PadButton.B))
        state.apply(PadEvent.ButtonUp(device, PadButton.A, 96))
        assertFalse(state.isPressed(PadButton.A))
    }

    @Test
    fun unmappedButtonsAreIgnored() {
        state.apply(PadEvent.ButtonDown(device, null, 999))
        for (button in PadButton.entries) assertFalse(state.isPressed(button))
    }

    @Test
    fun axesKeepLastValue() {
        state.apply(PadEvent.AxisMoved(device, PadAxis.LeftX, 0, -0.75f))
        state.apply(PadEvent.AxisMoved(device, PadAxis.RightY, 3, 0.5f))
        assertEquals(-0.75f, state.axis(PadAxis.LeftX), 0f)
        assertEquals(0.5f, state.axis(PadAxis.RightY), 0f)
        assertEquals(0f, state.axis(PadAxis.LeftY), 0f)
    }

    @Test
    fun triggerAxisBecomesButtonWithHysteresis() {
        state.apply(PadEvent.AxisMoved(device, PadAxis.RightTrigger, 5, 0.6f))
        assertTrue(state.isPressed(PadButton.RT))
        state.apply(PadEvent.AxisMoved(device, PadAxis.RightTrigger, 5, 0.4f))
        assertTrue(state.isPressed(PadButton.RT))
        state.apply(PadEvent.AxisMoved(device, PadAxis.RightTrigger, 5, 0.1f))
        assertFalse(state.isPressed(PadButton.RT))
        assertFalse(state.isPressed(PadButton.LT))
    }

    @Test
    fun triggerAxisReportsOnlyThresholdCrossings() {
        // A slow, partial pull (real triggers rarely report exactly 1.0): one press edge, one release edge
        val values = floatArrayOf(0.1f, 0.3f, 0.49f, 0.52f, 0.8f, 0.93f, 0.8f, 0.4f, 0.36f, 0.2f, 0f)
        val edges = ArrayList<String>()
        for (value in values) {
            val edge = state.apply(PadEvent.AxisMoved(device, PadAxis.LeftTrigger, 4, value))
                ?: continue
            edges.add("$edge ${if (state.isPressed(edge)) "down" else "up"} at $value")
        }
        assertEquals(listOf("LT down at 0.52", "LT up at 0.2"), edges)
    }

    @Test
    fun buttonsAndOtherAxesReportNoTriggerEdge() {
        assertNull(state.apply(PadEvent.ButtonDown(device, PadButton.RT, 105)))
        assertNull(state.apply(PadEvent.AxisMoved(device, PadAxis.LeftX, 0, 1f)))
        assertNull(state.apply(PadEvent.AxisMoved(device, null, 7, 1f)))
    }

    @Test
    fun disconnectClearsEverything() {
        state.apply(PadEvent.ButtonDown(device, PadButton.Start, 108))
        state.apply(PadEvent.AxisMoved(device, PadAxis.LeftY, 1, 1f))
        state.apply(PadEvent.Disconnected(device))
        assertFalse(state.isPressed(PadButton.Start))
        assertEquals(0f, state.axis(PadAxis.LeftY), 0f)
    }
}
