package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DirectionRepeaterTest {
    private val repeater = DirectionRepeater()
    private val delay = 0.35f
    private val interval = 0.09f

    private fun update(direction: NavAction?, delta: Float = 0.05f) = repeater.update(direction, delta, delay, interval)

    /** Steps fired while holding [direction] for [seconds] in 10 ms frames (after the first frame). */
    private fun stepsWhileHolding(direction: NavAction, seconds: Float): Int {
        var steps = 0
        var time = 0f
        while (time < seconds - 0.0001f) {
            if (update(direction, 0.01f) != null) steps++
            time += 0.01f
        }
        return steps
    }

    @Test
    fun firstPressStepsAtOnce() {
        assertEquals(NavAction.Down, update(NavAction.Down))
        assertNull(update(NavAction.Down))
    }

    @Test
    fun repeatsAfterTheDelayThenAtTheInterval() {
        update(NavAction.Down)
        assertEquals(0, stepsWhileHolding(NavAction.Down, 0.34f))
        assertEquals(1, stepsWhileHolding(NavAction.Down, 0.02f)) // crosses 0.35
        assertEquals(2, stepsWhileHolding(NavAction.Down, 0.2f)) // at 0.44 and 0.53
    }

    @Test
    fun releaseAndChangeOfDirectionStartOver() {
        update(NavAction.Down)
        stepsWhileHolding(NavAction.Down, 0.5f)
        assertNull(update(null))
        assertEquals(NavAction.Down, update(NavAction.Down))
        assertEquals(NavAction.Up, update(NavAction.Up))
    }

    @Test
    fun aLongFrameFiresOnlyOneStep() {
        update(NavAction.Left)
        assertEquals(NavAction.Left, update(NavAction.Left, 2f))
        assertNull(update(NavAction.Left, 0.01f))
    }

    @Test
    fun primedPressDoesNotStepAgainButRepeats() {
        repeater.prime(NavAction.Right, delay)
        assertNull(update(NavAction.Right, 0.01f))
        assertEquals(0, stepsWhileHolding(NavAction.Right, 0.33f))
        assertEquals(1, stepsWhileHolding(NavAction.Right, 0.02f))
    }
}
