package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.ui.screens.mainmenuscreen.MainMenuScreen

/**
 *  The Main Menu's buttons, without touching its file: they sit in a scroll pane added straight to the stage (one or two
 *  columns); the Civilopedia, Discord and GitHub buttons in the corners and the version label are outside it.
 */
internal object MainMenuFocus {
    private val fromRect = Rectangle()

    /** The scroll pane holding the menu buttons, or null. */
    private fun menuPane(screen: MainMenuScreen): ScrollPane? {
        for (child in screen.stage.root.children)
            if (child is ScrollPane) return child
        return null
    }

    /**
     *  Left / Right from a menu button move along its row of buttons, and stay at the edge: geometry jumped diagonally to
     *  a corner button (Left from Resume went to the Civilopedia's "?"). Anything else is geometry (null).
     */
    fun neighbor(screen: MainMenuScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Left && direction != NavAction.Right) return null
        val pane = menuPane(screen)
            ?: return null
        if (!from.isDescendantOf(pane)) return null
        FocusCandidates.stageBounds(from, fromRect)
        val index = candidates.best(from, direction, pane, accept = { fromRect.y < it.y + it.height && it.y < fromRect.y + fromRect.height })
        if (index < 0) return from
        return candidates.actors[index]
    }
}
