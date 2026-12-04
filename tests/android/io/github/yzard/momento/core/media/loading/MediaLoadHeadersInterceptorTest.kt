package io.github.yzard.momento.core.media.loading

import io.github.yzard.momento.core.cache.DiskMediaCache
import io.github.yzard.momento.core.cache.MediaCacheInterceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaLoadHeadersInterceptorTest {
    @get:org.junit.Rule val mainDispatcher = MainDispatcherRule()

    @get:Rule val temporary = TemporaryFolder()

    @Test fun pendingResponseDistinguishesViewerTileAndThumbnail() {
        MockWebServer().use { server ->
            server.start()
            val client = OkHttpClient.Builder().addInterceptor(MediaLoadHeadersInterceptor { Long.MAX_VALUE }).build()
            for ((code, tile) in listOf("preview_not_ready" to false, "preview_not_ready" to true, "thumbnail_not_ready" to false)) {
                server.enqueue(MockResponse().setResponseCode(409).setHeader("Retry-After", "2").setBody("""{"code":"$code"}"""))
                val request = Request.Builder().url(server.url("/api/v1/media/7/preview"))
                if (tile) request.header("Momento-Tile-Upgrade","1")
                val error = assertThrows(java.io.IOException::class.java) { client.newCall(request.build()).execute().close() }
                when {
                    tile -> assertEquals(java.io.IOException::class.java,error.javaClass)
                    code == "preview_not_ready" -> assertEquals(2L,(error as PendingPreview).retryAfter)
                    else -> assertEquals(2L,(error as PendingThumbnail).retryAfter)
                }
            }
        }
    }

    @Test fun networkGetsHintsAndCachedReadsStayLocal() {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setBody("thumbnail"))
            val cache = DiskMediaCache(temporary.newFolder(), 1024L * 1024)
            val client = OkHttpClient.Builder()
                .addInterceptor(MediaCacheInterceptor({ cache }, { "user" }, { true }, { 1L }))
                .addInterceptor(MediaLoadHeadersInterceptor { 1024L * 1024 })
                .build()
            MediaLoadSession.supported = true
            val request = Request.Builder().url(server.url("/api/v1/media/7/thumbnail")).header("Momento-Cache-Unit","7;hash.1").build()
            repeat(2) {
                client.newCall(request).execute().use { assertEquals("thumbnail", it.body!!.string()) }
            }
            assertEquals(1, server.requestCount)
            val sent = server.takeRequest()
            val crop = request.newBuilder().url(server.url("/api/v1/faces/detections/7/thumbnail"))
                .header("Momento-Cache-Unit", "face:7;hash.1").build()
            for (version in listOf("A", "B")) {
                server.enqueue(MockResponse().setBody(version))
                val versioned = crop.newBuilder().header("Momento-Cache-Unit", "face:7;$version").build()
                repeat(2) { client.newCall(versioned).execute().use { assertEquals(version,it.body!!.string()) } }
                val miss = server.takeRequest()
                assertNotNull(miss.getHeader("Momento-Load-Session"))
                assertNull(miss.getHeader("If-None-Match"))
            }
            assertEquals(3,server.requestCount)
            assertNull(sent.getHeader("Momento-Cache-Unit"))
            assertEquals(MediaLoadSession.hint()!!.sessionId, sent.getHeader("Momento-Load-Session"))
            assertEquals(MediaLoadSession.hint()!!.generation.toString(), sent.getHeader("Momento-Load-Generation"))
        } finally {
            MediaLoadSession.supported = false
            server.shutdown()
        }
    }
}
