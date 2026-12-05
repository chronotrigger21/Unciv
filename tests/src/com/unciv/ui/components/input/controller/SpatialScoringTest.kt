package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialScoringTest {
    /** The unit action bar: a column of 200x40 buttons (y up, so index 0 is at the top), 2 apart. */
    private val column = (0 until 4).map { Rectangle(10f, 300f - it * 42f, 200f, 40f) }

    private fun best(from: Rectangle, direction: NavAction, candidates: List<Rectangle> = column - from) =
        SpatialScoring.best(from, candidates, direction).let { if (it < 0) null else candidates[it] }

    @Test
    fun upAndDownInAColumn() {
        assertEquals(column[2], best(column[1], NavAction.Down))
        assertEquals(column[0], best(column[1], NavAction.Up))
    }

    @Test
    fun neverWraps() {
        assertEquals(null, best(column[0], NavAction.Up))
        assertEquals(null, best(column[3], NavAction.Down))
        assertEquals(null, best(column[1], NavAction.Left))
        assertEquals(null, best(column[1], NavAction.Right))
    }

    @Test
    fun pagingButtonsBelowTheColumn() {
        // "Back" and "Show more" side by side under the last action
        val back = Rectangle(10f, 130f, 95f, 40f)
        val more = Rectangle(110f, 130f, 95f, 40f)
        val all = column + listOf(back, more)
        // Both sit right below and overlap it across; the one whose center is closer wins
        assertEquals(more, best(column[3], NavAction.Down, all - column[3]))
        assertEquals(more, best(back, NavAction.Right, all - back))
        assertEquals(back, best(more, NavAction.Left, all - more))
        assertEquals(column[3], best(more, NavAction.Up, all - more))
    }

    @Test
    fun nearerRowBeatsAlignedButFarther() {
        val from = Rectangle(0f, 0f, 50f, 50f)
        val nearSlightlyOff = Rectangle(60f, 20f, 50f, 50f) // overlaps in y, right next to it
        val farAligned = Rectangle(300f, 0f, 50f, 50f)
        assertEquals(nearSlightlyOff, best(from, NavAction.Right, listOf(farAligned, nearSlightlyOff)))
    }

    @Test
    fun wideConeIsTheFallback() {
        val from = Rectangle(0f, 0f, 50f, 50f)
        // 100 to the right, 80 above: outside the 60 degree cone, inside the 90 degree one
        val diagonal = Rectangle(150f, 130f, 50f, 50f)
        assertEquals(diagonal, best(from, NavAction.Right, listOf(diagonal)))
        assertTrue(SpatialScoring.score(from, diagonal, NavAction.Right) < 0f)
        // Straight up is never "right"
        val above = Rectangle(0f, 200f, 50f, 50f)
        assertEquals(null, best(from, NavAction.Right, listOf(above)))
    }

    @Test
    fun nonDirectionsScoreNothing() {
        assertEquals(-1, SpatialScoring.best(column[0], column, NavAction.Confirm))
    }
}
