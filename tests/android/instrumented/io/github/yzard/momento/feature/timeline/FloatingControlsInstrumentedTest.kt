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
import org.junit.Rule
import org.junit.Test

class FloatingControlsInstrumentedTest {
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
