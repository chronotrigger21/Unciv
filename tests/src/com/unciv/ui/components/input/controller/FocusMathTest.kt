package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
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

    @Test
    fun tabOrderStepsWithoutWrapping() {
        assertEquals(listOf(3, 4), FocusMath.tabOrder(2, 5, forward = true))
        assertEquals(listOf(1, 0), FocusMath.tabOrder(2, 5, forward = false))
        assertEquals(emptyList<Int>(), FocusMath.tabOrder(4, 5, forward = true))
        assertEquals(emptyList<Int>(), FocusMath.tabOrder(0, 5, forward = false))
    }

    @Test
    fun tabOrderWithNoActivePage() {
        assertEquals(listOf(0, 1, 2), FocusMath.tabOrder(-1, 3, forward = true))
        assertEquals(listOf(2, 1, 0), FocusMath.tabOrder(-1, 3, forward = false))
        assertEquals(emptyList<Int>(), FocusMath.tabOrder(-1, 0, forward = true))
    }

    @Test
    fun textFieldDownPrefersTheDefaultButtonInTheRowBelow() {
        // AskTextPopup: the name field above, Close (left) and OK (right) below; geometry picked Close
        val close = Rectangle(100f, 0f, 200f, 50f)
        val ok = Rectangle(310f, 0f, 200f, 50f)
        val other = Rectangle(100f, -100f, 200f, 50f) // a lower row: never chosen
        val rects = listOf(close, ok, other)
        val ranks = listOf(FocusMath.RANK_BUTTON, FocusMath.RANK_RETURN, FocusMath.RANK_CONFIRM)
        assertEquals(1, FocusMath.preferDefaultInRow(0, rects, ranks) { true })
        // OK isn't that way: geometry's choice stays
        assertEquals(0, FocusMath.preferDefaultInRow(0, rects, ranks) { it != 1 })
        // Equal ranks: geometry's choice stays
        assertEquals(0, FocusMath.preferDefaultInRow(0, rects, listOf(2, 2, 2)) { true })
        assertEquals(-1, FocusMath.preferDefaultInRow(-1, rects, ranks) { true })
    }
}
