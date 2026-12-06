package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.unciv.ui.components.input.controller.ColumnNavigation.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class ColumnNavigationTest {
    @Test
    fun upAndDownStayInTheColumn() {
        // Up from the top of New Game's game options went over to the civilizations column; past the top, only a header
        // over the same column (the Mods screen's sort labels) counts
        assertEquals(listOf(Target.SameColumn, Target.AboveColumn), ColumnNavigation.targets(NavAction.Up))
        // Past a column's end, Down reaches the bottom bar
        assertEquals(listOf(Target.SameColumn, Target.OutsideColumns), ColumnNavigation.targets(NavAction.Down))
    }

    @Test
    fun leftAndRightMoveAlongTheRowThenToTheNextColumn() {
        // "Scientific" -> "Cultural" side by side in one column; from a select box, to the next column's nearest row
        val expected = listOf(Target.SameColumnRow, Target.NextColumnRow)
        assertEquals(expected, ColumnNavigation.targets(NavAction.Right))
        assertEquals(expected, ColumnNavigation.targets(NavAction.Left))
    }

    @Test
    fun nextColumnsAreTriedNearestFirst() {
        assertEquals(listOf(1, 2), ColumnNavigation.nextColumns(0, 3, NavAction.Right))
        assertEquals(listOf(1, 0), ColumnNavigation.nextColumns(2, 3, NavAction.Left))
        assertEquals(emptyList<Int>(), ColumnNavigation.nextColumns(2, 3, NavAction.Right))
        assertEquals(emptyList<Int>(), ColumnNavigation.nextColumns(0, 3, NavAction.Left))
    }

    @Test
    fun aHeaderLiesOverTheColumnItOverlapsMost() {
        // The Mods screen (stage units): installed, downloadable and info columns under their headers
        val columns = listOf(Rectangle(200f, 100f, 220f, 440f), Rectangle(430f, 100f, 250f, 440f), Rectangle(690f, 100f, 300f, 440f))
        assertEquals(0, ColumnNavigation.columnUnder(Rectangle(215f, 566f, 200f, 19f), columns)) // "Current mods"
        assertEquals(1, ColumnNavigation.columnUnder(Rectangle(456f, 566f, 194f, 19f), columns)) // "Downloadable mods"
        // "Sort and Filter" straddles the last two columns: the one it overlaps most wins
        assertEquals(2, ColumnNavigation.columnUnder(Rectangle(660f, 549f, 360f, 49f), columns))
        // Over none of them (the Multiplayer screen's Help button): -1
        assertEquals(-1, ColumnNavigation.columnUnder(Rectangle(1000f, 525f, 62f, 50f), columns))
        // Touching edges don't count as overlap
        assertEquals(-1, ColumnNavigation.columnUnder(Rectangle(150f, 566f, 50f, 19f), columns))
    }
}
