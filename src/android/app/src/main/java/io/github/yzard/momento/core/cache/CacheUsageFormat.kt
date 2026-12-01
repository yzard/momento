package io.github.yzard.momento.core.cache

import java.text.NumberFormat
import java.util.Locale

internal fun CacheUsage.formatted(): String {
    fun size(value: Long, limit: Boolean): String {
        val mib = value / 1048576.0
        val gib = mib >= 1024
        val decimals = if (gib) !(limit && mib % 1024 == 0.0) else !limit && value > 0 && mib < 10
        return String.format(Locale.getDefault(), if (decimals) "%.1f %s" else "%.0f %s",
            if (gib) mib / 1024 else mib, if (gib) "GiB" else "MiB")
    }
    val count = NumberFormat.getIntegerInstance()
    val items = if (mediaItems + mapTiles + faceCrops == 0) "No cached items"
        else "${count.format(mediaItems)} media · ${count.format(mapTiles)} map tiles" + if (faceCrops == 0) "" else " · ${count.format(faceCrops)} faces"
    return "${size(bytes,false)} / ${size(budgetBytes,true)}\n$items"
}
