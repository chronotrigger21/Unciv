package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.unciv.ui.components.widgets.TabbedPager

/**
 *  Applies [TabNavigation] to the [TabbedPager] around the focus. The tab bar is the pager's public `headerScroll`; the
 *  page is everything inside the pager's other scroll panes (its fixed header and its content). Anything else in the
 *  pager (e.g. the Empire Overview's Close button beside the tabs) is neither.
 */
internal object PagerFocus {
    private val paneRect = Rectangle()
    private val fromRect = Rectangle()

    private fun overlapsVertically(a: Rectangle, b: Rectangle): Boolean = a.y < b.y + b.height && b.y < a.y + a.height

    /**
     *  [from]'s neighbor in [direction]: a candidate, `from` itself to stay, or null to let geometry decide (not in a
     *  pager's tab bar or page, or Up / Down inside a pane that can still scroll that way).
     */
    fun neighbor(root: Group, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        val pager = FocusHints.pagerAround(from)
            ?: return null
        val fromTabBar = from.isDescendantOf(pager.headerScroll)
        if (!fromTabBar && !isInPage(pager, from)) return null
        // Inside a pane that can still scroll that way, Up / Down are the pane's job (its next item, or a page). Left /
        // Right try the row first and page the pane sideways only if the row is empty: a wide page (Options ->
        // Automation) let Right from a checkbox reach a slider further down.
        val pane = if (fromTabBar) null else FocusScrolling.scrollablePaneAround(from, root, direction)
        val sideways = direction == NavAction.Left || direction == NavAction.Right
        if (pane != null && !sideways) return null
        for (target in TabNavigation.targets(fromTabBar, direction)) {
            val index = when (target) {
                TabNavigation.Target.InPage -> candidates.best(from, direction, acceptActor = { isInPage(pager, it) })
                TabNavigation.Target.InPageRow -> {
                    FocusCandidates.stageBounds(from, fromRect)
                    candidates.best(from, direction, accept = { overlapsVertically(fromRect, it) }, acceptActor = { isInPage(pager, it) })
                }
                TabNavigation.Target.PageTopLeft -> pageTopLeft(pager, candidates)
                TabNavigation.Target.ActiveTab -> candidates.indexOf(activeTab(pager))
                TabNavigation.Target.Geometry -> return null
            }
            if (index >= 0) return candidates.actors[index]
        }
        if (pane != null) FocusScrolling.pagePane(pane, direction)
        return from
    }

    private fun activeTab(pager: TabbedPager): Actor? =
        if (pager.activePage < 0) null else pager.getPageButton(pager.activePage)

    /**
     *  The default focus for a context holding a [TabbedPager]: the open page's tab button. The standard default was the
     *  first tab ("About" in Options, "Cities" in the Empire Overview), though both reopen on the page last used.
     */
    fun activeTabUnder(root: Group): Actor? {
        val pager = FocusHints.firstPager(root)
            ?: return null
        return activeTab(pager)
    }

    /** Whether [actor] lies in [pager]'s page: inside one of its scroll panes other than the tab bar. */
    fun isInPage(pager: TabbedPager, actor: Actor): Boolean {
        for (child in pager.children)
            if (child is ScrollPane && child !== pager.headerScroll && actor.isDescendantOf(child)) return true
        return false
    }

    /** The visible page candidate nearest to the page's top-left corner, or -1. */
    private fun pageTopLeft(pager: TabbedPager, candidates: FocusCandidates): Int {
        var left = Float.MAX_VALUE
        var top = -Float.MAX_VALUE
        for (child in pager.children) {
            if (child !is ScrollPane || child === pager.headerScroll || child.actor == null) continue
            if (child.width <= 0f || child.height <= 0f) continue
            FocusCandidates.stageBounds(child, paneRect)
            left = minOf(left, paneRect.x)
            top = maxOf(top, paneRect.y + paneRect.height)
        }
        if (left == Float.MAX_VALUE) return -1
        val rects = ArrayList<Rectangle?>(candidates.size)
        for (index in candidates.actors.indices) {
            val usable = candidates.clips[index] == null && isInPage(pager, candidates.actors[index])
            rects.add(if (usable) candidates.rects[index] else null)
        }
        return TabNavigation.topLeftIndex(rects, left, top)
    }
}
