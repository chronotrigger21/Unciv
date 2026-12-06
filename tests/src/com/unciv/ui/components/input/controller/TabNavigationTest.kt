package com.unciv.ui.components.input.controller

import com.unciv.ui.components.input.controller.TabNavigation.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class TabNavigationTest {
    private fun fromTabs(direction: NavAction) = TabNavigation.targets(fromTabBar = true, direction)
    private fun fromPage(direction: NavAction) = TabNavigation.targets(fromTabBar = false, direction)

    @Test
    fun downFromTheTabBarEntersThePageAtItsTopLeft() {
        // On the Units page, geometry entered the grid at "Closest city" instead of the Name column
        assertEquals(listOf(Target.PageTopLeft, Target.Geometry), fromTabs(NavAction.Down))
        assertEquals(listOf(Target.Geometry), fromTabs(NavAction.Right))
        assertEquals(listOf(Target.Geometry), fromTabs(NavAction.Left))
        assertEquals(listOf(Target.Geometry), fromTabs(NavAction.Up))
    }

    @Test
    fun leftAndRightNeverLeaveThePage() {
        // Right from a wonder's icon went up to the Politics tab
        assertEquals(listOf(Target.InPage), fromPage(NavAction.Right))
        assertEquals(listOf(Target.InPage), fromPage(NavAction.Left))
    }

    @Test
    fun upFromThePageTopGoesToTheActiveTab() {
        assertEquals(listOf(Target.InPage, Target.ActiveTab), fromPage(NavAction.Up))
        assertEquals(listOf(Target.InPage, Target.Geometry), fromPage(NavAction.Down))
    }
}
