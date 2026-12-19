package com.unciv.ui.components.input.controller

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.math.Rectangle
import com.unciv.ui.components.input.ActorAttachments
import com.unciv.ui.components.input.KeyboardBinding
import com.unciv.ui.components.input.KeyboardBindings
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Group
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.SplitPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.unciv.ui.components.input.ActivationTypes
import com.unciv.ui.components.input.activate
import com.unciv.ui.screens.civilopediascreen.CivilopediaHistory
import com.unciv.ui.screens.civilopediascreen.CivilopediaScreen
import java.lang.ref.WeakReference

/**
 *  Finds the Civilopedia's parts for its [FocusHints] without touching the screen's file: below the category bar, a
 *  horizontal [SplitPane] holds the entry list's scroll pane (first) and the article's (second). The screen marks the
 *  current category button and the selected entry by tinting them [Color.BLUE].
 */
internal object CivilopediaFocus {
    /** The selected entry in the list, or null. */
    fun selectedEntry(screen: CivilopediaScreen): Actor? {
        val list = entryList(screen)
            ?: return null
        val table = list.actor as? Table
            ?: return null
        for (child in table.children)
            if (child !is Button && child.color == Color.BLUE) return child
        return null
    }

    /** The entry the last d-pad move opened, on [previewScreen], while it may still be the history's current step. */
    private var previewEntry: String? = null
    private var previewScreen = WeakReference<CivilopediaScreen>(null)

    /**
     *  A d-pad move onto [actor]: whether to open it (the selection follows the focus through the list, as the keyboard's
     *  Up / Down do). Opening an entry adds a history step (the back button). With
     *  [ControllerDecisions.CIVILOPEDIA_HISTORY_ON_A_ONLY], a step added by the previous d-pad move is replaced instead:
     *  the history steps back one place without navigating, so the next step prunes it. A ([commit]) keeps it.
     */
    fun selectOnFocus(screen: CivilopediaScreen, actor: Actor): Boolean {
        if (!isEntry(screen, actor)) return false
        if (!ControllerDecisions.CIVILOPEDIA_HISTORY_ON_A_ONLY) return true
        val preview = previewEntry
        val current = CivilopediaHistory.current()
        if (previewScreen.get() === screen && preview != null && current != null && current.entry == preview) {
            CivilopediaHistory.back { } // only moves the history's position; the tap below pushes over the preview...
            // ... unless it opens the entry now current (back where focus started), which pushes nothing: drop the preview
            removeFrom(CivilopediaHistory.position + 1)
        }
        // Back on an entry that is already a step (opened with A, or where focus started): the tap pushes nothing, so it
        // isn't a preview, and the next move must not drop it
        previewEntry = if (CivilopediaHistory.current()?.entry == actor.name) null else actor.name
        previewScreen = WeakReference(screen)
        return true
    }

    /**
     *  A on [actor]: the entry it shows stays a history step. A on the back button while the current step is an entry the
     *  d-pad only passed through: that step is dropped first, so Back returns to the last entry opened with A and leaves
     *  no stale forward step in the history menu (it showed "Contact Me" after moving through it).
     */
    fun commit(screen: CivilopediaScreen, actor: Actor) {
        if (isBackButton(actor)) {
            dropPreview(screen)
            return
        }
        if (!isEntry(screen, actor)) return
        previewEntry = null
    }

    private fun isBackButton(actor: Actor): Boolean {
        val shortcuts = ActorAttachments.getOrNull(actor)?.keyShortcuts
            ?: return false
        return KeyboardBindings[KeyboardBinding.PediaHistory] in shortcuts
    }

    /** Removes the current history step if it is the last one and only a d-pad preview (see [selectOnFocus]). */
    private fun dropPreview(screen: CivilopediaScreen) {
        val preview = previewEntry
        previewEntry = null
        if (!ControllerDecisions.CIVILOPEDIA_HISTORY_ON_A_ONLY || preview == null || previewScreen.get() !== screen) return
        val current = CivilopediaHistory.current()
        if (current == null || current.entry != preview || CivilopediaHistory.position == 0) return
        // A preview is always the last step; Back then goes from the (now missing) position to the one before
        removeFrom(CivilopediaHistory.position)
    }

    /** Removes the history steps from [first] on (the history's iterator is its stack's). */
    private fun removeFrom(first: Int) {
        val iterator = CivilopediaHistory.iterator()
        var index = 0
        while (iterator.hasNext()) {
            iterator.next()
            if (index >= first) iterator.remove()
            index++
        }
    }

    /**
     *  Where focus goes when the focused widget, centered at ([x], [y]) in stage coordinates, was removed. In the entry
     *  list (rebuilt by Back, the history menu and links): the entry now selected. In the article (a link opened another
     *  one): the new article's link nearest that spot, else the selected entry; the nearest widget anywhere was the
     *  category bar. Elsewhere null.
     */
    fun refocusAt(screen: CivilopediaScreen, candidates: FocusCandidates, x: Float, y: Float): Actor? {
        val list = entryList(screen)
            ?: return null
        FocusCandidates.stageBounds(list, paneRect)
        if (paneRect.contains(x, y)) return selectedEntry(screen)
        val article = articlePane(screen)
            ?: return null
        FocusCandidates.stageBounds(article, paneRect)
        if (!paneRect.contains(x, y)) return null
        val xs = ArrayList<Float>(candidates.size)
        val ys = ArrayList<Float>(candidates.size)
        for (index in candidates.actors.indices) {
            val inside = candidates.clips[index] == null && candidates.actors[index].isDescendantOf(article)
            val bounds = candidates.rects[index]
            xs.add(if (inside) bounds.x + bounds.width / 2 else FAR_AWAY)
            ys.add(if (inside) bounds.y + bounds.height / 2 else FAR_AWAY)
        }
        val index = FocusMath.nearestIndex(xs, ys, x, y)
        if (index >= 0 && xs[index] != FAR_AWAY) return candidates.actors[index]
        return selectedEntry(screen)
    }

    private val paneRect = Rectangle()
    private const val FAR_AWAY = Float.MAX_VALUE / 4

    /** Whether [actor] is an entry of the list (not a sub-category header). */
    fun isEntry(screen: CivilopediaScreen, actor: Actor): Boolean {
        if (actor is Button) return false
        val list = entryList(screen)
            ?: return false
        return actor.parent?.parent === list
    }

    /**
     *  Right from the entry list goes into the article (its link lines), or stays when it has none; Left from the article
     *  goes back to the selected entry, and Left from the list stays. Geometry let Right and Left from an entry reach the
     *  category bar above. Null elsewhere.
     */
    fun neighbor(screen: CivilopediaScreen, candidates: FocusCandidates, from: Actor, direction: NavAction): Actor? {
        val list = entryList(screen)
            ?: return null
        val article = articlePane(screen)
            ?: return null
        if (direction == NavAction.Right && from.isDescendantOf(list)) {
            val index = candidates.best(from, direction, article)
            return if (index >= 0) candidates.actors[index] else from
        }
        if (direction == NavAction.Left && from.isDescendantOf(article))
            return selectedEntry(screen) ?: from
        // Nothing lies left of the list: geometry went up to the category bar
        if (direction == NavAction.Left && from.isDescendantOf(list)) return from
        return null
    }

    /** The article's scroll pane, or null. */
    fun articlePane(screen: CivilopediaScreen): ScrollPane? = splitPaneChild(screen, 1)

    /**
     *  LB / RB: activates the previous / next category button (wrapping, as the keyboard's Left / Right do) and returns
     *  the new category's selected entry, else that category's button.
     */
    fun stepCategory(screen: CivilopediaScreen, forward: Boolean): Actor? {
        val current = currentCategoryButton(screen.stage.root)
            ?: return null
        val bar = current.parent
            ?: return null
        val buttons = ArrayList<Button>()
        for (child in bar.children) if (child is Button) buttons.add(child)
        val index = buttons.indexOf(current)
        val next = buttons[(index + (if (forward) 1 else -1) + buttons.size) % buttons.size]
        next.activate(ActivationTypes.Tap)
        return selectedEntry(screen) ?: next
    }

    private fun entryList(screen: CivilopediaScreen): ScrollPane? = splitPaneChild(screen, 0)

    private fun splitPaneChild(screen: CivilopediaScreen, index: Int): ScrollPane? {
        val split = horizontalSplitPane(screen.stage.root)
            ?: return null
        var found = 0
        for (child in split.children) {
            if (child !is ScrollPane) continue
            if (found == index) return child
            found++
        }
        return null
    }

    private fun horizontalSplitPane(group: Group): SplitPane? {
        for (child in group.children) {
            if (child is SplitPane && !child.isVertical) return child
            if (child !is Group) continue
            val found = horizontalSplitPane(child)
            if (found != null) return found
        }
        return null
    }

    /** The category buttons' bar (LB / RB step through it), or null. */
    fun categoryBar(screen: CivilopediaScreen): Actor? {
        var actor: Actor? = currentCategoryButton(screen.stage.root)
        while (actor != null && actor !is ScrollPane) actor = actor.parent
        return actor
    }

    private fun currentCategoryButton(group: Group): Button? {
        for (child in group.children) {
            if (child is Button && child.color == Color.BLUE) return child
            if (child !is Group) continue
            val found = currentCategoryButton(child)
            if (found != null) return found
        }
        return null
    }
}
