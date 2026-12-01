package io.github.yzard.momento.feature.viewer

import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.runtime.CompositionLocalProvider
import io.github.yzard.momento.core.ui.LocalMediaOrigin
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import io.github.yzard.momento.core.cache.MediaCacheStore
import io.github.yzard.momento.core.data.EncryptedTokenStore
import io.github.yzard.momento.core.data.SettingsStore
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.network.NetworkClient
import io.github.yzard.momento.core.model.Media
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.app.designsystem.MomentoFloatingIconButton
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import io.github.yzard.momento.core.data.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class ViewerChromeInstrumentedTest {
    @get:Rule val rule = createComposeRule()
    @Test fun lightViewerActionsMatchTheOtherFloatingButtons() = verify(ThemePreference.LIGHT)
    @Test fun darkViewerActionsMatchTheOtherFloatingButtons() = verify(ThemePreference.DARK)

    private fun verify(theme: ThemePreference) {
        var albums = 0
        var information = 0
        rule.setContent {
            MomentoTheme(theme) {
                Row(Modifier.background(MaterialTheme.colorScheme.background), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    MomentoFloatingIconButton(MomentoFloatingSize.LARGE, Icons.Default.Share, "Share", {}, Modifier.testTag("reference"))
                    ViewerActionGroup({ albums++ }, { information++ }, Modifier.testTag("actions"))
                }
            }
        }
        for (tag in listOf("reference", "actions")) rule.onNodeWithTag(tag).assertHeightIsEqualTo(MomentoFloatingSize.LARGE.height)
        val reference = rule.onNodeWithTag("reference").captureToImage().toPixelMap()
        val actions = rule.onNodeWithTag("actions").captureToImage().toPixelMap()
        // Compare the blank fill and top highlight outside the icons.
        for (y in listOf(1, reference.height / 5)) {
            val expected = reference[reference.width / 2, y]
            val actual = actions[actions.width / 2, y]
            assertColorMatches(expected, actual)
        }
        rule.onNodeWithContentDescription("Add to album").performClick()
        rule.onNodeWithContentDescription("Information").performClick()
        rule.runOnIdle { assertEquals(1, albums); assertEquals(1, information) }
    }
    @Test fun filmstripGapShowsTheBlackCanvas() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tokens = EncryptedTokenStore(context)
        val settings = SettingsStore(InstrumentationRegistry.getInstrumentation().context)
        kotlinx.coroutines.runBlocking { settings.setOrigin("http://127.0.0.1:1", true) }
        val repository = MomentoRepository(settings, tokens, NetworkClient(tokens, MediaCacheStore.get(context)))
        val media = (1L..3L).map { Media(it, "image.jpg", "image.jpg", "image", createdAt = "") }
        rule.setContent {
            CompositionLocalProvider(LocalMediaOrigin provides "http://127.0.0.1:1") {
                Box(Modifier.background(Color.Black)) {
                    ViewerFilmstrip(androidx.compose.foundation.lazy.rememberLazyListState(1), media, 1, repository, {}, {}, Modifier.width(200.dp).testTag("strip"))
                }
            }
        }
        val strip = rule.onNodeWithTag("strip")
        val selected = rule.onNode(isSelected()).fetchSemanticsNode().boundsInRoot
        val bounds = strip.fetchSemanticsNode().boundsInRoot
        val gap = with(rule.density) { 1.dp.roundToPx() }
        val pixels = strip.captureToImage().toPixelMap()
        assertColorMatches(Color.Black, pixels[(selected.right - bounds.left).toInt() + gap, pixels.height / 2])
    }

    private fun assertColorMatches(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, 0.08f)
        assertEquals(expected.green, actual.green, 0.08f)
        assertEquals(expected.blue, actual.blue, 0.08f)
    }
}
