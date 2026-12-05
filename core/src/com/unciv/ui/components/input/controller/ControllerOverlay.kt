package com.unciv.ui.components.input.controller

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.utils.Drawable
import com.unciv.ui.components.fonts.Fonts
import com.unciv.ui.images.ImageGetter
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 *  Draws the controller layer's visuals on top of the stage, after `UncivStage.draw()`.
 *  The stage's actors are never modified.
 *
 *  - Phase 0: the debug panel (Options > Debug > "Show controller debug overlay").
 *  - Phase 1: the virtual pointer, and the hold-to-end-turn progress bar on the Next Turn button.
 *  Later phases add the map reticle and the focus ring here.
 */
object ControllerOverlay {
    private const val padding = 6f
    private const val alpha = 0.85f
    private const val fontSize = 14f

    // Pointer radii in stage units, so the pointer follows the UI scale
    private const val pointerOuterRadius = 14f
    private const val pointerInnerRadius = 10f
    private const val pointerDotRadius = 2.5f
    private val pointerOutlineColor = Color(0f, 0f, 0f, 0.7f)
    private val pointerHeldColor = Color.GOLD

    private var label: Label? = null
    private val sb = StringBuilder(400)
    private val pointerPosition = Vector2()

    private const val holdBarHeight = 6f
    private const val holdBarInset = 12f
    private val holdBarBackground = Color(0f, 0f, 0f, 0.6f)
    private val holdBarFill = Color.GOLD
    private val holdBarPosition = Vector2()

    fun draw(stage: Stage) {
        val showPointer = ControllerInput.isStarted && ControllerInput.pointer.isVisible
        val showDebug = ControllerInput.showDebugOverlay
        val holdTarget = ControllerInput.holdTarget
        val showHold = ControllerInput.startHold.isHolding && holdTarget != null && holdTarget.stage === stage
        if (!showPointer && !showDebug && !showHold) return

        val batch = stage.batch
        batch.projectionMatrix = stage.camera.combined
        batch.begin()
        if (showDebug) drawDebugPanel(stage, batch)
        if (showHold) drawHoldBar(batch, holdTarget, ControllerInput.startHold.progress)
        if (showPointer) drawPointer(stage, batch)
        batch.end()
    }

    /** A bar filling along the bottom of [target] while Start is held to end the turn. */
    private fun drawHoldBar(batch: Batch, target: Actor, progress: Float) {
        target.localToStageCoordinates(holdBarPosition.set(holdBarInset, holdBarInset / 2))
        val width = target.width - 2 * holdBarInset
        val dot = ImageGetter.getWhiteDotDrawable()
        batch.color = holdBarBackground
        dot.draw(batch, holdBarPosition.x, holdBarPosition.y, width, holdBarHeight)
        batch.color = holdBarFill
        dot.draw(batch, holdBarPosition.x, holdBarPosition.y, width * progress, holdBarHeight)
        batch.color = Color.WHITE
    }

    private fun drawDebugPanel(stage: Stage, batch: Batch) {
        val label = getLabel()
        buildDebugText()
        label.setText(sb)
        label.pack()
        label.setPosition(padding, (stage.height - label.height) / 2)
        label.draw(batch, alpha)
    }

    /** A dark ring around a white disc (gold while a button is held) with a dark center dot at the hotspot. */
    private fun drawPointer(stage: Stage, batch: Batch) {
        val pointer = ControllerInput.pointer
        stage.screenToStageCoordinates(pointerPosition.set(pointer.x, pointer.y))
        // Looked up every frame: ImageGetter reloads its atlas when the ruleset or skin changes
        val circle = ImageGetter.getCircleDrawable()
        val fill = if (pointer.heldButton == VirtualPointer.NO_BUTTON) Color.WHITE else pointerHeldColor
        drawDisc(batch, circle, pointerOuterRadius, pointerOutlineColor)
        drawDisc(batch, circle, pointerInnerRadius, fill)
        drawDisc(batch, circle, pointerDotRadius, pointerOutlineColor)
        batch.color = Color.WHITE
    }

    private fun drawDisc(batch: Batch, circle: Drawable, radius: Float, color: Color) {
        batch.color = color
        circle.draw(batch, pointerPosition.x - radius, pointerPosition.y - radius, 2 * radius, 2 * radius)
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

        val pointer = ControllerInput.pointer
        sb.append("\nPointer: ").append(pointer.x.toInt()).append(", ").append(pointer.y.toInt())
        sb.append(if (pointer.isVisible) " shown" else " hidden")
        if (pointer.heldButton != VirtualPointer.NO_BUTTON) sb.append(", button ").append(pointer.heldButton).append(" held")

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
