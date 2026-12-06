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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import io.github.yzard.momento.core.data.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test

class MomentoPageScaffoldInstrumentedTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test fun floatingHeaderLeavesContentUncoveredAndTitleReadable() {
        val theme = mutableStateOf(ThemePreference.LIGHT)
        val fill = mutableStateOf(Color.White)
        composeRule.setContent {
            MomentoTheme(theme.value) {
                MomentoPageScaffold(
                    title = "Map",
                    subtitle = null,
                    titleAction = null,
                    backContentDescription = null,
                    onBack = null,
                    trailingContent = null,
                    headerStyle = MomentoPageHeaderStyle.FLOATING,
                    reserveBottomControls = true,
                    edgeToEdgeContent = false,
                    bottomContent = null,
                    modifier = Modifier.testTag("page"),
                ) {
                    Box(Modifier.fillMaxSize().background(fill.value))
                }
            }
        }
        val page = composeRule.onNodeWithTag("page")
        val capsule = composeRule.onNodeWithTag("page-title-capsule")
        for (preference in listOf(ThemePreference.LIGHT, ThemePreference.DARK)) {
            for (background in listOf(Color.White, Color.Black)) {
                composeRule.runOnIdle {
                    theme.value = preference
                    fill.value = background
                }
                composeRule.onNode(hasText("Map") and hasAnyAncestor(hasTestTag("page-title-capsule")))
                    .assertIsDisplayed()
                val pixels = page.captureToImage().toPixelMap()
                val origin = page.fetchSemanticsNode().boundsInRoot.topLeft
                val bounds = capsule.assertIsDisplayed().fetchSemanticsNode().boundsInRoot.translate(-origin)
                val x = pixels.width - 20
                for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
                    assertEquals("$preference/$background at ($x, $y)", background.toArgb(), pixels[x, y].toArgb())
                }
                if (background == Color.White) {
                    val glass = pixels[bounds.left.toInt() + 4, bounds.center.y.toInt()]
                    assertNotEquals(background.toArgb(), glass.toArgb())
                }
            }
        }
    }

    @Test fun lightCompactPageExposesOneTitleBackActionContentAndBottomControl() {
        var backClicks = 0
        composeRule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                MomentoPageScaffold(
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
