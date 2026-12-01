package io.github.yzard.momento.core.media.loading

import io.github.yzard.momento.core.model.Media

data class ViewerLoad(val id: Long, val priority: Int, val assetVersion: String?) {
    val preview get() = priority == 0 || priority == 4
}
object ViewerLoadPlan {
    fun create(items: List<Media>, focus: Int, idle: Boolean, metered: Boolean): List<ViewerLoad> = buildList {
        val item = items.getOrNull(focus) ?: return@buildList
        if (item.mediaType == "image") add(ViewerLoad(item.id, 0, item.assetVersion))
        add(ViewerLoad(item.id, 1, item.assetVersion))
        val offsets = listOf(1, -1, 2, -2)
        for (offset in offsets) items.getOrNull(focus + offset)?.let { add(ViewerLoad(it.id, 3, it.assetVersion)) }
        for (offset in offsets) {
            val neighbor = items.getOrNull(focus + offset) ?: continue
            if (neighbor.mediaType == "image" && (kotlin.math.abs(offset) == 1 || idle && !metered)) add(ViewerLoad(neighbor.id, 4, neighbor.assetVersion))
        }
    }
}
