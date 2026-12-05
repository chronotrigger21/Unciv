package com.unciv.ui.components.input.controller

import com.badlogic.gdx.utils.TimeUtils

/**
 *  Entry point of the controller layer: receives [PadEvent]s from the backend and processes them once per frame.
 *
 *  Phase 0 only tracks state for the debug overlay; later phases route input to the Map, Focus and Pointer modes.
 *  This object must never reference [GamepadBackend]: it is reachable from the web build through `UncivStage`.
 */
object ControllerInput {
    /** The [com.badlogic.gdx.Application] the backend registered with, or null if controller support isn't running. */
    internal var startedFor: Any? = null
    val isStarted get() = startedFor != null

    val state = PadState()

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

    /** Called by the backend. Both current backends call this on the GL thread, but it is safe from any thread. */
    fun post(event: PadEvent) {
        synchronized(queue) { queue.addLast(event) }
    }

    /** Called once per frame from `UncivStage.act()`, on the GL thread. */
    fun tick() {
        if (startedFor == null) return
        while (true) {
            val event = synchronized(queue) { queue.removeFirstOrNull() }
                ?: return
            handle(event)
        }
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
            }
            is PadEvent.AxisMoved -> {
                if (event.axis == null) lastUnknownAxis = event
                noteInput(event)
            }
            else -> noteInput(event)
        }
    }

    private fun noteInput(event: PadEvent) {
        activeDevice = event.device
        lastEvent = event
        lastInputMillis = TimeUtils.millis()
    }
}
