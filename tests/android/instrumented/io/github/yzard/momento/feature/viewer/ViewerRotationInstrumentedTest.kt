package io.github.yzard.momento.feature.viewer

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.core.media.loading.MediaLoadSession
import io.github.yzard.momento.core.ui.viewerFitSize
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class ViewerRotationInstrumentedTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val stage get() = rule.onNodeWithTag("viewport")

    private fun attach(fixture: ViewerPreviewFixture, landscape: Boolean) {
        rule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                fixture.Content {
                    val size = if (landscape) Modifier.size(340.dp, 260.dp) else Modifier.size(260.dp, 340.dp)
                    Box(size.testTag("viewport")) {
                        ViewerScreen(listOf(fixture.media), 0, fixture.repository, {}, {}, {})
                    }
                }
            }
        }
    }

    @Test fun rotationWithCachedPreviewShowsNoLoaderOrThumbnail() {
        ViewerPreviewFixture().use { fixture ->
            fixture.seed()
            attach(fixture, false)
            rule.waitUntil(15000) { stage.centerPixel() == Color.BLUE }
            rule.mainClock.autoAdvance = false
            rule.activityRule.scenario.recreate()
            attach(fixture, true)
            val frames = List(6) { index ->
                rule.mainClock.advanceTimeByFrame()
                stage.centerPixel("rotate_frame$index")
            }
            assertEquals(List(6) { Color.BLUE }, frames)
            rule.onNodeWithTag("viewerLoading").assertDoesNotExist()
            val viewport = stage.fetchSemanticsNode().size
            assertEquals(viewerFitSize(viewport, 4032f / 3024),
                rule.onNodeWithTag("viewerImage", useUnmergedTree = true).fetchSemanticsNode().size)
            assertEquals(1, fixture.previewRequests.get())
            assertEquals(0, fixture.thumbnailRequests.get())
        }
    }

    @Test fun rotationDuringDownloadKeepsLoaderAndDoesNotCancel() {
        ViewerPreviewFixture().use { fixture ->
            attach(fixture, false)
            rule.waitUntil(10000) { fixture.previewRequests.get() == 1 }
            rule.onNodeWithTag("viewerLoading").assertExists()
            val generation = MediaLoadSession.generation.value
            rule.activityRule.scenario.recreate()
            attach(fixture, true)
            rule.onNodeWithTag("viewerLoading").assertExists()
            assertEquals(generation, MediaLoadSession.generation.value)
            fixture.permitPreview.countDown()
            rule.waitUntil(15000) { stage.centerPixel() == Color.BLUE }
            rule.onNodeWithTag("viewerLoading").assertDoesNotExist()
            assertEquals(1, fixture.previewRequests.get())
            assertEquals(0, fixture.thumbnailRequests.get())
        }
    }
}
