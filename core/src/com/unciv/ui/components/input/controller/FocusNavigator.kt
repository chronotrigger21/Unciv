package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.utils.Disableable
import com.unciv.models.metadata.ControllerSettings
import com.unciv.ui.components.input.ActivationTypes
import com.unciv.ui.components.input.ActorAttachments
import com.unciv.ui.components.input.KeyboardBinding
import com.unciv.ui.components.input.KeyboardBindings
import com.unciv.ui.components.input.activate
import kotlin.math.abs

/**
 *  Focus mode: a highlight that the d-pad or left stick moves between buttons inside one container.
 *  See docs/controller/DESIGN.md, "Focus navigator".
 *
 *  Phase 2 is deliberately minimal: only Y on the map opens it, on the world screen's unit action bar.
 *  Candidates are visible, touchable, enabled actors with Unciv activation actions, or Scene2D [Button]s (whose
 *  children are skipped). Direction choice is [SpatialScoring]. [ControllerOverlay] draws the ring.
 */
class FocusNavigator {
    /** The container focus is limited to; null when Focus mode is off. */
    var container: Group? = null
        private set
    var focused: Actor? = null
        private set
    val isActive get() = container != null

    private var focusedIndex = 0
    private val candidates = ArrayList<Actor>()
    private val repeater = DirectionRepeater()
    private var stickDirection: NavAction? = null
    private val coords = Vector2()
    private val fromRect = Rectangle()

    /** Focuses the first candidate in [root]. Returns false (and stays off) if it has none. */
    fun open(root: Group): Boolean {
        collect(root)
        if (candidates.isEmpty()) return false
        container = root
        setFocus(0)
        repeater.reset()
        stickDirection = null
        return true
    }

    fun close() {
        container = null
        focused = null
        candidates.clear()
        repeater.reset()
        stickDirection = null
    }

    /**
     *  Per frame: keeps the focus on a live candidate (the container may rebuild its buttons, e.g. when paging the unit
     *  actions) and repeats held directions. Closes itself when the container is gone or has nothing focusable left.
     */
    fun update(state: PadState, delta: Float, settings: ControllerSettings) {
        val root = container
            ?: return
        if (root.stage == null || !isShown(root)) {
            close()
            return
        }
        val current = focused
        if (current == null || !current.isDescendantOf(root) || !isCandidate(current) || !isShown(current)) {
            collect(root)
            if (candidates.isEmpty()) {
                close()
                return
            }
            setFocus(focusedIndex.coerceAtMost(candidates.size - 1))
        }

        stickDirection = StickMath.stickDirection(state.axis(PadAxis.LeftX), state.axis(PadAxis.LeftY), stickDirection)
        val held = dpadDirection(state) ?: stickDirection
        val step = repeater.update(held, delta, settings.repeatDelay, settings.repeatInterval)
            ?: return
        move(step)
    }

    /** A d-pad button went down: step right away, then let [update] repeat it while held. */
    fun press(direction: NavAction, settings: ControllerSettings) {
        move(direction)
        repeater.prime(direction, settings.repeatDelay)
    }

    private fun dpadDirection(state: PadState): NavAction? = when {
        state.isPressed(PadButton.DpadUp) -> NavAction.Up
        state.isPressed(PadButton.DpadDown) -> NavAction.Down
        state.isPressed(PadButton.DpadLeft) -> NavAction.Left
        state.isPressed(PadButton.DpadRight) -> NavAction.Right
        else -> null
    }

    private fun move(direction: NavAction) {
        val root = container
            ?: return
        val current = focused
            ?: return
        collect(root)
        stageBounds(current, fromRect)
        // Only runs on navigation input, so allocating here is fine
        val others = ArrayList<Actor>(candidates.size)
        val otherRects = ArrayList<Rectangle>(candidates.size)
        for (candidate in candidates) {
            if (candidate === current) continue
            others.add(candidate)
            otherRects.add(stageBounds(candidate, Rectangle()))
        }
        val best = SpatialScoring.best(fromRect, otherRects, direction)
        if (best < 0) return
        setFocus(candidates.indexOf(others[best]))
    }

    /**
     *  A ([secondary] false) or X ([secondary] true) on the focused actor: its Unciv activation action (tap, or
     *  right-click / long press), else for a plain [Button] a synthesized tap through [tapAt] (stage coordinates).
     *
     *  @return true if Focus mode should stay on: after paging the unit actions ("Show more" / "Back"), or when X did
     *  nothing. Any other action hands control back to the map.
     */
    fun activate(secondary: Boolean, tapAt: (stageX: Float, stageY: Float) -> Unit): Boolean {
        val actor = focused
            ?: return false
        val paging = isPagingButton(actor)
        val handled = actor.activate(if (secondary) ActivationTypes.RightClick else ActivationTypes.Tap)
        if (!handled && secondary) return true
        if (!handled) {
            actor.localToStageCoordinates(coords.set(actor.width / 2, actor.height / 2))
            tapAt(coords.x, coords.y)
        }
        return paging
    }

    private fun setFocus(index: Int) {
        focusedIndex = index
        focused = candidates[index]
    }

    private fun collect(root: Group) {
        candidates.clear()
        collectFrom(root)
    }

    private fun collectFrom(group: Group) {
        for (child in group.children) {
            if (!child.isVisible) continue
            if (isCandidate(child)) {
                candidates.add(child) // a button's label and icon are not separate targets
                continue
            }
            if (child is Group && child.touchable != Touchable.disabled) collectFrom(child)
        }
    }

    companion object {
        fun isCandidate(actor: Actor): Boolean {
            if (actor.touchable != Touchable.enabled) return false
            if (actor is Disableable && actor.isDisabled) return false
            if (actor.width <= 0f || actor.height <= 0f) return false
            if (actor is Button) return true
            val attachments = ActorAttachments.getOrNull(actor)
                ?: return false
            val actions = attachments.activationActions
                ?: return false
            return actions.isNotEmpty()
        }

        /** The actor and all its ancestors are visible. */
        fun isShown(actor: Actor): Boolean {
            var current: Actor? = actor
            while (current != null) {
                if (!current.isVisible) return false
                current = current.parent
            }
            return true
        }

        /** The unit action bar's paging buttons ("Show more" / "Back"), recognized by their key bindings. */
        private fun isPagingButton(actor: Actor): Boolean {
            val shortcuts = ActorAttachments.getOrNull(actor)?.keyShortcuts
                ?: return false
            return KeyboardBindings[KeyboardBinding.ShowAdditionalActions] in shortcuts
                || KeyboardBindings[KeyboardBinding.HideAdditionalActions] in shortcuts
        }

        private val corner = Vector2()

        /** [actor]'s bounds in stage coordinates, written into [out]. */
        fun stageBounds(actor: Actor, out: Rectangle): Rectangle {
            actor.localToStageCoordinates(corner.set(0f, 0f))
            val left = corner.x
            val bottom = corner.y
            actor.localToStageCoordinates(corner.set(actor.width, actor.height))
            return out.set(minOf(left, corner.x), minOf(bottom, corner.y), abs(corner.x - left), abs(corner.y - bottom))
        }
    }
}
