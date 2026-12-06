package com.unciv.ui.components.input.controller

import com.unciv.ui.components.input.controller.ColumnNavigation.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class ColumnNavigationTest {
    @Test
    fun upAndDownStayInTheColumn() {
        // Up from the top of New Game's game options went over to the civilizations column
        assertEquals(listOf(Target.SameColumn), ColumnNavigation.targets(NavAction.Up))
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
}
