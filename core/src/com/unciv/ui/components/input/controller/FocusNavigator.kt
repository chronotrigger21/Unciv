package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.SelectBox
import com.badlogic.gdx.scenes.scene2d.ui.Slider
import com.badlogic.gdx.scenes.scene2d.ui.TextField
import com.unciv.models.metadata.ControllerSettings
import com.unciv.ui.components.input.ActivationTypes
import com.unciv.ui.components.input.ActorAttachments
import com.unciv.ui.components.input.KeyboardBinding
import com.unciv.ui.components.input.KeyboardBindings
import com.unciv.ui.components.input.activate
import com.unciv.ui.components.tilegroups.TileGroup
import com.unciv.ui.components.widgets.UncivSlider

/**
 *  What Focus mode is focusing: the world screen's HUD (the unit action bar after Y, or the whole HUD after the d-pad
 *  left the map), a popup, or a whole screen other than the world map.
 */
enum class FocusScope { Hud, Popup, Screen }

/**
 *  Focus mode: a highlight that the d-pad or left stick moves between the widgets under one root.
 *  See docs/controller/DESIGN.md, "Focus navigator".
 *
 *  - Candidates come from [FocusCandidates]; direction choice is [SpatialScoring]. Focus scrolls into view inside
 *    scroll panes, and when nothing lies in a direction the surrounding pane scrolls a page instead.
 *  - A activates: Unciv activation actions, else a synthesized tap. SelectBox opens its dropdown, which is then its own
 *    focus context (up/down choose, A confirms, B cancels). TextField gets keyboard focus and the on-screen keyboard; B
 *    ends editing. Sliders change by one step with left/right (up/down when vertical). X sends a right-click / long press.
 *  - Popups default to their Confirm-bound button ([FocusCandidates.defaultIndex]). The unit action bar starts on its
 *    first button and is left after an action, as in Phase 2.
 *  - Screens wait [SCREEN_SETTLE_SECONDS] before picking their default (screens scroll to their starting point a frame
 *    or two after they show) and give up after [SCREEN_WAIT_SECONDS] without candidates (then Pointer mode takes over).
 *  - [FocusHints] for the [hintContext] (the screen or popup) can set the default, explicit neighbors, Start's button
 *    and LB / RB.
 *  - The whole world-screen HUD ([openFromMap]) hands back to the map when a move would cross it ([HudRules]).
 *  - [ControllerOverlay] draws the ring from [ringBounds].
 */
class FocusNavigator {
    /** The root focus is limited to; null when Focus mode is off. */
    var container: Group? = null
        private set
    var scope = FocusScope.Hud
        private set
    /** The focused widget. Can be null in a popup whose content isn't there yet; it's picked as soon as it is. */
    var focused: Actor? = null
        private set
    val isActive get() = container != null
    /** The screen or popup whose [FocusHints] apply. */
    var hintContext: Any? = null
        private set
    /** The whole world-screen HUD: a d-pad move toward the map leaves Focus mode ([HudRules.decide]). */
    var exitsToMap = false
        private set
    /** False after real touch input: the ring is hidden, and the next d-pad or A press only shows it again. */
    var isRingVisible = true
        private set
    /** The focused SelectBox while its dropdown is open. */
    var dropdown: SelectBox<*>? = null
        private set

    val candidates = FocusCandidates()
    private val repeater = DirectionRepeater()
    private var stickDirection: NavAction? = null
    private var sinceCollect = 0f
    /** After an action in the unit action bar: close after this many frames, unless a popup took over first. */
    private var closeAfterFrames = 0
    /** Screen scope: seconds since it opened without focus. */
    private var waited = 0f
    /** Center of the last focused widget in stage coordinates, to find its neighbor if it disappears. */
    var lastCenterX = 0f
        private set
    var lastCenterY = 0f
        private set
    /** Screen scope: where focus was when the screen was left, for once it has settled (NaN: use the default). */
    private var pendingX = Float.NaN
    private var pendingY = Float.NaN
    private val coords = Vector2()
    private val tempRect = Rectangle()
    /** Seconds until the focus opened with is scrolled into view again (0: done). */
    private var rescrollIn = 0f

    /**
     *  Starts Focus mode on [root]. Focus goes to [preferred] if it's a candidate, else to the candidate nearest
     *  ([preferredX], [preferredY]) if given, else the default. A HUD root with no candidates stays off (returns false);
     *  a popup stays on and waits for its content.
     */
    fun open(root: Group, scope: FocusScope, preferred: Actor? = null, preferredX: Float = Float.NaN, preferredY: Float = Float.NaN,
             context: Any? = null, excluded: Actor? = null, exitsToMap: Boolean = false): Boolean {
        close()
        container = root
        this.scope = scope
        hintContext = context
        candidates.excluded = excluded
        candidates.walkInto = walkIntoFor(context)
        this.exitsToMap = exitsToMap
        candidates.collect(root)
        FocusDebug.dumpCandidates("open $scope ${FocusDebug.describe(root)}", candidates)
        var index = candidates.indexOf(preferred)
        // A screen whose remembered widget is gone, or that has none, waits until it has settled (see update) before
        // focusing the candidate nearest to where focus was, or its default: the New Game screen rebuilds its player rows
        // after the nation picker closes, and they were all still at one spot.
        if (scope == FocusScope.Screen && index < 0) {
            pendingX = preferredX
            pendingY = preferredY
            return true
        }
        if (index < 0 && !preferredX.isNaN()) index = candidates.nearestIndex(preferredX, preferredY)
        if (index < 0) index = defaultIndex()
        if (index >= 0) setFocus(candidates.actors[index], scroll = true)
        // A popup that has just opened may not be laid out yet (the Options popup reopened after a new UI scale had all its
        // widgets at one spot), so scroll the focus into view again once it has settled
        rescrollIn = LOST_SETTLE_SECONDS
        if (focused == null && scope == FocusScope.Hud) {
            close()
            return false
        }
        return true
    }

    fun close() {
        closeDropdown(choose = false)
        val current = focused
        if (current != null && isEditing(current)) endEditing(current)
        container = null
        focused = null
        hintContext = null
        exitsToMap = false
        waited = 0f
        pendingX = Float.NaN
        pendingY = Float.NaN
        candidates.clear()
        candidates.excluded = null
        candidates.walkInto = null
        repeater.reset()
        stickDirection = null
        closeAfterFrames = 0
        isRingVisible = true
        rescrollIn = 0f
    }

    /**
     *  The d-pad left the map in [direction] at ([fromX], [fromY]) (stage coordinates): focus the HUD widget that way under
     *  [root], never walking [excluded] (the map). Returns false, with Focus mode off, if there's none.
     */
    fun openFromMap(root: Group, excluded: Actor, context: Any, fromX: Float, fromY: Float, direction: NavAction, repeatDelay: Float,
                    scope: FocusScope = FocusScope.Hud): Boolean {
        close()
        candidates.excluded = excluded
        candidates.walkInto = walkIntoFor(context)
        candidates.collect(root)
        val index = HudRules.entryIndex(fromX, fromY, candidates.rects, direction)
        if (index < 0) {
            close()
            return false
        }
        val actor = candidates.actors[index]
        open(root, scope, actor, context = context, excluded = excluded, exitsToMap = scope == FocusScope.Hud)
        // A held d-pad repeats inside the HUD after the usual delay, not on the very next frame
        repeater.prime(direction, repeatDelay)
        return focused != null
    }

    /** Leave the unit action bar after the action that just ran, unless it opened a popup (then focus returns here). */
    fun closeSoon() {
        closeAfterFrames = 2
    }

    /** Real touch or mouse input: hide the ring (the unit action bar closes, as in Phase 2). */
    fun onRealInput() {
        if (!isActive) return
        if (scope == FocusScope.Hud) {
            close()
            return
        }
        closeDropdown(choose = false)
        isRingVisible = false
    }

    private fun defaultIndex(): Int {
        if (candidates.size == 0) return -1
        if (scope == FocusScope.Hud) return 0
        val context = hintContext
        if (context != null) {
            val hinted = FocusHints.forContext(context).defaultFocus?.invoke(context, candidates)
            val index = candidates.indexOf(hinted)
            if (index >= 0) return index
        }
        return candidates.defaultIndex()
    }

    /**
     *  Per frame: keeps focus on a live candidate (containers rebuild their buttons, popups fill in their content late),
     *  scrolls with the right stick and repeats held directions. Closes when the root is gone.
     */
    fun update(state: PadState, delta: Float, settings: ControllerSettings, scrollSpeed: Float) {
        val root = container
            ?: return
        if (closeAfterFrames > 0) {
            closeAfterFrames--
            if (closeAfterFrames == 0) close()
            return
        }
        if (root.stage == null || !FocusCandidates.isShown(root)) {
            close()
            return
        }
        val box = dropdown
        if (box != null && !isDropdownOpen(box)) dropdown = null
        if (rescrollIn > 0f) {
            rescrollIn -= delta
            val shown = focused
            if (rescrollIn <= 0f && shown != null && shown.stage != null) setFocus(shown, scroll = true)
        }

        val current = focused
        if (current == null || !isValid(current, root)) {
            sinceCollect += delta
            // A focused widget that just went (its page or row was rebuilt) is re-found by position once the new layout
            // has settled: on the first frame the rebuilt widgets can all sit at one spot (A on an Empire Overview
            // religion icon put focus on the page's header)
            val settle = when {
                current != null -> LOST_SETTLE_SECONDS
                scope == FocusScope.Screen -> SCREEN_SETTLE_SECONDS
                else -> RECOLLECT_SECONDS
            }
            if (sinceCollect >= settle) refocus(root)
            if (focused == null && scope == FocusScope.Hud) {
                close()
                return
            }
            if (focused == null && scope == FocusScope.Screen) {
                waited += delta
                if (waited >= SCREEN_WAIT_SECONDS) {
                    close()
                    return
                }
            }
        } else sinceCollect = 0f

        val scale = StickMath.stickScale(state.axis(PadAxis.RightX), state.axis(PadAxis.RightY))
        if (scale > 0f && dropdown == null) {
            val dx = state.axis(PadAxis.RightX) * scale * scrollSpeed * delta
            val dy = state.axis(PadAxis.RightY) * scale * scrollSpeed * delta
            val reading = readingPane()
            if (reading != null) FocusScrolling.scrollPaneBy(reading, dx, dy)
            else FocusScrolling.scrollBy(focused, root, dx, dy)
        }

        stickDirection = StickMath.stickDirection(state.axis(PadAxis.LeftX), state.axis(PadAxis.LeftY), stickDirection)
        val held = dpadDirection(state) ?: stickDirection
        val step = repeater.update(held, delta, settings.repeatDelay, settings.repeatInterval)
            ?: return
        move(step)
    }

    private fun refocus(root: Group) {
        sinceCollect = 0f
        candidates.collect(root)
        val hadFocus = focused != null
        focused = null
        if (!hadFocus) FocusDebug.dumpCandidates("default ${FocusDebug.describe(root)}", candidates)
        val x = if (hadFocus) lastCenterX else pendingX
        val y = if (hadFocus) lastCenterY else pendingY
        pendingX = Float.NaN
        pendingY = Float.NaN
        if (x.isNaN()) {
            val index = defaultIndex()
            if (index >= 0) setFocus(candidates.actors[index], scroll = true)
            return
        }
        var index = candidates.indexOf(hintedRefocus(x, y))
        if (index < 0) {
            // The rebuilt widget at the same spot, even disabled: the Empire Overview's religion icons are rebuilt with the
            // chosen one disabled, and focus jumped to the page's header (as with "disabled focus stays" in isValid).
            // Never a destructive button, as for the default: Back from the Diplomacy screen's gift menu put the ring on
            // "Declare war", one A press from a war.
            val same = widgetAt(root, x, y)
            if (same != null && !FocusCandidates.isDestructive(same)) {
                FocusDebug.refound(same, "same spot")
                setFocus(same, scroll = true)
                return
            }
            index = candidates.nearestIndex(x, y, avoidDestructive = true)
        }
        if (index >= 0) setFocus(candidates.actors[index], scroll = true)
    }

    /**
     *  The widget that could take focus (disabled or not) under ([x], [y]) in stage coordinates, inside [root] and not in
     *  the excluded subtree, or null.
     */
    private fun widgetAt(root: Group, x: Float, y: Float): Actor? {
        val stage = root.stage
            ?: return null
        var actor: Actor? = stage.hit(x, y, false)
        while (actor != null && actor !== root && !FocusCandidates.isCandidate(actor, allowDisabled = true)) actor = actor.parent
        if (actor == null || actor === root || !actor.isDescendantOf(root)) return null
        val excluded = candidates.excluded
        if (excluded != null && actor.isDescendantOf(excluded)) return null
        if (actor is TileGroup) return null
        val into = candidates.walkInto
        if (into != null && into(actor)) return null // walked into, never a stop itself (the unit panel)
        return if (FocusCandidates.isShown(actor)) actor else null
    }

    /** The context's [FocusHint.refocus] for focus lost at ([x], [y]), if any. */
    private fun hintedRefocus(x: Float, y: Float): Actor? {
        val context = hintContext
            ?: return null
        return FocusHints.forContext(context).refocus?.invoke(context, candidates, x, y)
    }

    private fun isValid(actor: Actor, root: Group): Boolean =
        actor.stage != null && actor.isDescendantOf(root) && FocusCandidates.isShown(actor) &&
            FocusCandidates.isCandidate(actor, allowDisabled = true)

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
        if (!isRingVisible) {
            isRingVisible = true
            return
        }
        val box = dropdown
        if (box != null) {
            moveInDropdown(box, direction)
            return
        }
        val current = focused
        if (current == null || !isValid(current, root)) {
            refocus(root)
            return
        }
        val editing = editingField()
        if (editing != null) endEditing(editing)
        if (adjustSlider(current, direction)) return
        candidates.collect(root)
        val hinted = hintedNeighbor(current, direction)
        if (hinted != null) {
            FocusDebug.move(direction, current, hinted, "hint")
            setFocus(hinted, scroll = true)
            selectIfHinted(hinted)
            return
        }
        // Inside a list that can still scroll this way, stay in it: its next item (even one scrolled out of view) beats
        // anything outside, e.g. Up in Options -> Display goes to the dropdown above, not the tab bar. Page if it has none.
        val pane = FocusScrolling.scrollablePaneAround(current, root, direction)
        val stage = root.stage
        FocusCandidates.stageBounds(current, tempRect)
        val outOfBar = if (pane == null) null else outOfSidewaysBar(current, pane, direction)
        if (outOfBar != null) {
            FocusDebug.move(direction, current, outOfBar, "out of the bar")
            setFocus(outOfBar, scroll = true)
            return
        }
        val hudFilter: ((Rectangle) -> Boolean)? = if (exitsToMap && pane == null && stage != null)
            { rect -> !HudRules.isFarSideways(tempRect, rect, direction, stage.width, stage.height) && !HudRules.isSameRowVertically(tempRect, rect, direction) }
            else null
        var best = -1
        // Left / Right in the HUD: the row first (HudRules.isInRow), then anything that way, for HudRules.decide
        if (hudFilter != null && (direction == NavAction.Left || direction == NavAction.Right))
            best = candidates.best(current, direction, pane, { rect -> hudFilter(rect) && HudRules.isInRow(tempRect, rect) })
        if (best < 0) best = candidates.best(current, direction, pane, hudFilter)
        if (scope == FocusScope.Popup && current is TextField && (direction == NavAction.Up || direction == NavAction.Down))
            best = preferDefaultInRow(best, direction)
        if (exitsToMap && pane == null) {
            val to = if (best >= 0) candidates.rects[best] else null
            val decision = if (stage == null) HudRules.Move.ToWidget
                else HudRules.decide(tempRect, to, direction, stage.width, stage.height)
            if (decision == HudRules.Move.ToMap) {
                FocusDebug.move(direction, current, null, "back to the map")
                close()
                return
            }
            if (decision == HudRules.Move.Stay) {
                FocusDebug.move(direction, current, if (best >= 0) candidates.actors[best] else null, "stay, not that one")
                return
            }
        }
        FocusDebug.move(direction, current, if (best >= 0) candidates.actors[best] else null, if (best >= 0) "geometry" else "page")
        if (best >= 0) {
            setFocus(candidates.actors[best], scroll = true)
            selectIfHinted(candidates.actors[best])
        }
        // In the world HUD the largest pane would be the map itself
        else if (pane != null || !exitsToMap) FocusScrolling.page(current, root, direction)
    }

    /**
     *  Left / Right in a bar that only scrolls sideways (a tab bar), at the edge of its view: the widget beside the bar in
     *  the same row (Options' close button, the Civilopedia's back, search and close buttons), if there is one, rather than
     *  the next tab hidden past the edge. Those were reachable only after the last tab; LB / RB still step through the
     *  tabs. Null when a visible widget in the bar lies that way, or nothing beside it.
     */
    private fun outOfSidewaysBar(current: Actor, pane: ScrollPane, direction: NavAction): Actor? {
        if (direction != NavAction.Left && direction != NavAction.Right) return null
        if (pane.isScrollY) return null
        val visibleNext = candidates.best(current, direction, pane, acceptActor = { actor -> candidates.clips[candidates.indexOf(actor)] == null })
        if (visibleNext >= 0) return null
        val beside = candidates.best(current, direction, accept = { rect -> HudRules.isInRow(tempRect, rect) },
            acceptActor = { actor -> !actor.isDescendantOf(pane) })
        return if (beside >= 0) candidates.actors[beside] else null
    }

    /** Up / Down from a text field into a button row: the row's default button ([FocusMath.preferDefaultInRow]). */
    private fun preferDefaultInRow(best: Int, direction: NavAction): Int {
        val ranks = ArrayList<Int>(candidates.size)
        for (index in candidates.actors.indices) ranks.add(FocusCandidates.defaultRank(candidates.actors[index]))
        return FocusMath.preferDefaultInRow(best, candidates.rects, ranks) { index ->
            candidates.clips[index] == null && SpatialScoring.score(tempRect, candidates.rects[index], direction) >= 0f
        }
    }

    private fun walkIntoFor(context: Any?): ((Actor) -> Boolean)? {
        if (context == null) return null
        val walkInto = FocusHints.forContext(context).walkInto
            ?: return null
        return { actor -> walkInto(context, actor) }
    }

    /** The [FocusHints] neighbor of [from] in [direction], if the hint names one that is a candidate. */
    private fun hintedNeighbor(from: Actor, direction: NavAction): Actor? {
        val context = hintContext
            ?: return null
        val hint = FocusHints.forContext(context).neighbor
            ?: return null
        val actor = hint(context, candidates, from, direction)
        if (candidates.indexOf(actor) < 0) return null
        return actor
    }

    /** LB / RB: the previous / next tab ([FocusHints.stepTabs]); focus goes to the new page's tab button. */
    fun stepTabs(forward: Boolean) {
        val root = container
            ?: return
        val context = hintContext
            ?: return
        if (dropdown != null) return
        if (!isRingVisible) {
            isRingVisible = true
            return
        }
        val tab = FocusHints.stepTabs(context, focused, root, forward)
            ?: return
        candidates.collect(root)
        FocusDebug.dumpCandidates("tabs ${FocusDebug.describe(tab)}", candidates)
        if (candidates.indexOf(tab) >= 0) setFocus(tab, scroll = true)
    }

    /**
     *  Start: press the context's [FocusHint.primary] button ("Pick" on picker screens), if it's showing and enabled.
     *  Synthesized taps go through [tapAt]. Returns true if there was one to press.
     */
    fun pressPrimary(tapAt: (stageX: Float, stageY: Float) -> Unit): Boolean {
        val actor = primaryButton()
            ?: return false
        if (!actor.activate(ActivationTypes.Tap)) {
            actor.localToStageCoordinates(coords.set(actor.width / 2, actor.height / 2))
            tapAt(coords.x, coords.y)
        }
        return true
    }

    /** The button Start would press ([FocusHint.primary]) if it's showing and enabled, else null. */
    fun primaryButton(): Actor? {
        val root = container
            ?: return null
        val context = hintContext
            ?: return null
        val actor = FocusHints.forContext(context).primary?.invoke(context)
            ?: return null
        if (actor.stage == null || !actor.isDescendantOf(root)) return null
        if (!FocusCandidates.isShown(actor) || !FocusCandidates.isCandidate(actor)) return null
        return actor
    }

    /** LT / RT: a page up or down in the scroll pane around the focus (or the root's main one). */
    fun page(down: Boolean) {
        val root = container
            ?: return
        if (dropdown != null) return
        val direction = if (down) NavAction.Down else NavAction.Up
        val reading = readingPane()
        if (reading != null) FocusScrolling.pagePane(reading, direction)
        else FocusScrolling.page(focused, root, direction)
    }

    /** The context's [FocusHint.readingPane], if it has one on the stage. */
    private fun readingPane(): ScrollPane? {
        val context = hintContext
            ?: return null
        val pane = FocusHints.forContext(context).readingPane?.invoke(context)
            ?: return null
        return if (pane.stage != null) pane else null
    }

    /** After a d-pad move onto [actor]: activate it too if the context's [FocusHint.selectOnFocus] says so. */
    private fun selectIfHinted(actor: Actor) {
        val context = hintContext
            ?: return
        val select = FocusHints.forContext(context).selectOnFocus
            ?: return
        if (select(context, actor)) actor.activate(ActivationTypes.Tap)
    }

    private fun setFocus(actor: Actor, scroll: Boolean) {
        focused = actor
        FocusCandidates.stageBounds(actor, tempRect)
        lastCenterX = tempRect.x + tempRect.width / 2
        lastCenterY = tempRect.y + tempRect.height / 2
        if (scroll) FocusScrolling.scrollIntoView(actor)
    }

    /**
     *  A ([secondary] false) or X ([secondary] true) on the focused widget. Synthesized taps go through [tapAt] (stage
     *  coordinates).
     *
     *  @return true if Focus mode should stay on in the unit action bar: after paging its actions ("Show more" / "Back"),
     *  after widgets that keep focus (dropdown, text field, slider), or when X did nothing. Popups ignore it.
     */
    fun activate(secondary: Boolean, tapAt: (stageX: Float, stageY: Float) -> Unit): Boolean {
        if (!isRingVisible) {
            isRingVisible = true
            return true
        }
        val box = dropdown
        if (box != null) {
            if (!secondary) closeDropdown(choose = true)
            return true
        }
        val actor = focused
            ?: return true
        if (secondary) return !actor.activate(ActivationTypes.RightClick)
        when (actor) {
            is SelectBox<*> -> {
                actor.showScrollPane()
                if (isDropdownOpen(actor)) dropdown = actor
                return true
            }
            is TextField -> {
                if (isEditing(actor)) endEditing(actor)
                else beginEditing(actor)
                return true
            }
            is Slider, is UncivSlider -> return true
        }
        val paging = isPagingButton(actor)
        val context = hintContext
        if (context != null) FocusHints.forContext(context).activated?.invoke(context, actor)
        if (!actor.activate(ActivationTypes.Tap)) {
            actor.localToStageCoordinates(coords.set(actor.width / 2, actor.height / 2))
            tapAt(coords.x, coords.y)
        }
        return paging
    }

    /** B: closes an open dropdown or ends text editing. Returns false if it did neither (then B means "back"). */
    fun cancel(): Boolean {
        if (dropdown != null) {
            closeDropdown(choose = false)
            return true
        }
        val editing = editingField()
            ?: return false
        endEditing(editing)
        return true
    }

    //region Widgets

    private fun isDropdownOpen(box: SelectBox<*>): Boolean = box.scrollPane.hasParent() && box.list.isTouchable

    private fun moveInDropdown(box: SelectBox<*>, direction: NavAction) {
        val list = box.list
        val index = FocusMath.listStep(list.selectedIndex, list.items.size, direction)
        if (index < 0) return
        list.selectedIndex = index
        itemBounds(box, index, tempRect)
        box.scrollPane.scrollTo(tempRect.x, tempRect.y, tempRect.width, tempRect.height)
    }

    /** The bounds of item [index] of [box]'s open list, in the list's own coordinates (as libGDX's List draws it). */
    private fun itemBounds(box: SelectBox<*>, index: Int, out: Rectangle): Rectangle {
        val list = box.list
        val background = list.style.background
        val top = background?.topHeight ?: 0f
        val left = background?.leftWidth ?: 0f
        val right = background?.rightWidth ?: 0f
        val itemHeight = list.itemHeight
        return out.set(left, list.height - top - (index + 1) * itemHeight, list.width - left - right, itemHeight)
    }

    private fun closeDropdown(choose: Boolean) {
        @Suppress("UNCHECKED_CAST")
        val box = dropdown as SelectBox<Any>?
            ?: return
        dropdown = null
        if (!isDropdownOpen(box)) return
        val list = box.list
        if (choose) {
            // As libGDX's own click on the list: clearing first makes choosing the current item fire a change event too
            val selected = list.selected
            if (selected != null) box.selection.items().clear()
            box.selection.choose(selected)
        } else {
            list.selection.set(box.selected)
        }
        box.hideScrollPane()
    }

    /**
     *  The text field in the container being edited, focused or not: popups such as AskTextPopup give their field the
     *  keyboard focus (and open the on-screen keyboard) themselves while focus sits on their OK button.
     */
    private fun editingField(): TextField? {
        val root = container
            ?: return null
        val field = root.stage?.keyboardFocus as? TextField
            ?: return null
        return if (field.isDescendantOf(root)) field else null
    }

    private fun isEditing(actor: Actor): Boolean = actor is TextField && actor.stage != null && actor.stage.keyboardFocus === actor

    private fun beginEditing(field: TextField) {
        val stage = field.stage
            ?: return
        stage.keyboardFocus = field
        field.selectAll()
        field.onscreenKeyboard.show(field)
    }

    private fun endEditing(actor: Actor) {
        val field = actor as? TextField
            ?: return
        field.onscreenKeyboard.close()
        val stage = field.stage
            ?: return
        if (stage.keyboardFocus === field) stage.keyboardFocus = null
    }

    /** Left/right (up/down on a vertical slider) change a focused slider by one step. Returns false for other directions. */
    private fun adjustSlider(actor: Actor, direction: NavAction): Boolean {
        val slider = when (actor) {
            is Slider -> actor
            is UncivSlider -> innerSlider(actor)
            else -> null
        } ?: return false
        val vertical = slider.isVertical
        val alongAxis = if (vertical) direction == NavAction.Up || direction == NavAction.Down
            else direction == NavAction.Left || direction == NavAction.Right
        if (!alongAxis) return false
        if (slider.isDisabled) return true
        val increase = direction == NavAction.Right || direction == NavAction.Up
        if (actor is UncivSlider && pressPlusMinus(actor, increase)) return true
        // ProgressBar.setValue fires a ChangeEvent, so the slider's listeners run as if it was dragged
        slider.value = FocusMath.sliderStep(slider.value, slider.minValue, slider.maxValue, slider.stepSize, increase)
        return true
    }

    private fun innerSlider(group: UncivSlider): Slider? {
        for (child in group.children) if (child is Slider) return child
        return null
    }

    /** UncivSlider's own +/- buttons (first and last clickable child) respect its snap values; use them when present. */
    private fun pressPlusMinus(group: UncivSlider, increase: Boolean): Boolean {
        var minus: Actor? = null
        var plus: Actor? = null
        for (child in group.children) {
            if (child is Slider) continue
            if (ActorAttachments.getOrNull(child)?.activationActions.isNullOrEmpty()) continue
            if (minus == null) minus = child
            plus = child
        }
        if (minus == null || plus == null || minus === plus) return false
        val button = if (increase) plus else minus
        // At either end the button is untouchable: nothing to do
        if (button.touchable == Touchable.enabled) button.activate(ActivationTypes.Tap)
        return true
    }

    //endregion

    /**
     *  The ring's bounds in stage coordinates, clipped to the scroll panes around the widget: the focused widget, or the
     *  chosen item of an open dropdown. Returns the actor the ring belongs to (for its stage), or null if nothing to draw.
     */
    fun ringBounds(out: Rectangle): Actor? {
        if (!isRingVisible) return null
        val box = dropdown
        if (box != null) {
            val list = box.list
            val index = list.selectedIndex
            if (index < 0) return null
            itemBounds(box, index, tempRect)
            list.localToStageCoordinates(coords.set(tempRect.x, tempRect.y))
            val x = coords.x
            val y = coords.y
            list.localToStageCoordinates(coords.set(tempRect.x + tempRect.width, tempRect.y + tempRect.height))
            out.set(x, y, coords.x - x, coords.y - y)
            return if (clipToPanes(list, out)) list else null
        }
        val actor = focused
            ?: return null
        if (actor.stage == null) return null // gone, about to be re-found
        FocusCandidates.stageBounds(actor, out)
        return if (clipToPanes(actor, out)) actor else null
    }

    private val paneRect = Rectangle()

    private fun clipToPanes(actor: Actor, rect: Rectangle): Boolean {
        var parent = actor.parent
        while (parent != null) {
            if (parent is ScrollPane) {
                FocusCandidates.stageBounds(parent, paneRect)
                val left = maxOf(rect.x, paneRect.x)
                val bottom = maxOf(rect.y, paneRect.y)
                val right = minOf(rect.x + rect.width, paneRect.x + paneRect.width)
                val top = minOf(rect.y + rect.height, paneRect.y + paneRect.height)
                if (right <= left || top <= bottom) return false
                rect.set(left, bottom, right - left, top - bottom)
            }
            parent = parent.parent
        }
        return true
    }

    companion object {
        /** How often a popup still waiting for focusable content is walked again. */
        const val RECOLLECT_SECONDS = 0.25f
        /** A focused widget that was removed is re-found after this long, once the rebuilt layout has settled. */
        const val LOST_SETTLE_SECONDS = 0.1f
        /** A new screen picks its default focus after this long, once it has scrolled to its starting point. */
        const val SCREEN_SETTLE_SECONDS = 0.15f
        /** A screen with no candidates for this long falls back to Pointer mode. */
        const val SCREEN_WAIT_SECONDS = 1f

        /** The unit action bar's paging buttons ("Show more" / "Back"), recognized by their key bindings. */
        private fun isPagingButton(actor: Actor): Boolean {
            val shortcuts = ActorAttachments.getOrNull(actor)?.keyShortcuts
                ?: return false
            return KeyboardBindings[KeyboardBinding.ShowAdditionalActions] in shortcuts
                || KeyboardBindings[KeyboardBinding.HideAdditionalActions] in shortcuts
        }

        /** [actor]'s bounds in stage coordinates, written into [out]. */
        fun stageBounds(actor: Actor, out: Rectangle): Rectangle = FocusCandidates.stageBounds(actor, out)
    }
}
