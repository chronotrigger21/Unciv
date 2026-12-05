package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ControllerLayoutTest {
    private val pointer = ControllerLayout.pointer

    @Test
    fun pointerFaceButtonsFollowTheDesignDoc() {
        assertEquals(NavAction.Confirm, pointer[PadButton.A])
        assertEquals(NavAction.Cancel, pointer[PadButton.B])
        assertEquals(NavAction.Secondary, pointer[PadButton.X])
        assertNull(pointer[PadButton.Y])
    }

    @Test
    fun pointerWorldScreenButtons() {
        assertEquals(NavAction.Primary, pointer[PadButton.Start])
        assertEquals(NavAction.Menu, pointer[PadButton.View])
        assertEquals(NavAction.PrevUnit, pointer[PadButton.LB])
        assertEquals(NavAction.NextUnit, pointer[PadButton.RB])
        assertEquals(NavAction.ZoomOut, pointer[PadButton.LT])
        assertEquals(NavAction.ZoomIn, pointer[PadButton.RT])
        assertEquals(NavAction.TogglePointer, pointer[PadButton.L3])
    }

    @Test
    fun noActionIsBoundTwiceInPointerMode() {
        assertEquals(pointer.size, pointer.values.toSet().size)
    }
}
