package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import com.badlogic.gdx.scenes.scene2d.Actor
import com.unciv.ui.screens.worldscreen.WorldScreen

/**
 *  The world screen's HUD hints that geometry and [HudRules] can't express, without touching its files.
 */
internal object HudFocus {
    private val panelRect = Rectangle()
    private val fromRect = Rectangle()

    /**
     *  The left edge as one column (unit panel, unit actions, diplomacy, policies, tech): Up from the unit panel goes to
     *  the nearest widget above it in its strip, and Down from a widget above the panel in that strip comes back to it,
     *  even across the map's left edge (more than [HudRules.MAP_GAP_FRACTION] of the stage), where [HudRules] would
     *  return to the map. Right or B still reach the map. Null (the usual rules) elsewhere or when nothing is that way.
     */
    fun leftColumn(screen: WorldScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        if (direction != NavAction.Up && direction != NavAction.Down) return null
        val panel = screen.bottomUnitTable
        if (!panel.isVisible || panel.stage == null) return null
        FocusCandidates.stageBounds(panel, panelRect)
        val inPanel = from.isDescendantOf(panel)
        if (direction == NavAction.Up) {
            if (!inPanel) return null
            // Moves straight up inside the panel (from its stats to the unit's name) are geometry's; its close button
            // up in the corner isn't "up" from the left arrow
            FocusCandidates.stageBounds(from, fromRect)
            if (candidates.best(from, direction, panel, accept = { rect -> overlapsHorizontally(rect, fromRect) }) >= 0) return null
        } else {
            if (inPanel) return null
            FocusCandidates.stageBounds(from, fromRect)
            if (!overlapsHorizontally(fromRect, panelRect) || fromRect.y < panelRect.y + panelRect.height) return null
        }
        val index = candidates.best(from, direction, accept = { rect -> overlapsHorizontally(rect, panelRect) })
        return if (index >= 0) candidates.actors[index] else null
    }

    private fun overlapsHorizontally(a: Rectangle, b: Rectangle): Boolean = a.x < b.x + b.width && b.x < a.x + a.width
}
