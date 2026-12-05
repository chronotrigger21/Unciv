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
    fun diagonalNeighborsCountWhenNothingIsInLine() {
        val from = Rectangle(0f, 0f, 50f, 50f)
        // 100 to the right, 80 above: nothing else to the right, so it's the target
        val diagonal = Rectangle(150f, 130f, 50f, 50f)
        assertEquals(diagonal, best(from, NavAction.Right, listOf(diagonal)))
        // Straight up is never "right"
        val above = Rectangle(0f, 200f, 50f, 50f)
        assertEquals(null, best(from, NavAction.Right, listOf(above)))
    }

    @Test
    fun theFirstRowBelowWinsEvenWhenOffsetSideways() {
        // Found on the Odin: Down from the "Display" tab of Options must reach the first dropdown ("UI Scale"), which sits
        // below and to the right, not a dropdown further down that happens to be at a steeper angle.
        val displayTab = Rectangle(600f, 920f, 206f, 80f)
        val uiScale = Rectangle(980f, 750f, 434f, 52f)
        val tileset = Rectangle(980f, 380f, 434f, 52f)
        assertEquals(uiScale, best(displayTab, NavAction.Down, listOf(tileset, uiScale)))
    }

    @Test
    fun inLineBeatsCloserButOffset() {
        val from = Rectangle(0f, 0f, 100f, 40f)
        val sameRowFar = Rectangle(400f, 0f, 100f, 40f)
        val offsetNear = Rectangle(120f, 60f, 100f, 40f)
        // Left/right: staying in the row always wins
        assertEquals(sameRowFar, best(from, NavAction.Right, listOf(offsetNear, sameRowFar)))
        // Up/down: the column wins unless the other one lies entirely closer
        val column = Rectangle(0f, 300f, 100f, 40f)
        val besideNear = Rectangle(150f, 60f, 100f, 40f)
        assertEquals(besideNear, best(from, NavAction.Up, listOf(column, besideNear)))
        val besideOverlapping = Rectangle(150f, 60f, 100f, 300f) // reaches past the column candidate
        assertEquals(column, best(from, NavAction.Up, listOf(column, besideOverlapping)))
    }

    @Test
    fun nonDirectionsScoreNothing() {
        assertEquals(-1, SpatialScoring.best(column[0], column, NavAction.Confirm))
    }

    /** A 3x3 grid of 100x40 buttons, 10 apart; grid[row][column], row 0 at the top. */
    private val grid = (0 until 3).map { row -> (0 until 3).map { col -> Rectangle(col * 110f, 200f - row * 50f, 100f, 40f) } }
    private val gridCells = grid.flatten()

    private fun gridBest(from: Rectangle, direction: NavAction) = best(from, direction, gridCells - from)

    @Test
    fun gridMovesOneCellAndNeverDiagonally() {
        val center = grid[1][1]
        assertEquals(grid[0][1], gridBest(center, NavAction.Up))
        assertEquals(grid[2][1], gridBest(center, NavAction.Down))
        assertEquals(grid[1][0], gridBest(center, NavAction.Left))
        assertEquals(grid[1][2], gridBest(center, NavAction.Right))
    }

    @Test
    fun gridEdgesStop() {
        assertEquals(null, gridBest(grid[0][0], NavAction.Up))
        assertEquals(null, gridBest(grid[0][0], NavAction.Left))
        assertEquals(null, gridBest(grid[2][2], NavAction.Right))
        assertEquals(null, gridBest(grid[2][2], NavAction.Down))
        // Along an edge, stay in the edge row / column
        assertEquals(grid[0][2], gridBest(grid[0][1], NavAction.Right))
        assertEquals(grid[2][0], gridBest(grid[1][0], NavAction.Down))
    }

    @Test
    fun twoColumnMenuWithAWideCloseButton() {
        // The game menu in two columns, with "Close" spanning both under the last row
        val left = (0 until 3).map { Rectangle(0f, 200f - it * 50f, 150f, 40f) }
        val right = (0 until 3).map { Rectangle(160f, 200f - it * 50f, 150f, 40f) }
        val close = Rectangle(0f, 50f, 310f, 40f)
        val all = left + right + close
        assertEquals(close, best(left[2], NavAction.Down, all - left[2]))
        assertEquals(close, best(right[2], NavAction.Down, all - right[2]))
        // Up from the wide button: both last-row buttons overlap it; the tie-break picks the nearer center, which is
        // equal here, so either is fine as long as it's in the last row
        val up = best(close, NavAction.Up, all - close)
        assertTrue(up == left[2] || up == right[2])
        assertEquals(right[0], best(left[0], NavAction.Right, all - left[0]))
    }

    @Test
    fun unevenRowsPickTheOverlappingNeighbor() {
        // Row of three narrow buttons over a row of two wide ones (centers don't line up)
        val top = (0 until 3).map { Rectangle(it * 100f, 100f, 90f, 40f) }
        val bottom = listOf(Rectangle(0f, 40f, 140f, 40f), Rectangle(150f, 40f, 140f, 40f))
        val all = top + bottom
        assertEquals(bottom[0], best(top[0], NavAction.Down, all - top[0]))
        assertEquals(bottom[1], best(top[2], NavAction.Down, all - top[2]))
        // The middle one overlaps both; the nearer center wins (bottom[1] starts at 150, center 220; bottom[0] center 70; top[1] center 145)
        assertEquals(bottom[0], best(top[1], NavAction.Down, all - top[1]))
        assertEquals(top[0], best(bottom[0], NavAction.Up, all - bottom[0]))
        assertEquals(top[2], best(bottom[1], NavAction.Up, all - bottom[1]))
    }

    @Test
    fun aShortRowMovesToTheNearestOneAcross() {
        // Three buttons on top, one below on the left: Right from the lone button has nothing in its row, so it goes to
        // the nearest one to the right (Android's FocusFinder does the same)
        val top = (0 until 3).map { Rectangle(it * 100f, 100f, 90f, 40f) }
        val lone = Rectangle(0f, 40f, 90f, 40f)
        assertEquals(top[1], best(lone, NavAction.Right, top))
        assertEquals(top[0], best(lone, NavAction.Up, top))
    }

    @Test
    fun scrollPaneMovesOnToHiddenItemsOfItsOwnList() {
        // A list in a scroll pane; items 0-2 are visible, 3 is scrolled out of view below
        val pane = Any()
        val items = (0 until 4).map { Rectangle(0f, 300f - it * 50f, 200f, 40f) }
        val clips = listOf<Any?>(null, null, null, pane)
        // Focus on item 2 inside the pane: the hidden item 3 is reachable
        assertEquals(3, SpatialScoring.best(items[2], items, NavAction.Down, clips, listOf(pane)))
        // Focus outside the pane (e.g. a button above it): hidden items don't count
        val outside = Rectangle(0f, 400f, 200f, 40f)
        assertEquals(0, SpatialScoring.best(outside, items, NavAction.Down, clips, emptyList()))
        val onlyHidden = listOf(items[3])
        assertEquals(-1, SpatialScoring.best(outside, onlyHidden, NavAction.Down, listOf(pane), emptyList()))
    }

    @Test
    fun hiddenItemsOfAnotherPaneAreSkipped() {
        val listPane = Any()
        val otherPane = Any()
        val from = Rectangle(0f, 200f, 200f, 40f)
        val hiddenElsewhere = Rectangle(0f, 150f, 200f, 40f) // nearer, but hidden in another pane
        val visibleFarther = Rectangle(0f, 50f, 200f, 40f)
        val candidates = listOf(hiddenElsewhere, visibleFarther)
        assertEquals(1, SpatialScoring.best(from, candidates, NavAction.Down, listOf(otherPane, null), listOf(listPane)))
        assertTrue(SpatialScoring.isReachable(null, emptyList()))
        assertTrue(SpatialScoring.isReachable(listPane, listOf(otherPane, listPane)))
    }

    @Test
    fun leftAlignedRowsOfDifferentWidthsAreNotLeftOrRightOfEachOther() {
        // The world screen's tile info panel on the Odin: Right from "City center" went up to the wider "Worker" row
        val worker = Rectangle(909f, 174f, 115f, 18f)
        val grassland = Rectangle(909f, 156f, 98f, 18f)
        val cityCenter = Rectangle(909f, 120f, 102f, 18f)
        val rows = listOf(worker, grassland)
        assertEquals(-1, SpatialScoring.best(cityCenter, rows, NavAction.Right))
        assertEquals(-1, SpatialScoring.best(worker, listOf(grassland, cityCenter), NavAction.Left))
        assertEquals(1, SpatialScoring.best(cityCenter, rows, NavAction.Up))
    }

    @Test
    fun edgesAFractionApartCountAsLevel() {
        // The Odin's top bar: Down from Overview picked a resource readout whose bottom was 0.4 below Overview's,
        // as "entirely closer" than the Next Turn button right below
        val overview = Rectangle(958f, 539f, 98f, 50f)
        val resource = Rectangle(586f, 538.6f, 38f, 22f)
        val nextTurn = Rectangle(834f, 446f, 222f, 73f)
        assertEquals(1, SpatialScoring.best(overview, listOf(resource, nextTurn), NavAction.Down))
    }

    @Test
    fun aStaggeredNeighborInTheSameRowNeverBeatsTheWidgetBelow() {
        // The Odin's top bar: Down from "Babylon" went to the turn label (a little lower, to the right) instead of the
        // tech button right below. The label overlaps Babylon vertically, so it isn't "entirely closer".
        val babylon = Rectangle(95f, 550f, 86f, 24f)
        val turnLabel = Rectangle(441f, 541f, 121f, 18f)
        val techButton = Rectangle(10f, 430f, 219f, 84f)
        assertEquals(1, SpatialScoring.best(babylon, listOf(turnLabel, techButton), NavAction.Down))
    }

    @Test
    fun aNearerWidgetAcrossTheScreenNeverBeatsTheWidgetBelow() {
        // The Odin's City screen: Down from the queue (top left) went to Citizen Management (top right, 12 below the
        // queue but 430 to the side) instead of the construction list's first header right below
        val queue = Rectangle(9f, 440f, 224f, 64f)
        val citizens = Rectangle(661f, 390f, 391f, 38f)
        val units = Rectangle(7f, 320f, 321f, 44f)
        assertEquals(1, SpatialScoring.best(queue, listOf(citizens, units), NavAction.Down))
    }
}
