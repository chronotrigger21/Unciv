package com.unciv.ui.components.input.controller

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.utils.Drawable
import com.badlogic.gdx.utils.TimeUtils
import com.unciv.UncivGame
import com.unciv.ui.components.fonts.Fonts
import com.unciv.ui.images.ImageGetter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 *  Draws the controller layer's visuals on top of the stage, after `UncivStage.draw()`.
 *  The stage's actors are never modified.
 *
 *  - Phase 0: the debug panel (Options > Debug > "Show controller debug overlay").
 *  - Phase 1: the virtual pointer, and the hold-to-end-turn progress bar on the Next Turn button.
 *  - Phase 2: the map cursor's reticle (its hex outline is a [MapCursorHighlight] inside the map) and the focus ring.
 *  - Phase 3: the ring follows [FocusNavigator.ringBounds] (an open dropdown's chosen item; clipped to scroll panes).
 */
object ControllerOverlay {
    private const val padding = 6f
    private const val alpha = 0.8f
    private const val fontSize = 12f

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

    // Map cursor reticle and focus ring, in stage units
    private const val reticleOuterRadius = 6f
    private const val reticleInnerRadius = 3.5f
    private const val ringWidth = 3f
    private const val ringGap = 2f
    private val ringShadow = Color(0f, 0f, 0f, 0.6f)
    private val ringBounds = Rectangle()

    fun draw(stage: Stage) {
        val showPointer = ControllerInput.isStarted && ControllerInput.pointer.isVisible
        val showDebug = ControllerInput.showDebugOverlay
        val holdTarget = ControllerInput.holdTarget
        val showHold = ControllerInput.startHold.isHolding && holdTarget != null && holdTarget.stage === stage
        val showReticle = ControllerInput.isStarted && ControllerInput.mode == ControllerMode.Map
            && ControllerInput.activeMapCursor.isVisible && UncivGame.Current.screen?.stage === stage
        val ringActor = if (ControllerInput.isStarted && ControllerInput.mode == ControllerMode.Focus)
            ControllerInput.focus.ringBounds(ringBounds) else null
        val showRing = ringActor != null && ringActor.stage === stage
        val showPrompts = ButtonPrompts.isShown(stage)
        if (!showPointer && !showDebug && !showHold && !showReticle && !showRing && !showPrompts) return

        val batch = stage.batch
        batch.projectionMatrix = stage.camera.combined
        batch.begin()
        if (showDebug) drawDebugPanel(stage, batch)
        if (showHold) drawHoldBar(batch, holdTarget, ControllerInput.startHold.progress)
        if (showReticle) drawReticle(batch)
        if (showRing) drawFocusRing(batch)
        if (showPrompts) ButtonPrompts.draw(stage, batch)
        if (showPointer) drawPointer(stage, batch)
        batch.end()
    }

    /** A small dot at the map cursor's exact point; the hex outline shows the hovered hex. */
    private fun drawReticle(batch: Batch) {
        val cursor = ControllerInput.activeMapCursor
        pointerPosition.set(cursor.x, cursor.y)
        val circle = ImageGetter.getCircleDrawable()
        drawDisc(batch, circle, reticleOuterRadius, pointerOutlineColor)
        drawDisc(batch, circle, reticleInnerRadius, Color.GOLD)
        batch.color = Color.WHITE
    }

    /** A gold outline, with a dark edge, just outside [ringBounds] (the focused actor); the actor itself is never modified. */
    private fun drawFocusRing(batch: Batch) {
        // Gently pulse so it reads as "focus" rather than a selected state
        val pulse = 0.75f + 0.25f * sin(TimeUtils.millis() % 1200L / 1200f * 2f * Math.PI.toFloat())
        val dot = ImageGetter.getWhiteDotDrawable()
        drawFrame(batch, dot, ringGap, ringWidth + 2f, ringShadow)
        batch.setColor(Color.GOLD.r, Color.GOLD.g, Color.GOLD.b, pulse)
        drawFrame(batch, dot, ringGap + 1f, ringWidth, null)
        batch.color = Color.WHITE
    }

    /** Four bars of [width] around [ringBounds], [gap] outside it. [color] null keeps the batch color. */
    private fun drawFrame(batch: Batch, dot: Drawable, gap: Float, width: Float, color: Color?) {
        if (color != null) batch.color = color
        val left = ringBounds.x - gap - width
        val bottom = ringBounds.y - gap - width
        val outerWidth = ringBounds.width + 2 * (gap + width)
        val outerHeight = ringBounds.height + 2 * (gap + width)
        dot.draw(batch, left, bottom, outerWidth, width)
        dot.draw(batch, left, bottom + outerHeight - width, outerWidth, width)
        dot.draw(batch, left, bottom + width, width, outerHeight - 2 * width)
        dot.draw(batch, left + outerWidth - width, bottom + width, width, outerHeight - 2 * width)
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
        // Bottom center, between the world screen's unit panel and tile info: the left edge covered the unit action bar
        // and list screens' entries, the top center the Empire Overview's pages
        label.setPosition((stage.width - label.width) / 2, padding)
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
        sb.append("\nTriggers: ")
        sb.append(format(ControllerInput.state.axis(PadAxis.LeftTrigger))).append(" / ")
        sb.append(format(ControllerInput.state.axis(PadAxis.RightTrigger)))

        val pointer = ControllerInput.pointer
        sb.append("\nPointer: ").append(pointer.x.toInt()).append(", ").append(pointer.y.toInt())
        sb.append(if (pointer.isVisible) " shown" else " hidden")
        if (pointer.heldButton != VirtualPointer.NO_BUTTON) sb.append(", button ").append(pointer.heldButton).append(" held")

        sb.append("\nMode: ").append(ControllerInput.mode.name)
        if (ControllerInput.modes.isPointerForced) sb.append(" (L3)")
        val cursor = ControllerInput.activeMapCursor
        sb.append("\nMap cursor: ").append(cursor.x.toInt()).append(", ").append(cursor.y.toInt())
        sb.append(if (cursor.isVisible) " shown" else " hidden")
        val hovered = cursor.hovered
        if (hovered != null) sb.append(", hex ").append(hovered.tileView.position().toString())
        val focus = ControllerInput.focus
        if (focus.isActive) {
            sb.append("\nFocus (").append(focus.scope.name).append(", ").append(focus.candidates.size).append(" candidates): ")
            sb.append(focus.focused?.javaClass?.simpleName ?: "none")
            if (focus.dropdown != null) sb.append(", dropdown open")
        }
        sb.append("\nRemembered contexts: ").append(ControllerInput.modes.memory.size)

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
