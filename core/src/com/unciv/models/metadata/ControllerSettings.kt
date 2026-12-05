package com.unciv.models.metadata

/** Gamepad settings, stored inside [GameSettings.controller]. See docs/controller/DESIGN.md, "Settings". */
class ControllerSettings {
    /** Read once at startup: when off, the gamepad library is never initialized. */
    var enabled = true

    /** Radial stick deadzone, 0..1. No UI yet (Phase 5). */
    var deadzone = 0.25f

    /** Virtual pointer speed multiplier; 1 crosses the screen's short side in a second at full deflection. No UI yet. */
    var pointerSpeed = 1f
}
