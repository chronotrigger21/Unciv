package com.unciv.ui.components.input.controller

import com.badlogic.gdx.math.Vector2
import com.badlogic.gdx.scenes.scene2d.Group
import com.unciv.ui.components.tilegroups.TileGroup
import com.unciv.ui.components.widgets.ZoomableScrollPane
import com.unciv.ui.screens.cityscreen.CityMapHolder
import com.unciv.ui.screens.cityscreen.CityScreen
import com.unciv.ui.screens.worldscreen.WorldScreen
import com.unciv.view.TileView

/**
 *  The tile map a [MapCursor] works on: the world map, or the City screen's map of the city's tiles.
 *  Both are a [ZoomableScrollPane] ([holder]) whose actor is a `TileGroupMap` ([tileMap]).
 *  Found by walking the screen's actors, so neither screen needs a hook.
 */
class CursorMap(val holder: ZoomableScrollPane, val tileMap: Group, val groups: Iterable<TileGroup>) {
    private val coords = Vector2()

    /** The tile group whose hex contains the stage point (the nearest tile center), or null off the map. */
    fun tileGroupAt(stageX: Float, stageY: Float): TileGroup? =
        MapCursorMath.nearestTileGroup(groups, tileMap.stageToLocalCoordinates(coords.set(stageX, stageY)))

    /** The tile group showing [tile], or null if it isn't on this map. */
    fun groupOf(tile: TileView): TileGroup? {
        val position = tile.position()
        for (group in groups)
            if (group.tileView.position() == position) return group
        return null
    }

    companion object {
        private var worldMap: CursorMap? = null
        private var cityMap: CursorMap? = null

        /** The world map; the same instance until the map's tiles are rebuilt. */
        fun of(screen: WorldScreen): CursorMap? {
            val holder = screen.mapHolder
            val tileMap = holder.actor as? Group
                ?: return null
            val cached = worldMap
            if (cached != null && cached.holder === holder && cached.tileMap === tileMap) return cached
            val map = CursorMap(holder, tileMap, holder.tileGroups.values)
            worldMap = map
            return map
        }

        /**
         *  The City screen's map. Its tile groups are the children of the `TileGroupMap` layer that does click detection
         *  (the City screen keeps its own list private).
         */
        fun of(screen: CityScreen): CursorMap? {
            var holder: CityMapHolder? = null
            for (child in screen.stage.root.children)
                if (child is CityMapHolder) holder = child
            if (holder == null) return null
            val tileMap = holder.actor as? Group
                ?: return null
            val cached = cityMap
            if (cached != null && cached.holder === holder && cached.tileMap === tileMap) return cached
            val groups = ArrayList<TileGroup>()
            for (layer in tileMap.children) {
                if (layer !is Group) continue
                for (child in layer.children)
                    if (child is TileGroup) groups.add(child)
                if (groups.isNotEmpty()) break
            }
            val map = CursorMap(holder, tileMap, groups)
            cityMap = map
            return map
        }
    }
}
