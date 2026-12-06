package com.unciv.ui.components.input.controller

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusHintTableTest {
    private open class BaseScreen
    private open class Picker : BaseScreen()
    private class TechPicker : Picker()
    private class Other : BaseScreen()
    private class Editor : BaseScreen()

    private val pickerPrimary: (Any) -> com.badlogic.gdx.scenes.scene2d.Actor? = { null }
    private val techPrimary: (Any) -> com.badlogic.gdx.scenes.scene2d.Actor? = { null }
    private val techTabs: (Any, Boolean) -> com.badlogic.gdx.scenes.scene2d.Actor? = { _, _ -> null }
    private val pickerSelect: (Any, com.badlogic.gdx.scenes.scene2d.Actor) -> Boolean = { _, _ -> true }

    private val table = FocusHintTable(listOf(
        Editor::class.java to FocusHint(pointerOnly = true),
        Picker::class.java to FocusHint(primary = pickerPrimary, pointerOnly = false, selectOnFocus = pickerSelect),
        TechPicker::class.java to FocusHint(tabs = techTabs),
    ))

    @Test
    fun unknownClassesGetNoHints() {
        val hint = table.resolve(Other::class.java)
        assertNull(hint.pointerOnly)
        assertNull(hint.primary)
        assertNull(hint.defaultFocus)
        assertNull(hint.neighbor)
        assertNull(hint.tabs)
        assertNull(hint.readingPane)
        assertNull(hint.selectOnFocus)
        assertNull(hint.walkInto)
        assertNull(hint.activated)
    }

    @Test
    fun walkIntoAndActivatedMergeLikeTheOthers() {
        val walkInto: (Any, com.badlogic.gdx.scenes.scene2d.Actor) -> Boolean = { _, _ -> true }
        val activated: (Any, com.badlogic.gdx.scenes.scene2d.Actor) -> Unit = { _, _ -> }
        val merged = FocusHintTable(listOf(
            Picker::class.java to FocusHint(walkInto = walkInto),
            TechPicker::class.java to FocusHint(activated = activated),
        )).resolve(TechPicker::class.java)
        assertSame(walkInto, merged.walkInto)
        assertSame(activated, merged.activated)
    }

    @Test
    fun subclassesInheritHints() {
        assertSame(pickerPrimary, table.resolve(TechPicker::class.java).primary)
        assertEquals(false, table.resolve(TechPicker::class.java).pointerOnly)
        assertSame(pickerSelect, table.resolve(TechPicker::class.java).selectOnFocus)
    }

    @Test
    fun specificHintsAddToInheritedOnesFieldByField() {
        val hint = table.resolve(TechPicker::class.java)
        assertSame(techTabs, hint.tabs)
        assertSame(pickerPrimary, hint.primary)
        assertNull(table.resolve(Picker::class.java).tabs)
    }

    @Test
    fun mostSpecificWins() {
        val overriding = FocusHintTable(listOf(
            Picker::class.java to FocusHint(primary = pickerPrimary),
            TechPicker::class.java to FocusHint(primary = techPrimary),
        ))
        assertSame(techPrimary, overriding.resolve(TechPicker::class.java).primary)
        assertSame(pickerPrimary, overriding.resolve(Picker::class.java).primary)
    }

    @Test
    fun pointerOnlyIsPerClass() {
        assertEquals(true, table.resolve(Editor::class.java).pointerOnly)
        assertTrue(table.resolve(Editor::class.java) === table.resolve(Editor::class.java)) // cached
    }

    @Test
    fun anonymousSubclassesResolveThroughTheirSuperclass() {
        val anonymous = object : Picker() {}
        assertSame(pickerPrimary, table.resolve(anonymous.javaClass).primary)
    }
}
