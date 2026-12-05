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

    @Test
    fun mapModeFollowsTheDesignDoc() {
        val map = ControllerLayout.map
        assertEquals(NavAction.Confirm, map[PadButton.A])
        assertEquals(NavAction.MoveHere, map[PadButton.X])
        assertEquals(NavAction.Cancel, map[PadButton.B])
        assertEquals(NavAction.UnitActions, map[PadButton.Y])
        assertEquals(NavAction.Recenter, map[PadButton.R3])
        assertEquals(NavAction.TogglePointer, map[PadButton.L3])
        assertEquals(map.size, map.values.toSet().size)
    }

    @Test
    fun mapAndPointerShareTheWorldScreenButtons() {
        for (button in listOf(PadButton.Start, PadButton.View, PadButton.LB, PadButton.RB, PadButton.LT, PadButton.RT))
            assertEquals(pointer[button], ControllerLayout.map[button])
    }

    @Test
    fun focusModeNavigatesWithTheDpadAndLeavesWithBOrY() {
        val focus = ControllerLayout.focus
        assertEquals(NavAction.Up, focus[PadButton.DpadUp])
        assertEquals(NavAction.Down, focus[PadButton.DpadDown])
        assertEquals(NavAction.Left, focus[PadButton.DpadLeft])
        assertEquals(NavAction.Right, focus[PadButton.DpadRight])
        assertEquals(NavAction.Confirm, focus[PadButton.A])
        assertEquals(NavAction.Cancel, focus[PadButton.B])
        assertEquals(NavAction.Cancel, focus[PadButton.Y])
        assertNull(focus[PadButton.LB]) // falls through to the map
    }
}
