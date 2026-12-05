package com.unciv.ui.components.input.controller

import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VirtualPointerTest {
    private val device = "Test pad"
    private val width = 1920
    private val height = 1080
    private val pointer = VirtualPointer()
    private val state = PadState()
    private val target = RecordingProcessor()

    /** Records every call as a short string. */
    private class RecordingProcessor : InputAdapter() {
        val calls = ArrayList<String>()
        override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int) = record("down $screenX,$screenY p$pointer b$button")
        override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int) = record("up $screenX,$screenY p$pointer b$button")
        override fun touchDragged(screenX: Int, screenY: Int, pointer: Int) = record("drag $screenX,$screenY p$pointer")
        override fun mouseMoved(screenX: Int, screenY: Int) = record("move $screenX,$screenY")
        override fun scrolled(amountX: Float, amountY: Float) = record("scroll $amountX,$amountY")
        private fun record(call: String): Boolean {
            calls.add(call)
            return true
        }
    }

    private fun stick(xAxis: PadAxis, yAxis: PadAxis, x: Float, y: Float) {
        state.apply(PadEvent.AxisMoved(device, xAxis, 0, x))
        state.apply(PadEvent.AxisMoved(device, yAxis, 1, y))
    }

    private fun update(delta: Float = 0.1f) = pointer.update(target, state, delta, width, height)

    /** Places the pointer: it starts in the center at its first update. */
    @Before
    fun placePointer() = update()

    @Test
    fun startsHiddenInTheCenterAndSendsNothingWhileIdle() {
        update()
        assertFalse(pointer.isVisible)
        assertEquals(960f, pointer.x)
        assertEquals(540f, pointer.y)
        assertTrue(target.calls.isEmpty())
    }

    @Test
    fun fullDeflectionMovesOneShortSidePerSecond() {
        stick(PadAxis.LeftX, PadAxis.LeftY, 1f, 0f)
        update(0.1f)
        assertTrue(pointer.isVisible)
        assertEquals(960f + 108f, pointer.x, 0.01f)
        assertEquals(540f, pointer.y, 0.01f)
        assertEquals(listOf("move 1068,540"), target.calls)
    }

    @Test
    fun stickDownMovesThePointerDown() {
        stick(PadAxis.LeftX, PadAxis.LeftY, 0f, 1f)
        update(0.1f)
        assertTrue(pointer.y > 540f)
    }

    @Test
    fun stickInsideDeadzoneDoesNothing() {
        stick(PadAxis.LeftX, PadAxis.LeftY, 0.2f, 0.1f)
        update()
        assertFalse(pointer.isVisible)
        assertEquals(960f, pointer.x)
        assertTrue(target.calls.isEmpty())
    }

    @Test
    fun pointerStaysOnScreen() {
        stick(PadAxis.LeftX, PadAxis.LeftY, -1f, -1f)
        for (i in 1..30) update(0.1f)
        assertEquals(0f, pointer.x)
        assertEquals(0f, pointer.y)
        stick(PadAxis.LeftX, PadAxis.LeftY, 1f, 1f)
        for (i in 1..30) update(0.1f)
        assertEquals(1919f, pointer.x)
        assertEquals(1079f, pointer.y)
    }

    @Test
    fun pointerFollowsAShrinkingScreen() {
        stick(PadAxis.LeftX, PadAxis.LeftY, 1f, 1f)
        for (i in 1..30) update(0.1f)
        stick(PadAxis.LeftX, PadAxis.LeftY, 0f, 0f)
        pointer.update(target, state, 0.1f, 800, 600)
        assertEquals(799f, pointer.x)
        assertEquals(599f, pointer.y)
    }

    @Test
    fun firstPressWhileHiddenOnlyShowsThePointer() {
        assertFalse(pointer.press(target, Input.Buttons.LEFT))
        assertTrue(pointer.isVisible)
        assertFalse(pointer.release(target, Input.Buttons.LEFT))
        assertTrue(target.calls.isEmpty())
    }

    @Test
    fun clickAndDrag() {
        pointer.press(target, Input.Buttons.LEFT) // shows it
        assertTrue(pointer.press(target, Input.Buttons.LEFT))
        stick(PadAxis.LeftX, PadAxis.LeftY, 1f, 0f)
        update(0.1f)
        assertTrue(pointer.release(target, Input.Buttons.LEFT))
        assertEquals(listOf("down 960,540 p0 b0", "drag 1068,540 p0", "up 1068,540 p0 b0"), target.calls)
    }

    @Test
    fun secondButtonIsIgnoredWhileOneIsHeld() {
        pointer.press(target, Input.Buttons.LEFT)
        pointer.press(target, Input.Buttons.LEFT)
        assertFalse(pointer.press(target, Input.Buttons.RIGHT))
        assertFalse(pointer.release(target, Input.Buttons.RIGHT))
        assertEquals(Input.Buttons.LEFT, pointer.heldButton)
    }

    @Test
    fun rightClick() {
        pointer.press(target, Input.Buttons.RIGHT)
        pointer.press(target, Input.Buttons.RIGHT)
        pointer.release(target, Input.Buttons.RIGHT)
        assertEquals(listOf("down 960,540 p0 b1", "up 960,540 p0 b1"), target.calls)
    }

    @Test
    fun noTargetMeansNothingIsHeld() {
        pointer.press(null, Input.Buttons.LEFT)
        assertFalse(pointer.press(null, Input.Buttons.LEFT))
        assertEquals(VirtualPointer.NO_BUTTON, pointer.heldButton)
    }

    @Test
    fun hideForgetsTheHeldButtonWithoutReleasingIt() {
        pointer.press(target, Input.Buttons.LEFT)
        pointer.press(target, Input.Buttons.LEFT)
        pointer.hide()
        assertFalse(pointer.isVisible)
        assertEquals(VirtualPointer.NO_BUTTON, pointer.heldButton)
        assertFalse(pointer.release(target, Input.Buttons.LEFT))
        assertEquals(listOf("down 960,540 p0 b0"), target.calls)
    }

    @Test
    fun toggleVisibleReleasesTheHeldButton() {
        pointer.toggleVisible(target)
        assertTrue(pointer.isVisible)
        pointer.press(target, Input.Buttons.LEFT)
        pointer.toggleVisible(target)
        assertFalse(pointer.isVisible)
        assertEquals(listOf("down 960,540 p0 b0", "up 960,540 p0 b0"), target.calls)
    }

    @Test
    fun scrollSendsFirstNotchImmediatelyThenAtTheStickRate() {
        stick(PadAxis.RightX, PadAxis.RightY, 0f, 1f)
        update(0.01f)
        assertEquals(listOf("move 960,540", "scroll 0.0,1.0"), target.calls)
        // Full deflection: 8 notches per second
        target.calls.clear()
        for (i in 1..100) update(0.01f)
        assertEquals(8, target.calls.count { it.startsWith("scroll") })
    }

    @Test
    fun scrollUpIsNegative() {
        stick(PadAxis.RightX, PadAxis.RightY, 0f, -1f)
        update(0.01f)
        assertEquals("scroll 0.0,-1.0", target.calls.last())
    }

    @Test
    fun scrollUsesOnlyTheDominantAxis() {
        stick(PadAxis.RightX, PadAxis.RightY, 0.9f, 0.4f)
        update(0.01f)
        assertEquals("scroll 1.0,0.0", target.calls.last())
    }

    @Test
    fun releasingTheScrollStickRestartsImmediately() {
        stick(PadAxis.RightX, PadAxis.RightY, 0f, 1f)
        update(0.01f)
        stick(PadAxis.RightX, PadAxis.RightY, 0f, 0f)
        update(0.01f)
        target.calls.clear()
        stick(PadAxis.RightX, PadAxis.RightY, 0f, 1f)
        update(0.01f)
        assertEquals(1, target.calls.count { it.startsWith("scroll") })
    }

    @Test
    fun speedSettingScalesMovement() {
        stick(PadAxis.LeftX, PadAxis.LeftY, 1f, 0f)
        pointer.update(target, state, 0.1f, width, height, speed = 2f)
        assertEquals(960f + 216f, pointer.x, 0.01f)
    }
}
