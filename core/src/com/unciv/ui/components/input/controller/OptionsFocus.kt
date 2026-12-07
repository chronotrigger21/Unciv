package com.unciv.ui.components.input.controller

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.utils.TimeUtils
import com.unciv.ui.popups.options.OptionsPopup

/**
 *  Keeps the focused setting when the Options popup reopens itself: changing the UI scale (or the font, skin, tileset...)
 *  reloads the screen and opens a new [OptionsPopup] on the same page, where focus went back to the page's tab. Pure
 *  matching by the candidate's place in reading order, since the new popup's widgets are new instances at new positions.
 */
internal object OptionsFocus {
    private var page = -1
    private var index = -1
    private var count = -1
    private var leftAt = 0L

    /** An Options popup is being left with [focused] among [candidates]. */
    fun left(popup: OptionsPopup, candidates: FocusCandidates, focused: Actor?) {
        val pager = FocusHints.firstPager(popup)
        page = pager?.activePage ?: -1
        index = candidates.indexOf(focused)
        count = candidates.size
        leftAt = TimeUtils.millis()
    }

    /**
     *  The candidate to focus in a new Options popup, if the last one closed less than [REOPEN_MILLIS] ago on the same page
     *  with the same number of candidates (the same layout); used once.
     */
    fun reopened(popup: OptionsPopup, candidates: FocusCandidates): Actor? {
        if (index < 0) return null
        if (TimeUtils.millis() - leftAt > REOPEN_MILLIS) {
            index = -1
            return null
        }
        // Only the same layout: the page may have changed (e.g. a setting shown only for some values)
        val pager = FocusHints.firstPager(popup)
        if (pager == null || pager.activePage != page || candidates.size != count) return null
        val actor = candidates.actors[index]
        index = -1
        return actor
    }

    /** A reload takes about a second on the Odin. */
    private const val REOPEN_MILLIS = 5000L
}
