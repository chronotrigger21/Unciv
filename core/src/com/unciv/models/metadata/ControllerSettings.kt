package com.unciv.models.metadata

/** Gamepad settings, stored inside [GameSettings.controller]. See docs/controller/DESIGN.md, "Settings". */
class ControllerSettings {
    /** Read once at startup: when off, the gamepad library is never initialized. */
    var enabled = true

    /** Radial stick deadzone, 0..1. No UI yet (Phase 5). */
    var deadzone = 0.25f

    /** Virtual pointer speed multiplier; 1 crosses the screen's short side in a second at full deflection. No UI yet. */
    var pointerSpeed = 1f

    /** Map cursor speed multiplier; 1 crosses about 6 hexes a second at full deflection, at any zoom. No UI yet. */
    var mapCursorSpeed = 1f

    /** Held d-pad or stick in Focus mode: first repeat after this many seconds, then one step per [repeatInterval]. */
    var repeatDelay = 0.35f
    var repeatInterval = 0.09f

    /** How long Start must be held to end the turn (other Next Turn button actions need a plain press); 0 = plain press. */
    var endTurnHoldSeconds = 0.5f
}
