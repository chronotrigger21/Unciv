package com.unciv.ui.components.input.controller

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.unciv.ui.components.fonts.Fonts
import com.unciv.ui.images.ImageGetter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 *  Draws the controller layer's visuals on top of the stage, after `UncivStage.draw()`.
 *  The stage's actors are never modified.
 *
 *  Phase 0: the debug panel (Options > Debug > "Show controller debug overlay").
 *  Later phases add the virtual pointer, the map reticle and the focus ring here.
 */
object ControllerOverlay {
    private const val padding = 6f
    private const val alpha = 0.85f
    private const val fontSize = 14f

    private var label: Label? = null
    private val sb = StringBuilder(400)

    fun draw(stage: Stage) {
        if (!ControllerInput.showDebugOverlay) return
        val label = getLabel()
        buildDebugText()
        label.setText(sb)
        label.pack()
        label.setPosition(padding, (stage.height - label.height) / 2)

        val batch = stage.batch
        batch.projectionMatrix = stage.camera.combined
        batch.begin()
        label.draw(batch, alpha)
        batch.end()
    }

    /** (Re)creates the label when the font has been replaced, e.g. after a skin or font change. */
    private fun getLabel(): Label {
        val existing = label
        if (existing != null && existing.style.font === Fonts.font) return existing
        val style = Label.LabelStyle(Fonts.font, Color.WHITE)
        style.background = ImageGetter.getWhiteDotDrawable().tint(Color.DARK_GRAY).apply {
            leftWidth = padding
            rightWidth = padding
            topHeight = padding
            bottomHeight = padding
        }
        val newLabel = Label("", style)
        newLabel.setFontScale(fontSize / Fonts.ORIGINAL_FONT_SIZE)
        label = newLabel
        return newLabel
    }

    private fun buildDebugText() {
        sb.clear()
        if (!ControllerInput.isStarted) {
            if (ControllerSupport.isSupported)
                sb.append("Controller support is off (Options) or failed to start - see log")
            else
                sb.append("Controller support is not available on this platform")
            return
        }

        val devices = ControllerInput.connectedDevices
        sb.append("Active: ").append(ControllerInput.activeDevice ?: "none")
        sb.append("\nConnected (").append(devices.size).append("): ").append(devices.joinToString())

        sb.append("\nLast: ")
        appendEvent(ControllerInput.lastEvent)
        sb.append("\nHeld:")
        for (button in PadButton.entries)
            if (ControllerInput.state.isPressed(button)) sb.append(' ').append(button.name)

        appendStick("\nLeft stick ", PadAxis.LeftX, PadAxis.LeftY)
        appendStick("\nRight stick", PadAxis.RightX, PadAxis.RightY)
        sb.append("\nTriggers (desktop axes): ")
        sb.append(format(ControllerInput.state.axis(PadAxis.LeftTrigger))).append(" / ")
        sb.append(format(ControllerInput.state.axis(PadAxis.RightTrigger)))

        val unknownAxis = ControllerInput.lastUnknownAxis
        if (unknownAxis != null)
            sb.append("\nUnmapped axis ").append(unknownAxis.rawAxis).append(" = ").append(format(unknownAxis.value))
    }

    private fun appendEvent(event: PadEvent?) {
        when (event) {
            null -> sb.append("-")
            is PadEvent.ButtonDown -> appendButton("down", event.button, event.rawCode)
            is PadEvent.ButtonUp -> appendButton("up", event.button, event.rawCode)
            is PadEvent.AxisMoved -> sb.append("axis ").append(event.axis?.name ?: "?").append(" (raw ").append(event.rawAxis).append(")")
            is PadEvent.Connected -> sb.append("connected ").append(event.device)
            is PadEvent.Disconnected -> sb.append("disconnected ").append(event.device)
        }
    }

    private fun appendButton(direction: String, button: PadButton?, rawCode: Int) {
        sb.append(button?.name ?: "UNMAPPED").append(' ').append(direction).append(" (raw ").append(rawCode).append(')')
    }

    private fun appendStick(title: String, xAxis: PadAxis, yAxis: PadAxis) {
        val x = ControllerInput.state.axis(xAxis)
        val y = ControllerInput.state.axis(yAxis)
        val scale = StickMath.stickScale(x, y)
        sb.append(title).append(" raw ").append(format(x)).append(", ").append(format(y))
        sb.append("  -> ").append(format(x * scale)).append(", ").append(format(y * scale))
    }

    /** "+0.25" style, without String.format (not reliable on the web build). */
    private fun format(value: Float): String {
        val hundredths = abs((value * 100).roundToInt())
        val sign = if (value < 0f && hundredths != 0) '-' else '+'
        val fraction = hundredths % 100
        return "$sign${hundredths / 100}.${if (fraction < 10) "0" else ""}$fraction"
    }
}
