package io.github.yzard.momento.feature.map

import io.github.yzard.momento.core.cache.DiskMediaCache
import io.github.yzard.momento.core.model.BoundingBox
import io.github.yzard.momento.core.model.MapCluster
import io.github.yzard.momento.core.model.MapClustersResponse
import kotlinx.coroutines.*
import retrofit2.HttpException

// The screen owns this scope. Camera collector cancellation does not cancel a shared box request.
internal class MapTileRepository(
    parent: CoroutineScope,
    private val disk: () -> DiskMediaCache,
    private val namespace: suspend () -> String,
    private val fetchVersion: suspend () -> String,
    private val fetchClusters: suspend (BoundingBox,Int) -> MapClustersResponse,
    private val online: () -> Boolean,
) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    val adoptedVersion = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity=1)
    val firstRead = CompletableDeferred<Unit>()
    fun close() = scope.cancel()
    private data class BoxResult(val version: String, val rows: Map<MapTileId,List<MapCluster>>)
    private val pending = mutableMapOf<String,Deferred<BoxResult>>()
    private var lastCheck = 0L
    private suspend fun version(ns: String) = withContext(Dispatchers.IO) { disk().currentMapVersion(ns) }
    suspend fun check(throttled: Boolean): Boolean {
        val ns = namespace()
        val now = System.currentTimeMillis()
        if (!online() || throttled && now-lastCheck < 60_000) return false
        if (ns in legacy) return true
        lastCheck = now
        val expected = version(ns)
        val next = try { fetchVersion() } catch (error: HttpException) {
            if (error.code() != 404) throw error
            legacy.add(ns)
            "legacy"
        }
        if (next == expected || namespace() != ns) return false
        return withContext(Dispatchers.IO) { disk().deleteMapTilesExcept(ns,next,expected) != expected }
    }
    suspend fun load(bounds: BoundingBox, zoom: Int, show: suspend (List<MapCluster>) -> Unit) {
        val ns = namespace()
        val visible = MapTileGrid.visible(bounds,zoom)
        while (true) {
            val expected = version(ns)
            val rows = withContext(Dispatchers.IO) {
                val hits = mutableMapOf<MapTileId,List<MapCluster>>()
                if (expected != null) for (t in visible) disk().readMapTile(ns,expected,t.id,System.currentTimeMillis())?.let { hits[t] = it }
                hits
            }
            fun result() = rows.values.flatten().filter { MapTileGrid.inside(bounds,it) }.distinctBy { it.id }
            val missing = visible - rows.keys
            if (rows.isNotEmpty() || !online()) show(result())
            firstRead.complete(Unit)
            if (missing.isEmpty() || !online()) return
            fun key(t:MapTileId) = "$ns/${t.id}"
            for (box in MapTileGrid.boxes(missing.filter { key(it) !in pending }.toSet())) {
                val task = scope.async(start=CoroutineStart.LAZY) {
                    try { fetchBox(ns,expected,zoom,box) }
                    finally { box.forEach { pending.remove(key(it)) } }
                }
                box.forEach { pending[key(it)] = task }
            }
            val tasks = missing.map { pending.getValue(key(it)) }.toMutableSet()
            tasks.forEach { it.start() }
            var assembled = expected
            while (tasks.isNotEmpty()) {
                val finished = kotlinx.coroutines.selects.select<Deferred<BoxResult>> {
                    for (task in tasks) task.onAwait { task }
                }
                tasks.remove(finished)
                val box = finished.await()
                if (box.version != version(ns)) continue
                if (box.version != assembled) { rows.clear(); assembled = box.version }
                for ((t,c) in box.rows) if (t in visible) rows[t] = c
                if (rows.isNotEmpty()) show(result())
            }
            if (rows.size == visible.size && assembled == version(ns)) return
        }
    }
    private suspend fun fetchBox(ns: String, expected: String?, zoom: Int, box: List<MapTileId>): BoxResult {
        val response = fetchClusters(MapTileGrid.bounds(box),zoom)
        val next = response.mapVersion ?: "legacy"
        if (namespace() != ns) throw CancellationException()
        val split = MapTileGrid.split(box,response.clusters)
        return withContext(Dispatchers.IO) {
            val cache = disk()
            val adopted = cache.deleteMapTilesIfChanged(ns,next,expected)
            if (adopted == next) {
                for ((tile,clusters) in split) cache.putMapTile(ns,next,tile.id,clusters,System.currentTimeMillis())
                if (expected != null && next != expected) adoptedVersion.tryEmit(Unit)
                BoxResult(next,split)
            } else BoxResult(adopted,emptyMap())
        }
    }
    private fun DiskMediaCache.deleteMapTilesIfChanged(ns:String,next:String,expected:String?):String =
        if (currentMapVersion(ns) == next) next else deleteMapTilesExcept(ns,next,expected)

    private companion object { val legacy = mutableSetOf<String>() }
}
