package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import kotlin.math.abs

/**
 *  When the d-pad moves focus between the map and the world screen's HUD. Pure logic, unit-tested.
 *  See docs/controller/DESIGN.md, "Map cursor" (d-pad) and "Focus navigator".
 *
 *  - Entering: the d-pad in Map mode focuses a HUD widget lying entirely in that direction from the map cursor: the nearest one
 *    straight that way (in the beam, e.g. the top-bar item right above the cursor), else [SpatialScoring]'s choice with
 *    the cursor point as the widget, among the widgets within 45 degrees of the direction if there are any. Unlike
 *    moves between widgets, a nearer widget off to the side doesn't win.
 *  - Leaving: a d-pad move in the HUD goes back to the map (the cursor where it was) when the nearest widget that way is
 *    across the map, i.e. the gap to it is more than [MAP_GAP_FRACTION] of the stage along the move. Neighbors along a
 *    screen edge (top bar to the tech button, notifications) stay in the HUD. With nothing that way (Down from the
 *    bottom edge), or only something far off to the side, focus stays put: the map isn't there either. See [decide].
 */
object HudRules {
    const val MAP_GAP_FRACTION = 0.25f

    /** Index in [candidates] to focus when the d-pad leaves the map at ([cursorX], [cursorY]) in [direction], or -1. */
    fun entryIndex(cursorX: Float, cursorY: Float, candidates: List<Rectangle>, direction: NavAction): Int {
        val from = Rectangle(cursorX, cursorY, 0f, 0f)
        // Only widgets entirely on that side of the cursor: Left must not pick a wide panel the cursor sits under
        // and within 45 degrees of the direction if any are, so Left doesn't pick a top-bar icon far above
        var beyond = ArrayList<Rectangle>(candidates.size)
        var indices = ArrayList<Int>(candidates.size)
        val inCone = ArrayList<Rectangle>(candidates.size)
        val inConeIndices = ArrayList<Int>(candidates.size)
        for ((index, candidate) in candidates.withIndex()) {
            if (!isBeyond(cursorX, cursorY, candidate, direction)) continue
            beyond.add(candidate)
            indices.add(index)
            if (!isInCone(cursorX, cursorY, candidate, direction)) continue
            inCone.add(candidate)
            inConeIndices.add(index)
        }
        if (inCone.isNotEmpty()) {
            beyond = inCone
            indices = inConeIndices
        }
        var best = -1
        var bestScore = Float.MAX_VALUE
        for ((index, candidate) in beyond.withIndex()) {
            if (!SpatialScoring.isInBeam(from, candidate, direction)) continue
            val score = SpatialScoring.score(from, candidate, direction)
            if (score < 0f || score >= bestScore) continue
            best = index
            bestScore = score
        }
        if (best < 0) best = SpatialScoring.best(from, beyond, direction)
        return if (best < 0) -1 else indices[best]
    }

    /** The point of [rect] nearest to ([x], [y]) lies within 45 degrees of [direction]. */
    fun isInCone(x: Float, y: Float, rect: Rectangle, direction: NavAction): Boolean {
        val dx = abs(x.coerceIn(rect.x, rect.x + rect.width) - x)
        val dy = abs(y.coerceIn(rect.y, rect.y + rect.height) - y)
        return when (direction) {
            NavAction.Up, NavAction.Down -> dx <= dy
            NavAction.Left, NavAction.Right -> dy <= dx
            else -> false
        }
    }

    /** [rect] lies entirely on the [direction] side of the point (touching counts). */
    fun isBeyond(x: Float, y: Float, rect: Rectangle, direction: NavAction): Boolean = when (direction) {
        NavAction.Up -> rect.y >= y
        NavAction.Down -> rect.y + rect.height <= y
        NavAction.Right -> rect.x >= x
        NavAction.Left -> rect.x + rect.width <= x
        else -> false
    }

    enum class Move { ToWidget, Stay, ToMap }

    /**
     *  [to] is more than [MAP_GAP_FRACTION] of the stage away from [from] sideways (edge to edge, across [direction]).
     *  Such widgets aren't "that way" in the HUD: Right from the top-right Overview button must not jump to the
     *  bottom-right minimap, and Up from the unit panel must not pick the tile info on the far right.
     */
    fun isFarSideways(from: Rectangle, to: Rectangle, direction: NavAction, stageWidth: Float, stageHeight: Float): Boolean {
        val vertical = direction == NavAction.Up || direction == NavAction.Down
        val sideways = if (vertical) maxOf(to.x - (from.x + from.width), from.x - (to.x + to.width))
            else maxOf(to.y - (from.y + from.height), from.y - (to.y + to.height))
        return sideways > (if (vertical) stageWidth else stageHeight) * MAP_GAP_FRACTION
    }

    /**
     *  What a d-pad move from [from] in [direction] does in the HUD, given [to], the best HUD candidate that way:
     *  - [Move.Stay] if there is none, or it is [isFarSideways] (the navigator filters those out first): the map isn't
     *    that way either;
     *  - [Move.ToMap] if the gap to it along the move is more than [MAP_GAP_FRACTION] of the stage (the map lies between);
     *  - [Move.ToWidget] otherwise.
     */
    fun decide(from: Rectangle, to: Rectangle?, direction: NavAction, stageWidth: Float, stageHeight: Float): Move {
        if (to == null) return Move.Stay
        val vertical = direction == NavAction.Up || direction == NavAction.Down
        val gap = when (direction) {
            NavAction.Up -> to.y - (from.y + from.height)
            NavAction.Down -> from.y - (to.y + to.height)
            NavAction.Right -> to.x - (from.x + from.width)
            NavAction.Left -> from.x - (to.x + to.width)
            else -> return Move.Stay
        }
        val alongSpan = if (vertical) stageHeight else stageWidth
        if (isFarSideways(from, to, direction, stageWidth, stageHeight)) return Move.Stay
        if (gap > alongSpan * MAP_GAP_FRACTION) return Move.ToMap
        return Move.ToWidget
    }
}
