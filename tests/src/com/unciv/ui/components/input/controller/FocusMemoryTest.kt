package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class FocusMemoryTest {
    private val memory = FocusMemory()
    private val screen = Any()
    private val popup = Any()
    private val unitBar = Any()
    private val upgradeButton = Any()

    @Test
    fun recallsWhatWasRemembered() {
        memory.remember(screen, unitBar, upgradeButton, 100f, 50f)
        val entry = memory.recall(screen)!!
        assertSame(unitBar, entry.container)
        assertSame(upgradeButton, entry.actor)
        assertEquals(100f, entry.centerX)
        assertEquals(50f, entry.centerY)
    }

    @Test
    fun contextsAreSeparate() {
        memory.remember(screen, unitBar, upgradeButton, 0f, 0f)
        assertNull(memory.recall(popup))
        val okButton = Any()
        memory.remember(popup, popup, okButton, 0f, 0f)
        assertSame(okButton, memory.recall(popup)!!.actor)
        assertSame(upgradeButton, memory.recall(screen)!!.actor)
    }

    @Test
    fun forgetMeansNoFocusToRestore() {
        memory.remember(screen, unitBar, upgradeButton, 0f, 0f)
        memory.forget(screen)
        assertNull(memory.recall(screen))
    }

    @Test
    fun rememberingAgainReplaces() {
        memory.remember(screen, unitBar, upgradeButton, 0f, 0f)
        val fortify = Any()
        memory.remember(screen, unitBar, fortify, 0f, 0f)
        assertSame(fortify, memory.recall(screen)!!.actor)
        assertEquals(1, memory.size)
    }

    @Test
    fun aMissingActorIsAllowed() {
        // A popup whose content wasn't there yet
        memory.remember(popup, popup, null, Float.NaN, Float.NaN)
        assertNull(memory.recall(popup)!!.actor)
    }

    @Test
    fun pruneDropsOnlyTheContextsThatAreGone() {
        val closedPopup = Any()
        memory.remember(screen, unitBar, upgradeButton, 0f, 0f)
        memory.remember(popup, popup, null, 0f, 0f)
        memory.remember(closedPopup, closedPopup, null, 0f, 0f)
        memory.prune { it === closedPopup }
        assertEquals(2, memory.size)
        assertNull(memory.recall(closedPopup))
        assertSame(upgradeButton, memory.recall(screen)!!.actor)
    }
}
