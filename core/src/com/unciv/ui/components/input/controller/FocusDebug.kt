package com.unciv.ui.components.input.controller

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Label

/**
 *  Development aid for tuning [FocusHints]: while the controller debug overlay is on, prints the focus candidates and
 *  every focus move to standard output (logcat tag System.out on Android, the console on desktop). Log.debug can't be
 *  used: it is silent in release builds, which the couch APK is.
 */
object FocusDebug {
    private val enabled get() = ControllerInput.showDebugOverlay

    fun dumpCandidates(reason: String, candidates: FocusCandidates) {
        if (!enabled) return
        val sb = StringBuilder()
        sb.append("UncivFocus ").append(reason).append(": ").append(candidates.size).append(" candidates")
        for (index in candidates.actors.indices) {
            val rect = candidates.rects[index]
            sb.append("\nUncivFocus  #").append(index).append(' ').append(describe(candidates.actors[index]))
                .append(" @").append(rect.x.toInt()).append(',').append(rect.y.toInt())
                .append(' ').append(rect.width.toInt()).append('x').append(rect.height.toInt())
            if (candidates.clips[index] != null) sb.append(" (scrolled away)")
        }
        println(sb)
    }

    fun move(direction: NavAction, from: Actor?, to: Actor?, how: String) {
        if (!enabled) return
        println("UncivFocus move $direction: ${describe(from)} -> ${describe(to)} ($how)")
    }

    /** Focus lost when its widget was rebuilt, and given to [to] (found [how]). */
    fun refound(to: Actor?, how: String) {
        if (!enabled) return
        println("UncivFocus refound: ${describe(to)} ($how)")
    }

    /** Class name and the first label's text, e.g. "TechButton 'Pottery'". */
    fun describe(actor: Actor?): String {
        if (actor == null) return "none"
        val name = actor.javaClass.simpleName.ifEmpty { actor.javaClass.superclass?.simpleName ?: "?" }
        val text = firstLabel(actor)?.text?.toString()?.replace('\n', ' ')?.take(30)
            ?: return name
        return "$name '$text'"
    }

    private fun firstLabel(actor: Actor): Label? {
        if (actor is Label) return actor
        if (actor !is Group) return null
        for (child in actor.children) {
            val label = firstLabel(child)
            if (label != null) return label
        }
        return null
    }
}
