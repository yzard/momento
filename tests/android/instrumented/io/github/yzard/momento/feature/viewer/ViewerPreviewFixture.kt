package io.github.yzard.momento.feature.viewer

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.test.platform.app.InstrumentationRegistry
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.core.cache.*
import io.github.yzard.momento.core.data.*
import io.github.yzard.momento.core.media.loading.MediaLoadSession
import io.github.yzard.momento.core.media.loading.MediaPrefetcher
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.core.model.TokenPair
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.core.ui.LocalMediaOrigin
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer

internal class ViewerPreviewFixture(private val previewStatus: Int = 200, private val pendingResponses: Int = 0) : Closeable {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val server = MockWebServer()
    private val cache = MediaCacheStore.get(context)
    private val settings = SettingsStore(context)
    private val tokens = EncryptedTokenStore(instrumentation.context)
    val repository = MomentoRepository(settings, tokens, NetworkClient(tokens, cache))
    val previewRequests = AtomicInteger()
    val thumbnailRequests = AtomicInteger()
    val permitPreview = CountDownLatch(1)
    val media = Media(987654, "fixture.png", "fixture.png", "image", width = 3024, height = 4032,
        createdAt = "", assetVersion = "blue")
    private val origin: String
    private val namespace: String
    private val ref: MediaAssetRef

    init {
        val preview = png(4032, 3024, Color.BLUE)
        val thumbnail = png(40, 40, Color.RED)
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = requireNotNull(request.path)
                val bytes = when {
                    path.endsWith("/preview") -> {
                        if (path == "/api/v1/media/${media.id}/preview" && previewRequests.incrementAndGet() <= pendingResponses) {
                            return MockResponse().setResponseCode(409).setHeader("Retry-After","1")
                                .setBody("""{"code":"preview_not_ready"}""")
                        }
                        if (!permitPreview.await(30, TimeUnit.SECONDS)) return MockResponse().setResponseCode(408)
                        if (previewStatus != 200) return MockResponse().setResponseCode(previewStatus)
                        preview
                    }
                    path.endsWith("/thumbnail") -> { thumbnailRequests.incrementAndGet(); thumbnail }
                    path.endsWith("/thumbnail/tiny") -> thumbnail
                    else -> return MockResponse().setResponseCode(404)
                }
                return MockResponse().setHeader("Content-Type", "image/png").setBody(Buffer().write(bytes))
            }
        }
        server.start()
        origin = server.url("/").toString().trimEnd('/')
        runBlocking { settings.setOrigin(origin, true) }
        tokens.saveLoginTokens(TokenPair("fixture", "fixture", "Bearer"))
        namespace = requireNotNull(repository.cacheNamespace())
        ref = MediaAssetRef("$origin/api/v1/media/${media.id}/preview", media.id, media.assetVersion, MediaRep.preview, CacheSubject.media)
        instrumentation.runOnMainSync { MediaLoadSession.reset() }
    }

    fun seed() {
        permitPreview.countDown()
        val bitmap = runBlocking { MediaPrefetcher.load(context, repository, ref, 0, 0) }
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let {
            val file = File(it, "viewer-fullres/seed.txt")
            file.parentFile!!.mkdirs()
            file.writeText("${bitmap.width} x ${bitmap.height}, ${bitmap.allocationByteCount} bytes, ${bitmap.config}\n")
        }
        check(bitmap.width == 4032 && bitmap.height == 3024)
    }

    fun warmNeighbors() = runBlocking {
        for (id in listOf(media.id - 1, media.id + 1)) {
            val neighbor = ref.copy(mediaId = id, url = "$origin/api/v1/media/$id/preview")
            MediaPrefetcher.load(context, repository, neighbor, 4, 0)
        }
    }

    @Composable fun Content(content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalMediaOrigin provides origin) {
            MomentoTheme(ThemePreference.DARK, content = content)
        }
    }

    override fun close() {
        permitPreview.countDown()
        instrumentation.runOnMainSync { MediaLoadSession.reset() }
        repository.authenticatedImageLoader(context).shutdown()
        server.shutdown()
        cache.disk.deleteNamespace(mediaNamespaceKey(origin, namespace))
        tokens.clear()
    }

    private fun png(width: Int, height: Int, color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            bitmap.eraseColor(color)
            ByteArrayOutputStream().use {
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                it.toByteArray()
            }
        } finally { bitmap.recycle() }
    }
}

internal fun SemanticsNodeInteraction.centerPixel(frame: String? = null): Int {
    val image = captureToImage()
    if (frame != null) {
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")?.let {
            val directory = File(it, "viewer-fullres").apply { mkdirs() }
            File(directory, "$frame.png").outputStream().use { stream ->
                check(image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
        }
    }
    return image.toPixelMap()[image.width / 2, image.height / 2].toArgb()
}
