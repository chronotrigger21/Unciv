package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle

/**
 *  Small pure helpers for Focus mode, unit-tested: default focus, re-finding focus, page scrolling and slider steps.
 *  See docs/controller/DESIGN.md, "Focus navigator".
 */
object FocusMath {
    /**
     *  Default-focus ranks, lowest wins: a popup's Confirm-bound button, then its RETURN (OK) button, then any button,
     *  then anything else, and destructive buttons last.
     */
    const val RANK_CONFIRM = 0
    const val RANK_RETURN = 1
    const val RANK_BUTTON = 2
    const val RANK_OTHER = 3
    /** A destructive (red) button: only when there's nothing else. */
    const val RANK_NEGATIVE = 4

    /** Index of the lowest rank (the first one on a tie, i.e. reading order), or -1 for an empty list. */
    fun defaultIndex(ranks: List<Int>): Int {
        var best = -1
        for ((index, rank) in ranks.withIndex())
            if (best < 0 || rank < ranks[best]) best = index
        return best
    }

    /** Index of the center in [xs], [ys] nearest to ([x], [y]), or -1 for empty lists. */
    fun nearestIndex(xs: List<Float>, ys: List<Float>, x: Float, y: Float): Int {
        var best = -1
        var bestDistance = Float.MAX_VALUE
        for (index in xs.indices) {
            val dx = xs[index] - x
            val dy = ys[index] - y
            val distance = dx * dx + dy * dy
            if (distance >= bestDistance) continue
            best = index
            bestDistance = distance
        }
        return best
    }

    /** Fraction of the visible height (or width) one page scroll moves, so a little of the previous page stays visible. */
    const val PAGE_FRACTION = 0.8f

    /**
     *  The scroll amount after one page in a scroll pane whose amount runs from 0 to [max] (libGDX: 0 is the top or left),
     *  showing [viewport] units; [forward] is down or right. Null when already at that edge.
     */
    fun pageStep(current: Float, max: Float, viewport: Float, forward: Boolean): Float? {
        if (max <= 0f) return null
        if (forward && current >= max) return null
        if (!forward && current <= 0f) return null
        val step = viewport * PAGE_FRACTION
        val target = if (forward) current + step else current - step
        return target.coerceIn(0f, max)
    }

    /** The value one [step] up or down from [value], clamped to [min]..[max]. */
    fun sliderStep(value: Float, min: Float, max: Float, step: Float, increase: Boolean): Float {
        val target = if (increase) value + step else value - step
        return target.coerceIn(min, max)
    }

    /** Index of [direction]'s neighbor in a list of [size] entries (a dropdown): Up and Down step, clamped; others stay. */
    fun listStep(index: Int, size: Int, direction: NavAction): Int {
        if (size <= 0) return -1
        val target = when (direction) {
            NavAction.Up -> index - 1
            NavAction.Down -> index + 1
            else -> index
        }
        return target.coerceIn(0, size - 1)
    }

    /**
     *  The page indices LB / RB should try, in order, from the [active] page of [count]: the next ones after it ([forward])
     *  or the previous ones before it, nearest first, so disabled pages can be skipped. Never wraps. With no active page
     *  (-1), forward starts at the first page and backward at the last.
     */
    fun tabOrder(active: Int, count: Int, forward: Boolean): List<Int> {
        if (count <= 0) return emptyList()
        if (forward) return ((active + 1).coerceAtLeast(0) until count).toList()
        val start = if (active < 0) count - 1 else active - 1
        return (start downTo 0).toList()
    }

    /**
     *  Up / Down from a popup's text field into a row of buttons: of the candidates in [best]'s row (overlapping it
     *  vertically) that [isThatWay] accepts, the one with the lowest default rank ([ranks]), else [best] (also on a tie).
     *  Down from the city rename field landed on Close, a little nearer than OK.
     */
    fun preferDefaultInRow(best: Int, rects: List<Rectangle>, ranks: List<Int>, isThatWay: (Int) -> Boolean): Int {
        if (best < 0) return best
        val row = rects[best]
        var chosen = best
        for (index in rects.indices) {
            if (index == best || ranks[index] >= ranks[chosen]) continue
            val rect = rects[index]
            if (rect.y >= row.y + row.height || row.y >= rect.y + rect.height) continue
            if (!isThatWay(index)) continue
            chosen = index
        }
        return chosen
    }
}
