package com.unciv.ui.components.input.controller

import java.lang.ref.WeakReference

enum class ControllerMode { Map, Focus, Pointer }

/**
 *  Works out which mode the controller is in. See docs/controller/DESIGN.md, "Mode controller".
 *
 *  The mode is derived from the game every frame rather than kept on a stack that screens and popups would have to
 *  update, so it needs no hooks and can't fall out of sync. Phase 2 is the minimal version:
 *  - World screen with no popup open: Map mode, or Focus mode while the player is in the unit action bar (Y).
 *  - Anything else (popups, other screens): Pointer mode.
 *  - L3 forces Pointer mode until it's pressed again or the context (screen or popup) changes.
 *
 *  Pure logic: [ControllerInput] passes the screen and popup instances and whether Focus is active.
 */
class ModeController {
    var mode = ControllerMode.Pointer
        private set
    var isPointerForced = false
        private set
    /** True during the [update] call in which the screen or popup changed. */
    var contextChanged = false
        private set

    // Weak, so a disposed screen or popup isn't kept alive just because it was the last context
    private var screenRef: WeakReference<Any>? = null
    private var popupRef: WeakReference<Any>? = null

    /** Call once per frame before handling input. Returns the current mode. */
    fun update(screen: Any?, popup: Any?, isWorldScreen: Boolean, isFocusActive: Boolean): ControllerMode {
        contextChanged = screen !== screenRef?.get() || popup !== popupRef?.get()
        if (contextChanged) {
            screenRef = if (screen == null) null else WeakReference(screen)
            popupRef = if (popup == null) null else WeakReference(popup)
            isPointerForced = false
        }
        mode = pick(isWorldScreen, popup != null, isPointerForced, isFocusActive)
        return mode
    }

    /** L3 in Map or Focus mode. */
    fun forcePointer() {
        isPointerForced = true
        mode = ControllerMode.Pointer
    }

    /** L3 in a forced Pointer mode; the next [update] picks the context's own mode again. */
    fun releasePointer() {
        isPointerForced = false
    }

    companion object {
        fun pick(isWorldScreen: Boolean, hasPopup: Boolean, isPointerForced: Boolean, isFocusActive: Boolean): ControllerMode {
            if (isPointerForced) return ControllerMode.Pointer
            if (!isWorldScreen || hasPopup) return ControllerMode.Pointer
            if (isFocusActive) return ControllerMode.Focus
            return ControllerMode.Map
        }
    }
}
