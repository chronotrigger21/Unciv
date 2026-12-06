package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle

/**
 *  Screens made of two sides, a list on the left and the selected item's details or actions on the right (the Diplomacy
 *  screen's civs and their diplomacy or trade, the save list and its buttons). Geometry mixed the two: Down in the trade
 *  table went across to a civ in the list, because the list's column runs the full height of the screen, and Right from
 *  the top save went to the fourth button down. Pure logic, unit-tested.
 */
object SideNavigation {
    /** Where a move may land, searched in order. */
    enum class Target {
        /** The best candidate by geometry on the side the focus is on. */
        SameSide,
        /** The best candidate by geometry on the other side. */
        OtherSide,
        /** The candidate on the right side nearest in height ([nearestRow]), however far right it lies. */
        RowOnRight,
        /** The list's selected item (the highlighted civ, the chosen save). */
        SelectedOnLeft,
        /** The best candidate anywhere except on the left side (the right side, a bottom bar, a Close button). */
        NotOnLeft,
        /** The best candidate anywhere except on the right side (the left side, a bottom bar, a Close button). */
        NotOnRight,
    }

    /**
     *  The targets to try for a move in [direction] from the left side ([fromLeft]) or the right side, in order. Empty
     *  means stay. Moves from neither side (e.g. a bottom bar or the Close button) and moves inside a pane that can still
     *  scroll that way aren't decided here: plain geometry and paging handle them.
     *
     *  - Left side: Up / Down stay in the list, and past its end leave for anything but the right side (a bottom bar).
     *    Right goes into the right side, to the item nearest in height: by geometry, a wide centered button further
     *    down beat the one in line, because its left edge stuck out. Left stays.
     *  - Right side: Up / Down never reach the list. Right stays on the right side: Right from a centered button jumped to
     *    the Close button in the corner. Left moves within the right side, and from its left edge goes back to the
     *    selected item in the list (or the nearest one if none is selected).
     */
    fun targets(fromLeft: Boolean, direction: NavAction): List<Target> = when {
        fromLeft && direction == NavAction.Right -> listOf(Target.RowOnRight)
        fromLeft && (direction == NavAction.Up || direction == NavAction.Down) -> listOf(Target.SameSide, Target.NotOnRight)
        fromLeft -> emptyList()
        direction == NavAction.Left -> listOf(Target.SameSide, Target.SelectedOnLeft, Target.OtherSide)
        direction == NavAction.Right -> listOf(Target.SameSide)
        else -> listOf(Target.NotOnLeft)
    }

    /**
     *  The index of the rectangle in [rects] whose vertical center is nearest to [from]'s, ties going to the one nearer
     *  horizontally; -1 if [rects] is empty.
     */
    fun nearestRow(from: Rectangle, rects: List<Rectangle>): Int {
        val fromY = from.y + from.height / 2
        val fromX = from.x + from.width / 2
        var best = -1
        var bestDy = Float.MAX_VALUE
        var bestDx = Float.MAX_VALUE
        for (index in rects.indices) {
            val rect = rects[index]
            val dy = kotlin.math.abs(rect.y + rect.height / 2 - fromY)
            val dx = kotlin.math.abs(rect.x + rect.width / 2 - fromX)
            if (dy > bestDy || (dy == bestDy && dx >= bestDx)) continue
            best = index
            bestDy = dy
            bestDx = dx
        }
        return best
    }
}
