package com.unciv.ui.components.input.controller

import com.badlogic.gdx.InputProcessor
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min

/**
 *  Pointer mode: a virtual mouse moved by the left stick. See docs/controller/DESIGN.md, "Virtual pointer".
 *
 *  - Position is in screen pixels with y pointing down, like [InputProcessor] coordinates.
 *  - Buttons send `touchDown`/`touchUp` on pointer 0 (gesture detectors only track pointers 0 and 1, and 1 is pinch);
 *    moving while a button is held sends `touchDragged`, otherwise `mouseMoved`.
 *  - The right stick sends whole scroll-wheel notches (the world map zooms one step per `scrolled` call,
 *    whatever the amount), on its dominant axis only.
 *  - Hidden until the controller is used; real touch or mouse input hides it again ([hide]).
 *    While hidden, the first A or X press only shows it, so nothing is clicked at a spot the player can't see.
 *
 *  Reads no Gdx state: [ControllerInput] passes the target processor (`Gdx.input.inputProcessor`, null while input
 *  is disabled), the pad state and the screen size, and sets [ControllerInput.isSynthesizing] around the calls.
 */
class VirtualPointer(
    /** Sends one scroll event; [ControllerInput] uses [PointerScrollFocus.scrolledAt] to aim it at the pane under the pointer. */
    private val sendScroll: (target: InputProcessor, screenX: Int, screenY: Int, amountX: Float, amountY: Float) -> Unit =
        { target, _, _, amountX, amountY -> target.scrolled(amountX, amountY) }
) {
    var x = 0f
        private set
    var y = 0f
        private set
    var isVisible = false
        private set
    /** The [com.badlogic.gdx.Input.Buttons] value currently held down, or [NO_BUTTON]. */
    var heldButton = NO_BUTTON
        private set

    private var isPlaced = false
    private var lastSentX = -1
    private var lastSentY = -1
    private var scrollAccumulator = SCROLL_START
    private var scrollVertical = true

    private val screenX get() = x.toInt()
    private val screenY get() = y.toInt()

    /** Hides the pointer after real touch or mouse input. A held button is forgotten, not released:
     *  the real touch that caused this already took over pointer 0. */
    fun hide() {
        isVisible = false
        heldButton = NO_BUTTON
    }

    fun toggleVisible(target: InputProcessor?) {
        if (!isVisible) {
            isVisible = true
            return
        }
        releaseHeld(target)
        isVisible = false
    }

    /** Shows the pointer at a screen position, e.g. where the map cursor was when L3 switched to Pointer mode. */
    fun showAt(screenX: Float, screenY: Float) {
        x = screenX
        y = screenY
        isPlaced = true
        isVisible = true
    }

    /** Per-frame update: moves the pointer with the left stick and scrolls with the right one. */
    fun update(
        target: InputProcessor?,
        state: PadState,
        delta: Float,
        screenWidth: Int,
        screenHeight: Int,
        deadzone: Float = StickMath.DEFAULT_DEADZONE,
        speed: Float = 1f,
    ) {
        placeOnScreen(screenWidth, screenHeight)
        move(state.axis(PadAxis.LeftX), state.axis(PadAxis.LeftY), delta, screenWidth, screenHeight, deadzone, speed)
        if (isVisible) sendMove(target)
        scroll(target, state.axis(PadAxis.RightX), state.axis(PadAxis.RightY), delta, deadzone)
    }

    /** Presses [button] at the pointer. Returns true if a touchDown was sent. */
    fun press(target: InputProcessor?, button: Int): Boolean {
        if (!isVisible) {
            isVisible = true
            return false
        }
        if (heldButton != NO_BUTTON) return false
        if (target == null) return false
        heldButton = button
        lastSentX = screenX
        lastSentY = screenY
        target.touchDown(screenX, screenY, POINTER, button)
        return true
    }

    /** Releases [button] if it is the one held. Returns true if a touchUp was sent. */
    fun release(target: InputProcessor?, button: Int): Boolean {
        if (heldButton != button) return false
        heldButton = NO_BUTTON
        if (target == null) return false
        target.touchUp(screenX, screenY, POINTER, button)
        return true
    }

    /** Releases whatever is held, e.g. when the controller disconnects. */
    fun releaseHeld(target: InputProcessor?) {
        release(target, heldButton)
    }

    /** Starts in the middle of the screen, and stays on it when the window shrinks. */
    private fun placeOnScreen(screenWidth: Int, screenHeight: Int) {
        if (!isPlaced) {
            x = screenWidth / 2f
            y = screenHeight / 2f
            isPlaced = true
        }
        clamp(screenWidth, screenHeight)
    }

    private fun clamp(screenWidth: Int, screenHeight: Int) {
        x = x.coerceIn(0f, (screenWidth - 1).coerceAtLeast(0).toFloat())
        y = y.coerceIn(0f, (screenHeight - 1).coerceAtLeast(0).toFloat())
    }

    private fun move(stickX: Float, stickY: Float, delta: Float, screenWidth: Int, screenHeight: Int, deadzone: Float, speed: Float) {
        val scale = StickMath.stickScale(stickX, stickY, deadzone)
        if (scale == 0f) return
        isVisible = true
        // Scaling with the screen's short side makes it feel the same on a handheld and a desktop monitor.
        val pixelsPerSecond = min(screenWidth, screenHeight) * SCREENS_PER_SECOND * speed
        x += stickX * scale * pixelsPerSecond * delta
        y += stickY * scale * pixelsPerSecond * delta
        clamp(screenWidth, screenHeight)
    }

    private fun sendMove(target: InputProcessor?) {
        if (screenX == lastSentX && screenY == lastSentY) return
        if (target == null) return
        lastSentX = screenX
        lastSentY = screenY
        if (heldButton == NO_BUTTON)
            target.mouseMoved(screenX, screenY)
        else
            target.touchDragged(screenX, screenY, POINTER)
    }

    private fun scroll(target: InputProcessor?, stickX: Float, stickY: Float, delta: Float, deadzone: Float) {
        val scale = StickMath.stickScale(stickX, stickY, deadzone)
        if (scale == 0f) {
            scrollAccumulator = SCROLL_START
            return
        }
        isVisible = true
        val vertical = abs(stickY) >= abs(stickX)
        if (vertical != scrollVertical) {
            scrollVertical = vertical
            scrollAccumulator = SCROLL_START
        }
        val value = (if (vertical) stickY else stickX) * scale
        scrollAccumulator += abs(value) * NOTCHES_PER_SECOND * delta
        if (scrollAccumulator < 1f) return
        val notches = floor(scrollAccumulator)
        scrollAccumulator -= notches
        if (target == null) return

        // Stage.scrolled gives the event the stage's last mouse position, which a new screen doesn't have yet
        if (heldButton == NO_BUTTON) {
            lastSentX = screenX
            lastSentY = screenY
            target.mouseMoved(screenX, screenY)
        }
        val amount = if (value < 0f) -notches else notches
        if (vertical)
            sendScroll(target, screenX, screenY, 0f, amount)
        else
            sendScroll(target, screenX, screenY, amount, 0f)
    }

    companion object {
        const val NO_BUTTON = -1
        const val POINTER = 0
        /** Full stick deflection crosses the screen's short side in one second at speed 1. */
        const val SCREENS_PER_SECOND = 1f
        /** Scroll-wheel notches per second at full right-stick deflection. */
        const val NOTCHES_PER_SECOND = 8f
        /** The first notch is sent as soon as the stick leaves the deadzone. */
        private const val SCROLL_START = 1f
    }
}
