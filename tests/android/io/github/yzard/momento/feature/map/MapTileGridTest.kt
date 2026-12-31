package io.github.yzard.momento.feature.map

import io.github.yzard.momento.core.model.BoundingBox
import io.github.yzard.momento.core.model.MapCluster
import org.junit.Assert.*
import org.junit.Test

class MapTileGridTest {
    @Test fun regionalViewRequestsCityCells() {
        assertEquals(listOf(5, 7, 8, 9, 20, 20), listOf(2, 4, 5, 6, 17, 20).map(MapTileGrid::clusterZoom))
        assertEquals(16, MapTileGrid.precision(MapTileGrid.clusterZoom(5)))
    }

    @Test fun precisionWrapPolesAndBoxEdges() {
        assertEquals(listOf(10,10,10,10,10,10,12,14,16,18,20,22,24,26,28,30,32,34,36,38,40,40),(0..21).map(MapTileGrid::precision))
        val wrap = MapTileGrid.visible(BoundingBox(90.0,-90.0,-179.0,179.0),6)
        assertEquals(setOf(0,7),wrap.map { it.x }.toSet())
        val tiles = MapTileGrid.visible(BoundingBox(90.0,-90.0,180.0,-180.0),6)
        val boxes = MapTileGrid.boxes(tiles)
        assertEquals(64,boxes.flatten().size)
        assertTrue(boxes.all { it.size <= 16 })
        val box = boxes.first()
        val bounds = MapTileGrid.bounds(box)
        val cluster = MapCluster("boundary",bounds.north,bounds.east,1,1)
        val split = MapTileGrid.split(box,listOf(cluster))
        assertEquals(listOf(cluster),split[box.last()])
        assertEquals(1,split.values.flatten().size)
    }
}
