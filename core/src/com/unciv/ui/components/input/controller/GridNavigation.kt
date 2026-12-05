package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import kotlin.math.abs

/**
 *  Moves between the cells of a sparse grid of columns, such as the tech tree, where [SpatialScoring]'s general rules
 *  go wrong: Down wanders sideways to a nearer cell in the next column, and Right skips columns to reach a cell in the
 *  same row. Used through [FocusHints]. Pure logic, unit-tested.
 *
 *  - Up / Down: the nearest cell in the same column (overlapping it horizontally), or none.
 *  - Left / Right: the nearest column that way (the cell with the smallest gap, and every cell overlapping it
 *    horizontally), then the cell in it nearest in height; ties go to the first in the list.
 */
object GridNavigation {
    /** Index in [cells] of [from]'s neighbor in [direction], or -1. [from] itself may be in [cells]. */
    fun neighbor(from: Rectangle, cells: List<Rectangle>, direction: NavAction): Int = when (direction) {
        NavAction.Up, NavAction.Down -> inColumn(from, cells, direction)
        NavAction.Left, NavAction.Right -> inNextColumn(from, cells, direction)
        else -> -1
    }

    private fun inColumn(from: Rectangle, cells: List<Rectangle>, direction: NavAction): Int {
        var best = -1
        var bestGap = Float.MAX_VALUE
        for ((index, cell) in cells.withIndex()) {
            if (!SpatialScoring.isInBeam(from, cell, direction)) continue
            val gap = gap(from, cell, direction)
                ?: continue
            if (gap >= bestGap) continue
            best = index
            bestGap = gap
        }
        return best
    }

    private fun inNextColumn(from: Rectangle, cells: List<Rectangle>, direction: NavAction): Int {
        // The nearest cell that way marks the column
        var nearest = -1
        var nearestGap = Float.MAX_VALUE
        for ((index, cell) in cells.withIndex()) {
            val gap = gap(from, cell, direction)
                ?: continue
            if (gap >= nearestGap) continue
            nearest = index
            nearestGap = gap
        }
        if (nearest < 0) return -1
        val column = cells[nearest]
        val fromCenterY = from.y + from.height / 2
        var best = -1
        var bestDistance = Float.MAX_VALUE
        for ((index, cell) in cells.withIndex()) {
            val sameColumn = cell.x < column.x + column.width && column.x < cell.x + cell.width
            if (!sameColumn) continue
            val distance = abs(cell.y + cell.height / 2 - fromCenterY)
            if (distance >= bestDistance) continue
            best = index
            bestDistance = distance
        }
        return best
    }

    /** Gap between the facing edges of [from] and [to] in [direction] (0 if touching), or null if [to] isn't that way. */
    private fun gap(from: Rectangle, to: Rectangle, direction: NavAction): Float? {
        val gap = when (direction) {
            NavAction.Up -> to.y - (from.y + from.height)
            NavAction.Down -> from.y - (to.y + to.height)
            NavAction.Right -> to.x - (from.x + from.width)
            NavAction.Left -> from.x - (to.x + to.width)
            else -> return null
        }
        // Overlapping cells aren't "that way" (the grid has gaps between cells)
        return if (gap < 0f) null else gap
    }
}
