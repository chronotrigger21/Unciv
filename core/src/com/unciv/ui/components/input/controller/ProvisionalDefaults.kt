package com.unciv.ui.components.input.controller

/**
 *  Defaults Ben agreed to "for now" on Dec 5, 2026, pending his final call after playing (Monoco 5274, "FINAL CALL").
 *  Each is one switch here, so keeping or reversing it is a one-line change. See docs/controller/DESIGN.md,
 *  "Provisional decisions (Ben's final call pending)". Two more need no code: A on the minimap does nothing (it isn't a
 *  candidate), and the Main Menu's version label stays a focus stop (geometry reaches it).
 */
internal object ProvisionalDefaults {
    /** A on the HUD's Next Turn button, when it would end the turn, needs the same hold as Start (false: a plain press). */
    const val NEXT_TURN_A_NEEDS_HOLD = true

    /** Leaving the HUD: a move whose gap to the next widget is over this fraction of the stage returns to the map. */
    const val MAP_GAP_FRACTION = 0.25f

    /** City screen: Up from the queue's top entry and Down from "Exit city" stay put (false: geometry jumps across). */
    const val CITY_EDGES_STAY = true

    /**
     *  City screen: re-entering a city starts on the construction queue (false: where focus was in the last City screen).
     *  Each city opens a new CityScreen, so true needs no code; false is handled in ControllerInput.switchFocusContext.
     */
    const val CITY_STARTS_ON_QUEUE = true

    /** Civilopedia: a history step only when A opens an entry, not on every d-pad move through the list (false: every move). */
    const val CIVILOPEDIA_HISTORY_ON_A_ONLY = true
}
