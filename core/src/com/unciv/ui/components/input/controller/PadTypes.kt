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
 *  Triggers can arrive either as buttons (Android) or as axes (desktop); either way they end up as
 *  [PadButton.LT] / [PadButton.RT] presses, using [StickMath.triggerPressed] for the axis case.
 */
class PadState {
    private val pressed = BooleanArray(PadButton.entries.size)
    private val axes = FloatArray(PadAxis.entries.size)

    fun isPressed(button: PadButton) = pressed[button.ordinal]
    fun axis(axis: PadAxis) = axes[axis.ordinal]

    fun apply(event: PadEvent) {
        when (event) {
            is PadEvent.ButtonDown -> if (event.button != null) pressed[event.button.ordinal] = true
            is PadEvent.ButtonUp -> if (event.button != null) pressed[event.button.ordinal] = false
            is PadEvent.AxisMoved -> applyAxis(event)
            is PadEvent.Connected -> {}
            is PadEvent.Disconnected -> clear()
        }
    }

    private fun applyAxis(event: PadEvent.AxisMoved) {
        if (event.axis == null) return
        axes[event.axis.ordinal] = event.value
        val trigger = when (event.axis) {
            PadAxis.LeftTrigger -> PadButton.LT
            PadAxis.RightTrigger -> PadButton.RT
            else -> return
        }
        pressed[trigger.ordinal] = StickMath.triggerPressed(event.value, pressed[trigger.ordinal])
    }

    fun clear() {
        pressed.fill(false)
        axes.fill(0f)
    }
}
