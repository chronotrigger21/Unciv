package com.unciv.app

import android.view.KeyEvent
import com.badlogic.gdx.controllers.android.AndroidControllers
import com.unciv.ui.components.input.controller.GamepadBackend
import com.unciv.ui.components.input.controller.PadButton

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
    GamepadBackend(extraButtons).start()
}
