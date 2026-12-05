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

    /** Map mode: the world screen with no popup open. The d-pad does nothing yet (Phase 4 moves it into the HUD). */
    val map: Map<PadButton, NavAction> = mapOf(
        PadButton.A to NavAction.Confirm,
        PadButton.X to NavAction.MoveHere,
        PadButton.B to NavAction.Cancel,
        PadButton.Y to NavAction.UnitActions,
        PadButton.Start to NavAction.Primary,
        PadButton.View to NavAction.Menu,
        PadButton.LB to NavAction.PrevUnit,
        PadButton.RB to NavAction.NextUnit,
        PadButton.LT to NavAction.ZoomOut,
        PadButton.RT to NavAction.ZoomIn,
        PadButton.R3 to NavAction.Recenter,
        PadButton.L3 to NavAction.TogglePointer,
    )

    /**
     *  Focus mode in the HUD (the unit action bar, Y on the map): Y goes back to the map like B.
     *  Buttons not listed here leave Focus mode and act as in [map].
     */
    val focus: Map<PadButton, NavAction> = mapOf(
        PadButton.A to NavAction.Confirm,
        PadButton.X to NavAction.Secondary,
        PadButton.B to NavAction.Cancel,
        PadButton.Y to NavAction.Cancel,
        PadButton.DpadUp to NavAction.Up,
        PadButton.DpadDown to NavAction.Down,
        PadButton.DpadLeft to NavAction.Left,
        PadButton.DpadRight to NavAction.Right,
        PadButton.L3 to NavAction.TogglePointer,
    )

    /**
     *  Focus mode inside a popup. B is Back (closes the popup through its own Back handling, after closing an open
     *  dropdown or ending text editing); LT/RT page the popup's scroll pane. Unlisted buttons do nothing.
     */
    val popupFocus: Map<PadButton, NavAction> = mapOf(
        PadButton.A to NavAction.Confirm,
        PadButton.X to NavAction.Secondary,
        PadButton.B to NavAction.Cancel,
        PadButton.DpadUp to NavAction.Up,
        PadButton.DpadDown to NavAction.Down,
        PadButton.DpadLeft to NavAction.Left,
        PadButton.DpadRight to NavAction.Right,
        PadButton.LT to NavAction.PageUp,
        PadButton.RT to NavAction.PageDown,
        PadButton.L3 to NavAction.TogglePointer,
    )
}
