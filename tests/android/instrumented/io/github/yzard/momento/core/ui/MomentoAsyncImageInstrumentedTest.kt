package io.github.yzard.momento.core.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.core.data.EncryptedTokenStore
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.data.SettingsStore
import io.github.yzard.momento.core.data.ThemePreference
import io.github.yzard.momento.core.network.NetworkClient
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import coil.ImageLoader
import io.github.yzard.momento.core.data.AuthenticatedMediaRepository
import io.github.yzard.momento.core.model.Media
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.ByteArrayOutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Rule
import org.junit.Test

class MomentoAsyncImageInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun contentDescriptionRemainsAvailableWhenImageFails() {
        composeRule.setContent {
            MomentoTheme(ThemePreference.DARK) {
                MomentoAsyncImage(
                    model = null,
                    repository = testRepository(),
                    contentDescription = "Memory preview",
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = androidx.compose.ui.Modifier.size(80.dp),
                )
            }
        }

        composeRule.onNodeWithContentDescription("Memory preview").fetchSemanticsNode()
    }

    @Test fun focusedThumbnailStaysVisibleUntilPreviewCompletes() {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val permitPreview = CountDownLatch(1)
        fun png(color: Int): ByteArray {
            val bitmap = Bitmap.createBitmap(if (color == Color.BLUE) 8 else 2, 2, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(color)
            return ByteArrayOutputStream().use {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                it.toByteArray()
            }
        }
        val http = OkHttpClient.Builder().addInterceptor { chain ->
            val preview = chain.request().url.encodedPath.endsWith("/preview")
            if (preview) check(permitPreview.await(15, TimeUnit.SECONDS))
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(png(if (preview) Color.BLUE else Color.RED).toResponseBody("image/png".toMediaType())).build()
        }.build()
        val loader = ImageLoader.Builder(context).okHttpClient(http).diskCache(null).memoryCache(null).build()
        val repository = object : AuthenticatedMediaRepository {
            override fun cacheNamespace(): String? = null
            override suspend fun thumbnailUrl(mediaId: Long, tiny: Boolean) = "https://images.invalid/api/v1/media/$mediaId/thumbnail"
            override suspend fun trashThumbnailUrl(mediaId: Long) = error("Unexpected trash request")
            override fun authenticatedImageLoader(context: android.content.Context) = loader
        }
        val media = Media(987654, "fixture.png", "fixture.png", "image", width = 8, height = 2, createdAt = "")
        composeRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(LocalMediaOrigin provides "https://images.invalid") {
                ProgressiveMomentoImage(media, repository, false, false, true, true,
                androidx.compose.ui.layout.ContentScale.Fit, Modifier.size(80.dp).testTag("progressive"))
            }
        }
        fun center() = composeRule.onNodeWithTag("progressive").captureToImage().let {
            it.toPixelMap()[it.width / 2, it.height / 2]
        }
        try {
            composeRule.waitUntil(10000) { center().let { it.red > 0.95f && it.blue < 0.05f } }
            fun outsideIsClear() = composeRule.onNodeWithTag("progressive").captureToImage().let { image ->
                val pixel = image.toPixelMap()[image.width / 2, image.height / 8]
                pixel.red < 0.95f || pixel.green > 0.05f
            }
            org.junit.Assert.assertTrue(outsideIsClear())
            permitPreview.countDown()
            composeRule.waitUntil(10000) { center().let { it.blue > 0.95f && it.red < 0.05f } }
            org.junit.Assert.assertTrue(outsideIsClear())
            composeRule.onNodeWithTag("viewerPlaceholder", useUnmergedTree = true).assertDoesNotExist()
        } finally { permitPreview.countDown(); loader.shutdown() }
    }

    private fun testRepository(): MomentoRepository {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val tokenStore = EncryptedTokenStore(context)
        return MomentoRepository(SettingsStore(context), tokenStore, NetworkClient(tokenStore, io.github.yzard.momento.core.cache.MediaCacheStore.get(context)))
    }
}
