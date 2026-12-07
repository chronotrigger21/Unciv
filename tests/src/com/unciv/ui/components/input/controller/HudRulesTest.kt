package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A 1000x600 stage with a world-screen-like HUD: top bar, tech button, notifications, unit table, minimap. */
class HudRulesTest {
    private val width = 1000f
    private val height = 600f
    private val topBarStat = Rectangle(400f, 570f, 60f, 30f)
    private val techButton = Rectangle(10f, 510f, 150f, 50f)
    private val notification = Rectangle(800f, 500f, 190f, 40f)
    private val unitTable = Rectangle(10f, 10f, 250f, 100f)
    private val minimap = Rectangle(780f, 10f, 210f, 150f)
    private val nextTurn = Rectangle(800f, 480f - 60f, 190f, 50f)
    private val hud = listOf(topBarStat, techButton, notification, unitTable, minimap)

    @Test
    fun entryPicksTheHudWidgetInThatDirectionFromTheCursor() {
        assertEquals(0, HudRules.entryIndex(430f, 300f, hud, NavAction.Up))
        assertEquals(3, HudRules.entryIndex(100f, 300f, hud, NavAction.Down))
        assertEquals(4, HudRules.entryIndex(900f, 300f, hud, NavAction.Down))
        assertEquals(1, HudRules.entryIndex(500f, 530f, hud, NavAction.Left))
        assertEquals(4, HudRules.entryIndex(600f, 60f, hud, NavAction.Right))
    }

    @Test
    fun entryIgnoresAWidePanelTheCursorIsUnder() {
        // Seen on the Odin: Left from the cursor picked the tutorial panel above it, whose center was just left of it
        val tutorial = Rectangle(248f, 359f, 569f, 170f)
        val techButton = Rectangle(10f, 430f, 219f, 84f)
        assertEquals(1, HudRules.entryIndex(533f, 300f, listOf(tutorial, techButton), NavAction.Left))
        assertEquals(0, HudRules.entryIndex(533f, 300f, listOf(tutorial, techButton), NavAction.Up))
    }

    @Test
    fun entryPrefersWidgetsWithin45Degrees() {
        // Seen on the Odin: Left from mid-screen picked a top-bar icon 64 units left but 270 up
        val icon = Rectangle(449f, 572f, 20f, 20f)
        val techButton = Rectangle(10f, 430f, 219f, 84f)
        val unitTable = Rectangle(5f, 5f, 268f, 95f)
        assertEquals(2, HudRules.entryIndex(533f, 300f, listOf(icon, techButton, unitTable), NavAction.Left)) // the nearer one
        // With nothing in the cone, anything beyond still counts
        assertEquals(0, HudRules.entryIndex(533f, 300f, listOf(icon), NavAction.Left))
    }

    @Test
    fun entryFindsNothingBeyondTheEdge() {
        // The cursor is already right of everything at that height
        assertEquals(-1, HudRules.entryIndex(995f, 300f, hud, NavAction.Right))
    }

    @Test
    fun movesAlongAScreenEdgeStayInTheHud() {
        assertEquals(HudRules.Move.ToWidget, HudRules.decide(topBarStat, techButton, NavAction.Down, width, height))
        assertEquals(HudRules.Move.ToWidget, HudRules.decide(notification, nextTurn, NavAction.Down, width, height))
        assertEquals(HudRules.Move.ToWidget, HudRules.decide(techButton, topBarStat, NavAction.Up, width, height))
    }

    @Test
    fun movesAcrossTheMapReturnToIt() {
        assertEquals(HudRules.Move.ToMap, HudRules.decide(techButton, unitTable, NavAction.Down, width, height))
        assertEquals(HudRules.Move.ToMap, HudRules.decide(unitTable, minimap, NavAction.Right, width, height))
        assertEquals(HudRules.Move.ToMap, HudRules.decide(unitTable, techButton, NavAction.Up, width, height))
    }

    @Test
    fun nothingThatWayStaysInTheHud() {
        // Down from the bottom edge: the map isn't down there either
        assertEquals(HudRules.Move.Stay, HudRules.decide(minimap, null, NavAction.Down, width, height))
    }

    @Test
    fun farOffToTheSideStays() {
        // Seen on the Odin: Right from the top-right Overview button went to the minimap's button in the bottom-right
        val overview = Rectangle(958f, 539f, 98f, 50f)
        val minimapButton = Rectangle(1026f, 0f, 40f, 40f)
        assertEquals(HudRules.Move.Stay, HudRules.decide(overview, minimapButton, NavAction.Right, 1066f, 600f))
    }

    @Test
    fun farSidewaysIsEdgeToEdge() {
        val unitPanelClose = Rectangle(254f, 81f, 30f, 30f)
        val tileInfo = Rectangle(909f, 138f, 63f, 18f)
        val policyButton = Rectangle(43f, 346f, 85f, 74f)
        assertEquals(true, HudRules.isFarSideways(unitPanelClose, tileInfo, NavAction.Up, 1066f, 600f))
        assertEquals(false, HudRules.isFarSideways(unitPanelClose, policyButton, NavAction.Up, 1066f, 600f))
    }

    @Test
    fun overlappingNeighborsNeverExit() {
        assertEquals(HudRules.Move.ToWidget, HudRules.decide(notification, Rectangle(790f, 480f, 50f, 50f), NavAction.Left, width, height))
    }

    @Test
    fun leftAndRightStayInTheRow() {
        // Seen on the Odin: Right from Next Turn went down to the notifications' "Production" header below it
        val productionHeader = Rectangle(830f, 380f, 170f, 30f)
        assertEquals(HudRules.Move.Stay, HudRules.decide(nextTurn, productionHeader, NavAction.Right, width, height))
        assertEquals(false, HudRules.isInRow(nextTurn, productionHeader))
        // Along a row still moves (top-bar stats side by side)
        val nextStat = Rectangle(480f, 575f, 60f, 25f)
        assertEquals(true, HudRules.isInRow(topBarStat, nextStat))
        assertEquals(HudRules.Move.ToWidget, HudRules.decide(topBarStat, nextStat, NavAction.Right, width, height))
        // Across the map still returns to it, in the row or not
        assertEquals(HudRules.Move.ToMap, HudRules.decide(unitTable, minimap, NavAction.Right, width, height))
        // Up / Down don't need a row
        assertEquals(HudRules.Move.ToWidget, HudRules.decide(notification, nextTurn, NavAction.Down, width, height))
    }

    @Test
    fun offRowLeftOrRightWithMapBesideGoesToTheMap() {
        // Seen on the Odin: Left from a notification stayed put; the map shows to its left, the tutorial box is higher up
        val tutorial = Rectangle(300f, 300f, 500f, 150f)
        val belowNotification = Rectangle(800f, 455f, 190f, 40f)
        assertEquals(HudRules.Move.ToMap, HudRules.decide(belowNotification, tutorial, NavAction.Left, width, height))
    }

    @Test
    fun entryPrefersALargerWidgetThatIsNearlyAsNear() {
        // Seen on the Odin (stage units): Left from the map at the unit panel's height entered on its close (X) button,
        // 11 units further right than the "next unit" arrow
        val close = Rectangle(254f, 81f, 30f, 30f)
        val nextArrow = Rectangle(208f, 55f, 65f, 45f)
        val prevArrow = Rectangle(5f, 55f, 65f, 45f)
        assertEquals(1, HudRules.entryIndex(600f, 90f, listOf(close, nextArrow, prevArrow), NavAction.Left))
        // The cursor just above the panel, both off line: the arrow still wins
        assertEquals(1, HudRules.entryIndex(533f, 119f, listOf(close, nextArrow, prevArrow), NavAction.Left))
        // Up into the top bar keeps the stat right above, even beside a wider one
        val stat = Rectangle(420f, 570f, 40f, 25f)
        val wideStat = Rectangle(470f, 570f, 120f, 25f)
        assertEquals(0, HudRules.entryIndex(440f, 300f, listOf(stat, wideStat), NavAction.Up))
        // A larger widget much further away doesn't win
        val farPanel = Rectangle(5f, 60f, 150f, 60f)
        assertEquals(0, HudRules.entryIndex(600f, 90f, listOf(close, farPanel), NavAction.Left))
    }

    @Test
    fun upAndDownSkipWidgetsInTheSameRow() {
        // The top bar: Overview (right) and the faith icon beside it, a little taller; the turn label below the stats
        val overview = Rectangle(1600f, 950f, 180f, 80f)
        val faith = Rectangle(1270f, 990f, 45f, 50f)
        assertTrue(HudRules.isSameRowVertically(overview, faith, NavAction.Up))
        val gold = Rectangle(500f, 1010f, 40f, 40f)
        val turn = Rectangle(740f, 960f, 230f, 40f)
        assertFalse(HudRules.isSameRowVertically(turn, gold, NavAction.Up))
        // Left / Right are row moves anyway
        assertFalse(HudRules.isSameRowVertically(overview, faith, NavAction.Left))
    }
}
