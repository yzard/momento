package io.github.yzard.momento.feature.map

import io.github.yzard.momento.core.model.BoundingBox
import io.github.yzard.momento.core.model.MapCluster
import kotlin.math.floor

internal data class MapTileId(val precision: Int, val x: Int, val y: Int) {
    val id get() = "$precision/$x/$y"
    val side get() = 1 shl ((precision - 6) / 2)
}

internal object MapTileGrid {
    // Request finer distance groups without changing the camera or saved viewport.
    fun clusterZoom(cameraZoom: Int) = minOf(20, cameraZoom + 3)

    fun precision(zoom: Int) = minOf(40,10 + 2 * maxOf(0,zoom - 5))
    private fun index(coord: Double, span: Int, side: Int) =
        floor((coord + span / 2.0) * side / span).toInt().coerceIn(0,side-1)

    fun visible(b: BoundingBox, zoom: Int): Set<MapTileId> = buildSet {
        val base = MapTileId(precision(zoom),0,0)
        val ranges = if (b.west <= b.east) listOf(b.west to b.east) else listOf(b.west to 180.0,-180.0 to b.east)
        for ((west,east) in ranges) for (y in index(b.south,180,base.side)..index(b.north,180,base.side))
            for (x in index(west,360,base.side)..index(east,360,base.side)) add(base.copy(x=x,y=y))
    }
    fun boxes(tiles: Set<MapTileId>): List<List<MapTileId>> = buildList {
        val missing = tiles.toMutableSet()
        for (t in tiles.sortedWith(compareBy({it.y},{it.x}))) {
            if (t !in missing) continue
            var width = 1
            while (width < 16 && t.copy(x=t.x+width) in missing) width++
            val box = mutableListOf<MapTileId>()
            for (y in t.y until t.y + 16/width) {
                val row = (0 until width).map { t.copy(x=t.x+it,y=y) }
                if (!missing.containsAll(row)) break
                missing.removeAll(row.toSet())
                box.addAll(row)
            }
            add(box)
        }
    }
    fun bounds(box: List<MapTileId>): BoundingBox {
        val a=box.first()
        val b=box.last()
        return BoundingBox((b.y+1)*180.0/a.side-90,a.y*180.0/a.side-90,(b.x+1)*360.0/a.side-180,a.x*360.0/a.side-180)
    }
    fun split(box: List<MapTileId>, clusters: List<MapCluster>): Map<MapTileId,List<MapCluster>> {
        val last = box.last()
        val rows = box.associateWith { mutableListOf<MapCluster>() }
        for (c in clusters) {
            val x = minOf(last.x,index(c.lng,360,last.side))
            val y = minOf(last.y,index(c.lat,180,last.side))
            rows[last.copy(x=x,y=y)]?.add(c)
        }
        return rows
    }
    fun inside(b: BoundingBox, c: MapCluster) = c.lat in b.south..b.north &&
        (if (b.west <= b.east) c.lng in b.west..b.east else c.lng >= b.west || c.lng <= b.east)
}
