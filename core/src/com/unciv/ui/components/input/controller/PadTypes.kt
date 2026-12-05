package com.unciv.ui.components.input.controller

/**
 *  Physical gamepad inputs, named by Xbox *position*: [A] is the bottom face button, [B] right, [X] left, [Y] top,
 *  whatever letters the pad prints on them.
 *
 *  These types deliberately import nothing from gdx-controllers, so code using them stays safe for the web build.
 */
enum class PadButton {
    A, B, X, Y,
    LB, RB, LT, RT,
    View, Start,
    L3, R3,
    DpadUp, DpadDown, DpadLeft, DpadRight,
}

enum class PadAxis {
    LeftX, LeftY, RightX, RightY,
    LeftTrigger, RightTrigger,
}

/** One input from the backend. [device] is the controller's display name. */
sealed class PadEvent(val device: String) {
    class Connected(device: String) : PadEvent(device)
    class Disconnected(device: String) : PadEvent(device)

    /** [button] is null when the backend doesn't know what [rawCode] means; the raw code is kept for the debug overlay. */
    class ButtonDown(device: String, val button: PadButton?, val rawCode: Int) : PadEvent(device)
    class ButtonUp(device: String, val button: PadButton?, val rawCode: Int) : PadEvent(device)

    /** [axis] is null for axes we don't use; [rawAxis] is the backend's axis index. */
    class AxisMoved(device: String, val axis: PadAxis?, val rawAxis: Int, val value: Float) : PadEvent(device)
}

/**
 *  Current state of the gamepad, built from [PadEvent]s.
 *
 *  Triggers arrive as axes (desktop, and Android through `AndroidControllerStarter`'s trigger listener) and on Android
 *  also as the library's own L2/R2 button events. Either way they end up as [PadButton.LT] / [PadButton.RT] presses,
 *  using [StickMath.triggerPressed] for the axis case.
 */
class PadState {
    private val pressed = BooleanArray(PadButton.entries.size)
    private val axes = FloatArray(PadAxis.entries.size)

    fun isPressed(button: PadButton) = pressed[button.ordinal]
    fun axis(axis: PadAxis) = axes[axis.ordinal]

    /**
     *  Updates the state from [event]. Returns the trigger button ([PadButton.LT] or [PadButton.RT]) if [event] is a
     *  trigger axis that just crossed the press or release threshold, so the caller can treat it as a button press
     *  or release ([isPressed] tells which); null otherwise.
     */
    fun apply(event: PadEvent): PadButton? {
        when (event) {
            is PadEvent.ButtonDown -> if (event.button != null) pressed[event.button.ordinal] = true
            is PadEvent.ButtonUp -> if (event.button != null) pressed[event.button.ordinal] = false
            is PadEvent.AxisMoved -> return applyAxis(event)
            is PadEvent.Connected -> {}
            is PadEvent.Disconnected -> clear()
        }
        return null
    }

    private fun applyAxis(event: PadEvent.AxisMoved): PadButton? {
        if (event.axis == null) return null
        axes[event.axis.ordinal] = event.value
        val trigger = when (event.axis) {
            PadAxis.LeftTrigger -> PadButton.LT
            PadAxis.RightTrigger -> PadButton.RT
            else -> return null
        }
        val wasPressed = pressed[trigger.ordinal]
        val isNowPressed = StickMath.triggerPressed(event.value, wasPressed)
        if (isNowPressed == wasPressed) return null
        pressed[trigger.ordinal] = isNowPressed
        return trigger
    }

    fun clear() {
        pressed.fill(false)
        axes.fill(0f)
    }
}
