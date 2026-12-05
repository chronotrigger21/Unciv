package com.unciv.ui.components.input.controller

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

/** Pure analog-input math, kept free of GL and libGDX state so it can be unit-tested. */
object StickMath {
    const val DEFAULT_DEADZONE = 0.25f
    const val TRIGGER_PRESS = 0.5f
    const val TRIGGER_RELEASE = 0.35f

    /**
     *  Factor to multiply a raw stick vector ([x], [y]) by, applying a radial [deadzone] and a squared response curve.
     *
     *  - Inside the deadzone (measured on the vector's length, not per axis) the result is 0.
     *  - Just outside it the output starts at 0 rather than jumping to [deadzone].
     *  - Lengths above 1 (square stick gates report up to about 1.41 on diagonals) are clamped to 1.
     *  - The direction is preserved; the output length is ((len - deadzone) / (1 - deadzone))², at most 1.
     */
    fun stickScale(x: Float, y: Float, deadzone: Float = DEFAULT_DEADZONE): Float {
        val length = sqrt(x * x + y * y)
        if (length <= deadzone || length == 0f) return 0f
        val normalized = (min(length, 1f) - deadzone) / (1f - deadzone)
        return normalized * normalized / length
    }

    const val DIRECTION_PRESS = 0.5f
    const val DIRECTION_RELEASE = 0.4f

    /**
     *  A stick used as a d-pad: the direction of its dominant axis once it is pushed past [DIRECTION_PRESS], held until
     *  it drops below [DIRECTION_RELEASE]. Near a diagonal the [previous] direction is kept unless the other axis is
     *  clearly larger, so it doesn't flicker. Raw values, y positive = down; returns Up/Down/Left/Right or null.
     */
    fun stickDirection(x: Float, y: Float, previous: NavAction?): NavAction? {
        val length = sqrt(x * x + y * y)
        val threshold = if (previous == null) DIRECTION_PRESS else DIRECTION_RELEASE
        if (length < threshold) return null
        val horizontal = if (x < 0f) NavAction.Left else NavAction.Right
        val vertical = if (y < 0f) NavAction.Up else NavAction.Down
        val ax = abs(x)
        val ay = abs(y)
        if (previous == horizontal && ax >= ay * DIAGONAL_STICKINESS) return horizontal
        if (previous == vertical && ay >= ax * DIAGONAL_STICKINESS) return vertical
        return if (ax > ay) horizontal else vertical
    }

    private const val DIAGONAL_STICKINESS = 0.75f

    /** Hysteresis for analog triggers used as buttons: press at [TRIGGER_PRESS], release below [TRIGGER_RELEASE]. */
    fun triggerPressed(value: Float, wasPressed: Boolean): Boolean =
        if (wasPressed) value > TRIGGER_RELEASE else value >= TRIGGER_PRESS
}
