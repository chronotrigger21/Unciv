package com.unciv.ui.components.input.controller

import com.badlogic.gdx.controllers.Controller
import com.badlogic.gdx.controllers.ControllerAdapter
import com.badlogic.gdx.controllers.ControllerMapping
import com.badlogic.gdx.controllers.Controllers

/**
 *  The only class that imports gdx-controllers. Translates library callbacks into [PadEvent]s for [ControllerInput].
 *
 *  Created only by the desktop and Android launchers, through [ControllerSupport.starter].
 *
 *  @param extraButtonCodes Platform-specific raw button codes, checked before the library's [ControllerMapping]:
 *         codes the mapping doesn't cover (Android's `KEYCODE_BUTTON_SELECT` for View) or gets wrong for us
 *         (the mapping calls Android's `KEYCODE_BACK` "back", i.e. View; a handheld's Back key should act as B).
 */
class GamepadBackend(
    private val extraButtonCodes: Map<Int, PadButton> = emptyMap()
) : ControllerAdapter() {

    fun start() {
        Controllers.addListener(this)
        // Controllers present at startup don't get a connected() callback
        for (controller in Controllers.getControllers())
            connected(controller)
    }

    override fun connected(controller: Controller) {
        ControllerInput.post(PadEvent.Connected(controller.name))
    }

    override fun disconnected(controller: Controller) {
        ControllerInput.post(PadEvent.Disconnected(controller.name))
    }

    // Returning false lets other listeners see the event too.
    override fun buttonDown(controller: Controller, buttonCode: Int): Boolean {
        ControllerInput.post(PadEvent.ButtonDown(controller.name, toPadButton(controller.mapping, buttonCode), buttonCode))
        return false
    }

    override fun buttonUp(controller: Controller, buttonCode: Int): Boolean {
        ControllerInput.post(PadEvent.ButtonUp(controller.name, toPadButton(controller.mapping, buttonCode), buttonCode))
        return false
    }

    override fun axisMoved(controller: Controller, axisCode: Int, value: Float): Boolean {
        ControllerInput.post(PadEvent.AxisMoved(controller.name, toPadAxis(controller.mapping, axisCode), axisCode, value))
        return false
    }

    private fun toPadButton(mapping: ControllerMapping, code: Int): PadButton? {
        val extra = extraButtonCodes[code]
        if (extra != null) return extra
        return toMappedPadButton(mapping, code)
    }

    private fun toMappedPadButton(mapping: ControllerMapping, code: Int): PadButton? = when (code) {
        mapping.buttonA -> PadButton.A
        mapping.buttonB -> PadButton.B
        mapping.buttonX -> PadButton.X
        mapping.buttonY -> PadButton.Y
        mapping.buttonL1 -> PadButton.LB
        mapping.buttonR1 -> PadButton.RB
        mapping.buttonL2 -> PadButton.LT
        mapping.buttonR2 -> PadButton.RT
        mapping.buttonBack -> PadButton.View
        mapping.buttonStart -> PadButton.Start
        mapping.buttonLeftStick -> PadButton.L3
        mapping.buttonRightStick -> PadButton.R3
        mapping.buttonDpadUp -> PadButton.DpadUp
        mapping.buttonDpadDown -> PadButton.DpadDown
        mapping.buttonDpadLeft -> PadButton.DpadLeft
        mapping.buttonDpadRight -> PadButton.DpadRight
        else -> null
    }

    private fun toPadAxis(mapping: ControllerMapping, code: Int): PadAxis? = when {
        code == mapping.axisLeftX -> PadAxis.LeftX
        code == mapping.axisLeftY -> PadAxis.LeftY
        code == mapping.axisRightX -> PadAxis.RightX
        code == mapping.axisRightY -> PadAxis.RightY
        // Desktop (Jamepad/SDL) has no trigger buttons in its mapping: the triggers are axes 4 and 5.
        // Android's mapping sets buttonL2/R2 instead and drops the trigger axes, reporting a press only at full travel,
        // so the Android starter feeds the raw trigger values to ControllerInput itself (AndroidControllerStarter.kt).
        mapping.buttonL2 != ControllerMapping.UNDEFINED -> null
        code == JAMEPAD_TRIGGER_LEFT -> PadAxis.LeftTrigger
        code == JAMEPAD_TRIGGER_RIGHT -> PadAxis.RightTrigger
        else -> null
    }

    private companion object {
        const val JAMEPAD_TRIGGER_LEFT = 4
        const val JAMEPAD_TRIGGER_RIGHT = 5
    }
}
