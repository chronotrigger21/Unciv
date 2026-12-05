package com.unciv.ui.components.input.controller

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.unciv.ui.images.ImageGetter
import kotlin.math.cos
import kotlin.math.sin

/**
 *  The map cursor's gold hex outline. [MapCursor] adds it to the tile map with `WorldMapHolder.addActorToTileGroupMap`
 *  and gives it the hovered tile group's bounds every frame, so it scrolls, zooms and wraps with the map.
 *  It draws its own outline and never touches `TileLayerOverlay`, so it can't clash with the selection highlight.
 */
internal class MapCursorHighlight : Actor() {
    /** Outline width in tile-map units; [MapCursor] raises it when zoomed out so it stays visible. */
    var lineWidth = 3f

    init {
        touchable = Touchable.disabled
        isVisible = false
    }

    override fun draw(batch: Batch, parentAlpha: Float) {
        // Looked up every frame: ImageGetter reloads its atlas when the ruleset or skin changes
        val region = ImageGetter.getWhiteDotDrawable().region
        val centerX = x + width / 2
        val centerY = y + height / 2
        val radius = MapCursorMath.HEX_RADIUS - lineWidth / 2
        val oldColor = batch.packedColor
        drawHex(batch, region, centerX, centerY, radius, lineWidth * 2f, shadowColor, parentAlpha)
        drawHex(batch, region, centerX, centerY, radius, lineWidth, Color.GOLD, parentAlpha)
        batch.packedColor = oldColor
    }

    /** Six edges, each a rotated thin rectangle from one corner to the next; corners at 0, 60, ... 300 degrees. */
    private fun drawHex(
        batch: Batch, region: com.badlogic.gdx.graphics.g2d.TextureRegion,
        centerX: Float, centerY: Float, radius: Float, thickness: Float, color: Color, parentAlpha: Float
    ) {
        batch.setColor(color.r, color.g, color.b, color.a * parentAlpha)
        // Edges are a little longer than the side, so the corners join without notches
        val length = radius + thickness * 0.6f
        for (corner in 0 until 6) {
            val angle = corner * 60f
            val radians = Math.toRadians(angle.toDouble())
            val cornerX = centerX + radius * cos(radians).toFloat()
            val cornerY = centerY + radius * sin(radians).toFloat()
            val edgeAngle = angle + 120f
            // Start half a corner overlap before the corner
            val edgeRadians = Math.toRadians(edgeAngle.toDouble())
            val back = thickness * 0.3f
            val startX = cornerX - back * cos(edgeRadians).toFloat()
            val startY = cornerY - back * sin(edgeRadians).toFloat()
            batch.draw(region, startX, startY - thickness / 2, 0f, thickness / 2, length, thickness, 1f, 1f, edgeAngle)
        }
    }

    private companion object {
        val shadowColor = Color(0f, 0f, 0f, 0.55f)
    }
}
