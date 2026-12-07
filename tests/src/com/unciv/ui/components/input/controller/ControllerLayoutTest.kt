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

    @Test
    fun popupFocusPagesWithTheTriggersAndNeverFallsThrough() {
        val popup = ControllerLayout.popupFocus
        assertEquals(NavAction.Confirm, popup[PadButton.A])
        assertEquals(NavAction.Secondary, popup[PadButton.X])
        assertEquals(NavAction.Cancel, popup[PadButton.B])
        assertEquals(NavAction.PageUp, popup[PadButton.LT])
        assertEquals(NavAction.PageDown, popup[PadButton.RT])
        assertEquals(NavAction.Down, popup[PadButton.DpadDown])
        assertEquals(NavAction.TogglePointer, popup[PadButton.L3])
        assertEquals(NavAction.PrevTab, popup[PadButton.LB])
        assertEquals(NavAction.NextTab, popup[PadButton.RB])
        // Start presses the popup's own main button, if any; world-screen buttons do nothing while a popup is open
        assertEquals(NavAction.Primary, popup[PadButton.Start])
        assertNull(popup[PadButton.View])
        assertEquals(popup.size, popup.values.toSet().size)
    }

    @Test
    fun mapDpadEntersTheHud() {
        val map = ControllerLayout.map
        assertEquals(NavAction.Up, map[PadButton.DpadUp])
        assertEquals(NavAction.Down, map[PadButton.DpadDown])
        assertEquals(NavAction.Left, map[PadButton.DpadLeft])
        assertEquals(NavAction.Right, map[PadButton.DpadRight])
    }

    @Test
    fun screenFocusIsPopupFocusWithStart() {
        val screen = ControllerLayout.screenFocus
        for ((button, action) in ControllerLayout.popupFocus) assertEquals(action, screen[button])
        assertEquals(NavAction.Primary, screen[PadButton.Start])
        assertNull(screen[PadButton.View])
        assertNull(screen[PadButton.Y])
    }

    @Test
    fun cityScreenAddsYForItsTilesAndTheTilesLeaveWithBOrY() {
        val city = ControllerLayout.cityScreenFocus
        for ((button, action) in ControllerLayout.screenFocus) assertEquals(action, city[button])
        assertEquals(NavAction.CityTiles, city[PadButton.Y])
        val tiles = ControllerLayout.cityTiles
        assertEquals(NavAction.Confirm, tiles[PadButton.A])
        assertEquals(NavAction.Secondary, tiles[PadButton.X])
        assertEquals(NavAction.Cancel, tiles[PadButton.B])
        assertEquals(NavAction.Cancel, tiles[PadButton.Y])
        assertEquals(NavAction.Left, tiles[PadButton.DpadLeft])
        // Nothing that only makes sense on the world map
        assertNull(tiles[PadButton.Start])
        assertNull(tiles[PadButton.LB])
    }
}
