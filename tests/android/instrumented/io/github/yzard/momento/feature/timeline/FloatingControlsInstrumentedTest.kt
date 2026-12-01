package io.github.yzard.momento.feature.timeline

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import io.github.yzard.momento.app.designsystem.MomentoGlassBar
import io.github.yzard.momento.app.designsystem.MomentoPageHeader
import io.github.yzard.momento.app.designsystem.MomentoPageTitleAction
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import io.github.yzard.momento.app.navigation.Destination
import io.github.yzard.momento.app.navigation.ShellOverlay
import io.github.yzard.momento.core.data.ThemePreference
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.app.designsystem.*
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FloatingControlsInstrumentedTest {
    @Test fun periodHighlightIsFlushWithDockEnds() {
        var period by mutableStateOf(TimelinePeriod.DAY)
        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                CompositionLocalProvider(LocalMomentoGlassState provides MomentoGlassState(MomentoGlassMode.SOLID, false)) {
                    ShellOverlay(Destination.TIMELINE, period, "", { period = it }, {}, {})
                }
            }
        }
        val dock = rule.onNodeWithTag("timeline-period-dock")
        val height = MomentoFloatingSize.LARGE.height
        // Each child rounds its width to physical pixels independently.
        val widthPx = with(rule.density) { height.roundToPx() * 4 }
        for (end in listOf(TimelinePeriod.DAY, TimelinePeriod.YEAR)) {
            rule.onNodeWithText(end.label).performClick()
            val slot = rule.onNode(hasText(end.label) and isSelected())
            slot.assertHeightIsEqualTo(height)
            dock.assertHeightIsEqualTo(height)
            val bounds = dock.fetchSemanticsNode().boundsInRoot
            val radio = slot.fetchSemanticsNode().boundsInRoot
            val first = end == TimelinePeriod.DAY
            assertEquals(widthPx.toFloat(), bounds.width, 0.5f)
            assertEquals(if (first) bounds.left else bounds.right, if (first) radio.left else radio.right, 0.5f)
            val pixels = dock.captureToImage().toPixelMap()
            val inset = with(rule.density) { 2.dp.roundToPx() }
            val x = if (first) inset else pixels.width - inset
            val selected = pixels[x, pixels.height / 2]
            assertEquals(0.32f, selected.red, 0.02f)
            assertEquals(selected, pixels[if (first) 2 * inset else pixels.width - 2 * inset, pixels.height / 2])
        }
    }

    @get:Rule val rule = createComposeRule()

    @Test fun timelineControlsUseTheirEdgeSize() {
        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                Box(Modifier.fillMaxSize()) {
                    MomentoGlassBar(modifier = Modifier.align(Alignment.TopStart)) {
                        MomentoPageHeader(
                            title = "2026-11-07",
                            subtitle = "Timeline",
                            titleAction = MomentoPageTitleAction(
                                contentDescription = "Choose period",
                                icon = Icons.Default.CalendarMonth,
                                testTag = "timeline-date-control",
                                perform = {},
                            ),
                            modifier = Modifier,
                            leadingContent = null,
                            trailingContent = {
                                TimelineSelectionControl(false, {}, {}, Modifier)
                            },
                        )
                    }
                    ShellOverlay(Destination.TIMELINE, TimelinePeriod.DAY, "", {}, {}, {})
                }
            }
        }
        for (tag in listOf("timeline-date-control", "timeline-selection-control", "timeline-menu-button", "timeline-period-dock", "timeline-search-button")) {
            val size = if (tag == "timeline-date-control" || tag == "timeline-selection-control") MomentoFloatingSize.REGULAR else MomentoFloatingSize.LARGE
            rule.onNodeWithTag(tag).assertHeightIsEqualTo(size.height)
        }
        rule.onNodeWithContentDescription("Open search").performClick()
        rule.onNodeWithTag("timeline-search-bar").assertHeightIsEqualTo(MomentoFloatingSize.LARGE.height)
        rule.onNodeWithTag("timeline-menu-button").assertHeightIsEqualTo(MomentoFloatingSize.LARGE.height)
        rule.onNodeWithTag("timeline-search-button").assertHeightIsEqualTo(MomentoFloatingSize.LARGE.height)
    }
}
