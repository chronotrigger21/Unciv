package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle

/**
 *  Screens laid out as columns side by side, each scrolling on its own (New Game: game options, map options,
 *  civilizations). Geometry crossed between them: Up from the top of the game options went over to the civilizations
 *  column. Pure logic, unit-tested.
 */
object ColumnNavigation {
    /** Where a move may land, searched in order. */
    enum class Target {
        /** The best candidate by geometry in the focus's column. */
        SameColumn,
        /** The best candidate by geometry in the focus's column that overlaps it vertically (the same row). */
        SameColumnRow,
        /** The candidate nearest in height ([SideNavigation.nearestRow]) in the next column that way with any. */
        NextColumnRow,
        /** The best candidate by geometry outside every column (a bottom bar). */
        OutsideColumns,
        /** The best candidate by geometry outside every column that lies over the focus's column (its header). */
        AboveColumn,
    }

    /**
     *  The targets to try for a move in [direction] from inside a column, in order. Empty means stay. Moves inside a pane
     *  that can still scroll that way aren't decided here (the pane's next item, or a page).
     *
     *  - Up stays in the column, and past its top reaches a header right above it (the Mods screen's sort labels), but
     *    never another column. Down stays in the column too, and past its end reaches what lies below the columns.
     *  - Left / Right move along the row in the column (two checkboxes side by side), else to the nearest row of the
     *    next column that way.
     */
    fun targets(direction: NavAction): List<Target> = when (direction) {
        NavAction.Up -> listOf(Target.SameColumn, Target.AboveColumn)
        NavAction.Down -> listOf(Target.SameColumn, Target.OutsideColumns)
        else -> listOf(Target.SameColumnRow, Target.NextColumnRow)
    }

    /**
     *  The columns to try for [Target.NextColumnRow], nearest first: the ones right of [current] for Right, left of it
     *  for Left, out of [count] columns ordered left to right.
     */
    fun nextColumns(current: Int, count: Int, direction: NavAction): List<Int> = when (direction) {
        NavAction.Right -> (current + 1 until count).toList()
        NavAction.Left -> (current - 1 downTo 0).toList()
        else -> emptyList()
    }

    /**
     *  The column a widget outside the columns ([from], e.g. a header) lies over: the one overlapping it most
     *  horizontally, or -1 if none overlaps. Down from the Mods screen's "Current mods" header went to the next column's
     *  first button, which was nearer than the header's own column.
     */
    fun columnUnder(from: Rectangle, columns: List<Rectangle>): Int {
        var best = -1
        var bestOverlap = 0f
        for (index in columns.indices) {
            val column = columns[index]
            val overlap = minOf(from.x + from.width, column.x + column.width) - maxOf(from.x, column.x)
            if (overlap <= bestOverlap) continue
            best = index
            bestOverlap = overlap
        }
        return best
    }
}
