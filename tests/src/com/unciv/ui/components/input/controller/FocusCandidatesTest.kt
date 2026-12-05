package com.unciv.ui.components.input.controller

import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.ui.Button
import com.unciv.testing.GdxTestRunner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(GdxTestRunner::class)
class FocusCandidatesTest {
    private fun button() = Button(Button.ButtonStyle()).apply { setSize(100f, 40f) }

    @Test
    fun enabledButtonIsACandidate() {
        assertTrue(FocusCandidates.isCandidate(button()))
    }

    @Test
    fun disabledButtonIsNotACandidateButKeepsFocus() {
        // The religion pickers' Selection.switch disables the button just chosen (isDisabled and Touchable.disabled)
        val chosen = button().apply {
            isDisabled = true
            touchable = Touchable.disabled
        }
        assertFalse(FocusCandidates.isCandidate(chosen))
        assertTrue(FocusCandidates.isCandidate(chosen, allowDisabled = true))
    }

    @Test
    fun allowDisabledStillNeedsASize() {
        val empty = Button(Button.ButtonStyle())
        assertFalse(FocusCandidates.isCandidate(empty, allowDisabled = true))
    }
}
