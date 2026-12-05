package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import kotlin.math.abs
import kotlin.math.max

/**
 *  Picks the widget to move focus to, from rectangles in stage coordinates (y up). Pure functions, unit-tested.
 *  See docs/controller/DESIGN.md, "Focus navigator". Used by [FocusCandidates].
 *
 *  Modeled on Android's FocusFinder (the design's cone test, tried first, skipped close neighbors that sit diagonally,
 *  e.g. Down from an Options tab to the first dropdown below it). For direction D:
 *  1. Only candidates whose center lies beyond the current one's center in direction D, and whose near and far edges
 *     both lie beyond the current one's by at least [EDGE_SLACK] (Android's rule, minus float noise), count. Never wraps. The edge rule matters in left-aligned
 *     columns of different widths (the tile info panel): a wider row's center is further right, but it isn't "right".
 *  2. "Along" is the gap between the facing edges in direction D (0 if they touch or overlap); "across" is the offset
 *     between the two centers across D. A candidate is "in the beam" if the two rectangles overlap across D (same row
 *     for Left/Right, same column for Up/Down).
 *  3. Score = 13 * along² + across²; lowest wins.
 *  4. The best candidate in the beam beats the best one outside it, except moving up or down when the outside one lies
 *     entirely closer (its far edge comes before the beam candidate's near edge) and entirely past the current one, and
 *     also has the lower score (so a far-off widget across the screen never wins just by being a little nearer).
 *
 *  Scroll panes: a candidate scrolled completely out of view in a scroll pane only counts when the focus is inside that
 *  same pane (moving on through a list scrolls it into view); hidden candidates of other panes are skipped.
 */
object SpatialScoring {
    private const val ALONG_WEIGHT = 13f
    /** Edges closer than this (stage units) count as level: layout rounding left the top bar's items a fraction apart. */
    private const val EDGE_SLACK = 1f

    /** Index of the best candidate in [direction] (Up, Down, Left or Right) from [from], or -1 if there is none. */
    fun best(from: Rectangle, candidates: List<Rectangle>, direction: NavAction): Int =
        best(from, candidates, direction, null)

    /**
     *  Like [best], but [clips] gives, per candidate, the scroll pane that hides it completely (null if it's at least
     *  partly visible), and [focusPanes] the scroll panes the focus is inside. Hidden candidates count only when their
     *  pane is one of [focusPanes] (compared by identity).
     */
    fun best(from: Rectangle, candidates: List<Rectangle>, direction: NavAction, clips: List<Any?>, focusPanes: List<Any>): Int {
        val reachable = BooleanArray(candidates.size) { isReachable(clips[it], focusPanes) }
        return best(from, candidates, direction, reachable)
    }

    fun isReachable(clip: Any?, focusPanes: List<Any>): Boolean {
        if (clip == null) return true
        for (pane in focusPanes) if (pane === clip) return true
        return false
    }

    private fun best(from: Rectangle, candidates: List<Rectangle>, direction: NavAction, reachable: BooleanArray?): Int {
        var beamIndex = -1
        var beamScore = Float.MAX_VALUE
        var otherIndex = -1
        var otherScore = Float.MAX_VALUE
        for ((index, candidate) in candidates.withIndex()) {
            if (reachable != null && !reachable[index]) continue
            val score = score(from, candidate, direction)
            if (score < 0f) continue
            if (isInBeam(from, candidate, direction)) {
                if (score >= beamScore) continue
                beamIndex = index
                beamScore = score
            } else {
                if (score >= otherScore) continue
                otherIndex = index
                otherScore = score
            }
        }
        if (beamIndex < 0) return otherIndex
        if (otherIndex < 0) return beamIndex
        if (direction == NavAction.Left || direction == NavAction.Right) return beamIndex
        // Up and down: the beam wins unless the other candidate lies entirely before it, and entirely past the current
        // one's facing edge (Android's isToDirectionOf): a staggered neighbor in the same row, such as a top-bar item a
        // little lower than the current one, never beats the widget right below
        val other = candidates[otherIndex]
        val otherIsPast = if (direction == NavAction.Down) other.y + other.height <= from.y else other.y >= from.y + from.height
        if (!otherIsPast) return beamIndex
        val beamAlong = along(from, candidates[beamIndex], direction)
        val otherFarEdge = alongToFarEdge(from, candidates[otherIndex], direction)
        // ... and only if it also scores better: Down from the City screen's queue (top left) went to Citizen
        // Management, a little lower but across the whole screen, instead of the construction list right below
        return if (otherFarEdge < beamAlong && otherScore < beamScore) otherIndex else beamIndex
    }

    /** Score of [to] seen from [from] in [direction] (lower is better), or -1 if it isn't in that direction. */
    fun score(from: Rectangle, to: Rectangle, direction: NavAction): Float {
        val fromCenterX = from.x + from.width / 2
        val fromCenterY = from.y + from.height / 2
        val toCenterX = to.x + to.width / 2
        val toCenterY = to.y + to.height / 2
        val across = when (direction) {
            NavAction.Up -> {
                if (toCenterY <= fromCenterY || to.y < from.y + EDGE_SLACK || to.y + to.height < from.y + from.height + EDGE_SLACK) return -1f
                abs(toCenterX - fromCenterX)
            }
            NavAction.Down -> {
                if (toCenterY >= fromCenterY || to.y > from.y - EDGE_SLACK || to.y + to.height > from.y + from.height - EDGE_SLACK) return -1f
                abs(toCenterX - fromCenterX)
            }
            NavAction.Right -> {
                if (toCenterX <= fromCenterX || to.x < from.x + EDGE_SLACK || to.x + to.width < from.x + from.width + EDGE_SLACK) return -1f
                abs(toCenterY - fromCenterY)
            }
            NavAction.Left -> {
                if (toCenterX >= fromCenterX || to.x > from.x - EDGE_SLACK || to.x + to.width > from.x + from.width - EDGE_SLACK) return -1f
                abs(toCenterY - fromCenterY)
            }
            else -> return -1f
        }
        val along = along(from, to, direction)
        return ALONG_WEIGHT * along * along + across * across
    }

    /** Gap between the facing edges in [direction], 0 if they touch or overlap. */
    private fun along(from: Rectangle, to: Rectangle, direction: NavAction): Float = when (direction) {
        NavAction.Up -> max(0f, to.y - (from.y + from.height))
        NavAction.Down -> max(0f, from.y - (to.y + to.height))
        NavAction.Right -> max(0f, to.x - (from.x + from.width))
        NavAction.Left -> max(0f, from.x - (to.x + to.width))
        else -> 0f
    }

    /** Distance from [from]'s facing edge to [to]'s far edge in [direction]. */
    private fun alongToFarEdge(from: Rectangle, to: Rectangle, direction: NavAction): Float = when (direction) {
        NavAction.Up -> max(0f, to.y + to.height - (from.y + from.height))
        NavAction.Down -> max(0f, from.y - to.y)
        NavAction.Right -> max(0f, to.x + to.width - (from.x + from.width))
        NavAction.Left -> max(0f, from.x - to.x)
        else -> 0f
    }

    /** The rectangles overlap across [direction]: same column for Up/Down, same row for Left/Right. */
    fun isInBeam(from: Rectangle, to: Rectangle, direction: NavAction): Boolean = when (direction) {
        NavAction.Up, NavAction.Down -> to.x < from.x + from.width && from.x < to.x + to.width
        NavAction.Left, NavAction.Right -> to.y < from.y + from.height && from.y < to.y + to.height
        else -> false
    }
}
