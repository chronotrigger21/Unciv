package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.ui.screens.newgamescreen.NewGameScreen

/**
 *  Applies [ColumnNavigation] to a screen's columns, given left to right. For the New Game screen they are found
 *  without touching its file: in landscape, the top table holds the game options' and map options' scroll panes and the
 *  player picker (which scrolls on its own); in portrait it holds expanders instead, and plain geometry applies.
 */
internal object ColumnsFocus {
    private val fromRect = Rectangle()

    /** The New Game screen's three columns, left to right, or null (portrait layout). */
    fun newGameColumns(screen: NewGameScreen): List<Actor>? {
        val picker = screen.playerPickerTable
        val top = picker.parent
            ?: return null
        val columns = ArrayList<Actor>()
        for (child in top.children)
            if (child is ScrollPane || child === picker) columns.add(child)
        if (columns.size < 2) return null
        return columns
    }

    /**
     *  [from]'s neighbor in [direction] among [columns] under [root]: a candidate, `from` itself to stay, or null to let
     *  geometry decide (`from` in no column, or Up / Down inside a pane that can still scroll that way).
     */
    fun neighbor(root: Group, columns: List<Actor>, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        var current = -1
        for (index in columns.indices) if (from.isDescendantOf(columns[index])) current = index
        if (current < 0) return null
        val vertical = direction == NavAction.Up || direction == NavAction.Down
        if (vertical && FocusScrolling.scrollablePaneAround(from, root, direction) != null) return null
        val column = columns[current] as? Group
            ?: return null
        FocusCandidates.stageBounds(from, fromRect)
        for (target in ColumnNavigation.targets(direction)) {
            val index = when (target) {
                ColumnNavigation.Target.SameColumn -> candidates.best(from, direction, column)
                ColumnNavigation.Target.SameColumnRow -> candidates.best(from, direction, column, accept = { overlapsVertically(it) })
                ColumnNavigation.Target.NextColumnRow -> nextColumnRow(columns, current, candidates, direction)
                ColumnNavigation.Target.OutsideColumns -> candidates.best(from, direction, acceptActor = { actor -> !isInAny(columns, actor) })
            }
            if (index >= 0) return candidates.actors[index]
        }
        return from
    }

    private fun overlapsVertically(rect: Rectangle): Boolean =
        fromRect.y < rect.y + rect.height && rect.y < fromRect.y + fromRect.height

    private fun isInAny(columns: List<Actor>, actor: Actor): Boolean {
        for (column in columns) if (actor.isDescendantOf(column)) return true
        return false
    }

    /** The visible candidate nearest in height to the focus in the next column that way that has any, or -1. */
    private fun nextColumnRow(columns: List<Actor>, current: Int, candidates: FocusCandidates, direction: NavAction): Int {
        for (next in ColumnNavigation.nextColumns(current, columns.size, direction)) {
            val rects = ArrayList<Rectangle>()
            val indices = ArrayList<Int>()
            for (index in candidates.actors.indices) {
                if (candidates.clips[index] != null || !candidates.actors[index].isDescendantOf(columns[next])) continue
                rects.add(candidates.rects[index])
                indices.add(index)
            }
            val best = SideNavigation.nearestRow(fromRect, rects)
            if (best >= 0) return indices[best]
        }
        return -1
    }
}
