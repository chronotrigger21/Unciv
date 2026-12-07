package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptLayoutTest {
    private val out = Rectangle()
    private val gap = PromptLayout.GAP

    private fun place(anchor: Rectangle, side: PromptSide, width: Float = 20f, height: Float = 20f) =
        PromptLayout.place(anchor, side, width, height, 1000f, 500f, out)

    @Test
    fun leftSitsOutsideTheLeftEdgeCenteredVertically() {
        val r = place(Rectangle(100f, 100f, 80f, 40f), PromptSide.Left)
        assertEquals(100f - gap - 20f, r.x, 0.01f)
        assertEquals(110f, r.y, 0.01f)
    }

    @Test
    fun leftSwitchesToTheRightAtTheStageEdge() {
        val r = place(Rectangle(5f, 100f, 80f, 40f), PromptSide.Left)
        assertEquals(85f + gap, r.x, 0.01f)
    }

    @Test
    fun rightSwitchesToTheLeftAtTheStageEdge() {
        // Next Turn: flush with the stage's right edge
        val r = place(Rectangle(900f, 400f, 100f, 50f), PromptSide.Right)
        assertEquals(900f - gap - 20f, r.x, 0.01f)
    }

    @Test
    fun aWidgetAsWideAsTheStageGetsTheGlyphJustInside() {
        val r = place(Rectangle(0f, 100f, 1000f, 40f), PromptSide.Left)
        assertEquals(gap, r.x, 0.01f)
        val right = place(Rectangle(0f, 100f, 1000f, 40f), PromptSide.Right)
        assertEquals(1000f - gap - 20f, right.x, 0.01f)
    }

    @Test
    fun aboveGoesBelowAtTheTopEdge() {
        val above = place(Rectangle(100f, 100f, 80f, 40f), PromptSide.Above)
        assertEquals(130f, above.x, 0.01f)
        assertEquals(140f + gap, above.y, 0.01f)
        val below = place(Rectangle(100f, 470f, 80f, 30f), PromptSide.Above)
        assertEquals(470f - gap - 20f, below.y, 0.01f)
    }

    @Test
    fun cornerIsCenteredOnTheBottomRightCornerAndKeptOnStage() {
        val r = place(Rectangle(100f, 100f, 80f, 40f), PromptSide.Corner)
        assertEquals(170f, r.x, 0.01f)
        assertEquals(90f, r.y, 0.01f)
        val start = place(Rectangle(100f, 100f, 80f, 40f), PromptSide.CornerStart)
        assertEquals(90f, start.x, 0.01f)
        assertEquals(90f, start.y, 0.01f)
        val clamped = place(Rectangle(950f, 0f, 50f, 40f), PromptSide.Corner)
        assertEquals(980f, clamped.x, 0.01f)
        assertEquals(0f, clamped.y, 0.01f)
    }

    @Test
    fun belowStartAndEndAlignWithTheBarsEndsAndFlipAboveAtTheBottom() {
        val bar = Rectangle(200f, 400f, 500f, 50f)
        val start = place(bar, PromptSide.BelowStart)
        assertEquals(200f, start.x, 0.01f)
        assertEquals(400f - gap - 20f, start.y, 0.01f)
        val end = place(bar, PromptSide.BelowEnd)
        assertEquals(680f, end.x, 0.01f)
        val flipped = place(Rectangle(200f, 10f, 500f, 50f), PromptSide.BelowStart)
        assertEquals(60f + gap, flipped.y, 0.01f)
    }

    @Test
    fun overIsCenteredOnTheWidget() {
        val r = place(Rectangle(100f, 100f, 60f, 40f), PromptSide.Over)
        assertEquals(120f, r.x, 0.01f)
        assertEquals(110f, r.y, 0.01f)
    }

    @Test
    fun iconShapedMeansAboutSquare() {
        assertTrue(PromptLayout.isIconShaped(60f, 60f))
        assertFalse(PromptLayout.isIconShaped(200f, 60f))
    }

    @Test
    fun glyphHeightFollowsTheShortSideWithinLimits() {
        assertEquals(900f * PromptLayout.HEIGHT_FRACTION, PromptLayout.glyphHeight(1600f, 900f), 0.01f)
        assertEquals(PromptLayout.MIN_HEIGHT, PromptLayout.glyphHeight(400f, 300f), 0.01f)
        assertEquals(PromptLayout.MAX_HEIGHT, PromptLayout.glyphHeight(4000f, 3000f), 0.01f)
    }
}
