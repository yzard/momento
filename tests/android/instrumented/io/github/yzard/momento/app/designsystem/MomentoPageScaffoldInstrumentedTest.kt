package io.github.yzard.momento.app.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import io.github.yzard.momento.app.navigation.saveTestImage
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import io.github.yzard.momento.core.data.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class MomentoPageScaffoldInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun bareTitleHeaderDrawsNoSurface() {
        val theme = mutableStateOf(ThemePreference.LIGHT)
        val fill = mutableStateOf(Color.White)
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f)) {
                MomentoTheme(theme.value) {
                    MomentoPageScaffold(
                        onPullRefresh = null,
                        title = "Map",
                        subtitle = null,
                        titleAction = null,
                        backContentDescription = null,
                        onBack = null,
                        trailingContent = null,
                        headerStyle = MomentoPageHeaderStyle.BARE_TITLE,
                        reserveBottomControls = true,
                        edgeToEdgeContent = false,
                        bottomContent = null,
                        modifier = Modifier.testTag("page"),
                    ) {
                        Box(Modifier.fillMaxSize().background(fill.value))
                    }
                }
            }
        }
        val page = composeRule.onNodeWithTag("page")
        val title = composeRule.onNodeWithTag("page-title")
        for (preference in listOf(ThemePreference.LIGHT, ThemePreference.DARK)) {
            val ink = momentoColorScheme(preference == ThemePreference.DARK).onBackground
            val fills = listOf("white" to Color.White, "black" to Color.Black, "grey" to Color(0xFF808080))
            var glyphLeft: Int? = null
            // Locate the first glyph on a contrasting fill before measuring its shadow on matching ink.
            for ((name, background) in fills.sortedBy { if (it.second == ink) 1 else 0 }) {
                composeRule.runOnIdle {
                    theme.value = preference
                    fill.value = background
                }
                composeRule.onNodeWithTag("page-title-capsule").assertDoesNotExist()
                composeRule.onNodeWithText("Map").assertIsDisplayed()
                val frame = page.captureToImage()
                saveTestImage(frame.asAndroidBitmap(), "designsystem", "bare-title-${preference.name.lowercase()}-$name")
                val pixels = frame.toPixelMap()
                val origin = page.fetchSemanticsNode().boundsInRoot.topLeft
                val bounds = title.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.translate(-origin)
                val rows = bounds.top.toInt() until bounds.bottom.toInt()
                for (x in listOf(bounds.right.toInt() + 16, pixels.width - 20)) {
                    for (y in rows) {
                        assertEquals("$preference/$name at ($x, $y)", background.toArgb(), pixels[x, y].toArgb())
                    }
                }
                if (background == ink) {
                    val x = requireNotNull(glyphLeft) - 2
                    assertTrue("Shadow beside Map on $name", rows.any { y -> pixels[x, y].toArgb() != background.toArgb() })
                } else if (glyphLeft == null) {
                    glyphLeft = (bounds.left.toInt() until bounds.right.toInt()).first { x ->
                        rows.any { y -> pixels[x, y].toArgb() == ink.toArgb() }
                    }
                }
            }
        }
    }

    @Test fun lightCompactPageExposesOneTitleBackActionContentAndBottomControl() {
        var backClicks = 0
        composeRule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                MomentoPageScaffold(
                    onPullRefresh = null,
                    title = "Paris",
                    subtitle = "France · 12 media",
                    titleAction = null,
                    backContentDescription = "Back to places",
                    onBack = { backClicks += 1 },
                    trailingContent = null,
                    headerStyle = MomentoPageHeaderStyle.BACKDROP,
                    reserveBottomControls = true,
                    edgeToEdgeContent = true,
                    bottomContent = { Text("Selection actions") },
                    modifier = Modifier,
                ) {
                    Box(Modifier.fillMaxSize()) { Text("Media content") }
                }
            }
        }

        composeRule.onNodeWithText("Paris").assertIsDisplayed()
        composeRule.onNodeWithText("France · 12 media").assertIsDisplayed()
        composeRule.onNodeWithText("Media content").assertIsDisplayed()
        composeRule.onNodeWithText("Selection actions").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back to places").assertHasClickAction().performClick()
        composeRule.runOnIdle { assertEquals(1, backClicks) }
    }

    @Test fun darkLargeFontPageKeepsTitleSubtitleAndContentVisible() {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.6f)) {
                MomentoTheme(ThemePreference.DARK) {
                    MomentoPageScaffold(
                        onPullRefresh = null,
                        title = "Albums",
                        subtitle = "24 memories",
                        titleAction = null,
                        backContentDescription = null,
                        onBack = null,
                        trailingContent = null,
                        headerStyle = MomentoPageHeaderStyle.BACKDROP,
                        reserveBottomControls = false,
                        edgeToEdgeContent = false,
                        bottomContent = null,
                        modifier = Modifier,
                    ) {
                        Box(Modifier.fillMaxSize()) { Text("Album grid") }
                    }
                }
            }
        }

        composeRule.onNodeWithText("Albums").assertIsDisplayed()
        composeRule.onNodeWithText("24 memories").assertIsDisplayed()
        composeRule.onNodeWithText("Album grid").assertIsDisplayed()
    }

    @Test fun systemThemePageKeepsTheSamePageContractAndTitleAction() {
        var periodClicks = 0
        composeRule.setContent {
            MomentoTheme(ThemePreference.SYSTEM) {
                MomentoPageScaffold(
                    onPullRefresh = null,
                    title = "2026-11-07",
                    subtitle = "Timeline",
                    titleAction = MomentoPageTitleAction(
                        contentDescription = "Choose period",
                        icon = Icons.Default.CalendarMonth,
                        testTag = "timeline-date-control",
                        perform = { periodClicks += 1 },
                    ),
                    backContentDescription = null,
                    onBack = null,
                    trailingContent = null,
                    headerStyle = MomentoPageHeaderStyle.BACKDROP,
                    reserveBottomControls = false,
                    edgeToEdgeContent = true,
                    bottomContent = null,
                    modifier = Modifier,
                ) {
                    Box(Modifier.fillMaxSize()) { Text("Timeline content") }
                }
            }
        }

        composeRule.onNodeWithText("2026-11-07").assertIsDisplayed()
        composeRule.onNodeWithText("Timeline content").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Choose period")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHasClickAction()
            .performClick()
        composeRule.runOnIdle { assertEquals(1, periodClicks) }
    }
}
