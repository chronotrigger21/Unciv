package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Container
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.ui.screens.newgamescreen.NationPickerPopup
import com.unciv.ui.screens.newgamescreen.NationTable

/**
 *  The New Game screen's nation picker popup, without touching its file: two scroll panes, the nation list first and the
 *  selected nation's details second (beside it in landscape, below it in portrait). The details pane's table confirms
 *  the selection when clicked. In List mode each entry is a [NationTable]; the details show another one. In Icons mode
 *  each entry is a [Container] around the nation's portrait, and the selected one runs the (endless) highlight action.
 */
internal object NationPickerFocus {
    private val leftRect = Rectangle()
    private val rightRect = Rectangle()

    /** The list's and the details' scroll panes, or null. */
    private fun panes(popup: NationPickerPopup): Pair<ScrollPane, ScrollPane>? {
        val found = ArrayList<ScrollPane>()
        collectPanes(popup, found)
        if (found.size < 2) return null
        return found[0] to found[1]
    }

    private fun collectPanes(group: Group, found: ArrayList<ScrollPane>) {
        for (child in group.children) {
            if (child is ScrollPane) found.add(child)
            else if (child is Group) collectPanes(child, found)
        }
    }

    /** The details pane's clickable table (confirms the selection), or null. */
    fun details(popup: NationPickerPopup): Actor? {
        val panes = panes(popup)
            ?: return null
        return panes.second.actor
    }

    /** The details' nation name, or null. */
    private fun selectedName(popup: NationPickerPopup): String? {
        val content = details(popup) as? Group
            ?: return null
        for (child in content.children)
            if (child is NationTable) return child.nation.name
        return null
    }

    /** The selected nation's entry in the list (either mode), or null. */
    fun selectedEntry(popup: NationPickerPopup): Actor? {
        val panes = panes(popup)
            ?: return null
        val list = panes.first.actor as? Group
            ?: return null
        for (child in list.children)
            if (child is Container<*> && child.hasActions()) return child
        val name = selectedName(popup)
            ?: return null
        for (child in list.children)
            if (child is NationTable && child.nation.name == name) return child
        return null
    }

    /** Whether [actor] is an entry of the list (either mode). */
    fun isEntry(popup: NationPickerPopup, actor: Actor): Boolean {
        if (actor !is NationTable && actor !is Container<*>) return false
        val panes = panes(popup)
            ?: return false
        return actor.parent === panes.first.actor
    }

    private val fromRect = Rectangle()

    /**
     *  Left/Right from a portrait (Icons mode) to the next one in its row, so the grid works like one; the sides' rules
     *  only apply past the row's ends. Null elsewhere.
     */
    private fun iconInRow(list: ScrollPane, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Left && direction != NavAction.Right) return null
        if (from !is Container<*> || from.parent !== list.actor) return null
        FocusCandidates.stageBounds(from, fromRect)
        val index = candidates.best(from, direction, list, accept = { rect -> HudRules.isInRow(fromRect, rect) })
        return if (index >= 0) candidates.actors[index] else null
    }

    /** The list and the details as [SideNavigation]'s two sides, when they're side by side (landscape). */
    fun neighbor(popup: NationPickerPopup, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        val panes = panes(popup)
            ?: return null
        FocusCandidates.stageBounds(panes.first, leftRect)
        FocusCandidates.stageBounds(panes.second, rightRect)
        if (rightRect.x < leftRect.x + leftRect.width) return null
        val inGrid = iconInRow(panes.first, candidates, from, direction)
        if (inGrid != null) return inGrid
        return SplitSidesFocus.neighbor(popup, panes.first, panes.second, candidates, from, direction) { selectedEntry(popup) }
    }
}
