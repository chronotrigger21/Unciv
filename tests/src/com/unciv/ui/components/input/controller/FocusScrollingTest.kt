package com.unciv.ui.components.input.controller

import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import com.unciv.testing.GdxTestRunner

@RunWith(GdxTestRunner::class)
class FocusScrollingTest {
    /** A pane 300 high over a column of 20 items 50 high (content 1000 high); item 0 at the top. */
    private val items = (0 until 20).map { Actor().apply { setSize(200f, 50f) } }
    private val content = Table().apply { for (item in items) { add(item).size(200f, 50f).row() } }
    private val pane = ScrollPane(content, ScrollPane.ScrollPaneStyle()).apply {
        setSize(200f, 300f)
        setSmoothScrolling(false)
        validate()
    }

    /** The item's bounds in the pane's own coordinates lie inside 0..300 after scrolling. */
    private fun assertVisible(index: Int) {
        pane.updateVisualScroll()
        pane.validate()
        pane.layout()
        val item = items[index]
        val bottom = item.localToAscendantCoordinates(pane, com.badlogic.gdx.math.Vector2(0f, 0f)).y
        val top = bottom + item.height
        assertTrue("item $index at $bottom..$top, scrollY ${pane.scrollY}", bottom >= -0.5f && top <= pane.height + 0.5f)
    }

    @Test
    fun scrollsDownToAHiddenItem() {
        pane.scrollY = 0f
        FocusScrolling.scrollIntoView(items[10])
        assertVisible(10)
    }

    @Test
    fun scrollsUpToAHalfHiddenItem() {
        pane.scrollY = 425f // item 8 (400..450 from the top) is half hidden above
        pane.updateVisualScroll()
        pane.layout()
        FocusScrolling.scrollIntoView(items[8])
        assertVisible(8)
    }

    @Test
    fun leavesAVisibleItemAlone() {
        pane.scrollY = 200f
        pane.updateVisualScroll()
        pane.layout()
        FocusScrolling.scrollIntoView(items[6])
        assertTrue(pane.scrollY == 200f)
    }

    /** A pane 300 wide over a row of 20 items 50 wide (content 1000 wide), like the Options tab bar. */
    private val tabs = (0 until 20).map { Actor().apply { setSize(50f, 40f) } }
    private val row = Table().apply { for (tab in tabs) add(tab).size(50f, 40f) }
    private val tabBar = ScrollPane(row, ScrollPane.ScrollPaneStyle()).apply {
        setSize(300f, 40f)
        setSmoothScrolling(false)
        setScrollingDisabled(false, true)
        validate()
    }

    /** The tab's left edge in the tab bar's coordinates after scrolling. */
    private fun tabLeft(index: Int): Float {
        tabBar.updateVisualScroll()
        tabBar.validate()
        tabBar.layout()
        return tabs[index].localToAscendantCoordinates(tabBar, com.badlogic.gdx.math.Vector2(0f, 0f)).x
    }

    @Test
    fun scrollsATabHalfHiddenOnTheRightJustIntoView() {
        tabBar.scrollX = 0f // tab 5 (250..300) is visible, tab 6 (300..350) hidden on the right
        FocusScrolling.scrollIntoView(tabs[6])
        val left = tabLeft(6)
        // Fully visible and at the right edge, not jumped to the left edge
        assertTrue("tab 6 at $left, scrollX ${tabBar.scrollX}", left >= 200f && left + 50f <= 300f + 0.5f)
    }

    @Test
    fun scrollsATabHalfHiddenOnTheLeftJustIntoView() {
        tabBar.scrollX = 225f // tab 4 (200..250) half hidden on the left
        tabBar.updateVisualScroll()
        FocusScrolling.scrollIntoView(tabs[4])
        val left = tabLeft(4)
        assertTrue("tab 4 at $left, scrollX ${tabBar.scrollX}", left >= -0.5f && left <= 50f)
    }

    @Test
    fun scrollPaneByMovesThatPaneAndClamps() {
        pane.scrollY = 0f
        FocusScrolling.scrollPaneBy(pane, 0f, 120f)
        assertTrue("scrollY ${pane.scrollY}", pane.scrollY == 120f)
        FocusScrolling.scrollPaneBy(pane, 0f, 5000f)
        assertTrue("scrollY ${pane.scrollY}", pane.scrollY == pane.maxY)
    }

    @Test
    fun pagePaneStopsAtTheEnd() {
        pane.scrollY = pane.maxY
        assertTrue(!FocusScrolling.pagePane(pane, NavAction.Down))
        assertTrue(FocusScrolling.pagePane(pane, NavAction.Up))
        assertTrue("scrollY ${pane.scrollY}", pane.scrollY < pane.maxY)
    }
}
