package io.github.yzard.momento.feature.timeline

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.app.designsystem.LocalMomentoBackdrop
import io.github.yzard.momento.app.designsystem.LocalMomentoGlassEnabled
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
    fun timelineWith2000ItemsScrollsWithGlassAndSolidFallback() {
        var glassEnabled by mutableStateOf(false)
        var targetIndex by mutableStateOf(0)

        rule.setContent {
            MomentoTheme(ThemePreference.DARK) {
                CompositionLocalProvider(LocalMomentoGlassEnabled provides glassEnabled) {
                    val backdrop = rememberMomentoBackdrop()
                    val gridState = rememberLazyGridState()
                    LaunchedEffect(targetIndex) {
                        gridState.scrollToItem(targetIndex)
                    }
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            state = gridState,
                            horizontalArrangement = Arrangement.spacedBy(momentoGridGap),
                            verticalArrangement = Arrangement.spacedBy(momentoGridGap),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("perf-timeline-grid")
                                .momentoBackdropSource(backdrop),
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
                            FloatingTimelineHeader(
                                label = "2026-11-07",
                                choosePeriod = {},
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
        }

        val steps = listOf(0, 200, 400, 600, 800, 1000, 1200, 1400, 1600, 1800, 1990)

        fun measureScroll(enableGlass: Boolean): Long {
            rule.runOnUiThread {
                glassEnabled = enableGlass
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

        val solidMs = measureScroll(enableGlass = false)
        val glassMs = measureScroll(enableGlass = true)
        println("MOMENTO_GLASS_PERF solidMs=$solidMs glassMs=$glassMs")
        assertTrue("Expected glass scroll ($glassMs ms) to finish within bounded budget vs solid ($solidMs ms)", glassMs <= maxOf(solidMs * 4L, solidMs + 4_000L))
    }
}
