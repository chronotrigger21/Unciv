package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HoldTimerTest {
    private val timer = HoldTimer()

    @Test
    fun idleTimerNeverFires() {
        assertFalse(timer.update(1f))
        assertEquals(0f, timer.progress)
    }

    @Test
    fun firesOnceWhenTheHoldCompletes() {
        timer.start(0.5f)
        assertFalse(timer.update(0.2f))
        assertEquals(0.4f, timer.progress, 0.001f)
        assertFalse(timer.update(0.2f))
        assertTrue(timer.update(0.2f))
        assertFalse(timer.isHolding)
        assertFalse(timer.update(0.2f))
    }

    @Test
    fun releasingEarlyCancels() {
        timer.start(0.5f)
        timer.update(0.4f)
        timer.cancel()
        assertFalse(timer.update(0.2f))
        assertEquals(0f, timer.progress)
    }

    @Test
    fun restartingResetsTheElapsedTime() {
        timer.start(0.5f)
        timer.update(0.4f)
        timer.start(0.5f)
        assertFalse(timer.update(0.2f))
        assertTrue(timer.update(0.3f))
    }
}
