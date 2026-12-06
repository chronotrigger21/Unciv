package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.SplitPane

/**
 *  Applies [SideNavigation] to a screen with a list on the left and details on the right, found by walking the stage so
 *  the screen's own file stays untouched: the two widgets of a horizontal [SplitPane] (Diplomacy), or any two actors
 *  the caller finds (the save screens).
 */
internal object SplitSidesFocus {
    /** The first horizontal [SplitPane] under [group], or null. */
    fun splitPane(group: Group): SplitPane? {
        for (child in group.children) {
            if (child is SplitPane && !child.isVertical) return child
            if (child !is Group) continue
            val found = splitPane(child)
            if (found != null) return found
        }
        return null
    }

    /** [neighbor] with the first and second widget of the first horizontal [SplitPane] under [root] as the two sides. */
    fun neighborInSplitPane(root: Group, candidates: FocusCandidates, from: Actor, direction: NavAction, selected: (left: Actor) -> Actor?): Actor? {
        val split = splitPane(root)
            ?: return null
        if (split.children.size < 2) return null
        return neighbor(root, split.children[0], split.children[1], candidates, from, direction, selected)
    }

    /**
     *  [from]'s neighbor in [direction] ([SideNavigation.targets]) between the [left] and [right] sides under [root]: a
     *  candidate, `from` itself to stay, or null to let geometry decide (`from` on neither side, or inside a pane that can
     *  still scroll that way). [selected] finds the list's selected item on the left side.
     */
    fun neighbor(root: Group, left: Actor, right: Actor, candidates: FocusCandidates, from: Actor, direction: NavAction,
                 selected: (left: Actor) -> Actor?): Actor? {
        val fromLeft = from.isDescendantOf(left)
        if (!fromLeft && !from.isDescendantOf(right)) return null
        if (FocusScrolling.scrollablePaneAround(from, root, direction) != null) return null
        for (target in SideNavigation.targets(fromLeft, direction)) {
            val index = when (target) {
                SideNavigation.Target.SameSide -> candidates.best(from, direction, (if (fromLeft) left else right) as? Group)
                SideNavigation.Target.OtherSide -> candidates.best(from, direction, (if (fromLeft) right else left) as? Group)
                SideNavigation.Target.RowOnRight -> rowOnRight(candidates, from, right)
                SideNavigation.Target.SelectedOnLeft -> candidates.indexOf(selected(left))
                SideNavigation.Target.NotOnLeft -> candidates.best(from, direction, acceptActor = { !it.isDescendantOf(left) })
                SideNavigation.Target.NotOnRight -> candidates.best(from, direction, acceptActor = { !it.isDescendantOf(right) })
            }
            if (index >= 0) return candidates.actors[index]
        }
        return from
    }

    private val fromRect = Rectangle()

    /** The visible candidate on the [right] side nearest in height to [from] ([SideNavigation.nearestRow]), or -1. */
    private fun rowOnRight(candidates: FocusCandidates, from: Actor, right: Actor): Int {
        val rects = ArrayList<Rectangle>()
        val indices = ArrayList<Int>()
        for (index in candidates.actors.indices) {
            if (candidates.clips[index] != null || !candidates.actors[index].isDescendantOf(right)) continue
            rects.add(candidates.rects[index])
            indices.add(index)
        }
        val best = SideNavigation.nearestRow(FocusCandidates.stageBounds(from, fromRect), rects)
        return if (best >= 0) indices[best] else -1
    }
}
