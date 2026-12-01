package io.github.yzard.momento.feature.media

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import kotlin.math.ceil

class MediaComponentsInstrumentedTest {
    @get:Rule val rule = createComposeRule()

    @Test fun tileAndInsetSelectionHaveSquareCorners() {
        var selected by mutableStateOf(false)
        rule.setContent {
            Box(Modifier.size(120.dp).testTag("tile").background(Color.Green)) {
                Box(Modifier.fillMaxSize().mediaTileFrame(selected, Color.White).background(Color.Red))
            }
        }
        for (state in listOf(false, true)) {
            rule.runOnIdle { selected = state }
            val pixels = rule.onNodeWithTag("tile").captureToImage().toPixelMap()
            val inset = if (state) ceil(pixels.width * 0.03).toInt() + 1 else 0
            val expected = if (state) Color.White else Color.Red
            for (x in listOf(inset, pixels.width - 1 - inset)) {
                for (y in listOf(inset, pixels.height - 1 - inset)) {
                    assertEquals(expected, pixels[x, y])
                }
            }
        }
    }
}
