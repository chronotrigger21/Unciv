package com.unciv.ui.components.input.controller

/**
 *  Turns a held direction into discrete steps: one step when it is first pressed, then after [delay][update] one step
 *  every interval while it stays held. Changing direction starts over. Pure logic, unit-tested.
 */
class DirectionRepeater {
    private var current: NavAction? = null
    private var elapsed = 0f
    private var nextStepAt = 0f

    /** Returns the direction to step in this frame, or null. [direction] is the one held now (null = none). */
    fun update(direction: NavAction?, delta: Float, delay: Float, interval: Float): NavAction? {
        if (direction == null) {
            current = null
            return null
        }
        if (direction != current) {
            current = direction
            elapsed = 0f
            nextStepAt = delay
            return direction
        }
        elapsed += delta
        if (elapsed < nextStepAt) return null
        nextStepAt += interval
        // At most one step per frame: after a long frame, restart the cadence instead of firing a burst
        if (nextStepAt <= elapsed) nextStepAt = elapsed + interval
        return direction
    }

    /** A direction button was just pressed and has already stepped once: repeat from now on, without stepping again now. */
    fun prime(direction: NavAction, delay: Float) {
        current = direction
        elapsed = 0f
        nextStepAt = delay
    }

    fun reset() {
        current = null
    }
}
