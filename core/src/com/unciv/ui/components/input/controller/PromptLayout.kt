package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Rectangle

/** Where a button glyph sits relative to the widget it labels; see [PromptLayout.place]. */
enum class PromptSide {
    /** Just outside the widget's left edge, centered vertically (console style: the glyph before the label). */
    Left,
    /** Just outside the right edge, centered vertically. */
    Right,
    /** Just above the widget, centered horizontally. */
    Above,
    /** Just below the widget, flush with its left edge (LB under a tab bar's start); above it if there's no room. */
    BelowStart,
    /** Just below the widget, flush with its right edge (RB under a tab bar's end); above it if there's no room. */
    BelowEnd,
    /** Centered on the widget, covering it: for an icon the glyph stands in for (the unit panel's idle-unit arrows). */
    Over,
    /** Centered on the widget's bottom-right corner: for the focused widget, whose neighbors sit close on every side. */
    Corner,
    /** Centered on the widget's bottom-left corner (Next Turn, whose small Skip button can sit just left of it). */
    CornerStart,
}

/** Pure placement math for [ButtonPrompts], unit-tested. Coordinates are stage coordinates (y up). */
object PromptLayout {
    /** Space between a widget and a glyph placed outside it. */
    const val GAP = 4f

    /** Glyph height as a fraction of the stage's short side, kept within [MIN_HEIGHT]..[MAX_HEIGHT]. */
    const val HEIGHT_FRACTION = 0.045f
    const val MIN_HEIGHT = 20f
    const val MAX_HEIGHT = 56f

    /** A widget about this square or narrower is an icon button (a close X): its glyph goes above or below, not beside. */
    const val ICON_ASPECT = 1.5f

    fun isIconShaped(width: Float, height: Float): Boolean = width <= height * ICON_ASPECT

    fun glyphHeight(stageWidth: Float, stageHeight: Float): Float =
        (minOf(stageWidth, stageHeight) * HEIGHT_FRACTION).coerceIn(MIN_HEIGHT, MAX_HEIGHT)

    /**
     *  The glyph's rectangle ([width] x [height]) beside [anchor] on [side], written to [out]. Left and Right switch to
     *  the other side when the glyph wouldn't fit on the stage, then fall back to just inside the anchor's edge; Above
     *  goes below, and BelowStart / BelowEnd above, when there's no room. Finally the glyph is kept fully on the stage.
     */
    fun place(anchor: Rectangle, side: PromptSide, width: Float, height: Float, stageWidth: Float, stageHeight: Float,
              out: Rectangle): Rectangle {
        val centerY = anchor.y + (anchor.height - height) / 2
        when (side) {
            PromptSide.Left, PromptSide.Right -> {
                val left = anchor.x - GAP - width
                val right = anchor.x + anchor.width + GAP
                val leftFits = left >= 0f
                val rightFits = right + width <= stageWidth
                val x = when {
                    side == PromptSide.Left && leftFits -> left
                    side == PromptSide.Right && rightFits -> right
                    side == PromptSide.Left && rightFits -> right
                    side == PromptSide.Right && leftFits -> left
                    side == PromptSide.Left -> anchor.x + GAP
                    else -> anchor.x + anchor.width - GAP - width
                }
                out.set(x, centerY, width, height)
            }
            PromptSide.Above -> {
                val x = anchor.x + (anchor.width - width) / 2
                val above = anchor.y + anchor.height + GAP
                val y = if (above + height <= stageHeight) above else anchor.y - GAP - height
                out.set(x, y, width, height)
            }
            PromptSide.BelowStart, PromptSide.BelowEnd -> {
                val x = if (side == PromptSide.BelowStart) anchor.x else anchor.x + anchor.width - width
                val below = anchor.y - GAP - height
                val y = if (below >= 0f) below else anchor.y + anchor.height + GAP
                out.set(x, y, width, height)
            }
            PromptSide.Over -> out.set(anchor.x + (anchor.width - width) / 2, centerY, width, height)
            PromptSide.Corner -> out.set(anchor.x + anchor.width - width / 2, anchor.y - height / 2, width, height)
            PromptSide.CornerStart -> out.set(anchor.x - width / 2, anchor.y - height / 2, width, height)
        }
        out.x = out.x.coerceIn(0f, maxOf(0f, stageWidth - width))
        out.y = out.y.coerceIn(0f, maxOf(0f, stageHeight - height))
        return out
    }
}
