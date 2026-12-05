package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FocusMathTest {
    @Test
    fun defaultPrefersConfirmThenReturnThenButtons() {
        // ConfirmPopup: Cancel (a button), then OK (bound to Confirm)
        assertEquals(1, FocusMath.defaultIndex(listOf(FocusMath.RANK_BUTTON, FocusMath.RANK_CONFIRM)))
        // A plain OK popup with a clickable icon above it
        assertEquals(1, FocusMath.defaultIndex(listOf(FocusMath.RANK_OTHER, FocusMath.RANK_RETURN)))
        assertEquals(0, FocusMath.defaultIndex(listOf(FocusMath.RANK_CONFIRM, FocusMath.RANK_RETURN)))
        // The game menu: no confirm, so the first button in reading order
        assertEquals(1, FocusMath.defaultIndex(listOf(FocusMath.RANK_OTHER, FocusMath.RANK_BUTTON, FocusMath.RANK_BUTTON)))
        assertEquals(0, FocusMath.defaultIndex(listOf(FocusMath.RANK_OTHER, FocusMath.RANK_OTHER)))
        assertEquals(-1, FocusMath.defaultIndex(emptyList()))
        // "Disband unit?": Cancel, then the red Disband button bound to Confirm -> Cancel
        assertEquals(0, FocusMath.defaultIndex(listOf(FocusMath.RANK_BUTTON, FocusMath.RANK_NEGATIVE)))
        // Only a destructive button: still focusable
        assertEquals(0, FocusMath.defaultIndex(listOf(FocusMath.RANK_NEGATIVE)))
    }

    @Test
    fun nearestIndexFindsTheClosestCenter() {
        val xs = listOf(0f, 100f, 200f)
        val ys = listOf(0f, 0f, 0f)
        assertEquals(1, FocusMath.nearestIndex(xs, ys, 120f, 30f))
        assertEquals(2, FocusMath.nearestIndex(xs, ys, 500f, 0f))
        assertEquals(-1, FocusMath.nearestIndex(emptyList(), emptyList(), 0f, 0f))
    }

    @Test
    fun pageStepMovesMostOfAViewportAndStopsAtTheEdges() {
        assertEquals(80f, FocusMath.pageStep(0f, 500f, 100f, forward = true)!!, 0.001f)
        assertEquals(500f, FocusMath.pageStep(450f, 500f, 100f, forward = true)!!, 0.001f)
        assertEquals(0f, FocusMath.pageStep(50f, 500f, 100f, forward = false)!!, 0.001f)
        assertNull(FocusMath.pageStep(500f, 500f, 100f, forward = true))
        assertNull(FocusMath.pageStep(0f, 500f, 100f, forward = false))
        // Nothing to scroll
        assertNull(FocusMath.pageStep(0f, 0f, 100f, forward = true))
    }

    @Test
    fun sliderStepClamps() {
        assertEquals(0.6f, FocusMath.sliderStep(0.5f, 0f, 1f, 0.1f, increase = true), 0.0001f)
        assertEquals(0.4f, FocusMath.sliderStep(0.5f, 0f, 1f, 0.1f, increase = false), 0.0001f)
        assertEquals(1f, FocusMath.sliderStep(0.95f, 0f, 1f, 0.1f, increase = true), 0.0001f)
        assertEquals(0f, FocusMath.sliderStep(0.05f, 0f, 1f, 0.1f, increase = false), 0.0001f)
    }

    @Test
    fun listStepMovesUpAndDownWithoutWrapping() {
        assertEquals(2, FocusMath.listStep(1, 5, NavAction.Down))
        assertEquals(0, FocusMath.listStep(1, 5, NavAction.Up))
        assertEquals(0, FocusMath.listStep(0, 5, NavAction.Up))
        assertEquals(4, FocusMath.listStep(4, 5, NavAction.Down))
        assertEquals(3, FocusMath.listStep(3, 5, NavAction.Left))
        // Nothing selected yet: Down picks the first entry
        assertEquals(0, FocusMath.listStep(-1, 5, NavAction.Down))
        assertEquals(-1, FocusMath.listStep(0, 0, NavAction.Down))
    }
}
