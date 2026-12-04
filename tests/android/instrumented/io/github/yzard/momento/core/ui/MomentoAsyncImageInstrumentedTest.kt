package io.github.yzard.momento.core.ui

import android.graphics.Color
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.core.data.*
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.feature.viewer.ViewerPreviewFixture
import io.github.yzard.momento.feature.viewer.centerPixel
import org.junit.Assert.*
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

    private val stage get() = composeRule.onNodeWithTag("progressive")

    private fun show(fixture: ViewerPreviewFixture, focused: () -> Boolean) {
        composeRule.setContent {
            fixture.Content {
                ProgressiveMomentoImage(fixture.media, fixture.repository, false, false, true, focused(),
                    ContentScale.Fit, Modifier.size(240.dp, 320.dp)
                        .background(androidx.compose.ui.graphics.Color.Black).testTag("progressive"))
            }
        }
    }

    @Test fun cacheMissShowsLoaderThenPreviewAndNeverThumbnail() {
        ViewerPreviewFixture().use { fixture ->
            show(fixture) { true }
            composeRule.waitUntil(10000) { fixture.previewRequests.get() == 1 }
            val pending = stage.centerPixel("miss_pending")
            composeRule.onNodeWithTag("viewerLoading").assertExists()
            assertEquals(Color.BLACK, pending)
            assertEquals(0, fixture.thumbnailRequests.get())
            fixture.permitPreview.countDown()
            composeRule.waitUntil(10000) { stage.centerPixel() == Color.BLUE }
            assertEquals(Color.BLUE, stage.centerPixel("miss_preview"))
            composeRule.onNodeWithTag("viewerLoading").assertDoesNotExist()
            composeRule.onNodeWithTag("viewerError").assertDoesNotExist()
            assertEquals(0, fixture.thumbnailRequests.get())
        }
    }

    @Test fun pendingPreviewShowsLoaderThenImage() {
        ViewerPreviewFixture(pendingResponses = 3).use { fixture ->
            show(fixture) { true }
            composeRule.waitUntil(15000) { fixture.previewRequests.get() == 4 }
            composeRule.onNodeWithTag("viewerLoading").assertExists()
            composeRule.onNodeWithTag("viewerError").assertDoesNotExist()
            stage.centerPixel("pending_409_loader")
            assertEquals(0, fixture.thumbnailRequests.get())
            fixture.permitPreview.countDown()
            composeRule.waitUntil(10000) { stage.centerPixel() == Color.BLUE }
            assertEquals(Color.BLUE, stage.centerPixel("pending_409_image"))
            composeRule.onNodeWithTag("viewerLoading").assertDoesNotExist()
            assertEquals(0, fixture.thumbnailRequests.get())
        }
    }

    @Test fun cacheHitPaintsPreviewOnFirstFrame() {
        ViewerPreviewFixture().use { fixture ->
            fixture.seed()
            fixture.warmNeighbors()
            composeRule.mainClock.autoAdvance = false
            show(fixture) { true }
            val colors = List(6) { frame ->
                composeRule.mainClock.advanceTimeByFrame()
                stage.centerPixel("cached_open_frame$frame")
            }
            assertEquals(List(6) { Color.BLUE }, colors)
            composeRule.onNodeWithTag("viewerLoading").assertDoesNotExist()
            assertEquals(0, fixture.thumbnailRequests.get())
            assertEquals(1, fixture.previewRequests.get())
        }
    }

    @Test fun focusChangeKeepsDecodedPreview() {
        ViewerPreviewFixture().use { fixture ->
            fixture.seed()
            val focused = mutableStateOf(false)
            show(fixture) { focused.value }
            composeRule.waitUntil(10000) { stage.centerPixel() == Color.BLUE }
            composeRule.mainClock.autoAdvance = false
            composeRule.runOnIdle { focused.value = true }
            repeat(3) {
                composeRule.mainClock.advanceTimeByFrame()
                assertEquals(Color.BLUE, stage.centerPixel())
                composeRule.onNodeWithTag("viewerLoading").assertDoesNotExist()
            }
            assertEquals(1, fixture.previewRequests.get())
        }
    }

    @Test fun previewFailureShowsErrorNotThumbnail() {
        ViewerPreviewFixture(500).use { fixture ->
            fixture.permitPreview.countDown()
            show(fixture) { true }
            composeRule.waitUntil(10000) {
                composeRule.onAllNodesWithTag("viewerError").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("viewerLoading").assertDoesNotExist()
            assertNotEquals(Color.RED, stage.centerPixel())
            assertEquals(0, fixture.thumbnailRequests.get())
        }
    }

    private fun testRepository(): MomentoRepository {
        val context = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        val tokenStore = EncryptedTokenStore(context)
        return MomentoRepository(SettingsStore(context), tokenStore, NetworkClient(tokenStore, io.github.yzard.momento.core.cache.MediaCacheStore.get(context)))
    }
}
