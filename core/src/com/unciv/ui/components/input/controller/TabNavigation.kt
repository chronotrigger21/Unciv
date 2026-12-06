package com.unciv.ui.components.input.controller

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
        /** The visible candidate nearest to the page's top-left corner. */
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
     *  - Page: Left / Right stay in the page. Up moves within the page, and from its top goes to the active tab. Down
     *    moves within the page, and past its end follows geometry (a popup's buttons below, if any).
     */
    fun targets(fromTabBar: Boolean, direction: NavAction): List<Target> = when {
        fromTabBar && direction == NavAction.Down -> listOf(Target.PageTopLeft, Target.Geometry)
        fromTabBar -> listOf(Target.Geometry)
        direction == NavAction.Up -> listOf(Target.InPage, Target.ActiveTab)
        direction == NavAction.Down -> listOf(Target.InPage, Target.Geometry)
        else -> listOf(Target.InPage)
    }
}
