package com.unciv.ui.components.input.controller

/**
 *  What the player means by a button press, independent of which button it was.
 *  [ControllerLayout] maps [PadButton]s to these per mode; the modes act on them.
 *  See docs/controller/DESIGN.md, "Nav actions and layouts".
 */
enum class NavAction {
    Up, Down, Left, Right,
    /** A: tap / left click / activate */
    Confirm,
    /** B: back, close, deselect */
    Cancel,
    /** X: right click / long press */
    Secondary,
    /** Y: tooltip or description (Focus mode) */
    Info,
    PrevTab, NextTab,
    PageUp, PageDown,
    /** Start: the screen's main button (Next Turn on the world screen) */
    Primary,
    /** View: the game menu */
    Menu,
    /** L3 */
    TogglePointer,
    /** R3 */
    Recenter,
    PrevUnit, NextUnit,
    ZoomIn, ZoomOut,
    /** Y on the map: jump to the unit action bar */
    UnitActions,
    /** X on the map: move or attack with the selected unit */
    MoveHere,
    CityTiles,
}
