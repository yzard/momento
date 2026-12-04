package io.github.yzard.momento.core.media.loading

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

class MediaLoadHeadersInterceptor(private val budget: () -> Long): Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original=chain.request()
        if(original.method!="GET" || !asset.matches(original.url.encodedPath))return chain.proceed(original)
        val upgrade=original.header("Momento-Tile-Upgrade")!=null
        if (upgrade && !MediaPrefetcher.allowance.hasRemaining(budget())) {
            throw IOException("Tile preview download allowance exhausted")
        }
        val request=original.newBuilder().removeHeader("Momento-Tile-Upgrade")
        MediaLoadSession.hint()?.let {
            request.header("Momento-Load-Session",it.sessionId)
            request.header("Momento-Load-Generation",it.generation.toString())
        }
        val response=chain.proceed(request.build())
        if (response.code == 409) {
            val code = runCatching {
                Json.parseToJsonElement(response.peekBody(2048).string()).jsonObject["code"]?.jsonPrimitive?.content
            }.getOrNull()
            val retry = response.header("Retry-After")?.toLongOrNull()
            val error = when (code) {
                "thumbnail_not_ready" -> PendingThumbnail(retry)
                "preview_not_ready" -> if (upgrade) IOException("Tile preview is pending") else PendingPreview(retry)
                else -> null
            }
            if (error != null) {
                response.close()
                throw error
            }
        }
        if(upgrade && response.code==200 && !MediaPrefetcher.allowance.reserve(response.body?.contentLength() ?: -1,budget())){
            response.close()
            throw IOException("Tile preview exceeds the download allowance")
        }
        return response
    }
    private companion object {val asset=Regex("/api/v1/(?:(?:media|trash)/[0-9]+/(?:thumbnail(?:/tiny)?|preview)|faces/(?:groups|detections)/[0-9]+/thumbnail|places/[^/]+/thumbnail)")}
}
