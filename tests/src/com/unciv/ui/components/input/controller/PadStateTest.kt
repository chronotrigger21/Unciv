package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun disconnectClearsEverything() {
        state.apply(PadEvent.ButtonDown(device, PadButton.Start, 108))
        state.apply(PadEvent.AxisMoved(device, PadAxis.LeftY, 1, 1f))
        state.apply(PadEvent.Disconnected(device))
        assertFalse(state.isPressed(PadButton.Start))
        assertEquals(0f, state.axis(PadAxis.LeftY), 0f)
    }
}
