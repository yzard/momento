package io.github.yzard.momento.app.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import android.os.Build
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.core.data.ThemePreference
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class MomentoFloatingGlassInstrumentedTest {
    @Test fun actionGroupKeepsItsPadding() {
        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                MomentoFloatingGroup(MomentoFloatingSize.LARGE, Modifier.testTag("action-group")) {
                    Box(Modifier.size(MomentoFloatingSize.LARGE.height))
                }
            }
        }
        val expected = with(rule.density) { 52.dp.roundToPx() + 2 * 4.dp.roundToPx() }
        assertEquals(expected.toFloat(), rule.onNodeWithTag("action-group").fetchSemanticsNode().boundsInRoot.width, 0.01f)
    }

    @get:Rule val rule = createComposeRule()

    @Test fun circularButtonsHaveWhiteIconsAndNoOutlineOrShadowInEitherTheme() {
        var theme by mutableStateOf(ThemePreference.LIGHT)
        var backdrop by mutableStateOf(Color.White)
        var size by mutableStateOf(MomentoFloatingSize.REGULAR)
        rule.setContent {
            MomentoTheme(theme) {
                CompositionLocalProvider(LocalMomentoGlassState provides MomentoGlassState(MomentoGlassMode.TINT, false)) {
                    Box(Modifier.size(80.dp).background(backdrop).testTag("sample"), contentAlignment = Alignment.Center) {
                        MomentoFloatingIconButton(size, Icons.Default.Add, "Add", {})
                    }
                }
            }
        }
        for (variant in MomentoFloatingSize.entries) {
            for (color in listOf(Color.White, Color.Black)) {
                for (appearance in listOf(ThemePreference.LIGHT, ThemePreference.DARK)) {
                    rule.runOnIdle { theme = appearance; backdrop = color; size = variant }
                    val pixels = rule.onNodeWithTag("sample").captureToImage().toPixelMap()
                    val mid = pixels.width / 2
                    val edge = (pixels.width - with(rule.density) { variant.height.roundToPx() }) / 2
                    assertEquals(color, pixels[edge - 2, mid])
                    val fill = (41f * 0.88f / 255f) + color.red * 0.12f
                    assertEquals(fill, pixels[edge + 2, mid].red, 0.035f)
                    assertEquals(1f, pixels[mid, mid].red, 0.035f)
                }
            }
        }
    }

    @Test fun groupUsesTheSameBlurOverLightAndDarkPages() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        var theme by mutableStateOf(ThemePreference.LIGHT)
        var background by mutableStateOf(Color.White)
        rule.setContent {
            MomentoTheme(theme) {
                val source = rememberMomentoBackdrop()
                CompositionLocalProvider(
                    LocalMomentoBackdrop provides source,
                    LocalMomentoGlassState provides MomentoGlassState(MomentoGlassMode.BLUR, false),
                ) {
                    Box(Modifier.size(220.dp, 148.dp).testTag("group-sample"), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxSize().momentoBackdropSource(source).background(background))
                        MomentoFloatingGroup(MomentoFloatingSize.LARGE, Modifier.testTag("group")) {
                            repeat(3) { MomentoFloatingGroupIconSlot(Icons.Default.Add, "Add $it", {}) }
                        }
                    }
                }
            }
        }
        val sample = rule.onNodeWithTag("group-sample")
        val group = rule.onNodeWithTag("group").assertHeightIsEqualTo(52.dp)
        for (color in listOf(Color.White, Color.Black)) {
            for (appearance in listOf(ThemePreference.LIGHT, ThemePreference.DARK)) {
                rule.runOnIdle { theme = appearance; background = color }
                val bounds = group.fetchSemanticsNode().boundsInRoot
                val origin = sample.fetchSemanticsNode().boundsInRoot
                val x = (bounds.left - origin.left).toInt()
                val y = (bounds.center.y - origin.top).toInt()
                val pixels = sample.captureToImage().toPixelMap()
                assertEquals(color, pixels[x - 2, y])
                val fill = (41f / 255f) * 0.8f + color.red * 0.2f
                assertEquals(fill, pixels[x + 2, y].red, 0.035f)
            }
        }
    }
}
