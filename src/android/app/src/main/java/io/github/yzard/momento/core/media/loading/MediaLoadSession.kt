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
    fun hint() = if (supported) LoadGeneration(id, counter.get()) else null
    fun begin(keep: Set<String> = emptySet()) {
        MediaPrefetcher.cancelExcept(keep)
        if (counter.get() == 9_007_199_254_740_991L) {
            end()
            rotateIdentity()
        } else {
            generation.value = counter.incrementAndGet()
        }
        val request = hint() ?: return
        val api = service ?: return
        scope.launch {
            try {
                api.beginLoad(request)
            } catch (error: Exception) {
                android.util.Log.d("MediaLoad", "Begin failed", error)
            }
        }
    }
    fun end() {
        MediaPrefetcher.cancelExcept(emptySet())
        val request = hint() ?: return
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
    fun rotateIdentity() {
        MediaPrefetcher.cancelExcept(emptySet())
        id = UUID.randomUUID().toString()
        counter.set(1)
        generation.value = 1
        MediaPrefetcher.reset()
    }
}
