package com.unciv.ui.components.input.controller

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.utils.TimeUtils
import com.unciv.UncivGame
import com.unciv.models.metadata.ControllerSettings
import com.unciv.ui.components.input.ActivationTypes
import com.unciv.ui.components.input.KeyShortcutListener
import com.unciv.ui.components.input.activate
import com.unciv.ui.components.input.KeyboardBinding
import com.unciv.ui.components.tilegroups.TileGroup
import com.unciv.ui.popups.Popup
import com.unciv.ui.popups.options.OptionsPopup
import com.unciv.ui.popups.activePopup
import com.unciv.ui.screens.basescreen.BaseScreen
import com.unciv.ui.screens.cityscreen.CityScreen
import com.unciv.ui.screens.worldscreen.WorldScreen
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 *  Entry point of the controller layer: receives [PadEvent]s from the backend and processes them once per frame.
 *
 *  [ModeController] picks the mode every frame (Focus in popups and on screens with focus support, Map on the world
 *  screen with no popup or Focus while in its HUD, Pointer everywhere else, L3 to force Pointer) and input is routed to it:
 *  [MapCursor] (Map), [FocusNavigator] (Focus) or [VirtualPointer] (Pointer). On the world screen Start, View, LB/RB and
 *  LT/RT fire their keyboard bindings in every mode (Start needs a short hold when it would end the turn).
 *  This object must never reference [GamepadBackend]: it is reachable from the web build through `UncivStage`.
 */
object ControllerInput {
    /** The [com.badlogic.gdx.Application] the backend registered with, or null if controller support isn't running. */
    internal var startedFor: Any? = null
    val isStarted get() = startedFor != null

    val state = PadState()
    val pointer = VirtualPointer(PointerScrollFocus::scrolledAt)
    val modes = ModeController()
    val mapCursor = MapCursor()
    /** The map cursor on the City screen's tiles (Y from its panels); separate, so the world map's cursor keeps its place. */
    val cityCursor = MapCursor()
    /** The cursor of the map on the current screen: [cityCursor] on the City screen, else [mapCursor]. */
    val activeMapCursor: MapCursor get() = if (UncivGame.Current.screen is CityScreen) cityCursor else mapCursor
    val focus = FocusNavigator()
    val mode get() = modes.mode

    /** Start held on the world screen (to end the turn, or for the Next Turn menu); [ControllerOverlay] draws its progress on [holdTarget]. */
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

    /**
     *  True from the pad's last button press (or a firm stick push) until real touch or mouse input: the pad is the
     *  device in use, so [ButtonPrompts] are shown.
     */
    var isPadInUse = false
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

        updateMode()
        while (true) {
            val event = synchronized(queue) { queue.removeFirstOrNull() }
                ?: break
            handle(event)
        }
        val delta = Gdx.graphics.deltaTime.coerceAtMost(MAX_DELTA)
        when (modes.mode) {
            ControllerMode.Pointer -> updatePointer(delta)
            ControllerMode.Map -> updateMapCursor(delta)
            ControllerMode.Focus -> updateFocus(delta)
        }
        updateStartHold(delta)
    }

    /** Called by `UncivStage` for every touch-down and mouse move. Real ones hide the pointer until the pad is used again. */
    fun onStagePointerInput() {
        if (isSynthesizing) return
        isPadInUse = false
        pointer.hide()
        mapCursor.hide()
        cityCursor.hide()
        focus.onRealInput()
    }

    /** Re-reads the context (screen, popup) and handles a mode change. Cheap; called every tick and after each button. */
    private fun updateMode() {
        val old = modes.mode
        val screen = UncivGame.Current.screen
        val popup = screen?.activePopup
        val leaving = modes.context
        // The City screen's tiles stay in use while popups come and go and when buying a tile reopens the screen
        if (screen !is CityScreen) inCityTiles = false
        modes.update(screen, popup, hasMap(screen), focus.isActive)
        if (modes.contextChanged) {
            switchFocusContext(leaving, screen, popup)
            modes.update(screen, popup, hasMap(screen), focus.isActive)
        }
        if (modes.mode != old) onModeChanged(old, modes.mode)
    }

    private fun hasMap(screen: BaseScreen?): Boolean = screen is WorldScreen || (screen is CityScreen && inCityTiles)

    /** True while the City screen's map cursor is in use (Map mode there); see [enterCityTiles]. */
    private var inCityTiles = false

    /**
     *  The screen or popup changed: remember where focus was in the context being left, then focus the new one, restoring
     *  its remembered focus if it has one. A popup gets its default focus, and so does any other screen unless it is
     *  [FocusHints.isPointerOnly]; the world screen returns to the HUD only if that's where focus was, otherwise to the
     *  map cursor, which never moved.
     */
    private fun switchFocusContext(leaving: Any?, screen: BaseScreen?, popup: Popup?) {
        if (leaving != null) rememberFocus(leaving)
        focus.close()
        modes.memory.prune { it is Popup && it.stage == null }
        val context: Any = popup ?: screen
            ?: return
        val saved = modes.memory.recall(context)
        if (popup != null) {
            if (saved == null) focus.open(popup, FocusScope.Popup, context = popup)
            else focus.open(popup, FocusScope.Popup, saved.actor as? Actor, saved.centerX, saved.centerY, context = popup)
            return
        }
        if (screen == null) return
        if (screen !is WorldScreen) {
            openScreenFocus(screen, saved)
            return
        }
        val container = saved?.container as? Group
            ?: return
        if (container.stage == null || !FocusCandidates.isShown(container)) return
        // The whole HUD (d-pad from the map) or just the unit action bar (Y)
        val wholeHud = container === screen.stage.root
        focus.open(container, FocusScope.Hud, saved.actor as? Actor, saved.centerX, saved.centerY, context = screen,
            excluded = if (wholeHud) screen.mapHolder else null, exitsToMap = wholeHud)
    }

    /** Remembers where focus is in [context] (a screen or popup being left), so coming back puts it there again. */
    private fun rememberFocus(context: Any) {
        val container = focus.container
        val focused = focus.focused
        if (context is OptionsPopup) OptionsFocus.left(context, focus.candidates, focused)
        // A closed popup never comes back (a reopened one is a new instance): nothing to remember for it
        if (container == null || (context is Popup && context.stage == null)) {
            // On the City screen's tiles focus is already closed: keep what was remembered when they were entered
            if (!(context is CityScreen && inCityTiles)) modes.memory.forget(context)
            return
        }
        // A focused widget already off the stage (the New Game screen rebuilds a player's row as the nation
        // picker opens) has no stage position any more: use where it last was.
        if (focused == null) rect.set(Float.NaN, Float.NaN, 0f, 0f)
        else if (focused.stage == null) rect.set(focus.lastCenterX, focus.lastCenterY, 0f, 0f)
        else FocusNavigator.stageBounds(focused, rect)
        modes.memory.remember(context, container, focused, rect.x + rect.width / 2, rect.y + rect.height / 2)
        if (context is CityScreen) lastCityFocus.set(rect.x + rect.width / 2, rect.y + rect.height / 2)
    }

    /** Focus on a screen other than the world map: its remembered focus ([saved]) or its default. */
    private fun openScreenFocus(screen: BaseScreen, saved: FocusMemory.Entry?) {
        if (FocusHints.isPointerOnly(screen)) return
        if (screen is CityScreen && inCityTiles) return // Map mode on its tiles
        // Each city opens a new CityScreen, so it starts on its default (the queue). With
        // ControllerDecisions.CITY_STARTS_ON_QUEUE off, it starts where focus was in the last City screen instead.
        if (saved == null && screen is CityScreen && !ControllerDecisions.CITY_STARTS_ON_QUEUE && !lastCityFocus.x.isNaN())
            focus.open(screen.stage.root, FocusScope.Screen, null, lastCityFocus.x, lastCityFocus.y, context = screen)
        else if (saved == null) focus.open(screen.stage.root, FocusScope.Screen, context = screen)
        else focus.open(screen.stage.root, FocusScope.Screen, saved.actor as? Actor, saved.centerX, saved.centerY, context = screen)
    }

    private fun onModeChanged(old: ControllerMode, new: ControllerMode) {
        if (old == ControllerMode.Pointer) {
            synthesize { pointer.releaseHeld(Gdx.input.inputProcessor) }
            pointer.hide()
        }
        // Focus stays open under a forced Pointer mode, so L3 returns to it; back on the map it has no business
        if (new == ControllerMode.Map) focus.close()
        // Leaving the map hides its highlight, but the cursor stays "in use", so A works right away when it's back.
        // In the world screen's HUD it stays visible: that's where B or the d-pad returns to.
        if (new == ControllerMode.Pointer || (new == ControllerMode.Focus && focus.scope != FocusScope.Hud)) mapCursor.suspend()
        if (new != ControllerMode.Map) cityCursor.suspend()
    }

    private fun handle(event: PadEvent) {
        // A trigger can be pressed twice over on Android: by its axis (our threshold) and by the library's own L2/R2
        // button event (which only fires at exactly full travel). Only the first one counts; see PadState.
        val button = buttonOf(event)
        val wasPressed = button != null && state.isPressed(button)
        val triggerEdge = state.apply(event)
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
                if (triggerEdge == null) return
                if (state.isPressed(triggerEdge)) buttonDown(triggerEdge)
                else buttonUp(triggerEdge)
            }
            is PadEvent.ButtonDown -> {
                noteInput(event)
                if (event.button != null && !wasPressed) buttonDown(event.button)
            }
            is PadEvent.ButtonUp -> {
                noteInput(event)
                if (event.button != null && wasPressed) buttonUp(event.button)
            }
        }
    }

    private fun buttonOf(event: PadEvent): PadButton? = when (event) {
        is PadEvent.ButtonDown -> event.button
        is PadEvent.ButtonUp -> event.button
        else -> null
    }

    private fun noteInput(event: PadEvent) {
        if (event !is PadEvent.AxisMoved || abs(event.value) >= PAD_IN_USE_AXIS) isPadInUse = true
        activeDevice = event.device
        lastEvent = event
        lastInputMillis = TimeUtils.millis()
    }

    private fun buttonDown(button: PadButton) {
        when (modes.mode) {
            ControllerMode.Pointer -> pointerButtonDown(button)
            ControllerMode.Map -> mapButtonDown(button)
            ControllerMode.Focus -> focusButtonDown(button)
        }
        updateMode()
    }

    private fun pointerButtonDown(button: PadButton) {
        val action = ControllerLayout.pointer[button]
            ?: return
        val target = Gdx.input.inputProcessor
        when (action) {
            NavAction.Confirm -> synthesize { pointer.press(target, Input.Buttons.LEFT) }
            NavAction.Secondary -> synthesize { pointer.press(target, Input.Buttons.RIGHT) }
            NavAction.Cancel -> pressBack()
            NavAction.TogglePointer -> {
                if (modes.isPointerForced) modes.releasePointer() // back to Map mode on the world screen
                else synthesize { pointer.toggleVisible(target) }
            }
            else -> worldScreenButton(action)
        }
    }

    private fun mapButtonDown(button: PadButton) {
        val cityScreen = UncivGame.Current.screen as? CityScreen
        if (cityScreen != null) {
            cityTilesButtonDown(cityScreen, button)
            return
        }
        val action = ControllerLayout.map[button]
            ?: return
        if (action == NavAction.TogglePointer) {
            forcePointer(mapCursor.x, mapCursor.y)
            return
        }
        val screen = worldMapScreen()
            ?: return
        val map = CursorMap.of(screen)
            ?: return
        val target = Gdx.input.inputProcessor
        when (action) {
            NavAction.Confirm -> synthesize { mapCursor.tap(screen.stage, map, target, Input.Buttons.LEFT) }
            NavAction.MoveHere -> synthesize { mapCursor.tap(screen.stage, map, target, Input.Buttons.RIGHT) }
            NavAction.Cancel -> pressBack()
            NavAction.UnitActions -> focus.open(screen.unitActionsTable, FocusScope.Hud, context = screen)
            NavAction.Recenter -> {
                val unit = screen.bottomUnitTable.selectedUnit
                mapCursor.recenter(screen.stage, map, if (unit == null) null else screen.mapHolder.tileGroups[unit.getTile()])
            }
            NavAction.Up, NavAction.Down, NavAction.Left, NavAction.Right -> enterHud(screen, action)
            else -> worldScreenButton(action)
        }
    }

    /**
     *  The d-pad in Map mode: focus the HUD widget in [direction] from the map cursor (or the screen's center if the
     *  cursor was never placed). Nothing happens if there's none that way.
     */
    private fun enterHud(screen: WorldScreen, direction: NavAction) {
        val stage = screen.stage
        val placed = mapCursor.isPlaced
        val fromX = if (placed) mapCursor.x else stage.width / 2
        val fromY = if (placed) mapCursor.y else stage.height / 2
        focus.openFromMap(stage.root, screen.mapHolder, screen, fromX, fromY, direction,
            UncivGame.Current.settings.controller.repeatDelay)
    }

    /** Map mode on the City screen: the map cursor on the city's tiles; see [ControllerLayout.cityTiles]. */
    private fun cityTilesButtonDown(screen: CityScreen, button: PadButton) {
        val action = ControllerLayout.cityTiles[button]
            ?: return
        if (action == NavAction.TogglePointer) {
            forcePointer(cityCursor.x, cityCursor.y)
            return
        }
        val stage = screen.stage
        if (Gdx.input.inputProcessor !== stage) return
        val map = CursorMap.of(screen)
            ?: return
        val target = Gdx.input.inputProcessor
        when (action) {
            NavAction.Confirm -> synthesize { cityCursor.tapCityTile(stage, target, onWorkedIcon = true) }
            NavAction.Secondary -> synthesize { cityCursor.tapCityTile(stage, target, onWorkedIcon = false) }
            NavAction.Cancel -> leaveCityTiles(screen)
            NavAction.ZoomIn, NavAction.ZoomOut -> {
                cityCursor.followDuringZoom()
                if (action == NavAction.ZoomIn) map.holder.zoomIn() else map.holder.zoomOut()
            }
            NavAction.Recenter -> cityCursor.recenter(stage, map, cityCenter(screen, map))
            NavAction.Up, NavAction.Down, NavAction.Left, NavAction.Right -> {
                // Into the panels that way, as from the world map; nothing happens if there's none
                if (!focus.openFromMap(stage.root, map.holder, screen, cityCursor.x, cityCursor.y, action,
                        UncivGame.Current.settings.controller.repeatDelay, FocusScope.Screen)) return
                inCityTiles = false
            }
            else -> {}
        }
    }

    /**
     *  Y on the City screen's panels: Map mode on the city's tiles, the cursor on the selected tile (else the city
     *  center). Focus is remembered, so B or Y puts it back ([leaveCityTiles]).
     */
    private fun enterCityTiles(screen: CityScreen) {
        val map = CursorMap.of(screen)
            ?: return
        var start: TileGroup? = null
        val selected = screen.selectedTile
        if (selected != null) start = map.groupOf(selected)
        if (start == null) start = cityCenter(screen, map)
        if (start == null) return
        rememberFocus(screen)
        focus.close()
        inCityTiles = true
        cityCursor.placeOn(start, screen.stage)
    }

    private fun leaveCityTiles(screen: CityScreen) {
        inCityTiles = false
        cityCursor.suspend()
        openScreenFocus(screen, modes.memory.recall(screen))
    }

    private fun cursorMapOf(screen: BaseScreen): CursorMap? = when (screen) {
        is WorldScreen -> CursorMap.of(screen)
        is CityScreen -> CursorMap.of(screen)
        else -> null
    }

    private fun cityCenter(screen: CityScreen, map: CursorMap): TileGroup? = map.groupOf(screen.cityView.getCenterTile())

    private fun focusButtonDown(button: PadButton) {
        val inPopup = focus.scope == FocusScope.Popup
        val onScreen = focus.scope == FocusScope.Screen
        val cityScreen = if (onScreen) UncivGame.Current.screen as? CityScreen else null
        val layout = when {
            focus.scope == FocusScope.Popup -> ControllerLayout.popupFocus
            cityScreen != null -> ControllerLayout.cityScreenFocus
            onScreen -> ControllerLayout.screenFocus
            else -> ControllerLayout.focus
        }
        val action = layout[button]
        if (action == null) {
            if (inPopup || onScreen) return
            // Anything else leaves the action bar and does what it does on the map
            focus.close()
            updateMode()
            if (modes.mode == ControllerMode.Map) mapButtonDown(button)
            return
        }
        val settings = UncivGame.Current.settings.controller
        when (action) {
            NavAction.Up, NavAction.Down, NavAction.Left, NavAction.Right -> focus.press(action, settings)
            NavAction.Confirm, NavAction.Secondary -> {
                if (action == NavAction.Confirm && holdNextTurnWithA()) return
                activateFocused(action == NavAction.Secondary)
            }
            NavAction.Cancel -> {
                if (focus.cancel()) return
                if (inPopup || onScreen) pressBack()
                else focus.close()
            }
            NavAction.PageUp, NavAction.PageDown -> focus.page(action == NavAction.PageDown)
            NavAction.PrevTab, NavAction.NextTab -> synthesize { focus.stepTabs(action == NavAction.NextTab) }
            NavAction.Primary -> pressPrimary()
            NavAction.CityTiles -> if (cityScreen != null && Gdx.input.inputProcessor === cityScreen.stage) enterCityTiles(cityScreen)
            NavAction.TogglePointer -> {
                val focused = focus.focused
                if (focused == null) forcePointer(mapCursor.x, mapCursor.y)
                else {
                    focused.localToStageCoordinates(coords.set(focused.width / 2, focused.height / 2))
                    forcePointer(coords.x, coords.y)
                }
            }
            else -> {}
        }
    }

    private fun activateFocused(secondary: Boolean) {
        val stage = focus.container?.stage
            ?: return
        // Activation actions don't go through the input processor, so check it's live (not disabled for the AI's turn)
        if (Gdx.input.inputProcessor !== stage) return
        var stay = true
        synthesize { stay = focus.activate(secondary, ::tapAtStage) }
        // Leaving the action bar waits two frames: if the action opened a popup, focus comes back here when it closes.
        // The whole HUD (d-pad from the map) stays open: B or the d-pad toward the map leaves it.
        if (!stay && focus.scope == FocusScope.Hud && !focus.exitsToMap) focus.closeSoon()
    }

    /**
     *  A on the HUD's Next Turn button when it would end the turn: start the same hold as Start's
     *  ([ControllerDecisions.NEXT_TURN_A_NEEDS_HOLD]); releasing A early cancels it. Returns false to activate as usual.
     */
    private fun holdNextTurnWithA(): Boolean {
        if (!ControllerDecisions.NEXT_TURN_A_NEEDS_HOLD) return false
        if (focus.scope != FocusScope.Hud) return false
        val screen = worldMapScreen()
            ?: return false
        if (focus.focused !== screen.nextTurnButton || !screen.nextTurnButton.isNextTurnAction()) return false
        val endTurnHold = UncivGame.Current.settings.controller.endTurnHoldSeconds
        if (endTurnHold <= 0f) return false
        startOpensMenu = false
        holdTarget = screen.nextTurnButton
        startHold.start(endTurnHold)
        holdingWithA = true
        return true
    }

    /** Where focus was when the last City screen was left (stage coordinates; NaN: none yet). */
    private val lastCityFocus = Vector2(Float.NaN, Float.NaN)

    /** True while [startHold] was started by A on the Next Turn button rather than by Start. */
    private var holdingWithA = false

    /** Start on a screen: its main button ([FocusHint.primary]), if it has one and it's enabled. */
    private fun pressPrimary() {
        val stage = focus.container?.stage
            ?: return
        if (Gdx.input.inputProcessor !== stage) return
        synthesize { focus.pressPrimary(::tapAtStage) }
    }

    /** Start, View, LB/RB and LT/RT: the same in every mode, and only on the world screen with no popup open. */
    private fun worldScreenButton(action: NavAction) {
        val screen = worldMapScreen()
            ?: return
        val inMap = modes.mode == ControllerMode.Map
        when (action) {
            NavAction.Primary -> pressStart()
            NavAction.Menu -> dispatch(screen, KeyboardBinding.Menu)
            NavAction.PrevUnit, NavAction.NextUnit -> {
                val tileBefore = screen.mapHolder.selectedTile
                val unitBefore = screen.bottomUnitTable.selectedUnit
                dispatch(screen, if (action == NavAction.PrevUnit) KeyboardBinding.PrevIdleButton else KeyboardBinding.NextIdleButton)
                if (inMap) mapCursor.followSelection(screen, tileBefore, unitBefore)
            }
            NavAction.ZoomIn, NavAction.ZoomOut -> {
                if (inMap) mapCursor.followDuringZoom()
                dispatch(screen, if (action == NavAction.ZoomIn) KeyboardBinding.ZoomIn else KeyboardBinding.ZoomOut)
            }
            else -> {}
        }
    }

    /** L3 from Map or Focus mode: Pointer mode, with the pointer shown at [stageX], [stageY] on the current screen. */
    private fun forcePointer(stageX: Float, stageY: Float) {
        val old = modes.mode
        modes.forcePointer()
        onModeChanged(old, ControllerMode.Pointer)
        val screen = UncivGame.Current.screen
            ?: return
        screen.stage.stageToScreenCoordinates(coords.set(stageX, stageY))
        pointer.showAt(coords.x, coords.y)
    }

    /** A synthesized tap (touch down and up, pointer 0) at a point in the current screen's stage coordinates. */
    private fun tapAtStage(stageX: Float, stageY: Float) {
        val target = Gdx.input.inputProcessor
            ?: return
        val screen = UncivGame.Current.screen
            ?: return
        screen.stage.stageToScreenCoordinates(coords.set(stageX, stageY))
        val screenX = coords.x.roundToInt()
        val screenY = coords.y.roundToInt()
        target.touchDown(screenX, screenY, VirtualPointer.POINTER, Input.Buttons.LEFT)
        target.touchUp(screenX, screenY, VirtualPointer.POINTER, Input.Buttons.LEFT)
    }

    private fun buttonUp(button: PadButton) {
        val action = ControllerLayout.pointer[button]
            ?: return
        if (holdingWithA && action == NavAction.Confirm) {
            holdingWithA = false
            startHold.cancel() // released before the hold completed (if it completed, this does nothing)
        }
        val target = Gdx.input.inputProcessor
        when (action) {
            NavAction.Confirm -> synthesize { pointer.release(target, Input.Buttons.LEFT) }
            NavAction.Secondary -> synthesize { pointer.release(target, Input.Buttons.RIGHT) }
            NavAction.Primary -> releaseStart()
            else -> {}
        }
    }

    private fun updateMapCursor(delta: Float) {
        val screen = UncivGame.Current.screen
            ?: return
        val map = cursorMapOf(screen)
            ?: return
        val inputEnabled = Gdx.input.inputProcessor === screen.stage
        activeMapCursor.update(screen.stage, map, state, delta, UncivGame.Current.settings.controller, inputEnabled)
    }

    private fun updateFocus(delta: Float) {
        val screen = UncivGame.Current.screen
        val scrollSpeed = if (screen == null) 0f else FOCUS_SCROLL_SPEED * minOf(screen.stage.width, screen.stage.height)
        focus.update(state, delta, UncivGame.Current.settings.controller, scrollSpeed)
        if (!focus.isActive) updateMode()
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
     *  - When that would end the turn, Start must be held for [ControllerSettings.endTurnHoldSeconds] instead, so a
     *    stray press can't end it ([updateStartHold] fires it).
     *  - Otherwise a short press does the button's action when Start is released, and holding it for
     *    [MENU_HOLD_SECONDS] opens the Next Turn menu instead (the button's long-press / right-click menu, which offers
     *    "Next Turn" with units still idle).
     */
    private fun pressStart() {
        val screen = worldMapScreen()
            ?: return
        val endsTurn = screen.nextTurnButton.isNextTurnAction()
        val endTurnHold = UncivGame.Current.settings.controller.endTurnHoldSeconds
        if (endsTurn && endTurnHold <= 0f) {
            dispatch(screen, KeyboardBinding.NextTurn)
            return
        }
        startOpensMenu = !endsTurn
        holdingWithA = false
        holdTarget = screen.nextTurnButton
        startHold.start(if (endsTurn) endTurnHold else MENU_HOLD_SECONDS)
    }

    /** Start released: a short press on a button that doesn't end the turn does its action now. */
    private fun releaseStart() {
        if (holdingWithA) return
        if (!startHold.isHolding) return
        startHold.cancel()
        if (!startOpensMenu) return
        val screen = worldMapScreen()
            ?: return
        if (screen.nextTurnButton !== holdTarget) return
        dispatch(screen, KeyboardBinding.NextTurn)
    }

    private fun updateStartHold(delta: Float) {
        if (!startHold.isHolding) return
        val screen = worldMapScreen()
        if (screen == null || screen.nextTurnButton !== holdTarget) {
            startHold.cancel() // a popup opened, the screen changed or input got disabled
            return
        }
        if (!startHold.update(delta)) return
        holdingWithA = false
        if (startOpensMenu) synthesize { screen.nextTurnButton.activate(ActivationTypes.RightClick) }
        else dispatch(screen, KeyboardBinding.NextTurn)
    }

    /** True while the current Start hold would open the Next Turn menu rather than end the turn. */
    private var startOpensMenu = false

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

    private val coords = Vector2()
    private val rect = Rectangle()

    private inline fun synthesize(action: () -> Unit) {
        isSynthesizing = true
        try {
            action()
        } finally {
            isSynthesizing = false
        }
    }

    /** A stick or trigger pushed at least this far counts as using the pad (not drift or a light touch). */
    private const val PAD_IN_USE_AXIS = 0.5f

    /** Longest frame time the pointer moves for, so a stall doesn't fling it across the screen. */
    private const val MAX_DELTA = 0.1f

    /** Holding Start this long opens the Next Turn menu when the button doesn't end the turn. */
    private const val MENU_HOLD_SECONDS = 0.5f

    /** Right-stick scrolling in Focus mode at full deflection, in short sides of the stage per second. */
    private const val FOCUS_SCROLL_SPEED = 1.2f
}
