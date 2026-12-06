package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.ui.screens.modmanager.ModManagementScreen
import com.unciv.ui.screens.multiplayerscreens.MultiplayerScreen
import com.unciv.ui.screens.newgamescreen.NewGameScreen

/**
 *  Applies [ColumnNavigation] to a screen's columns, given left to right, found without touching the screens' files:
 *  - New Game: in landscape, the top table holds the game options' and map options' scroll panes and the player picker
 *    (which scrolls on its own); in portrait it holds expanders instead, and plain geometry applies.
 *  - Multiplayer: the game list's scroll pane, the game's buttons and the general buttons, side by side.
 *  - Mods: in landscape, the installed mods', downloadable mods' and mod info scroll panes in the top table (portrait:
 *    expanders, geometry).
 */
internal object ColumnsFocus {
    private val fromRect = Rectangle()
    private val columnRect = Rectangle()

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

    /** The Multiplayer screen's three columns, left to right: the game list, the game's buttons, the general buttons. */
    fun multiplayerColumns(screen: MultiplayerScreen): List<Actor>? {
        val pane = screen.gameList.parent
            ?: return null
        val main = pane.parent
            ?: return null
        if (main.children.size < 2) return null
        return main.children.toList()
    }

    /** The Mods screen's three scroll panes (installed, downloadable, mod info) left to right, or null (portrait). */
    fun modColumns(screen: ModManagementScreen): List<Actor>? {
        val columns = ArrayList<Actor>()
        for (child in screen.topTable.children)
            if (child is ScrollPane) columns.add(child)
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
        if (current < 0) return intoColumnBelow(columns, candidates, from, direction)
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
                ColumnNavigation.Target.AboveColumn -> {
                    FocusCandidates.stageBounds(column, columnRect)
                    candidates.best(from, direction, accept = { overlapsHorizontally(columnRect, it) },
                        acceptActor = { actor -> !isInAny(columns, actor) })
                }
            }
            if (index >= 0) return candidates.actors[index]
        }
        return from
    }

    /**
     *  Down from outside the columns (a header): if geometry would land in a column other than the one under [from],
     *  the best candidate in the column under it instead; null (geometry) otherwise, e.g. into an open filter panel.
     */
    private fun intoColumnBelow(columns: List<Actor>, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Down) return null
        val geometry = candidates.best(from, direction)
        if (geometry < 0) return null
        val landing = columnOf(columns, candidates.actors[geometry])
        if (landing < 0) return null
        val rects = ArrayList<Rectangle>()
        for (column in columns) rects.add(FocusCandidates.stageBounds(column, Rectangle()))
        val under = ColumnNavigation.columnUnder(FocusCandidates.stageBounds(from, fromRect), rects)
        if (under < 0 || under == landing) return null
        val column = columns[under] as? Group
            ?: return null
        val index = candidates.best(from, direction, column)
        return if (index >= 0) candidates.actors[index] else null
    }

    private fun columnOf(columns: List<Actor>, actor: Actor): Int {
        for (index in columns.indices) if (actor.isDescendantOf(columns[index])) return index
        return -1
    }

    private fun overlapsHorizontally(a: Rectangle, b: Rectangle): Boolean = a.x < b.x + b.width && b.x < a.x + a.width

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
