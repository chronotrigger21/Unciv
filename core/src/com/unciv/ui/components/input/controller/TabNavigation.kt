package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle

/**
 *  Moves between a [com.unciv.ui.components.widgets.TabbedPager]'s tab bar and its page, where geometry went wrong in the
 *  Empire Overview: Down from the tab bar entered the Units page in the middle of its grid ("Closest city"), and Right
 *  from a wonder's icon jumped up to the tab bar, losing the place. Pure logic, unit-tested.
 */
object TabNavigation {
    /** Where a move may land, searched in order. */
    enum class Target {
        /** The best candidate by geometry inside the page (its fixed header and its scrolling content). */
        InPage,
        /** The best candidate by geometry inside the page that overlaps the focus vertically (in the same row). */
        InPageRow,
        /** The visible candidate nearest to the page's top-left corner ([topLeftIndex]). */
        PageTopLeft,
        /** The active page's tab button. */
        ActiveTab,
        /** Plain geometry, unrestricted. */
        Geometry,
    }

    /**
     *  The targets to try for a move in [direction] from the tab bar ([fromTabBar]) or from inside the page, in order.
     *  Empty means stay.
     *
     *  - Tab bar: Down enters the page at its top-left (the start of a list, or a grid's first column); anything else is
     *    geometry (Left / Right along the tabs).
     *  - Page: Left / Right move along the row, and stay if nothing else is in it: Right from a full-width checkbox in
     *    Options reached a slider at the bottom of the page. Up moves within the page, and from its top goes to the
     *    active tab. Down moves within the page, and past its end follows geometry (a popup's buttons below, if any).
     */
    fun targets(fromTabBar: Boolean, direction: NavAction): List<Target> = when {
        fromTabBar && direction == NavAction.Down -> listOf(Target.PageTopLeft, Target.Geometry)
        fromTabBar -> listOf(Target.Geometry)
        direction == NavAction.Up -> listOf(Target.InPage, Target.ActiveTab)
        direction == NavAction.Down -> listOf(Target.InPage, Target.Geometry)
        else -> listOf(Target.InPageRow)
    }

    /**
     *  The index of the rectangle in [rects] whose top-left corner is nearest to ([left], [top]), counting the vertical
     *  gap double, so the first row wins over something further left lower down (Options' Sound page is centered: its
     *  first slider beat "Download music" below it); null entries are skipped. -1 if none.
     */
    fun topLeftIndex(rects: List<Rectangle?>, left: Float, top: Float): Int {
        var best = -1
        var bestScore = Float.MAX_VALUE
        for (index in rects.indices) {
            val rect = rects[index]
                ?: continue
            val score = 2 * kotlin.math.abs(top - (rect.y + rect.height)) + kotlin.math.abs(rect.x - left)
            if (score >= bestScore) continue
            best = index
            bestScore = score
        }
        return best
    }
}
