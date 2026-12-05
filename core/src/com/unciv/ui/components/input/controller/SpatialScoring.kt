package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.tan

/**
 *  Picks the widget to move focus to, from rectangles in stage coordinates (y up). Pure functions, unit-tested.
 *  See docs/controller/DESIGN.md, "Focus navigator". Phase 2 only uses it for the unit action bar; Phase 3 extends it.
 *
 *  For direction D:
 *  1. Only candidates whose center lies beyond the current one's center in direction D count.
 *  2. "Along" is the gap between the facing edges in direction D (0 if they touch or overlap);
 *     "sideways" is the gap between the two rectangles across D (0 if they overlap, i.e. same row or column).
 *  3. Candidates must lie in a 60 degree cone (sideways <= along * tan 30); if none do, a 90 degree one.
 *  4. Score = along + 2 * sideways, plus a small tie-break on the offset between centers; lowest wins. Never wraps.
 */
object SpatialScoring {
    private val narrowCone = tan(Math.toRadians(30.0)).toFloat()
    private const val WIDE_CONE = 1f // tan 45
    private const val CENTER_TIE_BREAK = 0.1f

    /** Index of the best candidate in [direction] (Up, Down, Left or Right) from [from], or -1 if there is none. */
    fun best(from: Rectangle, candidates: List<Rectangle>, direction: NavAction): Int {
        val narrow = best(from, candidates, direction, narrowCone)
        if (narrow >= 0) return narrow
        return best(from, candidates, direction, WIDE_CONE)
    }

    private fun best(from: Rectangle, candidates: List<Rectangle>, direction: NavAction, cone: Float): Int {
        var bestIndex = -1
        var bestScore = Float.MAX_VALUE
        for ((index, candidate) in candidates.withIndex()) {
            val score = score(from, candidate, direction, cone)
            if (score < 0f || score >= bestScore) continue
            bestIndex = index
            bestScore = score
        }
        return bestIndex
    }

    /** Score of [to] seen from [from] in [direction], or -1 if it isn't in that direction within the [cone]. */
    fun score(from: Rectangle, to: Rectangle, direction: NavAction, cone: Float = narrowCone): Float {
        val fromCenterX = from.x + from.width / 2
        val fromCenterY = from.y + from.height / 2
        val toCenterX = to.x + to.width / 2
        val toCenterY = to.y + to.height / 2
        val along: Float
        val sideways: Float
        val centerOffset: Float
        when (direction) {
            NavAction.Up -> {
                if (toCenterY <= fromCenterY) return -1f
                along = max(0f, to.y - (from.y + from.height))
                sideways = gap(from.x, from.width, to.x, to.width)
                centerOffset = abs(toCenterX - fromCenterX)
            }
            NavAction.Down -> {
                if (toCenterY >= fromCenterY) return -1f
                along = max(0f, from.y - (to.y + to.height))
                sideways = gap(from.x, from.width, to.x, to.width)
                centerOffset = abs(toCenterX - fromCenterX)
            }
            NavAction.Right -> {
                if (toCenterX <= fromCenterX) return -1f
                along = max(0f, to.x - (from.x + from.width))
                sideways = gap(from.y, from.height, to.y, to.height)
                centerOffset = abs(toCenterY - fromCenterY)
            }
            NavAction.Left -> {
                if (toCenterX >= fromCenterX) return -1f
                along = max(0f, from.x - (to.x + to.width))
                sideways = gap(from.y, from.height, to.y, to.height)
                centerOffset = abs(toCenterY - fromCenterY)
            }
            else -> return -1f
        }
        if (sideways > along * cone) return -1f
        return along + 2 * sideways + CENTER_TIE_BREAK * centerOffset
    }

    /** Gap between the intervals [aStart, aStart + aLength] and [bStart, bStart + bLength]; 0 if they overlap. */
    private fun gap(aStart: Float, aLength: Float, bStart: Float, bLength: Float): Float =
        max(0f, max(bStart - (aStart + aLength), aStart - (bStart + bLength)))
}
