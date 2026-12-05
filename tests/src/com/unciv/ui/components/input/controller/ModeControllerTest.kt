package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ModeControllerTest {
    private val modes = ModeController()
    private val worldScreen = Any()
    private val otherScreen = Any()
    private val popup = Any()

    @Test
    fun pickFollowsTheDesign() {
        assertEquals(ControllerMode.Map, ModeController.pick(isWorldScreen = true, hasPopup = false, isPointerForced = false, isFocusActive = false))
        assertEquals(ControllerMode.Focus, ModeController.pick(isWorldScreen = true, hasPopup = false, isPointerForced = false, isFocusActive = true))
        assertEquals(ControllerMode.Focus, ModeController.pick(isWorldScreen = true, hasPopup = true, isPointerForced = false, isFocusActive = false))
        assertEquals(ControllerMode.Focus, ModeController.pick(isWorldScreen = false, hasPopup = true, isPointerForced = false, isFocusActive = false))
        assertEquals(ControllerMode.Pointer, ModeController.pick(isWorldScreen = false, hasPopup = false, isPointerForced = false, isFocusActive = false))
        assertEquals(ControllerMode.Focus, ModeController.pick(isWorldScreen = false, hasPopup = false, isPointerForced = false, isFocusActive = true))
        assertEquals(ControllerMode.Pointer, ModeController.pick(isWorldScreen = false, hasPopup = false, isPointerForced = true, isFocusActive = true))
        assertEquals(ControllerMode.Pointer, ModeController.pick(isWorldScreen = false, hasPopup = true, isPointerForced = true, isFocusActive = false))
        assertEquals(ControllerMode.Pointer, ModeController.pick(isWorldScreen = true, hasPopup = false, isPointerForced = true, isFocusActive = true))
    }

    @Test
    fun popupsSwitchToFocusAndBack() {
        assertEquals(ControllerMode.Map, modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false))
        assertEquals(ControllerMode.Focus, modes.update(worldScreen, popup, isWorldScreen = true, isFocusActive = false))
        assertTrue(modes.contextChanged)
        assertEquals(ControllerMode.Map, modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false))
    }

    @Test
    fun contextChangedOnlyOnTheFrameItChanges() {
        modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false)
        assertTrue(modes.contextChanged)
        modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false)
        assertFalse(modes.contextChanged)
        modes.update(otherScreen, null, isWorldScreen = false, isFocusActive = false)
        assertTrue(modes.contextChanged)
    }

    @Test
    fun forcedPointerLastsUntilReleased() {
        modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false)
        modes.forcePointer()
        assertEquals(ControllerMode.Pointer, modes.mode)
        assertEquals(ControllerMode.Pointer, modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false))
        modes.releasePointer()
        assertEquals(ControllerMode.Map, modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false))
    }

    @Test
    fun forcedPointerEndsWhenTheContextChanges() {
        modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false)
        modes.forcePointer()
        modes.update(worldScreen, popup, isWorldScreen = true, isFocusActive = false)
        assertFalse(modes.isPointerForced)
        assertEquals(ControllerMode.Map, modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false))
    }

    @Test
    fun contextIsThePopupElseTheScreen() {
        modes.update(worldScreen, null, isWorldScreen = true, isFocusActive = false)
        assertSame(worldScreen, modes.context)
        modes.update(worldScreen, popup, isWorldScreen = true, isFocusActive = false)
        assertSame(popup, modes.context)
    }

    @Test
    fun popupsOnOtherScreensUseFocusAndReturnToPointer() {
        assertEquals(ControllerMode.Pointer, modes.update(otherScreen, null, isWorldScreen = false, isFocusActive = false))
        assertEquals(ControllerMode.Focus, modes.update(otherScreen, popup, isWorldScreen = false, isFocusActive = true))
        assertEquals(ControllerMode.Pointer, modes.update(otherScreen, null, isWorldScreen = false, isFocusActive = false))
    }

    @Test
    fun screensWithFocusUseFocusAndL3StillForcesPointer() {
        assertEquals(ControllerMode.Focus, modes.update(otherScreen, null, isWorldScreen = false, isFocusActive = true))
        modes.forcePointer()
        assertEquals(ControllerMode.Pointer, modes.update(otherScreen, null, isWorldScreen = false, isFocusActive = true))
        modes.releasePointer()
        assertEquals(ControllerMode.Focus, modes.update(otherScreen, null, isWorldScreen = false, isFocusActive = true))
        // Focus gave up (no candidates, or a pointer-only screen): Pointer is the fallback
        assertEquals(ControllerMode.Pointer, modes.update(otherScreen, null, isWorldScreen = false, isFocusActive = false))
    }
}
