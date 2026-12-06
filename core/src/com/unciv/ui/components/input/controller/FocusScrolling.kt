package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.ui.components.tilegroups.TileGroupMap
import com.unciv.ui.screens.cityscreen.CityMapHolder
import com.unciv.ui.screens.worldscreen.NotificationsScroll
import com.unciv.ui.screens.worldscreen.worldmap.WorldMapHolder

/**
 *  Scroll panes in Focus mode: keep the focused widget in view, page when the d-pad finds nothing further, and scroll
 *  with the right stick. Only uses ScrollPane's own API (scrollTo, scroll amounts), so its smooth scrolling still applies.
 */
object FocusScrolling {
    /** Space kept around the focused widget when scrolling it into view, in stage units. */
    private const val MARGIN = 8f
    private val corner = Vector2()
    private val rect = Rectangle()

    /** Scrolls every scroll pane around [actor], innermost first, so the actor is in view. */
    fun scrollIntoView(actor: Actor) {
        var parent = actor.parent
        while (parent != null) {
            if (parent is ScrollPane) scrollIntoView(parent, actor)
            parent = parent.parent
        }
    }

    private fun scrollIntoView(pane: ScrollPane, actor: Actor) {
        val content = pane.actor
            ?: return
        // isDescendantOf counts the actor itself, but localToAscendantCoordinates throws for it: the focus can be a pane's
        // whole content (the nation picker's preview), which needs no scrolling anyway.
        if (actor === content || !actor.isDescendantOf(content)) return
        actor.localToAscendantCoordinates(content, corner.set(0f, 0f))
        val left = corner.x
        val bottom = corner.y
        actor.localToAscendantCoordinates(content, corner.set(actor.width, actor.height))
        val width = corner.x - left
        val height = corner.y - bottom
        // libGDX 1.14.2's scrollTo is off on both axes. X: it clamps amountX to [x, x + width - viewport], bounds the wrong
        // way round for anything narrower than the view, so an item partly hidden on the right jumped to the left edge;
        // we set X ourselves. Y: it keeps amountY within [maxY - y + h, maxY - y + viewport], one rectangle height too far
        // down, so passing the rectangle's top as y gives the real "fully in view" range. See FocusScrollingTest.
        val marginWidth = width + 2 * MARGIN
        val marginHeight = height + 2 * MARGIN
        val scrollX = pane.scrollX
        pane.scrollTo(scrollX, bottom - MARGIN + marginHeight, pane.scrollWidth, marginHeight)
        if (!pane.isScrollX || marginWidth > pane.scrollWidth) return
        val targetX = scrollX.coerceIn(left - MARGIN + marginWidth - pane.scrollWidth, left - MARGIN)
        pane.scrollX = targetX.coerceIn(0f, pane.maxX)
    }

    /**
     *  One page in [direction] in the scroll pane around [from] that can still scroll that way, or else in the largest such
     *  pane under [root]. Returns true if something scrolled.
     */
    fun page(from: Actor?, root: Group, direction: NavAction): Boolean {
        val pane = paneFor(from, root, direction)
            ?: return false
        return pagePane(pane, direction)
    }

    /** Pages [pane] itself one page in [direction]; false if it can't go further. */
    fun pagePane(pane: ScrollPane, direction: NavAction): Boolean {
        val vertical = direction == NavAction.Up || direction == NavAction.Down
        val forward = direction == NavAction.Down || direction == NavAction.Right
        if (vertical) {
            val target = FocusMath.pageStep(pane.scrollY, pane.maxY, pane.scrollHeight, forward)
                ?: return false
            pane.scrollY = target
        } else {
            val target = FocusMath.pageStep(pane.scrollX, pane.maxX, pane.scrollWidth, forward)
                ?: return false
            pane.scrollX = target
        }
        return true
    }

    /** Right stick: scroll by [dx], [dy] stage units (y positive = down) in the pane found as for [page]. */
    fun scrollBy(from: Actor?, root: Group, dx: Float, dy: Float) {
        if (dy != 0f) {
            val pane = paneFor(from, root, if (dy > 0f) NavAction.Down else NavAction.Up)
            if (pane != null) scrollPaneBy(pane, 0f, dy)
        }
        if (dx != 0f) {
            val pane = paneFor(from, root, if (dx > 0f) NavAction.Right else NavAction.Left)
            if (pane != null) scrollPaneBy(pane, dx, 0f)
        }
    }

    /** Scrolls [pane] itself by [dx], [dy] stage units (y positive = down). */
    fun scrollPaneBy(pane: ScrollPane, dx: Float, dy: Float) {
        pane.scrollX = pane.scrollX + dx
        pane.scrollY = pane.scrollY + dy
        pane.updateVisualScroll()
    }

    /** The innermost scroll pane around [from], below [root], that can still scroll in [direction], or null. */
    fun scrollablePaneAround(from: Actor, root: Group, direction: NavAction): ScrollPane? {
        var parent = from.parent
        while (parent != null) {
            if (parent is ScrollPane && canScroll(parent, direction)) return parent
            if (parent === root) break
            parent = parent.parent
        }
        return null
    }

    private fun paneFor(from: Actor?, root: Group, direction: NavAction): ScrollPane? {
        if (from != null) {
            val around = scrollablePaneAround(from, root, direction)
            if (around != null) return around
        }
        if (root is ScrollPane && canScroll(root, direction)) return root
        return largestPane(root, direction)
    }

    private fun largestPane(group: Group, direction: NavAction): ScrollPane? {
        var best: ScrollPane? = null
        var bestArea = 0f
        for (child in group.children) {
            // The world map pans through Map mode, never by paging it as a list (the HUD's right stick, LT/RT). Nor does
            // the City screen's map: the d-pad at a panel's edge slid it sideways, and the right stick should scroll the
            // construction list.
            if (!child.isVisible || child is TileGroupMap<*> || child is WorldMapHolder || child is CityMapHolder) continue
            if (child is ScrollPane && canScroll(child, direction)) {
                FocusCandidates.stageBounds(child, rect)
                val area = rect.width * rect.height
                if (area > bestArea) {
                    best = child
                    bestArea = area
                }
            }
            if (child !is Group) continue
            val inner = largestPane(child, direction)
                ?: continue
            FocusCandidates.stageBounds(inner, rect)
            val area = rect.width * rect.height
            if (area > bestArea) {
                best = inner
                bestArea = area
            }
        }
        return best
    }

    /**
     *  Whether [pane] can still scroll in [direction]. Never sideways for the world screen's notifications: their items
     *  are wider than the pane, and Left inside the list paged it sideways before leaving it.
     */
    fun canScroll(pane: ScrollPane, direction: NavAction): Boolean = when (direction) {
        NavAction.Up -> pane.isScrollY && !pane.isScrollingDisabledY && pane.scrollY > 0f
        NavAction.Down -> pane.isScrollY && !pane.isScrollingDisabledY && pane.scrollY < pane.maxY
        NavAction.Left -> pane.isScrollX && !pane.isScrollingDisabledX && pane.scrollX > 0f && pane !is NotificationsScroll
        NavAction.Right -> pane.isScrollX && !pane.isScrollingDisabledX && pane.scrollX < pane.maxX && pane !is NotificationsScroll
        else -> false
    }
}
