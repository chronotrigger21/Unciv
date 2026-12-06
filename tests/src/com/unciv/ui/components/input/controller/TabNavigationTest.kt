package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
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
    fun leftAndRightOnlyMoveAlongTheRow() {
        // Right from a wonder's icon went up to the Politics tab; Right from a checkbox in Options to a slider far below
        assertEquals(listOf(Target.InPageRow), fromPage(NavAction.Right))
        assertEquals(listOf(Target.InPageRow), fromPage(NavAction.Left))
    }

    @Test
    fun upFromThePageTopGoesToTheActiveTab() {
        assertEquals(listOf(Target.InPage, Target.ActiveTab), fromPage(NavAction.Up))
        assertEquals(listOf(Target.InPage, Target.Geometry), fromPage(NavAction.Down))
    }

    @Test
    fun theTopLeftFavorsTheFirstRow() {
        // Options -> Sound on the Odin (stage units): the page is centered, "Download music" lies further left but lower
        val pageLeft = 212f
        val pageTop = 495f
        val effectsSlider = Rectangle(546f, 311f, 200f, 30f)
        val ambientSlider = Rectangle(546f, 271f, 200f, 30f)
        val downloadMusic = Rectangle(453f, 196f, 159f, 50f)
        assertEquals(0, TabNavigation.topLeftIndex(listOf(effectsSlider, ambientSlider, downloadMusic), pageLeft, pageTop))
    }

    @Test
    fun theTopLeftStillPicksTheGridsFirstColumnUnderACenteredHeader() {
        // Empire Overview -> Units: "Unit Supply" (centered, a little higher) vs the grid's "Name" header (left)
        val unitSupply = Rectangle(395f, 484f, 267f, 38f)
        val nameHeader = Rectangle(148f, 449f, 103f, 18f)
        assertEquals(1, TabNavigation.topLeftIndex(listOf(unitSupply, nameHeader), 0f, 535f))
    }

    @Test
    fun theTopLeftSkipsMissingEntries() {
        assertEquals(1, TabNavigation.topLeftIndex(listOf(null, Rectangle(0f, 0f, 10f, 10f)), 0f, 100f))
        assertEquals(-1, TabNavigation.topLeftIndex(listOf(null), 0f, 100f))
    }
}
