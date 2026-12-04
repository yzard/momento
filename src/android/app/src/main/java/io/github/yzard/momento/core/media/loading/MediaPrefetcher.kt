package io.github.yzard.momento.core.media.loading

import io.github.yzard.momento.core.cache.MediaRep
import io.github.yzard.momento.core.cache.MediaAssetRef
import io.github.yzard.momento.core.cache.MediaCacheStore
import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import coil.size.Precision
import coil.size.Scale
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import coil.request.ErrorResult
import coil.request.ImageRequest
import coil.request.SuccessResult
import io.github.yzard.momento.core.data.AuthenticatedMediaRepository
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.IOException

internal class PreviewAllowance {
    private var downloaded = 0L
    @Synchronized fun hasRemaining(budget: Long) = downloaded < budget / 4
    @Synchronized fun reserve(bytes: Long, budget: Long): Boolean {
        if (bytes !in 0L..8L * 1024 * 1024 || bytes > budget / 4 - downloaded) return false
        downloaded += bytes
        return true
    }
    @Synchronized fun reset() { downloaded = 0 }
}

internal fun canDispatch(priority: Int, active: List<Int>, visibleThumbnailsPending: Boolean): Boolean {
    fun group(value: Int) = if (value == 3) 2 else value
    fun preview(value: Int) = value == 0 || value >= 4
    return active.size < 6 &&
        active.count { group(it) == group(priority) } < (if (group(priority) == 2) 4 else 1) &&
        (!preview(priority) || active.count(::preview) < 2) &&
        (priority != 5 || !visibleThumbnailsPending)
}

internal class PendingPreview(val retryAfter: Long?) : IOException("Preview is pending")
internal class PendingThumbnail(val retryAfter: Long?) : IOException("Thumbnail is pending")

internal class MediaLoadQueue<T>(
    private val scope: CoroutineScope,
    private val completed: (String, Int, T) -> Unit,
) {
    private class Work<T>(val url: String, var priority: Int, val read: suspend (Int) -> T) {
        val result = CompletableDeferred<T>()
        var readers = 0
        var worker: Job? = null
        var retry: Job? = null
        var pendingAttempts = 0
        var retriedMissing = false
    }
    private val queue = linkedMapOf<String, Work<T>>()
    private val active = mutableListOf<Int>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var retained = emptySet<String>()

    init { scope.launch { for (signal in wake) dispatch() } }

    fun cancelExcept(keep: Set<String>) {
        retained = keep
        queue.values.filter { it.url !in keep }.forEach(::cancel)
    }

    private fun cancel(work: Work<T>) {
        if (queue[work.url] === work) queue.remove(work.url)
        work.result.cancel()
        work.retry?.cancel()
        work.worker?.cancel()
        wake.trySend(Unit)
    }

    private fun retryDelay(work: Work<T>, error: Throwable): Long? {
        if (error is PendingPreview && (work.priority == 0 || work.priority == 4)) {
            return (error.retryAfter ?: 2L).coerceIn(1L, 10L)
        }
        if (error is PendingThumbnail && work.pendingAttempts < 6) {
            val backoff = minOf(30L, 2L shl work.pendingAttempts++)
            return error.retryAfter ?: backoff
        }
        if (error is coil.network.HttpException && error.response.code == 404 && !work.retriedMissing) {
            work.retriedMissing = true
            return 5
        }
        return null
    }

    private fun dispatch() {
        for (work in queue.values.sortedBy { it.priority }) {
            val priority = work.priority
            if (work.worker != null || work.retry != null ||
                !canDispatch(priority, active, queue.values.any { it.priority == 2 })) continue
            active.add(priority)
            val worker = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    val bitmap = work.read(priority)
                    completed(work.url, work.priority, bitmap)
                    work.result.complete(bitmap)
                } catch (error: Exception) {
                    val seconds = retryDelay(work, error)
                    if (seconds == null || work.result.isCancelled) work.result.completeExceptionally(error)
                    else work.retry = scope.launch {
                        delay((seconds.coerceIn(0, Long.MAX_VALUE / 1000) * 1000).coerceAtLeast(1))
                        work.retry = null
                        wake.trySend(Unit)
                    }
                } finally {
                    if (work.retry == null && queue[work.url] === work) queue.remove(work.url)
                    active.remove(priority)
                    work.worker = null
                    wake.trySend(Unit)
                }
            }
            work.worker = worker
            worker.start()
        }
    }

    suspend fun loadAsset(key: String, priority: Int, local: suspend () -> T?, network: suspend (Int) -> T): T =
        local() ?: load(key, priority, network)

    suspend fun load(url: String, priority: Int, read: suspend (Int) -> T): T {
        val work = queue.getOrPut(url) { Work(url, priority, read) }
        work.priority = minOf(work.priority, priority)
        work.readers++
        wake.trySend(Unit)
        return try { work.result.await() } finally {
            work.readers--
            if (work.readers == 0 && !work.result.isCompleted && url !in retained) cancel(work)
        }
    }
}

internal const val VIEWER_PREVIEW_MAX_EDGE = 4096
internal const val PREVIEW_MEMORY_BYTES = 160 * 1024 * 1024

internal fun viewerDecodeSize(width: Int, height: Int): IntSize {
    val edge = maxOf(width, height)
    if (edge <= VIEWER_PREVIEW_MAX_EDGE) return IntSize(width, height)
    val scale = VIEWER_PREVIEW_MAX_EDGE.toDouble() / edge
    return IntSize(maxOf(1, (width * scale).roundToInt()), maxOf(1, (height * scale).roundToInt()))
}

internal class ViewerPreviewCache<T : Any>(budget: Int, cost: (T) -> Int) {
    private val images = object : androidx.collection.LruCache<String, T>(budget) {
        override fun sizeOf(key: String, value: T) = cost(value)
    }
    var pinnedKey: String? = null
        private set
    private var pinned: T? = null

    fun retainViewerPreview(key: String?) {
        if (key == pinnedKey) return
        pinned = key?.let { images[it] }
        pinnedKey = key
    }

    fun get(key: String): T? = if (key == pinnedKey && pinned != null) pinned else images[key]

    fun put(key: String, value: T) {
        if (key == pinnedKey) pinned = value
        images.put(key, value)
    }

    fun reset() {
        retainViewerPreview(null)
        images.evictAll()
    }
}

internal class LocalPreviewReads<T>(private val scope: CoroutineScope) {
    private class Read<T>(val result: Deferred<T>) { var readers = 0 }
    private val inflightLocal = mutableMapOf<String, Read<T>>()

    suspend fun load(key: String, decode: suspend () -> T): T {
        val read = inflightLocal.getOrPut(key) { Read(scope.async(start = CoroutineStart.LAZY) { decode() }) }
        read.readers++
        return try { read.result.await() } finally {
            if (--read.readers == 0) {
                if (inflightLocal[key] === read) inflightLocal.remove(key)
                read.result.cancel()
            }
        }
    }

    fun reset() {
        val pending = inflightLocal.values.toList()
        inflightLocal.clear()
        pending.forEach { it.result.cancel() }
    }
}

// All mutable queue state and decoded bitmaps belong to the session's main dispatcher.
object MediaPrefetcher {
    private val decoded = lazy { LruCache<String, Bitmap>(24) }
    private val neighbors by decoded
    private fun bitmapCache(bytes: Int) = object : LruCache<String, Bitmap>(bytes) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val decodedTinies = lazy { bitmapCache(8 * 1024 * 1024) }
    private val tinies by decodedTinies
    fun thumbnailInMemory(ref: MediaAssetRef, namespace: String?): Bitmap? =
        (if (ref.rep == MediaRep.tiny) tinies else neighbors).get(ref.loadKey(namespace))

    private val decodedPreviews = lazy {
        ViewerPreviewCache<Bitmap>(PREVIEW_MEMORY_BYTES) { it.allocationByteCount }
    }
    private val previews by decodedPreviews
    private val localReads by lazy { LocalPreviewReads<Bitmap?>(MediaLoadSession.scope) }
    val focusedPreviewKey: String? get() = if (decodedPreviews.isInitialized()) previews.pinnedKey else null
    fun retainViewerPreview(key: String?) { previews.retainViewerPreview(key) }
    private var epoch = 0L

    fun previewInMemory(ref: MediaAssetRef, namespace: String?): Bitmap? =
        previews.get(ref.loadKey(namespace))

    private val pending = lazy {
        MediaLoadQueue<Bitmap>(MediaLoadSession.scope) { path, priority, bitmap ->
            if (priority == 1 || priority == 3) neighbors.put(path, bitmap)
        }
    }
    private val queue by pending
    internal val allowance = PreviewAllowance()
    fun reset() {
        epoch++
        allowance.reset()
        if (decoded.isInitialized()) neighbors.evictAll()
        if (decodedTinies.isInitialized()) tinies.evictAll()
        if (decodedPreviews.isInitialized()) previews.reset()
        localReads.reset()
    }
    fun cancelExcept(keep: Set<String>) { if (keep.isNotEmpty() || pending.isInitialized()) queue.cancelExcept(keep) }

    suspend fun load(context: Context, repository: AuthenticatedMediaRepository, ref: MediaAssetRef,
                     priority: Int, pixels: Int): Bitmap =
        requireNotNull(loadBitmap(context, repository, ref, priority, pixels, localOnly = false))

    suspend fun viewerPreview(context: Context, repository: AuthenticatedMediaRepository, ref: MediaAssetRef,
                              focused: Boolean): Bitmap? =
        loadBitmap(context, repository, ref, 0, 0, localOnly = !focused)

    fun touch(context: Context, ref: MediaAssetRef, namespace: String?) {
        val key = ref.unitKey(namespace) ?: return
        MediaLoadSession.scope.launch(Dispatchers.IO) {
            try { MediaCacheStore.get(context).disk.readUnit(key, ref.rep, System.currentTimeMillis())?.close() }
            catch (_: IOException) { /* The decoded bitmap remains usable. */ }
        }
    }

    private suspend fun loadBitmap(context: Context, repository: AuthenticatedMediaRepository, ref: MediaAssetRef,
                                   priority: Int, pixels: Int, localOnly: Boolean): Bitmap? = withContext(Dispatchers.Main.immediate) {
        val namespace = repository.cacheNamespace()
        val key = ref.loadKey(namespace)
        val unitKey = ref.unitKey(namespace)
        val generation = epoch
        val fullPreview = priority == 0 || priority == 4
        val memory = if (fullPreview) previews.get(key) else thumbnailInMemory(ref, namespace)
        if (memory != null && priority != 5) {
            touch(context, ref, namespace)
            return@withContext memory
        }
        suspend fun decode(data: Any, actualPriority: Int): Bitmap {
            val viewerDecode = actualPriority == 0 || actualPriority == 4
            // A retained preview can outlive the Activity that first requested it.
            val decodeContext = if (viewerDecode) context.applicationContext else context
            val request = ImageRequest.Builder(decodeContext).data(data).allowHardware(false)
            if (viewerDecode) {
                request.size(VIEWER_PREVIEW_MAX_EDGE, VIEWER_PREVIEW_MAX_EDGE)
                    .scale(Scale.FIT).precision(Precision.INEXACT).allowHardware(true)
            } else if (pixels > 0) request.size(pixels, pixels)
            if (data is String) {
                ref.unitHeader?.let { request.setHeader(MediaAssetRef.HEADER,it) }
                if (actualPriority == 5) request.setHeader("Momento-Tile-Upgrade","1")
            }
            return when (val result = repository.authenticatedImageLoader(context).execute(request.build())) {
                is SuccessResult -> result.drawable.toBitmap().let { bitmap ->
                    if (!viewerDecode) return@let bitmap
                    val size = viewerDecodeSize(bitmap.width, bitmap.height)
                    if (bitmap.width == size.width && bitmap.height == size.height) bitmap
                    else Bitmap.createScaledBitmap(bitmap, size.width, size.height, true)
                }
                is ErrorResult -> throw result.throwable
            }
        }
        suspend fun readDisk(): Bitmap? {
            if (unitKey == null) return null
            val bitmap = withContext(Dispatchers.IO) {
                val snapshot = try {
                    val disk = MediaCacheStore.get(context).disk
                    val now = System.currentTimeMillis()
                    disk.readUnit(unitKey, ref.rep, now)
                        ?: if (ref.rep == MediaRep.tiny) disk.readUnit(unitKey, MediaRep.thumbnail, now) else null
                } catch (_: IOException) { null }
                snapshot?.use {
                    if (priority == 5 && it.length > 8L * 1024 * 1024) throw IOException("Cached preview exceeds the tile allowance")
                    decode(it.file, priority)
                }
            } ?: return null
            if (generation != epoch || namespace != repository.cacheNamespace()) throw CancellationException()
            if (fullPreview) previews.put(key, bitmap)
            else if (ref.rep == MediaRep.tiny) tinies.put(key, bitmap)
            else if (priority == 1 || priority == 3) neighbors.put(key, bitmap)
            return bitmap
        }
        suspend fun local(): Bitmap? = if (fullPreview) {
            localReads.load(key, ::readDisk) ?: previews.get(key)
        } else readDisk()
        if (ref.rep == MediaRep.tiny && unitKey != null) {
            val normal = neighbors.get(ref.copy(rep = MediaRep.thumbnail).loadKey(namespace))
            if (normal != null) {
                val localTiny = local()
                if (localTiny != null) return@withContext localTiny
                val bitmap = decode(normal, priority)
                if (generation != epoch || namespace != repository.cacheNamespace()) throw CancellationException()
                tinies.put(key, bitmap)
                return@withContext bitmap
            }
        }
        if (localOnly) return@withContext local()
        queue.loadAsset(key, priority, ::local) { actualPriority ->
            if (generation != epoch || namespace != repository.cacheNamespace()) throw CancellationException()
            decode(ref.url,actualPriority).also {
                if (generation != epoch || namespace != repository.cacheNamespace()) throw CancellationException()
                if (actualPriority == 0 || actualPriority == 4) previews.put(key, it)
                else if (ref.rep == MediaRep.tiny) tinies.put(key, it)
                else if (unitKey == null) neighbors.put(key,it)
            }
        }
    }
}
