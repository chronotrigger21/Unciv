package com.unciv.app

import android.util.SparseArray
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import com.badlogic.gdx.Gdx
import com.badlogic.gdx.backends.android.AndroidInput
import com.badlogic.gdx.controllers.android.AndroidControllers
import com.unciv.ui.components.input.controller.ControllerInput
import com.unciv.ui.components.input.controller.GamepadBackend
import com.unciv.ui.components.input.controller.PadAxis
import com.unciv.ui.components.input.controller.PadButton
import com.unciv.ui.components.input.controller.PadEvent
import kotlin.math.max

/**
 *  Controller fork: Android side of [com.unciv.ui.components.input.controller.ControllerSupport.starter].
 *
 *  gdx-controllers ignores d-pad key codes by default (they aren't "gamepad buttons" to Android), which would
 *  let them through to Unciv as arrow keys and pan the map. With this off, every key from a gamepad device is
 *  consumed by the library and reaches us only as a controller event. See docs/controller/DESIGN.md, "Plumbing".
 */
internal fun startAndroidControllers() {
    AndroidControllers.ignoreNoGamepadButtons = false
    // Most pads send BUTTON_SELECT for View/Select; the library's Android mapping only knows KEYCODE_BACK, which on
    // handhelds like the Odin 2 Mini is a separate Back key on the same input device - that one should act like B.
    // The library consumes that Back key (Unciv catches Back), so it only reaches Unciv through this layer.
    val extraButtons = mapOf(
        KeyEvent.KEYCODE_BUTTON_SELECT to PadButton.View,
        KeyEvent.KEYCODE_BACK to PadButton.B,
    )
    // Before the library's own listener (created by GamepadBackend.start), which consumes joystick motion events
    (Gdx.input as AndroidInput).addGenericMotionListener(TriggerAxisListener())
    GamepadBackend(extraButtons).start()
}

/**
 *  Passes the analog triggers to [ControllerInput] as [PadAxis.LeftTrigger] / [PadAxis.RightTrigger] axis values;
 *  `PadState` turns them into LT/RT presses with its own thresholds.
 *
 *  gdx-controllers 2.2.4 takes `AXIS_LTRIGGER` / `AXIS_RTRIGGER` out of its axis events and reports them only as
 *  L2/R2 button presses at exactly full travel (1.0) and releases at exactly 0.0, so a pull that stops short, as a
 *  finger on the Odin 2 Mini's triggers usually does, did nothing. Some pads report `BRAKE` / `GAS` instead, so the
 *  larger of each pair is used. The library's own L2/R2 events still arrive; `ControllerInput` ignores a press for a
 *  trigger that is already down. Only observes: returns false so the library still gets every event.
 */
private class TriggerAxisListener : View.OnGenericMotionListener {
    /** Last values sent per input device id: left, right. */
    private val lastValues = SparseArray<FloatArray>()

    override fun onGenericMotion(view: View?, event: MotionEvent): Boolean {
        if (!event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return false
        if (event.action != MotionEvent.ACTION_MOVE) return false
        val device = event.device
            ?: return false
        var last = lastValues.get(device.id)
        if (last == null) {
            last = FloatArray(2)
            lastValues.put(device.id, last)
        }
        val left = max(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
        val right = max(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
        if (left != last[0]) {
            last[0] = left
            ControllerInput.post(PadEvent.AxisMoved(device.name, PadAxis.LeftTrigger, MotionEvent.AXIS_LTRIGGER, left))
        }
        if (right != last[1]) {
            last[1] = right
            ControllerInput.post(PadEvent.AxisMoved(device.name, PadAxis.RightTrigger, MotionEvent.AXIS_RTRIGGER, right))
        }
        return false
    }
}
