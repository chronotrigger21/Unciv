package com.unciv.ui.components.input.controller

import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 *  Where focus was in each context (a popup, or a screen with no popup), so closing a popup can put it back.
 *  See docs/controller/DESIGN.md, "Mode controller".
 *
 *  Everything is held weakly: a closed popup or a disposed screen can be collected, and an entry never keeps the
 *  focused actor (a child of the context) alive. Pure logic on [Any], unit-tested.
 */
class FocusMemory {
    /** The focus container and actor, and the focused actor's center in stage coordinates (to find a neighbor if it's gone). */
    class Entry(container: Any, actor: Any?, val centerX: Float, val centerY: Float) {
        private val containerRef = WeakReference(container)
        private val actorRef = if (actor == null) null else WeakReference(actor)
        val container: Any? get() = containerRef.get()
        val actor: Any? get() = actorRef?.get()
    }

    private val entries = WeakHashMap<Any, Entry>()

    fun remember(context: Any, container: Any, actor: Any?, centerX: Float, centerY: Float) {
        entries[context] = Entry(container, actor, centerX, centerY)
    }

    /** The context was left without focus (e.g. the world screen in Map mode), so returning to it must not restore any. */
    fun forget(context: Any) {
        entries.remove(context)
    }

    /** The saved focus for [context], or null if none or its container is gone. */
    fun recall(context: Any): Entry? {
        val entry = entries[context]
            ?: return null
        if (entry.container == null) return null
        return entry
    }

    /** Drops every context [isGone] says is gone for good (a closed popup), so the debug panel's count stays honest. */
    fun prune(isGone: (Any) -> Boolean) {
        val iterator = entries.keys.iterator()
        while (iterator.hasNext()) if (isGone(iterator.next())) iterator.remove()
    }

    val size get() = entries.size
}
