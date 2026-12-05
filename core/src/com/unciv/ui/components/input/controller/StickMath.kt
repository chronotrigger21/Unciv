package com.unciv.ui.components.input.controller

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

    /** Hysteresis for analog triggers used as buttons: press at [TRIGGER_PRESS], release below [TRIGGER_RELEASE]. */
    fun triggerPressed(value: Float, wasPressed: Boolean): Boolean =
        if (wasPressed) value > TRIGGER_RELEASE else value >= TRIGGER_PRESS
}
