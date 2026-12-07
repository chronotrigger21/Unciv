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
    /** See [ControllerDecisions.MAP_GAP_FRACTION]. */
    const val MAP_GAP_FRACTION = ControllerDecisions.MAP_GAP_FRACTION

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
        if (best >= 0) best = largestNearlyAsNear(from, beyond, best, direction)
        return if (best < 0) -1 else indices[best]
    }

    /**
     *  Entering: the largest widget at most [ENTRY_TIE] stage units further than the chosen one ([chosen]), both along
     *  the move and sideways (only widgets in line with the cursor, if [chosen] is). Left from the map at the unit panel's height entered on its small close (X) button, which
     *  sticks out 11 units further right than the "next unit" arrow below it.
     */
    private fun largestNearlyAsNear(from: Rectangle, candidates: List<Rectangle>, chosen: Int, direction: NavAction): Int {
        val alongLimit = gap(from, candidates[chosen], direction) + ENTRY_TIE
        // In line with the cursor, only others in line (Up into the top bar keeps the stat right above)
        val chosenAcross = gapAcross(from, candidates[chosen], direction)
        val acrossLimit = if (chosenAcross <= 0f) 0f else chosenAcross + ENTRY_TIE
        var best = chosen
        var bestArea = candidates[chosen].area()
        for ((index, candidate) in candidates.withIndex()) {
            if (gap(from, candidate, direction) > alongLimit || gapAcross(from, candidate, direction) > acrossLimit) continue
            if (candidate.area() <= bestArea) continue
            best = index
            bestArea = candidate.area()
        }
        return best
    }

    /** Distance between [from] and [to] across [direction], edge to edge (0 when they overlap that way). */
    private fun gapAcross(from: Rectangle, to: Rectangle, direction: NavAction): Float {
        val vertical = direction == NavAction.Up || direction == NavAction.Down
        val gap = if (vertical) maxOf(to.x - (from.x + from.width), from.x - (to.x + to.width))
            else maxOf(to.y - (from.y + from.height), from.y - (to.y + to.height))
        return maxOf(gap, 0f)
    }

    /** Distance from [from]'s edge to [to]'s near edge along [direction]. */
    private fun gap(from: Rectangle, to: Rectangle, direction: NavAction): Float = when (direction) {
        NavAction.Up -> to.y - (from.y + from.height)
        NavAction.Down -> from.y - (to.y + to.height)
        NavAction.Right -> to.x - (from.x + from.width)
        NavAction.Left -> from.x - (to.x + to.width)
        else -> 0f
    }

    /** How much further than the chosen widget a larger one may be and still win on entry, in stage units. */
    const val ENTRY_TIE = 24f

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
     *  - for Left / Right to a widget not in the same row ([isInRow]): [Move.ToMap] if there is room beside [from] that
     *    way (the map shows there: Left from a notification), [Move.Stay] at the screen edge (Right from Next Turn);
     *  - [Move.ToWidget] otherwise.
     */
    fun decide(from: Rectangle, to: Rectangle?, direction: NavAction, stageWidth: Float, stageHeight: Float): Move {
        if (to == null) return Move.Stay
        val vertical = direction == NavAction.Up || direction == NavAction.Down
        if (direction !in listOf(NavAction.Up, NavAction.Down, NavAction.Left, NavAction.Right)) return Move.Stay
        val gap = gap(from, to, direction)
        val alongSpan = if (vertical) stageHeight else stageWidth
        if (isFarSideways(from, to, direction, stageWidth, stageHeight)) return Move.Stay
        if (gap > alongSpan * MAP_GAP_FRACTION) return Move.ToMap
        if (!vertical && !isInRow(from, to)) return if (roomToEdge(from, direction, stageWidth) > stageWidth * EDGE_ROOM_FRACTION) Move.ToMap else Move.Stay
        return Move.ToWidget
    }

    /** Space between [from] and the stage edge in [direction] (Left / Right only). */
    private fun roomToEdge(from: Rectangle, direction: NavAction, stageWidth: Float): Float =
        if (direction == NavAction.Left) from.x else stageWidth - (from.x + from.width)

    /** Off-row Left / Right goes to the map only if more than this fraction of the stage width lies beside [from]. */
    const val EDGE_ROOM_FRACTION = 0.05f

    /**
     *  [to] overlaps [from] vertically. Left / Right in the HUD move along a row only (the navigator tries the row
     *  first): Right from the Next Turn button went down to the notifications' "Production" header below it.
     */
    fun isInRow(from: Rectangle, to: Rectangle): Boolean = from.y < to.y + to.height && to.y < from.y + from.height

    /**
     *  For Up / Down ([direction]): [to] shares a row with [from], overlapping it vertically by at least half the
     *  shorter one's height, so it isn't "up" or "down" from it in the HUD. Up from the top bar's Overview button went to
     *  the faith icon beside it, whose top edge is a little higher. Left / Right: always false.
     */
    fun isSameRowVertically(from: Rectangle, to: Rectangle, direction: NavAction): Boolean {
        if (direction != NavAction.Up && direction != NavAction.Down) return false
        val overlap = minOf(from.y + from.height, to.y + to.height) - maxOf(from.y, to.y)
        return overlap >= minOf(from.height, to.height) * SAME_ROW_FRACTION
    }

    /** See [isSameRowVertically]. */
    const val SAME_ROW_FRACTION = 0.5f
}
