package com.unciv.ui.components.input.controller

import com.badlogic.gdx.Input
import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.unciv.models.metadata.ControllerSettings
import com.unciv.ui.components.tilegroups.TileGroup
import com.unciv.ui.components.tilegroups.TileGroupMap
import com.unciv.ui.screens.worldscreen.WorldScreen
import com.unciv.ui.components.widgets.ZoomableScrollPane
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 *  Map mode: a hex cursor on a tile map, separate from the camera. See docs/controller/DESIGN.md, "Map cursor".
 *  [ControllerInput] has one for the world map and one for the City screen's map ([CursorMap] says which map).
 *
 *  - The cursor is a point in stage coordinates (y up); the hovered hex comes from [CursorMap.tileGroupAt]
 *    and gets a gold outline ([MapCursorHighlight]).
 *  - Left stick moves it at a speed that scales with zoom ([MapCursorMath.cursorSpeed]). Movement into the outer 20%
 *    of the view scrolls the camera instead ([MapCursorMath.edgeStep]); the cursor only goes further where the camera
 *    can't, and never leaves the screen.
 *  - Right stick pans the camera; the cursor keeps its place on screen, so its hex changes.
 *  - Jumps (LB/RB, R3) and zooming make the cursor follow a tile while the camera animates ([follow]).
 *  - A/X tap rule ([tap]): A over a plain tile (or nothing) taps the hovered hex, so it always acts on the highlighted
 *    hex; A over anything else (a city banner, a "move here" button, a HUD widget) taps the exact cursor point, so
 *    that actor gets it. X (right-click, "move here") taps the hex, except over a HUD widget, which it right-clicks (the Next Turn menu). "Taps the hex" means its center, or the
 *    first uncovered point when a city banner covers the center ([MapCursorMath.TILE_TAP_FRACTIONS]); the map's tap
 *    listener treats any tap on a banner as a click on that city, whatever the button.
 *
 *  Camera moves use the map's own panning and scrolling (`doKeyOrMousePanning`, `scrollTo`), and actions are
 *  synthesized touches, so no game logic is called directly.
 */
class MapCursor {
    var x = 0f
        private set
    var y = 0f
        private set
    /** Hidden until the controller is used in Map mode; real touch or mouse input hides it again. */
    var isVisible = false
        private set
    /** The tile group under the cursor, or null when it's off the map. */
    var hovered: TileGroup? = null
        private set

    /** False until the first Map-mode frame puts the cursor in the screen's center. */
    var isPlaced = false
        private set
    private val highlight = MapCursorHighlight()

    /** Tile group the cursor is following while the camera scrolls or zooms, and the cursor's offset inside it. */
    private var follow: Actor? = null
    private val followOffset = Vector2()
    /** Keep following for at least this many frames: scroll and zoom actions only start at the next act(). */
    private var followFrames = 0

    private val coords = Vector2()

    fun show() {
        isVisible = true
    }

    /** After real touch or mouse input, or when leaving Map mode. */
    fun hide() {
        isVisible = false
        highlight.isVisible = false
        follow = null
    }

    /** Leaving Map mode for a popup or Pointer mode: hide the highlight, but stay in use so A works right away on return. */
    fun suspend() {
        highlight.isVisible = false
        follow = null
    }

    /** Per-frame update in Map mode. Sticks only move things when [inputEnabled] (input isn't disabled by a load or the AI turn). */
    fun update(stage: Stage, map: CursorMap, state: PadState, delta: Float, settings: ControllerSettings, inputEnabled: Boolean) {
        val mapHolder = map.holder
        if (!isPlaced) {
            x = stage.width / 2
            y = stage.height / 2
            isPlaced = true
        }
        x = x.coerceIn(OUTER_MARGIN, outerMax(stage.width))
        y = y.coerceIn(OUTER_MARGIN, outerMax(stage.height))

        if (inputEnabled) {
            panWithRightStick(mapHolder, state, delta, settings, stage.width, stage.height)
            moveWithLeftStick(mapHolder, state, delta, settings, stage.width, stage.height)
        }
        updateFollow(mapHolder, stage.width, stage.height)

        hovered = map.tileGroupAt(x, y)
        updateHighlight(map)
    }

    private fun moveWithLeftStick(mapHolder: ZoomableScrollPane, state: PadState, delta: Float, settings: ControllerSettings, width: Float, height: Float) {
        val stickX = state.axis(PadAxis.LeftX)
        val stickY = state.axis(PadAxis.LeftY)
        val scale = StickMath.stickScale(stickX, stickY, settings.deadzone)
        if (scale == 0f) return
        follow = null
        isVisible = true
        val speed = MapCursorMath.cursorSpeed(mapHolder.scaleX, min(width, height), settings.mapCursorSpeed)
        val dx = stickX * scale * speed * delta
        val dy = -stickY * scale * speed * delta // stick y points down, stage y up
        val edgeX = width * MapCursorMath.EDGE_FRACTION
        val edgeY = height * MapCursorMath.EDGE_FRACTION
        x = MapCursorMath.edgeStep(x, dx, edgeX, width - edgeX, OUTER_MARGIN, outerMax(width)) { panX(mapHolder, it) }
        y = MapCursorMath.edgeStep(y, dy, edgeY, height - edgeY, OUTER_MARGIN, outerMax(height)) { panY(mapHolder, it) }
    }

    private fun panWithRightStick(mapHolder: ZoomableScrollPane, state: PadState, delta: Float, settings: ControllerSettings, width: Float, height: Float) {
        val stickX = state.axis(PadAxis.RightX)
        val stickY = state.axis(PadAxis.RightY)
        val scale = StickMath.stickScale(stickX, stickY, settings.deadzone)
        if (scale == 0f) return
        follow = null
        isVisible = true
        val speed = min(width, height) * MapCursorMath.PAN_SCREENS_PER_SECOND
        panX(mapHolder, stickX * scale * speed * delta)
        panY(mapHolder, -stickY * scale * speed * delta)
    }

    /**
     *  Moves the view right by [amount] stage units (negative = left) with the map's own keyboard/edge panning, which
     *  respects the explored-region limits. Returns how far the view really moved.
     */
    private fun panX(mapHolder: ZoomableScrollPane, amount: Float): Float {
        val speed = mapHolder.mapPanningSpeed
        if (speed <= 0f) return 0f
        val before = mapHolder.scrollX
        mapHolder.doKeyOrMousePanning(-amount / speed, 0f)
        var moved = mapHolder.scrollX - before
        // World wrap: scrollX jumps by a whole map width when crossing the seam
        if (mapHolder.continuousScrollingX && abs(moved) > mapHolder.maxX / 2)
            moved -= if (moved > 0f) mapHolder.maxX else -mapHolder.maxX
        return moved * mapHolder.scaleX
    }

    /** Moves the view up by [amount] stage units (negative = down); see [panX]. scrollY counts from the top. */
    private fun panY(mapHolder: ZoomableScrollPane, amount: Float): Float {
        val speed = mapHolder.mapPanningSpeed
        if (speed <= 0f) return 0f
        val before = mapHolder.scrollY
        mapHolder.doKeyOrMousePanning(0f, -amount / speed)
        return (before - mapHolder.scrollY) * mapHolder.scaleY
    }

    private fun updateFollow(mapHolder: ZoomableScrollPane, width: Float, height: Float) {
        val target = follow
            ?: return
        if (target.stage == null) {
            follow = null
            return
        }
        target.localToStageCoordinates(coords.set(followOffset))
        x = coords.x.coerceIn(OUTER_MARGIN, outerMax(width))
        y = coords.y.coerceIn(OUTER_MARGIN, outerMax(height))
        if (followFrames > 0) followFrames--
        else if (!mapHolder.isScrolling() && !mapHolder.isZooming()) follow = null
    }

    private fun startFollow(group: Actor, offsetX: Float, offsetY: Float) {
        follow = group
        followOffset.set(offsetX, offsetY)
        followFrames = FOLLOW_MIN_FRAMES
    }

    private fun updateHighlight(map: CursorMap) {
        val group = hovered
        if (!isVisible || group == null) {
            highlight.isVisible = false
            return
        }
        if (highlight.parent !== map.tileMap) {
            // First use, a new screen, or the map's tiles were rebuilt. Added last, so it's drawn above all layers.
            highlight.remove()
            map.tileMap.addActor(highlight)
        }
        highlight.isVisible = true
        highlight.setBounds(group.x, group.y, group.width, group.height)
        // About 2.5 stage units on screen, but never thinner than 3 map units when zoomed in
        highlight.lineWidth = max(3f, 2.5f / map.holder.scaleX)
    }

    /**
     *  A (button 0) or X (button 1): a synthesized tap following the tap rule in the class doc.
     *  While hidden, the first press only shows the cursor, so nothing happens at a spot the player can't see.
     *  Returns true if a tap was sent.
     */
    fun tap(stage: Stage, map: CursorMap, target: InputProcessor?, button: Int): Boolean {
        if (!isVisible) {
            isVisible = true
            return false
        }
        if (target == null) return false
        val mapHolder = map.holder
        val group = hovered
        // X means "move to this hex" (even over a city banner), unless the cursor is over the HUD, where it right-clicks the
        // widget (e.g. the Next Turn button's menu); A goes to the hex unless the cursor is on something else
        val hit = stage.hit(x, y, true)
        val atExactPoint = if (button == Input.Buttons.RIGHT) isHudHit(hit, mapHolder) else !isPlainMapHit(hit, mapHolder)
        if (group == null || atExactPoint) coords.set(x, y)
        else if (!findTileTapPoint(group, stage)) return false
        tapAt(stage, target, button)
        return true
    }

    /**
     *  On the City screen: A ([onWorkedIcon]) taps the hovered tile's citizen icon, which works or frees the tile (or
     *  offers to buy it), and falls back to the tile when it has none; X taps the tile itself, which only selects it
     *  (its info, with Buy and Lock buttons, shows beside the map). Same first-press rule as [tap].
     */
    fun tapCityTile(stage: Stage, target: InputProcessor?, onWorkedIcon: Boolean): Boolean {
        if (!isVisible) {
            isVisible = true
            return false
        }
        if (target == null) return false
        val group = hovered
            ?: return false
        if (!onWorkedIcon || !findWorkedIconPoint(group, stage)) {
            if (!findTileTapPoint(group, stage)) return false
        }
        tapAt(stage, target, Input.Buttons.LEFT)
        return true
    }

    /** Sends a tap at [coords] (stage coordinates) to [target]. */
    private fun tapAt(stage: Stage, target: InputProcessor, button: Int) {
        stage.stageToScreenCoordinates(coords)
        val screenX = coords.x.roundToInt()
        val screenY = coords.y.roundToInt()
        target.touchDown(screenX, screenY, VirtualPointer.POINTER, button)
        target.touchUp(screenX, screenY, VirtualPointer.POINTER, button)
    }

    /**
     *  Puts into [coords] the first of [MapCursorMath.TILE_TAP_FRACTIONS] in [group] where a tap reaches its citizen
     *  icon: the only touchable actor on the City screen's tiles other than the tile groups themselves.
     */
    private fun findWorkedIconPoint(group: TileGroup, stage: Stage): Boolean {
        val tileMap = group.parent?.parent
            ?: return false
        // Not the map itself or one of its layer groups either
        return pixelPointHits(group, stage) { it !is TileGroup && it !== tileMap && it.parent !== tileMap && it.isDescendantOf(tileMap) }
    }

    /** Puts into [coords] the first tap point in [group] (whole screen pixels) whose hit passes [accept]. */
    private inline fun pixelPointHits(group: TileGroup, stage: Stage, accept: (Actor) -> Boolean): Boolean {
        val halfWidth = group.width / 2
        val halfHeight = group.height / 2
        for (fraction in MapCursorMath.TILE_TAP_FRACTIONS) {
            group.localToStageCoordinates(coords.set(halfWidth + fraction.x * halfWidth, halfHeight + fraction.y * halfHeight))
            // Test the point the tap will really reach: whole screen pixels. Near a banner's edge, rounding can move a
            // point from the tile onto the banner (seen on the Odin, where a stage unit is 1.8 pixels).
            stage.stageToScreenCoordinates(coords)
            stage.screenToStageCoordinates(coords.set(coords.x.roundToInt().toFloat(), coords.y.roundToInt().toFloat()))
            val hit = stage.hit(coords.x, coords.y, true)
                ?: continue
            if (accept(hit)) return true
        }
        return false
    }

    /**
     *  Puts into [coords] (stage coordinates) the first of [MapCursorMath.TILE_TAP_FRACTIONS] in [group] where a tap
     *  reaches the tile rather than a city banner or button covering part of it. False if the whole tile is covered.
     */
    // The map's tap listener only acts on a hit that is the tile group itself
    private fun findTileTapPoint(group: TileGroup, stage: Stage): Boolean = pixelPointHits(group, stage) { it === group }

    /** True for hits that belong to the map itself rather than something on it: tiles, gaps between them, nothing. */
    private fun isPlainMapHit(hit: Actor?, mapHolder: ZoomableScrollPane): Boolean {
        if (hit == null) return true
        if (hit is TileGroup || hit is TileGroupMap<*>) return true
        return hit === mapHolder || hit.parent === mapHolder
    }

    /** True for hits on the HUD: anything that isn't part of the map holder. */
    private fun isHudHit(hit: Actor?, mapHolder: ZoomableScrollPane): Boolean = hit != null && !hit.isDescendantOf(mapHolder)

    /**
     *  R3: center the camera on the cursor's hex. If it's already centered there, jump to [home] instead (the selected
     *  unit's tile on the world map, the city center on the City screen). The cursor follows its hex while the camera scrolls.
     */
    fun recenter(stage: Stage, map: CursorMap, home: TileGroup?) {
        isVisible = true
        val group = hovered
        val atCenter = abs(x - stage.width / 2) < CENTERED_TOLERANCE && abs(y - stage.height / 2) < CENTERED_TOLERANCE
        if (group != null && !atCenter) {
            scrollToTile(map.holder, group)
            return
        }
        if (home != null) scrollToTile(map.holder, home)
    }

    /** Puts the cursor on [group]'s center (kept on the screen) and shows it: entering the City screen's map. */
    fun placeOn(group: TileGroup, stage: Stage) {
        group.localToStageCoordinates(coords.set(group.width / 2, group.height / 2))
        x = coords.x.coerceIn(OUTER_MARGIN, outerMax(stage.width))
        y = coords.y.coerceIn(OUTER_MARGIN, outerMax(stage.height))
        isPlaced = true
        isVisible = true
        follow = null
    }

    /** Scrolls the camera to center [group] the way `WorldMapHolder.setCenterPosition` does, without touching selection. */
    private fun scrollToTile(mapHolder: ZoomableScrollPane, group: TileGroup) {
        mapHolder.scrollTo(group.x + group.width / 2, mapHolder.maxY - (group.y + group.height / 2))
        startFollow(group, group.width / 2, group.height / 2)
    }

    /**
     *  After LB/RB fired Prev/Next idle unit: if that selected something or moved the camera, the cursor follows the
     *  newly selected tile (`setCenterPosition` scrolls to it). [selectedTileBefore] and [selectedUnitBefore] are
     *  taken before firing the binding.
     */
    fun followSelection(screen: WorldScreen, selectedTileBefore: Any?, selectedUnitBefore: Any?) {
        isVisible = true
        val mapHolder = screen.mapHolder
        val tile = mapHolder.selectedTile
            ?: return
        val changed = tile !== selectedTileBefore || screen.bottomUnitTable.selectedUnit !== selectedUnitBefore
        if (!changed && !mapHolder.isScrolling()) return
        val group = mapHolder.tileGroups[tile]
            ?: return
        startFollow(group, group.width / 2, group.height / 2)
    }

    /** Before LT/RT zoom: keep the cursor on the same spot of its hex while the zoom animates (the view zooms about its center). */
    fun followDuringZoom() {
        val group = hovered
            ?: return
        group.stageToLocalCoordinates(coords.set(x, y))
        startFollow(group, coords.x, coords.y)
    }

    private companion object {
        /** Distance from the screen edge, in stage units, that the cursor stays inside. */
        const val OUTER_MARGIN = 8f
        const val FOLLOW_MIN_FRAMES = 2
        const val CENTERED_TOLERANCE = 3f

        fun outerMax(size: Float) = max(OUTER_MARGIN, size - OUTER_MARGIN)
    }
}
