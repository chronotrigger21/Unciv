package com.unciv.ui.components.input.controller

/**
 *  Button-to-action tables, one per mode, matching the tables in docs/controller/DESIGN.md, "Target experience".
 *  Kept as plain data so rebinding can be added later without touching the modes.
 */
object ControllerLayout {
    /** Pointer mode. Start, View, LB/RB and LT/RT only do something on the world screen with no popup open. */
    val pointer: Map<PadButton, NavAction> = mapOf(
        PadButton.A to NavAction.Confirm,
        PadButton.X to NavAction.Secondary,
        PadButton.B to NavAction.Cancel,
        PadButton.Start to NavAction.Primary,
        PadButton.View to NavAction.Menu,
        PadButton.LB to NavAction.PrevUnit,
        PadButton.RB to NavAction.NextUnit,
        PadButton.LT to NavAction.ZoomOut,
        PadButton.RT to NavAction.ZoomIn,
        PadButton.L3 to NavAction.TogglePointer,
    )
}
