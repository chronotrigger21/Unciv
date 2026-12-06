package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.unciv.ui.components.input.controller.SideNavigation.Target
import org.junit.Assert.assertEquals
import org.junit.Test

class SideNavigationTest {
    private fun fromList(direction: NavAction) = SideNavigation.targets(fromLeft = true, direction)
    private fun fromDetails(direction: NavAction) = SideNavigation.targets(fromLeft = false, direction)

    @Test
    fun theListKeepsUpAndDownAndOnlyRightLeavesIt() {
        // Past the list's end, Up / Down may reach a bottom bar or a Close button, never the right side
        assertEquals(listOf(Target.SameSide, Target.NotOnRight), fromList(NavAction.Up))
        assertEquals(listOf(Target.SameSide, Target.NotOnRight), fromList(NavAction.Down))
        assertEquals(listOf(Target.RowOnRight), fromList(NavAction.Right))
        assertEquals(emptyList<Target>(), fromList(NavAction.Left))
    }

    @Test
    fun movesInTheDetailsNeverReachTheListExceptLeft() {
        // Down from "Gold per turn" in the trade table went to the civ in the list instead of the offer below
        assertEquals(listOf(Target.NotOnLeft), fromDetails(NavAction.Down))
        assertEquals(listOf(Target.NotOnLeft), fromDetails(NavAction.Up))
        // Right from a centered button went to the Close button in the top corner
        assertEquals(listOf(Target.SameSide), fromDetails(NavAction.Right))
    }

    @Test
    fun leftFromTheDetailsReturnsToTheSelectedItemOnlyAtTheirEdge() {
        // From Rome's items, Left goes to our items first; from our items, to the selected civ
        assertEquals(listOf(Target.SameSide, Target.SelectedOnLeft, Target.OtherSide), fromDetails(NavAction.Left))
    }

    @Test
    fun rightFromTheListGoesToTheButtonInLineNotTheWideOneSticking() {
        // The Load screen on the Odin (stage units): the top save, then the buttons on the right
        val topSave = Rectangle(193f, 501f, 126f, 50f)
        val loadCopiedData = Rectangle(538f, 446f, 163f, 50f)
        val loadFromCustomLocation = Rectangle(499f, 386f, 242f, 50f)
        val deleteSave = Rectangle(562f, 314f, 117f, 50f)
        val copySavedGame = Rectangle(487f, 254f, 266f, 50f)
        val buttons = listOf(copySavedGame, deleteSave, loadFromCustomLocation, loadCopiedData)
        assertEquals(3, SideNavigation.nearestRow(topSave, buttons))
        assertEquals(1, SideNavigation.nearestRow(Rectangle(193f, 321f, 126f, 50f), buttons))
    }

    @Test
    fun nearestRowTiesGoToTheNearerOneAndEmptyFindsNothing() {
        val from = Rectangle(0f, 100f, 100f, 50f)
        val far = Rectangle(800f, 100f, 100f, 50f)
        val near = Rectangle(300f, 100f, 100f, 50f)
        assertEquals(1, SideNavigation.nearestRow(from, listOf(far, near)))
        assertEquals(-1, SideNavigation.nearestRow(from, emptyList()))
    }
}
