package com.unciv.ui.components.input.controller

import com.badlogic.gdx.InputProcessor
import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Stage
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane

/**
 *  Sends the virtual pointer's scroll-wheel notches to the scroll pane under the pointer.
 *
 *  `Stage.scrolled` goes to the stage's scroll focus, not to the actor under the mouse. Unciv's `AutoScrollPane`
 *  takes the focus on mouse enter, but libGDX only fires enter/exit for the mouse on desktop, so on Android the
 *  pointer would scroll whatever had focus last (often nothing). So for each notch the focus is moved, for the
 *  duration of that one event, to the nearest scroll pane under the pointer that can scroll in that direction.
 *  The event itself still goes through the input processor.
 */
internal object PointerScrollFocus {
    private val coords = Vector2()

    fun scrolledAt(target: InputProcessor, screenX: Int, screenY: Int, amountX: Float, amountY: Float) {
        if (target !is Stage) {
            target.scrolled(amountX, amountY)
            return
        }
        val pane = findScrollPane(target, screenX, screenY, vertical = amountY != 0f)
        val saved = target.scrollFocus
        if (pane == null || pane === saved) {
            target.scrolled(amountX, amountY)
            return
        }
        target.scrollFocus = pane
        try {
            target.scrolled(amountX, amountY)
        } finally {
            if (target.scrollFocus === pane) target.scrollFocus = saved
        }
    }

    private fun findScrollPane(stage: Stage, screenX: Int, screenY: Int, vertical: Boolean): ScrollPane? {
        stage.screenToStageCoordinates(coords.set(screenX.toFloat(), screenY.toFloat()))
        var actor: Actor? = stage.hit(coords.x, coords.y, true)
        while (actor != null) {
            if (actor is ScrollPane && (if (vertical) actor.isScrollY else actor.isScrollX)) return actor
            actor = actor.parent
        }
        return null
    }
}
