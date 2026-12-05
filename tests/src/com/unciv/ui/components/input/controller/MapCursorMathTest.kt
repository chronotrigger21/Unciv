package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MapCursorMathTest {
    // ---- nearestTileGroup

    /** A 54x54 "tile group" whose center is at (centerX, centerY), like the real ones. */
    private fun group(centerX: Float, centerY: Float) = Actor().apply { setBounds(centerX - 27f, centerY - 27f, 54f, 54f) }

    private val pitch = MapCursorMath.HEX_PITCH

    @Test
    fun hexGeometryMatchesTheTileMap() {
        assertEquals(69.28f, pitch, 0.01f)
        assertEquals(40f, MapCursorMath.HEX_RADIUS, 0.01f)
    }

    @Test
    fun nearestCenterWins() {
        val a = group(0f, 0f)
        val b = group(0f, pitch) // the 12 o'clock neighbor
        val groups = listOf(a, b)
        assertSame(a, MapCursorMath.nearestTileGroup(groups, Vector2(0f, pitch / 2 - 1f)))
        assertSame(b, MapCursorMath.nearestTileGroup(groups, Vector2(0f, pitch / 2 + 1f)))
    }

    @Test
    fun pointInAHexCornerOutsideItsSquareStillFindsIt() {
        // The 54x54 square doesn't cover the hex's left and right corners; the nearest-center rule does
        val a = group(0f, 0f)
        assertSame(a, MapCursorMath.nearestTileGroup(listOf(a), Vector2(-38f, 0f)))
    }

    @Test
    fun offTheMapIsNull() {
        val a = group(0f, 0f)
        assertNull(MapCursorMath.nearestTileGroup(listOf(a), Vector2(41f, 0f)))
        assertNull(MapCursorMath.nearestTileGroup(emptyList<Actor>(), Vector2(0f, 0f)))
    }

    // ---- cursorSpeed

    @Test
    fun cursorSpeedScalesWithZoom() {
        val atOne = MapCursorMath.cursorSpeed(1f, 1080f, 1f)
        assertEquals(pitch * MapCursorMath.HEXES_PER_SECOND, atOne, 0.01f)
        assertEquals(2 * atOne, MapCursorMath.cursorSpeed(2f, 1080f, 1f), 0.01f)
        assertEquals(2 * atOne, MapCursorMath.cursorSpeed(1f, 1080f, 2f), 0.01f)
    }

    @Test
    fun cursorSpeedHasAFloorWhenZoomedFarOut() {
        val floor = 1080f * MapCursorMath.MIN_SCREENS_PER_SECOND
        assertEquals(floor, MapCursorMath.cursorSpeed(0.1f, 1080f, 1f), 0.01f)
    }

    // ---- edgeStep: inner box 200..800, screen 8..992

    private val pans = ArrayList<Float>()

    /** A camera that can move [room] more units in the direction asked (positive or negative), and records requests. */
    private fun camera(room: Float): (Float) -> Float = { amount ->
        pans.add(amount)
        if (amount > 0f) minOf(amount, room) else maxOf(amount, -room)
    }

    private fun step(position: Float, delta: Float, room: Float = 1000f) =
        MapCursorMath.edgeStep(position, delta, 200f, 800f, 8f, 992f, camera(room))

    @Test
    fun insideTheInnerBoxTheCursorMovesAndTheCameraDoesNot() {
        assertEquals(550f, step(500f, 50f), 0.001f)
        assertEquals(450f, step(500f, -50f), 0.001f)
        assertEquals(emptyList<Float>(), pans)
    }

    @Test
    fun movementPastTheInnerEdgeScrollsTheCamera() {
        assertEquals(800f, step(790f, 30f), 0.001f)
        assertEquals(listOf(20f), pans)
        assertEquals(200f, step(205f, -25f), 0.001f)
        assertEquals(listOf(20f, -20f), pans)
    }

    @Test
    fun whereTheCameraIsBlockedTheCursorGoesOnToTheScreenEdge() {
        assertEquals(830f, step(800f, 30f, room = 0f), 0.001f)
        assertEquals(820f, step(800f, 30f, room = 10f), 0.001f) // the camera took 10, the cursor the other 20
        assertEquals(992f, step(980f, 50f, room = 0f), 0.001f) // never off screen
        assertEquals(8f, step(20f, -50f, room = 0f), 0.001f)
    }

    @Test
    fun beyondTheInnerEdgeOutwardMovementGoesToTheCameraFirst() {
        assertEquals(900f, step(900f, 30f), 0.001f)
        assertEquals(listOf(30f), pans)
    }

    @Test
    fun movingBackInwardIsAlwaysFree() {
        assertEquals(870f, step(900f, -30f), 0.001f)
        assertEquals(emptyList<Float>(), pans)
    }

    @Test
    fun noMovementOnlyClamps() {
        assertEquals(992f, step(2000f, 0f), 0.001f)
        assertEquals(emptyList<Float>(), pans)
    }

    // ---- TILE_TAP_FRACTIONS

    @Test
    fun tileTapPointsStartAtTheCenterAndStayInsideTheTileSquareAndItsHex() {
        val fractions = MapCursorMath.TILE_TAP_FRACTIONS
        assertEquals(17, fractions.size)
        assertEquals(0f, fractions[0].len(), 0.001f)
        // The tile and its six neighbors (flat-top hexes: neighbors toward the edge midpoints at 30, 90, ... 330 degrees)
        val tile = group(0f, 0f)
        val groups = arrayListOf(tile)
        for (angle in 30..330 step 60) {
            val radians = Math.toRadians(angle.toDouble())
            groups.add(group(pitch * kotlin.math.cos(radians).toFloat(), pitch * kotlin.math.sin(radians).toFloat()))
        }
        for (fraction in fractions) {
            // Inside the tappable square (tile groups are 54x54), not just near its edge
            assertTrue(kotlin.math.abs(fraction.x) < 0.9f && kotlin.math.abs(fraction.y) < 0.9f)
            val point = Vector2(fraction.x * 27f, fraction.y * 27f)
            assertSame(tile, MapCursorMath.nearestTileGroup(groups, point))
        }
    }

    @Test
    fun tileTapPointsTryTheUpperHalfFirst() {
        // City banners sit across the middle and lower half of a tile; each ring starts with its three upper points
        val fractions = MapCursorMath.TILE_TAP_FRACTIONS
        for (index in listOf(1, 2, 3, 9, 10, 11))
            assertTrue(fractions[index].y > 0f)
    }
}
