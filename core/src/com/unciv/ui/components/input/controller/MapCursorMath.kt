package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.unciv.ui.components.tilegroups.TileGroupMap
import kotlin.math.max
import kotlin.math.sqrt

/** Pure geometry for the map cursor ([MapCursor]), free of GL and game state so it can be unit-tested. */
object MapCursorMath {
    /** Distance between neighboring hex centers in tile-map units: `HexMath.hex2WorldCoords` puts neighbors sqrt(3)
     *  apart and `TileGroupMap` scales that by 0.8 * groupSize. */
    val HEX_PITCH = sqrt(3f) * 0.8f * TileGroupMap.groupSize
    /** Center-to-corner radius of a hex in tile-map units (hexes have corners to the left and right). */
    val HEX_RADIUS = HEX_PITCH / sqrt(3f)

    /** Hexes the cursor crosses per second at full deflection and cursor speed 1, at any zoom. */
    const val HEXES_PER_SECOND = 6f
    /** ...but never slower on screen than this many short sides per second, so it doesn't crawl when zoomed far out. */
    const val MIN_SCREENS_PER_SECOND = 0.3f
    /** Right-stick camera panning: short sides per second at full deflection. */
    const val PAN_SCREENS_PER_SECOND = 1.2f
    /** Edge scrolling starts when the cursor would enter the outer 20% of the map view. */
    const val EDGE_FRACTION = 0.2f

    /**
     *  Where to tap on a tile, best first, as fractions of the tile group's half width and height from its center: the
     *  center, then two square rings of eight points (upper points first in each ring, because city banners sit across
     *  the middle and lower half). [MapCursor] taps the first one that isn't covered by a city banner or button, so a
     *  tap meant for the tile reaches the tile.
     *
     *  Only the tile group's square is tappable, not the whole hex (the gaps between squares hit `TileGroupMap`, which
     *  the map's tap listener ignores), so the points stay inside the square. At normal zoom a city's banner and
     *  strength badge cover the center and the inner ring; the outer ring's upper corners, beside the badge, are free.
     */
    val TILE_TAP_FRACTIONS: List<Vector2> = run {
        val points = ArrayList<Vector2>()
        points.add(Vector2(0f, 0f))
        val directions = listOf(0 to 1, 1 to 1, -1 to 1, 1 to 0, -1 to 0, 0 to -1, 1 to -1, -1 to -1)
        for (fraction in listOf(0.45f, 0.85f)) {
            for ((dx, dy) in directions)
                points.add(Vector2(dx * fraction, dy * fraction))
        }
        points
    }

    /**
     *  The group whose center is nearest to [point] (in the groups' parent coordinates), or null if none is within a
     *  hex radius. With hexes on a regular grid, the nearest center is exactly the hex that contains the point.
     *  A linear scan: a few thousand tiles cost well under a millisecond, and it copes with world wrap, which moves
     *  tile groups by a whole map width.
     */
    fun <T : Actor> nearestTileGroup(groups: Iterable<T>, point: Vector2): T? {
        var best: T? = null
        var bestDistance2 = HEX_RADIUS * HEX_RADIUS
        for (group in groups) {
            val dx = group.x + group.width / 2 - point.x
            val dy = group.y + group.height / 2 - point.y
            val distance2 = dx * dx + dy * dy
            if (distance2 >= bestDistance2) continue
            best = group
            bestDistance2 = distance2
        }
        return best
    }

    /** Cursor speed in stage units per second at full deflection, for map [zoom] (the map holder's scale). */
    fun cursorSpeed(zoom: Float, shortSide: Float, speedSetting: Float): Float =
        max(HEX_PITCH * zoom * HEXES_PER_SECOND, shortSide * MIN_SCREENS_PER_SECOND) * speedSetting

    /**
     *  Moves one axis of the cursor by [delta] with edge scrolling.
     *
     *  The cursor moves freely between [innerMin] and [innerMax]. Movement that would carry it past the inner edge it is
     *  heading for goes to the camera instead: [panCamera] is asked to move the view by that amount (same sign as
     *  [delta]) and returns how much it really moved, which is less where the map or the explored region ends.
     *  Whatever the camera couldn't take moves the cursor on toward the screen edge, clamped to [outerMin]..[outerMax],
     *  so the cursor never leaves the screen. Moving back inward is always free.
     *
     *  @return the new position
     */
    fun edgeStep(
        position: Float,
        delta: Float,
        innerMin: Float,
        innerMax: Float,
        outerMin: Float,
        outerMax: Float,
        panCamera: (Float) -> Float,
    ): Float {
        if (delta == 0f) return position.coerceIn(outerMin, outerMax)
        val free = if (delta > 0f) (innerMax - position).coerceIn(0f, delta)
            else (innerMin - position).coerceIn(delta, 0f)
        var result = position + free
        val rest = delta - free
        if (rest != 0f) result += rest - panCamera(rest)
        return result.coerceIn(outerMin, outerMax)
    }
}
