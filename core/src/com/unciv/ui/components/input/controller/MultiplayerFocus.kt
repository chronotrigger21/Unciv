package com.unciv.ui.components.input.controller

import com.badlogic.gdx.scenes.scene2d.Actor
import com.unciv.ui.screens.multiplayerscreens.MultiplayerScreen
import java.lang.ref.WeakReference

/**
 *  The Multiplayer screen's selected game, for its [FocusHints], without touching its file: the screen keeps the
 *  selection private and doesn't mark it, so this remembers the game the controller last selected (default focus, a
 *  d-pad move through the list, or A).
 */
internal object MultiplayerFocus {
    private var selectedGame = WeakReference<Actor>(null)

    fun isGame(screen: MultiplayerScreen, actor: Actor): Boolean = actor.parent === screen.gameList

    /** [actor] was selected, if it's a game. */
    fun noteSelected(screen: MultiplayerScreen, actor: Actor) {
        if (isGame(screen, actor)) selectedGame = WeakReference(actor)
    }

    /**
     *  Left from the game's buttons (the second column) goes back to the selected game rather than the game nearest in
     *  height, which selected that one instead. Null (the columns' rules) elsewhere, or with no selected game in view.
     */
    fun neighbor(columns: List<Actor>, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Left || columns.size < 2 || !from.isDescendantOf(columns[1])) return null
        val game = selectedGame.get()
            ?: return null
        val index = candidates.indexOf(game)
        if (index < 0 || candidates.clips[index] != null) return null
        return game
    }
}
