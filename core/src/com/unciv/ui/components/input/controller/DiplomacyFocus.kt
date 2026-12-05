package com.unciv.ui.components.input.controller

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.ui.screens.diplomacyscreen.DiplomacyScreen

/**
 *  The Diplomacy screen's parts for its [FocusHints], without touching the screen's file: a horizontal SplitPane holds
 *  the civ list's scroll pane (left) and the selected civ's diplomacy or trade table (right). The selected civ's button
 *  is the only Table in the list with a background (`highlightCiv`).
 */
internal object DiplomacyFocus {
    /** The highlighted civ in the list, or null when none is selected yet. */
    fun selectedCiv(screen: DiplomacyScreen): Actor? {
        val split = SplitSidesFocus.splitPane(screen.stage.root)
            ?: return null
        if (split.children.isEmpty) return null
        return selectedIn(split.children[0])
    }

    /** The highlighted civ button inside [left] (the list's scroll pane), or null. */
    fun selectedIn(left: Actor): Actor? {
        val list = (left as? ScrollPane)?.actor as? Table
            ?: return null
        for (child in list.children)
            if (child is Table && child.background != null) return child
        return null
    }

    fun neighbor(screen: DiplomacyScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? =
        SplitSidesFocus.neighborInSplitPane(screen.stage.root, candidates, from, direction, ::selectedIn)
}
