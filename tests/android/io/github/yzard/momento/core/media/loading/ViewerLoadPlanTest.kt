package io.github.yzard.momento.core.media.loading

import io.github.yzard.momento.core.model.Media
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerLoadPlanTest {
    @Test fun tinyWindowClampsAtBothEnds() {
        val items = (0L..39L).map { Media(it, "item", "item", "image", createdAt = "", assetVersion = "v$it") }
        for (focus in listOf(0, 17, 39)) {
            assertEquals(items.filter { kotlin.math.abs(it.id - focus) <= 12 }.map { StripLoad(it.id, it.assetVersion) },
                ViewerLoadPlan.strip(items, focus))
        }
    }

    @Test fun forwardFirstWithVideoAndMeteredConnections() {
        val items = (1L..5L).map { Media(it, "item", "item", if (it == 4L) "video" else "image", createdAt = "") }
        val ready = ViewerLoadPlan.create(items, 2, true, false)
        assertEquals(listOf(3L, 3L, 4L, 2L, 5L, 1L, 2L, 5L, 1L), ready.map { it.id })
        assertEquals(listOf(0, 1, 3, 3, 3, 3, 4, 4, 4), ready.map { it.priority })
        assertEquals(listOf(2L), ViewerLoadPlan.create(items, 2, true, true).filter { it.priority == 4 }.map { it.id })
        assertEquals(emptyList<ViewerLoad>(), ViewerLoadPlan.create(items, -1, false, true))
    }
}
