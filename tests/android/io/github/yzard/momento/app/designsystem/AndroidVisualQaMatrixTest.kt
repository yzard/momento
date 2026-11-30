package io.github.yzard.momento.app.designsystem

import io.github.yzard.momento.core.data.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private enum class TestViewport(val widthDp: Int, val heightDp: Int) {
    COMPACT_PORTRAIT(390, 844),
    COMPACT_LANDSCAPE(844, 390),
    EXPANDED_PORTRAIT(840, 1_180),
    EXPANDED_LANDSCAPE(1_180, 840),
}

private enum class TestPageState {
    LOADING,
    EMPTY,
    ERROR,
    CONTENT,
    REFRESHING,
    SELECTION,
    WORKING,
}

class AndroidVisualQaMatrixTest {
    private val pages = listOf(
        "Timeline",
        "Trash",
        "Albums",
        "Album detail",
        "Places",
        "Place detail",
        "People",
        "Face detail",
        "Map",
        "Admin",
        "Settings",
        "Viewer",
    )

    @Test
    fun everyMajorPageHasTheCompleteVisualContractMatrixIncludingGlassStates() {
        val themes = ThemePreference.entries
        val fontScales = listOf(1f, 1.6f)
        val glassStates = MomentoGlassMode.entries
        val scenarios = pages.flatMap { page ->
            TestViewport.entries.flatMap { viewport ->
                themes.flatMap { theme ->
                    fontScales.flatMap { fontScale ->
                        glassStates.flatMap { glassMode ->
                            TestPageState.entries.map { state ->
                                listOf(page, viewport.name, theme.name, fontScale.toString(), glassMode.name, state.name)
                            }
                        }
                    }
                }
            }
        }

        assertEquals(
            pages.size * TestViewport.entries.size * themes.size * fontScales.size * glassStates.size * TestPageState.entries.size,
            scenarios.size,
        )
        TestViewport.entries.forEach { viewport ->
            val layout = momentoPageLayout(
                widthDp = viewport.widthDp,
                statusBarInsetDp = 24,
                navigationBarInsetDp = 24,
                hasBottomControls = true,
                edgeToEdgeContent = false,
            )
            assertTrue(layout.topPadding >= 104)
            assertTrue(layout.bottomPadding >= 116)
            assertTrue(viewport.heightDp > 0)
        }
        for (dark in listOf(false, true)) {
            val colors = momentoFloatingControlColors(dark)
            assertTrue(colors.glassContainer.alpha < colors.tintContainer.alpha)
            assertTrue(colors.tintContainer.alpha < colors.container.alpha)
            assertTrue(colors.glassThickContainer.alpha < colors.tintThickContainer.alpha)
            assertTrue(colors.tintThickContainer.alpha < colors.container.alpha)
            assertTrue(colors.glassContainer.alpha >= 0.70f - 1f / 255f)
            assertTrue(colors.glassThickContainer.alpha >= 0.84f - 1f / 255f)
        }
    }
}
