package com.unciv.ui.components.input.controller

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.unciv.ui.screens.savescreens.LoadOrSaveScreen
import com.unciv.ui.screens.savescreens.VerticalFileListScrollPane

/**
 *  The Load and Save screens' parts for their [FocusHints], without touching their files: the save list (a
 *  [VerticalFileListScrollPane], inside a column that may also hold the search field) on the left, and the column of
 *  buttons (rightSideTable) beside it in the top table. The list tints the selected save's button [Color.GREEN].
 */
internal object SaveScreenFocus {
    /** The save list, or null. */
    fun fileList(screen: LoadOrSaveScreen): VerticalFileListScrollPane? = findList(screen.stage.root)

    private fun findList(group: Group): VerticalFileListScrollPane? {
        for (child in group.children) {
            if (child is VerticalFileListScrollPane) return child
            if (child !is Group) continue
            val found = findList(child)
            if (found != null) return found
        }
        return null
    }

    /** Whether [actor] is one of the list's save buttons. */
    fun isSave(screen: LoadOrSaveScreen, actor: Actor): Boolean {
        if (actor !is TextButton) return false
        val list = fileList(screen)
            ?: return false
        return actor.parent === list.actor
    }

    /** The selected save's button inside [left] (the list's column), or null. */
    fun selectedIn(left: Actor): Actor? {
        val column = left as? Group
            ?: return null
        val list = findList(column)
            ?: return null
        val buttons = list.actor as? Table
            ?: return null
        for (child in buttons.children)
            if (child is TextButton && child.color == Color.GREEN) return child
        return null
    }

    /** The list's two sides ([SideNavigation]): the list's column and the next actor in the top table (the buttons). */
    fun neighbor(screen: LoadOrSaveScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        val list = fileList(screen)
            ?: return null
        val column = list.parent
            ?: return null
        val top = column.parent
            ?: return null
        val index = top.children.indexOf(column, true)
        if (index < 0 || index + 1 >= top.children.size) return null
        return SplitSidesFocus.neighbor(screen.stage.root, column, top.children[index + 1], candidates, from, direction, ::selectedIn)
    }
}
