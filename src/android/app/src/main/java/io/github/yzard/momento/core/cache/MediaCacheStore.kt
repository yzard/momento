package io.github.yzard.momento.core.cache

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.Interceptor

class MediaCacheStore private constructor(context: Context) {
    private val preferences = context.getSharedPreferences("momento_media_cache", Context.MODE_PRIVATE)
    private val selected = MutableStateFlow(parseMediaCacheLimit(preferences.getString("limit", null)))
    val limit = selected.asStateFlow()
    private val storage = lazy { openDisk(context.cacheDir, selected.value.bytes) }
    internal val disk by storage
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    suspend fun setLimit(limit: MediaCacheLimit) = withContext(Dispatchers.IO) {
        disk.resize(limit.bytes)
        if (!preferences.edit().putString("limit", limit.name).commit()) throw IOException("Could not save cache size")
        selected.value = limit
    }

    suspend fun clear() = withContext(Dispatchers.IO) { disk.clear() }

    fun interceptor(namespace: () -> String?): Interceptor = MediaCacheInterceptor({
        if (storage.isInitialized()) disk else kotlinx.coroutines.runBlocking(Dispatchers.IO) { disk }
    }, namespace, {
        val network = connectivity.activeNetwork
        network != null && connectivity.getNetworkCapabilities(network)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }, System::currentTimeMillis)

    companion object {
        internal fun openDisk(parent: File, bytes: Long): DiskMediaCache {
            val legacy = File(parent,"media-cache-v1")
            if (legacy.exists() && !legacy.deleteRecursively()) throw IOException("Could not remove the old media cache")
            return DiskMediaCache(File(parent,"media-cache-v2"),bytes)
        }
        @Volatile private var instance: MediaCacheStore? = null
        fun get(context: Context): MediaCacheStore = instance ?: synchronized(this) {
            instance ?: MediaCacheStore(context.applicationContext).also { instance = it }
        }
    }
}
