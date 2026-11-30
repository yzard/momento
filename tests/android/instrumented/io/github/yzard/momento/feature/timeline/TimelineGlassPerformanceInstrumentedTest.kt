package io.github.yzard.momento.feature.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.github.yzard.momento.app.designsystem.LocalMomentoBackdrop
import io.github.yzard.momento.app.designsystem.LocalMomentoGlassState
import io.github.yzard.momento.app.designsystem.MomentoGlassBar
import io.github.yzard.momento.app.designsystem.MomentoGlassMode
import io.github.yzard.momento.app.designsystem.MomentoGlassState
import io.github.yzard.momento.app.designsystem.MomentoPageHeader
import io.github.yzard.momento.app.designsystem.MomentoPageTitleAction
import io.github.yzard.momento.app.designsystem.MomentoTheme
import io.github.yzard.momento.app.designsystem.momentoBackdropSource
import io.github.yzard.momento.app.designsystem.momentoGridGap
import io.github.yzard.momento.app.designsystem.rememberMomentoBackdrop
import io.github.yzard.momento.core.data.ThemePreference
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class TimelineGlassPerformanceInstrumentedTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun timelineWith2000ItemsScrollsInSolidTintAndBlurModes() {
        var glassMode by mutableStateOf(MomentoGlassMode.SOLID)
        var targetIndex by mutableStateOf(0)

        rule.setContent {
            MomentoTheme(ThemePreference.DARK) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(glassMode, crossWindowBlur = false),
                ) {
                    val backdrop = rememberMomentoBackdrop()
                    val gridState = rememberLazyGridState()
                    LaunchedEffect(targetIndex) {
                        gridState.scrollToItem(targetIndex)
                    }
                    Box(Modifier.fillMaxSize()) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            state = gridState,
                            horizontalArrangement = Arrangement.spacedBy(momentoGridGap),
                            verticalArrangement = Arrangement.spacedBy(momentoGridGap),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("perf-timeline-grid")
                                .momentoBackdropSource(backdrop)
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            items(2_000, key = { it }) { index ->
                                val tone = ((index * 37) % 200) + 32
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .background(Color(tone, (tone + 40) % 255, (tone + 90) % 255)),
                                )
                            }
                        }
                        CompositionLocalProvider(LocalMomentoBackdrop provides backdrop) {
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
                                    trailingContent = null,
                                )
                            }
                        }
                    }
                }
            }
        }

        val steps = listOf(0, 200, 400, 600, 800, 1000, 1200, 1400, 1600, 1800, 1990)

        fun measureScroll(mode: MomentoGlassMode): Long {
            rule.runOnUiThread {
                glassMode = mode
                targetIndex = 0
            }
            rule.waitForIdle()
            val startNs = System.nanoTime()
            for (index in steps) {
                rule.runOnUiThread { targetIndex = index }
                rule.waitForIdle()
            }
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000L
            rule.onNodeWithTag("timeline-date-control").assertIsDisplayed()
            return elapsedMs
        }

        val solidMs = measureScroll(MomentoGlassMode.SOLID)
        val tintMs = measureScroll(MomentoGlassMode.TINT)
        val blurMs = measureScroll(MomentoGlassMode.BLUR)
        println("MOMENTO_GLASS_PERF solidMs=$solidMs tintMs=$tintMs blurMs=$blurMs")
        val budgetMs = maxOf(solidMs * 4L, solidMs + 4_000L)
        assertTrue(
            "Expected tint scroll ($tintMs ms) to finish within bounded budget ($budgetMs ms) vs solid ($solidMs ms)",
            tintMs <= budgetMs,
        )
        assertTrue(
            "Expected blur scroll ($blurMs ms) to finish within bounded budget ($budgetMs ms) vs solid ($solidMs ms)",
            blurMs <= budgetMs,
        )
    }
}
