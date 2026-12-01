package io.github.yzard.momento.feature.map

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import io.github.yzard.momento.app.designsystem.*
import io.github.yzard.momento.app.navigation.*
import io.github.yzard.momento.core.data.ThemePreference
import io.github.yzard.momento.feature.timeline.TimelinePeriod
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MapFloatingControlsInstrumentedTest {
    @get:Rule val rule = createComposeRule()
    @Test fun locateMirrorsMenuWithHintAndInBothDirections() {
        var hint by mutableStateOf(false)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                MomentoTheme(ThemePreference.LIGHT) {
                    Box(Modifier.fillMaxSize()) {
                        MomentoFloatingBottomCorner(Alignment.BottomEnd, Modifier) { LocateControls(hint) {} }
                        ShellOverlay(Destination.MAP, TimelinePeriod.DAY, "", {}, {}, {})
                    }
                }
            }
        }
        for (layout in LayoutDirection.entries) for (show in listOf(false, true)) {
            rule.runOnIdle { direction = layout; hint = show }
            val menu = rule.onNodeWithTag("timeline-menu-button")
            val locate = rule.onNodeWithTag("map-locate-button")
            for (button in listOf(menu, locate)) {
                button.assertWidthIsEqualTo(MomentoFloatingSize.LARGE.height)
                button.assertHeightIsEqualTo(MomentoFloatingSize.LARGE.height)
            }
            val a = menu.fetchSemanticsNode().boundsInRoot
            val b = locate.fetchSemanticsNode().boundsInRoot
            val root = rule.onRoot().fetchSemanticsNode().boundsInRoot
            assertEquals(a.bottom, b.bottom, 0.5f)
            assertEquals(a.left - root.left, root.right - b.right, 0.5f)
            org.junit.Assert.assertEquals(layout == LayoutDirection.Ltr, a.left < b.left)
        }
    }
}
