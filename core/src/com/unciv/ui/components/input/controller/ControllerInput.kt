package com.unciv.ui.components.input.controller

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.utils.TimeUtils
import com.unciv.UncivGame
import com.unciv.models.metadata.ControllerSettings
import com.unciv.ui.components.input.KeyShortcutListener
import com.unciv.ui.components.input.KeyboardBinding
import com.unciv.ui.popups.activePopup
import com.unciv.ui.screens.worldscreen.WorldScreen

/**
 *  Entry point of the controller layer: receives [PadEvent]s from the backend and processes them once per frame.
 *
 *  Phase 1: everything goes to Pointer mode ([VirtualPointer]); on the world screen Start, View, LB/RB and LT/RT
 *  also fire their keyboard bindings (Start needs a short hold when it would end the turn). Later phases add Map and Focus modes.
 *  This object must never reference [GamepadBackend]: it is reachable from the web build through `UncivStage`.
 */
object ControllerInput {
    /** The [com.badlogic.gdx.Application] the backend registered with, or null if controller support isn't running. */
    internal var startedFor: Any? = null
    val isStarted get() = startedFor != null

    val state = PadState()
    val pointer = VirtualPointer(PointerScrollFocus::scrolledAt)

    /** Start held while the Next Turn button would end the turn; [ControllerOverlay] draws its progress on [holdTarget]. */
    val startHold = HoldTimer()
    var holdTarget: Actor? = null
        private set

    /** True while the controller layer is sending synthesized input, so [onStagePointerInput] can tell it from real input. */
    var isSynthesizing = false
        private set

    /** Toggled from the Debug options page; drawn by [ControllerOverlay]. Not persisted. */
    var showDebugOverlay = false

    // Debug info, also the start of active-device tracking: the controller that sent the latest input is the active one.
    private val connected = ArrayList<String>()
    val connectedDevices: List<String> get() = connected
    var activeDevice: String? = null
        private set
    var lastEvent: PadEvent? = null
        private set
    /** Last [PadEvent.AxisMoved] whose axis we don't use, so unexpected axes show up in the overlay. */
    var lastUnknownAxis: PadEvent.AxisMoved? = null
        private set
    var lastInputMillis = 0L
        private set

    private val queue = ArrayDeque<PadEvent>()
    /** Every stage calls [tick] from its act(); only the first call per frame does anything. */
    private var lastTickFrame = -1L

    /** Called by the backend. Both current backends call this on the GL thread, but it is safe from any thread. */
    fun post(event: PadEvent) {
        synchronized(queue) { queue.addLast(event) }
    }

    /** Called once per frame from `UncivStage.act()`, on the GL thread. */
    fun tick() {
        if (startedFor == null) return
        val frame = Gdx.graphics.frameId
        if (frame == lastTickFrame) return
        lastTickFrame = frame

        while (true) {
            val event = synchronized(queue) { queue.removeFirstOrNull() }
                ?: break
            handle(event)
        }
        val delta = Gdx.graphics.deltaTime.coerceAtMost(MAX_DELTA)
        updatePointer(delta)
        updateStartHold(delta)
    }

    /** Called by `UncivStage` for every touch-down and mouse move. Real ones hide the pointer until the pad is used again. */
    fun onStagePointerInput() {
        if (isSynthesizing) return
        pointer.hide()
    }

    private fun handle(event: PadEvent) {
        state.apply(event)
        when (event) {
            is PadEvent.Connected -> {
                if (event.device !in connected) connected.add(event.device)
                if (activeDevice == null) activeDevice = event.device
            }
            is PadEvent.Disconnected -> {
                connected.remove(event.device)
                if (activeDevice == event.device) activeDevice = connected.firstOrNull()
                synthesize { pointer.releaseHeld(Gdx.input.inputProcessor) }
            }
            is PadEvent.AxisMoved -> {
                if (event.axis == null) lastUnknownAxis = event
                noteInput(event)
            }
            is PadEvent.ButtonDown -> {
                noteInput(event)
                if (event.button != null) buttonDown(event.button)
            }
            is PadEvent.ButtonUp -> {
                noteInput(event)
                if (event.button != null) buttonUp(event.button)
            }
        }
    }

    private fun noteInput(event: PadEvent) {
        activeDevice = event.device
        lastEvent = event
        lastInputMillis = TimeUtils.millis()
    }

    private fun buttonDown(button: PadButton) {
        val action = ControllerLayout.pointer[button]
            ?: return
        val target = Gdx.input.inputProcessor
        when (action) {
            NavAction.Confirm -> synthesize { pointer.press(target, Input.Buttons.LEFT) }
            NavAction.Secondary -> synthesize { pointer.press(target, Input.Buttons.RIGHT) }
            NavAction.Cancel -> pressBack()
            NavAction.TogglePointer -> synthesize { pointer.toggleVisible(target) }
            NavAction.Primary -> pressStart()
            NavAction.Menu -> dispatchOnWorldMap(KeyboardBinding.Menu)
            NavAction.PrevUnit -> dispatchOnWorldMap(KeyboardBinding.PrevIdleButton)
            NavAction.NextUnit -> dispatchOnWorldMap(KeyboardBinding.NextIdleButton)
            NavAction.ZoomIn -> dispatchOnWorldMap(KeyboardBinding.ZoomIn)
            NavAction.ZoomOut -> dispatchOnWorldMap(KeyboardBinding.ZoomOut)
            else -> {}
        }
    }

    private fun buttonUp(button: PadButton) {
        val action = ControllerLayout.pointer[button]
            ?: return
        val target = Gdx.input.inputProcessor
        when (action) {
            NavAction.Confirm -> synthesize { pointer.release(target, Input.Buttons.LEFT) }
            NavAction.Secondary -> synthesize { pointer.release(target, Input.Buttons.RIGHT) }
            NavAction.Primary -> startHold.cancel()
            else -> {}
        }
    }

    private fun updatePointer(delta: Float) {
        val settings = UncivGame.Current.settings.controller
        synthesize {
            pointer.update(Gdx.input.inputProcessor, state, delta, Gdx.graphics.width, Gdx.graphics.height,
                settings.deadzone, settings.pointerSpeed)
        }
    }

    /** B: a Back key press. Every popup and screen already handles Back (and ESC, which KeyShortcutListener treats alike). */
    private fun pressBack() {
        val target = Gdx.input.inputProcessor
            ?: return
        synthesize {
            target.keyDown(Input.Keys.BACK)
            target.keyUp(Input.Keys.BACK)
        }
    }

    /**
     *  Start presses the Next Turn button, whatever it currently shows (Next unit, Pick a tech...).
     *  When that would end the turn, Start must be held for [ControllerSettings.endTurnHoldSeconds] instead, so a
     *  stray press can't end it ([updateStartHold] fires it).
     */
    private fun pressStart() {
        val screen = worldMapScreen()
            ?: return
        val holdSeconds = UncivGame.Current.settings.controller.endTurnHoldSeconds
        if (holdSeconds <= 0f || !screen.nextTurnButton.isNextTurnAction()) {
            dispatch(screen, KeyboardBinding.NextTurn)
            return
        }
        holdTarget = screen.nextTurnButton
        startHold.start(holdSeconds)
    }

    private fun updateStartHold(delta: Float) {
        if (!startHold.isHolding) return
        val screen = worldMapScreen()
        if (screen == null || screen.nextTurnButton !== holdTarget) {
            startHold.cancel() // a popup opened, the screen changed or input got disabled
            return
        }
        if (startHold.update(delta)) dispatch(screen, KeyboardBinding.NextTurn)
    }

    /**
     *  Fires [binding] as if its key had been pressed, but only on the world screen with no popup open:
     *  elsewhere the same key may mean something else (Next Turn's default key N starts a new game on the main menu).
     */
    private fun dispatchOnWorldMap(binding: KeyboardBinding) {
        val screen = worldMapScreen()
            ?: return
        dispatch(screen, binding)
    }

    /** The world screen, if it's showing with no popup open and input enabled; null otherwise. */
    private fun worldMapScreen(): WorldScreen? {
        val screen = UncivGame.Current.screen
        if (screen !is WorldScreen) return null
        if (screen.activePopup != null) return null
        if (Gdx.input.inputProcessor !== screen.stage) return null // input disabled, e.g. during the AI's turn
        return screen
    }

    private fun dispatch(screen: WorldScreen, binding: KeyboardBinding) {
        for (listener in screen.stage.root.listeners) {
            if (listener !is KeyShortcutListener) continue
            synthesize { listener.dispatch(binding) }
            return
        }
    }

    private inline fun synthesize(action: () -> Unit) {
        isSynthesizing = true
        try {
            action()
        } finally {
            isSynthesizing = false
        }
    }

    /** Longest frame time the pointer moves for, so a stall doesn't fling it across the screen. */
    private const val MAX_DELTA = 0.1f
}
