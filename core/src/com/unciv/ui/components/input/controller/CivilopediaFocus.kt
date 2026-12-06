package com.unciv.ui.components.input.controller

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.SplitPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.ui.components.input.ActivationTypes
import com.unciv.ui.components.input.activate
import com.unciv.ui.screens.civilopediascreen.CivilopediaScreen

/**
 *  Finds the Civilopedia's parts for its [FocusHints] without touching the screen's file: below the category bar, a
 *  horizontal [SplitPane] holds the entry list's scroll pane (first) and the article's (second). The screen marks the
 *  current category button and the selected entry by tinting them [Color.BLUE].
 */
internal object CivilopediaFocus {
    /** The selected entry in the list, or null. */
    fun selectedEntry(screen: CivilopediaScreen): Actor? {
        val list = entryList(screen)
            ?: return null
        val table = list.actor as? Table
            ?: return null
        for (child in table.children)
            if (child !is Button && child.color == Color.BLUE) return child
        return null
    }

    /** Whether [actor] is an entry of the list (not a sub-category header). */
    fun isEntry(screen: CivilopediaScreen, actor: Actor): Boolean {
        if (actor is Button) return false
        val list = entryList(screen)
            ?: return false
        return actor.parent?.parent === list
    }

    /**
     *  Right from the entry list goes into the article (its link lines), or stays when it has none; Left from the article
     *  goes back to the selected entry, and Left from the list stays. Geometry let Right and Left from an entry reach the
     *  category bar above. Null elsewhere.
     */
    fun neighbor(screen: CivilopediaScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        val list = entryList(screen)
            ?: return null
        val article = articlePane(screen)
            ?: return null
        if (direction == NavAction.Right && from.isDescendantOf(list)) {
            val index = candidates.best(from, direction, article)
            return if (index >= 0) candidates.actors[index] else from
        }
        if (direction == NavAction.Left && from.isDescendantOf(article))
            return selectedEntry(screen) ?: from
        // Nothing lies left of the list: geometry went up to the category bar
        if (direction == NavAction.Left && from.isDescendantOf(list)) return from
        return null
    }

    /** The article's scroll pane, or null. */
    fun articlePane(screen: CivilopediaScreen): ScrollPane? = splitPaneChild(screen, 1)

    /**
     *  LB / RB: activates the previous / next category button (wrapping, as the keyboard's Left / Right do) and returns
     *  the new category's selected entry, else that category's button.
     */
    fun stepCategory(screen: CivilopediaScreen, forward: Boolean): Actor? {
        val current = currentCategoryButton(screen.stage.root)
            ?: return null
        val bar = current.parent
            ?: return null
        val buttons = ArrayList<Button>()
        for (child in bar.children) if (child is Button) buttons.add(child)
        val index = buttons.indexOf(current)
        val next = buttons[(index + (if (forward) 1 else -1) + buttons.size) % buttons.size]
        next.activate(ActivationTypes.Tap)
        return selectedEntry(screen) ?: next
    }

    private fun entryList(screen: CivilopediaScreen): ScrollPane? = splitPaneChild(screen, 0)

    private fun splitPaneChild(screen: CivilopediaScreen, index: Int): ScrollPane? {
        val split = horizontalSplitPane(screen.stage.root)
            ?: return null
        var found = 0
        for (child in split.children) {
            if (child !is ScrollPane) continue
            if (found == index) return child
            found++
        }
        return null
    }

    private fun horizontalSplitPane(group: Group): SplitPane? {
        for (child in group.children) {
            if (child is SplitPane && !child.isVertical) return child
            if (child !is Group) continue
            val found = horizontalSplitPane(child)
            if (found != null) return found
        }
        return null
    }

    private fun currentCategoryButton(group: Group): Button? {
        for (child in group.children) {
            if (child is Button && child.color == Color.BLUE) return child
            if (child !is Group) continue
            val found = currentCategoryButton(child)
            if (found != null) return found
        }
        return null
    }
}
