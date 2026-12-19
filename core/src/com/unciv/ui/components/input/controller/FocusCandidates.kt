package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.badlogic.gdx.scenes.scene2d.ui.Slider
import com.badlogic.gdx.scenes.scene2d.ui.TextButton
import com.badlogic.gdx.scenes.scene2d.ui.TextField
import com.badlogic.gdx.scenes.scene2d.utils.Disableable
import com.unciv.ui.components.input.ActivationTypes
import com.unciv.ui.components.input.ActorAttachments
import com.unciv.ui.components.input.KeyCharAndCode
import com.unciv.ui.components.input.KeyboardBinding
import com.unciv.ui.components.input.KeyboardBindings
import com.unciv.ui.components.tilegroups.TileGroupMap
import com.unciv.ui.components.widgets.UncivSlider
import com.unciv.ui.screens.basescreen.BaseScreen
import kotlin.math.abs

/**
 *  The focusable widgets under one root (a popup, or a container such as the unit action bar), with their bounds in
 *  stage coordinates. See docs/controller/DESIGN.md, "Focus navigator".
 *
 *  An actor qualifies when it and its ancestors are visible, it is touchable and enabled, has a size, isn't off the stage,
 *  and is a Scene2D [Button] (incl. CheckBox), [SelectBox], [Slider], [TextField], an [UncivSlider] (one target for the
 *  slider and its +/- buttons), or has Unciv activation actions. A qualifying actor's children are skipped, so focus
 *  lands on a button, not its label. The map's [TileGroupMap] is never walked (thousands of actors, and Map mode owns it).
 *
 *  [collect] walks the tree; [FocusNavigator] calls it on navigation input and at most every 0.25 s otherwise.
 */
class FocusCandidates {
    val actors = ArrayList<Actor>()
    val rects = ArrayList<Rectangle>()
    /** Per candidate: the scroll pane that hides it completely, or null if it's at least partly visible. */
    val clips = ArrayList<ScrollPane?>()
    val size get() = actors.size
    /** A subtree never walked, e.g. the world map holder when the whole world screen is the root (Map mode owns it). */
    var excluded: Actor? = null
    /** Candidates walked into instead, so the candidates inside them count ([FocusHint.walkInto]). */
    var walkInto: ((Actor) -> Boolean)? = null

    private val rectPool = ArrayList<Rectangle>()
    private val paneRect = Rectangle()

    fun clear() {
        actors.clear()
        rectPool.addAll(rects)
        rects.clear()
        clips.clear()
    }

    fun collect(root: Group) {
        clear()
        walk(root)
    }

    fun indexOf(actor: Actor?): Int {
        if (actor == null) return -1
        for (index in actors.indices) if (actors[index] === actor) return index
        return -1
    }

    private fun walk(group: Group) {
        for (child in group.children) {
            if (!child.isVisible) continue
            if (child is TileGroupMap<*>) continue
            if (child === excluded) continue
            if (isCandidate(child)) {
                val into = walkInto
                if (into != null && child is Group && into(child)) walk(child)
                else add(child)
                continue
            }
            if (child is Group && child.touchable != Touchable.disabled) walk(child)
        }
    }

    private fun add(actor: Actor) {
        val stage = actor.stage
            ?: return
        if (actors.isNotEmpty() && isSameTarget(actors[actors.size - 1], actor)) return
        val rect = if (rectPool.isEmpty()) Rectangle() else rectPool.removeAt(rectPool.size - 1)
        stageBounds(actor, rect)
        val clip = clippingPane(actor, rect)
        // Off the stage and not merely scrolled away inside a pane: unreachable
        val offStage = rect.x >= stage.width || rect.y >= stage.height || rect.x + rect.width <= 0f || rect.y + rect.height <= 0f
        if (offStage && clip == null) {
            rectPool.add(rect)
            return
        }
        actors.add(actor)
        rects.add(rect)
        clips.add(clip)
    }

    /**
     *  [second] is the same target as [first], the candidate just before it: siblings whose tap does exactly the same
     *  (the same action instances), like the world screen's top-bar stats, where the icon and the label each get the
     *  same onClick. Focus stops on the first one only.
     */
    private fun isSameTarget(first: Actor, second: Actor): Boolean {
        if (first.parent !== second.parent) return false
        val firstTaps = ActorAttachments.getOrNull(first)?.activationActions?.get(ActivationTypes.Tap)
            ?: return false
        val secondTaps = ActorAttachments.getOrNull(second)?.activationActions?.get(ActivationTypes.Tap)
            ?: return false
        if (firstTaps.isEmpty() || firstTaps.size != secondTaps.size) return false
        for (index in firstTaps.indices) if (firstTaps[index] !== secondTaps[index]) return false
        return true
    }

    /** The innermost scroll pane around [actor] whose bounds don't overlap [rect] at all, or null. */
    private fun clippingPane(actor: Actor, rect: Rectangle): ScrollPane? {
        var parent = actor.parent
        while (parent != null) {
            if (parent is ScrollPane && !rect.overlaps(stageBounds(parent, paneRect))) return parent
            parent = parent.parent
        }
        return null
    }

    /**
     *  Index of the best candidate in [direction] from [from] (which may or may not be a candidate), or -1.
     *  With [within], only candidates inside that group count; with [accept], only those whose stage bounds it accepts;
     *  with [acceptActor], only the actors it accepts.
     */
    fun best(from: Actor, direction: NavAction, within: Group? = null, accept: ((Rectangle) -> Boolean)? = null,
             acceptActor: ((Actor) -> Boolean)? = null): Int {
        val fromRect = stageBounds(from, Rectangle())
        val others = ArrayList<Rectangle>(size)
        val otherClips = ArrayList<Any?>(size)
        val otherIndices = ArrayList<Int>(size)
        for (index in actors.indices) {
            if (actors[index] === from) continue
            if (within != null && !actors[index].isDescendantOf(within)) continue
            if (acceptActor != null && !acceptActor(actors[index])) continue
            if (accept != null && !accept(rects[index])) continue
            others.add(rects[index])
            otherClips.add(clips[index])
            otherIndices.add(index)
        }
        val best = SpatialScoring.best(fromRect, others, direction, otherClips, scrollPanesAround(from))
        if (best < 0) return -1
        return otherIndices[best]
    }

    /**
     *  The popup default: its Confirm-bound button, else its OK (RETURN) button, else the first button, else the first
     *  candidate; destructive (red) buttons last.
     */
    fun defaultIndex(): Int {
        val ranks = ArrayList<Int>(size)
        for (index in actors.indices)
            ranks.add(if (clips[index] != null) Int.MAX_VALUE else defaultRank(actors[index]))
        return FocusMath.defaultIndex(ranks)
    }

    /**
     *  The visible candidate whose center is nearest to ([x], [y]) in stage coordinates, or -1. With [avoidDestructive],
     *  a destructive (red) button is taken only when nothing else is visible.
     */
    fun nearestIndex(x: Float, y: Float, avoidDestructive: Boolean = false): Int {
        if (avoidDestructive) {
            val index = nearestIndex(x, y) { clips[it] == null && !isDestructive(actors[it]) }
            if (index >= 0 && clips[index] == null && !isDestructive(actors[index])) return index
        }
        return nearestIndex(x, y) { clips[it] == null }
    }

    /** Nearest by center among the indices [eligible] accepts; the others count as far away (may still be returned). */
    private fun nearestIndex(x: Float, y: Float, eligible: (Int) -> Boolean): Int {
        val xs = ArrayList<Float>(size)
        val ys = ArrayList<Float>(size)
        for (index in actors.indices) {
            val ok = eligible(index)
            xs.add(if (ok) rects[index].x + rects[index].width / 2 else FAR_AWAY)
            ys.add(if (ok) rects[index].y + rects[index].height / 2 else FAR_AWAY)
        }
        return FocusMath.nearestIndex(xs, ys, x, y)
    }

    companion object {
        /** Off-screen stand-in for a candidate [nearestIndex] must not pick. */
        private const val FAR_AWAY = Float.MAX_VALUE / 4

        /**
         *  Whether [actor] can take focus. [allowDisabled] keeps a widget that is disabled (or made untouchable) after it
         *  took focus: the religion pickers disable the belief button the player just selected, and the ring must stay
         *  on it rather than jump to its neighbor. Moving never enters a disabled widget.
         */
        fun isCandidate(actor: Actor, allowDisabled: Boolean = false): Boolean {
            if (actor.width <= 0f || actor.height <= 0f) return false
            // Tables are childrenOnly-touchable, yet touches on their children reach their listeners (e.g. a Civilopedia
            // link line with onClick), so only Touchable.disabled rules an actor out
            if (actor.touchable == Touchable.disabled && !allowDisabled) return false
            // One target for its slider and +/- buttons
            if (actor is UncivSlider) return allowDisabled || !actor.isDisabled
            if (actor is Disableable && actor.isDisabled && !allowDisabled) return false
            if (actor is Button || actor is SelectBox<*> || actor is Slider || actor is TextField) return true
            val attachments = ActorAttachments.getOrNull(actor)
                ?: return false
            val actions = attachments.activationActions
                ?: return false
            return actions.isNotEmpty()
        }

        /** A destructive button: red, the skin's "negative" style (Disband, Exit, Declare war...). */
        fun isDestructive(actor: Actor): Boolean = actor is TextButton && actor.style === negativeStyle()

        fun defaultRank(actor: Actor): Int {
            // A destructive button is never the default, even when bound to Confirm, so A pressed twice can't disband a
            // unit
            if (isDestructive(actor)) return FocusMath.RANK_NEGATIVE
            val shortcuts = ActorAttachments.getOrNull(actor)?.keyShortcuts
            if (shortcuts != null) {
                if (KeyboardBindings[KeyboardBinding.Confirm] in shortcuts) return FocusMath.RANK_CONFIRM
                if (KeyCharAndCode.RETURN in shortcuts) return FocusMath.RANK_RETURN
            }
            if (actor is Button) return FocusMath.RANK_BUTTON
            return FocusMath.RANK_OTHER
        }

        private fun negativeStyle(): TextButton.TextButtonStyle? =
            BaseScreen.skin.optional("negative", TextButton.TextButtonStyle::class.java)

        /** The actor and all its ancestors are visible. */
        fun isShown(actor: Actor): Boolean {
            var current: Actor? = actor
            while (current != null) {
                if (!current.isVisible) return false
                current = current.parent
            }
            return true
        }

        /** The scroll panes [actor] is inside, innermost first. */
        fun scrollPanesAround(actor: Actor): List<ScrollPane> {
            val panes = ArrayList<ScrollPane>(2)
            var parent = actor.parent
            while (parent != null) {
                if (parent is ScrollPane) panes.add(parent)
                parent = parent.parent
            }
            return panes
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
