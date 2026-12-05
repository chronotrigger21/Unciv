package com.unciv.models.metadata

/** Gamepad settings, stored inside [GameSettings.controller]. See docs/controller/DESIGN.md, "Settings". */
class ControllerSettings {
    /** Read once at startup: when off, the gamepad library is never initialized. */
    var enabled = true
}
