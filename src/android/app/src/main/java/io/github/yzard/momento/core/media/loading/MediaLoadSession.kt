package io.github.yzard.momento.core.media.loading

import io.github.yzard.momento.core.network.MomentoApi
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.Serializable

@Serializable data class LoadGeneration(val sessionId: String, val generation: Long)
@Serializable data class EndLoad(val sessionId: String)

object MediaLoadSession {
    private val counter = AtomicLong(1)
    val generation = MutableStateFlow(1L)
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    @Volatile private var id = UUID.randomUUID().toString()
    @Volatile var supported = false
    @Volatile var thumbnailSize = 400
    @Volatile private var service: MomentoApi? = null
    fun configure(api: MomentoApi, enabled: Boolean, size: Int) {
        service = api
        supported = enabled
        thumbnailSize = size
    }
    private var opened = false
    private var plannedFocus: String? = null
    private var viewerKeys = emptySet<String>()
    @Synchronized fun hint(): LoadGeneration? {
        if (!supported) return null
        opened = true
        return LoadGeneration(id,counter.get())
    }
    @Synchronized fun begin(keep: Set<String> = emptySet()) {
        val focus = MediaPrefetcher.focusedPreviewKey
        if (focus != null && focus == plannedFocus) {
            // The Activity and the collection underneath the viewer also begin on recreation.
            // Keep the server generation until the focused viewer changes its plan.
            if (keep.isEmpty() || keep == viewerKeys) return
        }
        plannedFocus = focus
        viewerKeys = keep
        MediaPrefetcher.cancelExcept(keep)
        if (counter.get() == 9_007_199_254_740_991L) {
            end()
            rotateIdentity()
        } else {
            generation.value = counter.incrementAndGet()
        }
        if (!opened || !supported) return
        val request = LoadGeneration(id,counter.get())
        val api = service ?: return
        scope.launch {
            try {
                api.beginLoad(request)
            } catch (error: Exception) {
                android.util.Log.d("MediaLoad", "Begin failed", error)
            }
        }
    }
    @Synchronized fun end() {
        plannedFocus = null
        viewerKeys = emptySet()
        MediaPrefetcher.cancelExcept(emptySet())
        if (!opened || !supported) return
        opened = false
        val request = LoadGeneration(id,counter.get())
        val api = service ?: return
        scope.launch {
            try {
                api.endLoad(EndLoad(request.sessionId))
            } catch (error: Exception) {
                android.util.Log.d("MediaLoad", "End failed", error)
            }
        }
    }
    fun reset() {
        end()
        supported = false
        service = null
        rotateIdentity()
    }
    @Synchronized fun rotateIdentity() {
        plannedFocus = null
        viewerKeys = emptySet()
        opened = false
        MediaPrefetcher.cancelExcept(emptySet())
        id = UUID.randomUUID().toString()
        counter.set(1)
        generation.value = 1
        MediaPrefetcher.reset()
    }
}
