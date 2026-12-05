package com.unciv.ui.components.input.controller

/**
 *  Press-and-hold timing for buttons whose action must not happen by accident, like Start ending the turn.
 *  [update] returns true exactly once, when the button has been held for the whole duration.
 *  Pure logic with no Gdx state, so it can be unit-tested.
 */
class HoldTimer {
    var isHolding = false
        private set
    private var elapsed = 0f
    private var duration = 0f

    /** 0 when not holding, rising to 1 when the hold completes. */
    val progress: Float
        get() = if (!isHolding || duration <= 0f) 0f else (elapsed / duration).coerceAtMost(1f)

    fun start(seconds: Float) {
        isHolding = true
        elapsed = 0f
        duration = seconds
    }

    fun cancel() {
        isHolding = false
    }

    fun update(delta: Float): Boolean {
        if (!isHolding) return false
        elapsed += delta
        if (elapsed < duration) return false
        isHolding = false
        return true
    }
}
