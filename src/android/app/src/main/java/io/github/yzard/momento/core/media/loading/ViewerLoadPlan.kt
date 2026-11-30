package io.github.yzard.momento.core.media.loading

import io.github.yzard.momento.core.model.Media

data class ViewerLoad(val id: Long, val priority: Int) {
    val preview get() = priority == 0 || priority == 4
}
object ViewerLoadPlan {
    fun create(items: List<Media>, focus: Int, idle: Boolean, metered: Boolean): List<ViewerLoad> = buildList {
        val item = items.getOrNull(focus) ?: return@buildList
        if (item.mediaType == "image") add(ViewerLoad(item.id, 0))
        add(ViewerLoad(item.id, 1))
        val offsets = listOf(1, -1, 2, -2)
        for (offset in offsets) items.getOrNull(focus + offset)?.let { add(ViewerLoad(it.id, 3)) }
        for (offset in offsets) {
            val neighbor = items.getOrNull(focus + offset) ?: continue
            if (neighbor.mediaType == "image" && (kotlin.math.abs(offset) == 1 || idle && !metered)) add(ViewerLoad(neighbor.id, 4))
        }
    }
}
