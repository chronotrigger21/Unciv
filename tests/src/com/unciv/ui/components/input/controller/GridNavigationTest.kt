package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import org.junit.Assert.assertEquals
import org.junit.Test

/** The start of the tech tree as the Odin laid it out: columns 345 apart, rows 64 apart, buttons 265x60. */
class GridNavigationTest {
    private fun tech(column: Int, row: Int) = Rectangle(20f + 345f * column, 675f - 64f * row, 265f, 60f)

    private val agriculture = tech(0, 5)
    private val pottery = tech(1, 1)
    private val animalHusbandry = tech(1, 4)
    private val archery = tech(1, 6)
    private val mining = tech(1, 8)
    private val sailing = tech(2, 0)
    private val calendar = tech(2, 1)
    private val optics = tech(3, 0)
    private val philosophy = tech(4, 1)
    private val compass = tech(6, 0)
    private val theology = tech(5, 1)
    private val education = tech(6, 2)
    private val cells = listOf(agriculture, pottery, animalHusbandry, archery, mining, sailing, calendar, optics,
        philosophy, compass, theology, education)

    private fun move(from: Rectangle, direction: NavAction): Rectangle? {
        val index = GridNavigation.neighbor(from, cells, direction)
        return if (index < 0) null else cells[index]
    }

    @Test
    fun downStaysInTheColumn() {
        // Geometry went from Compass to Theology (a column to the left), then kept drifting left
        assertEquals(education, move(compass, NavAction.Down))
        assertEquals(archery, move(animalHusbandry, NavAction.Down))
        assertEquals(mining, move(archery, NavAction.Down))
        assertEquals(null, move(mining, NavAction.Down))
    }

    @Test
    fun upStaysInTheColumn() {
        assertEquals(animalHusbandry, move(archery, NavAction.Up))
        assertEquals(null, move(sailing, NavAction.Up))
        assertEquals(null, move(philosophy, NavAction.Up))
    }

    @Test
    fun rightGoesToTheNextColumnNotTheNextCellInTheRow() {
        // Geometry went from Optics straight to Compass, three columns on
        assertEquals(philosophy, move(optics, NavAction.Right))
        assertEquals(calendar, move(pottery, NavAction.Right))
        assertEquals(theology, move(philosophy, NavAction.Right))
    }

    @Test
    fun leftAndRightPickTheNearestRowInThatColumn() {
        // Agriculture sits between Animal Husbandry and Archery, equally far: the first (upper) one wins
        assertEquals(animalHusbandry, move(agriculture, NavAction.Right))
        assertEquals(agriculture, move(archery, NavAction.Left))
        assertEquals(pottery, move(calendar, NavAction.Left))
    }

    @Test
    fun nothingPastTheEdges() {
        assertEquals(null, move(agriculture, NavAction.Left))
        assertEquals(null, move(education, NavAction.Right))
    }
}
