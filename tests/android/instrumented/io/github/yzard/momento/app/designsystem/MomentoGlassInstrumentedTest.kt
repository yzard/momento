package io.github.yzard.momento.app.designsystem

import android.os.Build
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.core.data.ThemePreference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class MomentoGlassInstrumentedTest {
    @get:Rule val rule = createComposeRule()

    private data class RegionStats(val mean: Double, val stdDev: Double, val pixels: DoubleArray)

    private fun luminance(color: Color): Double =
        0.2126 * color.red + 0.7152 * color.green + 0.0722 * color.blue

    private fun measureInnerRegion(bitmap: ImageBitmap): RegionStats {
        val pixels = bitmap.toPixelMap()
        val startX = (pixels.width * 0.2f).toInt()
        val endX = (pixels.width * 0.8f).toInt().coerceAtLeast(startX + 1)
        val startY = (pixels.height * 0.2f).toInt()
        val endY = (pixels.height * 0.8f).toInt().coerceAtLeast(startY + 1)
        val values = DoubleArray((endX - startX) * (endY - startY))
        var count = 0
        var sum = 0.0
        for (y in startY until endY) {
            for (x in startX until endX) {
                val lum = luminance(pixels[x, y])
                values[count++] = lum
                sum += lum
            }
        }
        val mean = sum / count
        var varianceSum = 0.0
        for (i in 0 until count) {
            val delta = values[i] - mean
            varianceSum += delta * delta
        }
        return RegionStats(mean = mean, stdDev = sqrt(varianceSum / count), pixels = values)
    }

    @Composable
    private fun StripedBackdrop(
        stripeCount: Int,
        modifier: Modifier,
    ) {
        Row(modifier) {
            repeat(stripeCount) { index ->
                Box(
                    Modifier
                        .width(8.dp)
                        .fillMaxHeight()
                        .background(if (index % 2 == 0) Color.Black else Color.White),
                )
            }
        }
    }

    @Test
    fun headerRevealsSharpStripesAtItsBottomAndKeepsForegroundOpaque() {
        var theme by mutableStateOf(ThemePreference.LIGHT)
        var mode by mutableStateOf(MomentoGlassMode.TINT)
        rule.setContent {
            MomentoTheme(theme) {
                val backdrop = rememberMomentoBackdrop()
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(mode, crossWindowBlur = false),
                    LocalMomentoBackdrop provides backdrop,
                ) {
                    // Supply opaque stripe pixels above the sample for the blur kernel.
                    Box(Modifier.size(240.dp, 236.dp), contentAlignment = Alignment.Center) {
                        StripedBackdrop(
                            stripeCount = 30,
                            modifier = Modifier.fillMaxSize().momentoBackdropSource(backdrop),
                        )
                        Box(Modifier.size(240.dp, 140.dp).testTag("header-sample")) {
                            MomentoGlassBar(Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
                                    Box(Modifier.size(12.dp).background(Color.Green))
                                }
                            }
                        }
                    }
                }
            }
        }

        for (testTheme in listOf(ThemePreference.LIGHT, ThemePreference.DARK)) {
            for (testMode in MomentoGlassMode.entries) {
                rule.runOnIdle {
                    theme = testTheme
                    mode = testMode
                }
                val pixels = rule.onNodeWithTag("header-sample").captureToImage().toPixelMap()
                fun stripeContrast(y: Int): Double {
                    val stripe = (pixels.width / 4 until pixels.width * 3 / 4).map { x -> luminance(pixels[x, y]) }
                    return stripe.max() - stripe.min()
                }
                val top = stripeContrast(1)
                val middle = stripeContrast(pixels.height / 2)
                val bottom = stripeContrast(pixels.height - 1)
                val label = "$testTheme/$testMode contrast: top=$top middle=$middle bottom=$bottom"
                assertTrue(label, top < 0.30 && middle > top + 0.25 && bottom > 0.97)
                assertTrue(label, bottom > middle + 0.20)
                if (testMode == MomentoGlassMode.BLUR && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    assertTrue("Expected blurred stripes at the top. $label", top < 0.08)
                }
                val foreground = pixels[pixels.width - 3, pixels.height - 3]
                assertTrue("Expected opaque green foreground", foreground.green > 0.98f && foreground.red < 0.02f)
            }
        }
    }

    @Test
    fun blurTintAndSolidModesProduceDistinctOpticalOutputs() {
        var mode by mutableStateOf(MomentoGlassMode.SOLID)
        var showSurface by mutableStateOf(false)

        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(mode, crossWindowBlur = false),
                ) {
                    val backdrop = rememberMomentoBackdrop()
                    Box(Modifier.size(280.dp, 180.dp)) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .momentoBackdropSource(backdrop)
                                .background(Color.White),
                        ) {
                            StripedBackdrop(stripeCount = 40, modifier = Modifier.fillMaxSize())
                        }
                        if (!showSurface) {
                            Box(
                                Modifier
                                    .align(Alignment.Center)
                                    .size(200.dp, 100.dp)
                                    .testTag("glass-sample"),
                            )
                        } else {
                            MomentoGlassSurface(
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(200.dp, 100.dp)
                                    .testTag("glass-sample"),
                                shape = RoundedCornerShape(momentoLargeRadius),
                                material = MomentoGlassMaterial.CHROME,
                                fillOverride = null,
                                elevated = true,
                                backdrop = backdrop,
                            ) {
                                Box(Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }

        rule.waitForIdle()
        val rawStats = measureInnerRegion(rule.onNodeWithTag("glass-sample").captureToImage())

        rule.runOnUiThread {
            showSurface = true
            mode = MomentoGlassMode.SOLID
        }
        rule.waitForIdle()
        val solidStats = measureInnerRegion(rule.onNodeWithTag("glass-sample").captureToImage())

        rule.runOnUiThread { mode = MomentoGlassMode.TINT }
        rule.waitForIdle()
        val tintStats = measureInnerRegion(rule.onNodeWithTag("glass-sample").captureToImage())

        rule.runOnUiThread { mode = MomentoGlassMode.BLUR }
        rule.waitForIdle()
        val blurStats = measureInnerRegion(rule.onNodeWithTag("glass-sample").captureToImage())

        val lightColors = momentoGlassPanelColors(darkTheme = false)
        val tintOverBlack = luminance(lightColors.tintContainer.compositeOver(Color.Black))
        val tintOverWhite = luminance(lightColors.tintContainer.compositeOver(Color.White))

        assertTrue("Expected raw stripes stdDev (${rawStats.stdDev}) > 0.3", rawStats.stdDev > 0.3)
        assertTrue("Expected SOLID stdDev (${solidStats.stdDev}) < 0.03", solidStats.stdDev < 0.03)
        assertTrue("Expected TINT stdDev (${tintStats.stdDev}) > 0.03", tintStats.stdDev > 0.03)
        assertTrue(
            "Expected TINT mean (${tintStats.mean}) between $tintOverBlack and $tintOverWhite",
            tintStats.mean in tintOverBlack..tintOverWhite,
        )
        assertTrue(
            "Expected BLUR stdDev (${blurStats.stdDev}) < 0.25 * rawStdDev (${rawStats.stdDev})",
            blurStats.stdDev < 0.25 * rawStats.stdDev,
        )
        assertTrue(
            "Expected BLUR mean (${blurStats.mean}) < SOLID mean (${solidStats.mean}) - 0.05",
            blurStats.mean < solidStats.mean - 0.05,
        )
    }

    @Test
    fun elevatedShadowDoesNotDarkenCenterOverPureWhiteBackdrop() {
        var mode by mutableStateOf(MomentoGlassMode.TINT)

        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(mode, crossWindowBlur = false),
                ) {
                    val backdrop = rememberMomentoBackdrop()
                    Box(Modifier.size(280.dp, 180.dp)) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .momentoBackdropSource(backdrop)
                                .background(Color.White),
                        )
                        MomentoGlassSurface(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(200.dp, 100.dp)
                                .testTag("white-shadow-check"),
                            shape = RoundedCornerShape(momentoLargeRadius),
                            material = MomentoGlassMaterial.CHROME,
                            fillOverride = null,
                            elevated = true,
                            backdrop = backdrop,
                        ) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        val lightColors = momentoGlassPanelColors(darkTheme = false)
        val tintOverWhite = luminance(lightColors.tintContainer.compositeOver(Color.White))
        val blurOverWhite = luminance(lightColors.glassContainer.compositeOver(Color.White))

        rule.waitForIdle()
        val tintCenter = measureInnerRegion(rule.onNodeWithTag("white-shadow-check").captureToImage()).mean
        assertTrue(
            "Expected TINT center luminance ($tintCenter) >= ${tintOverWhite - 0.03}",
            tintCenter >= tintOverWhite - 0.03,
        )

        rule.runOnUiThread { mode = MomentoGlassMode.BLUR }
        rule.waitForIdle()
        val blurCenter = measureInnerRegion(rule.onNodeWithTag("white-shadow-check").captureToImage()).mean
        assertTrue(
            "Expected BLUR center luminance ($blurCenter) >= ${blurOverWhite - 0.03}",
            blurCenter >= blurOverWhite - 0.03,
        )
    }

    @Test
    fun backdropScrollUpdatesGlassOutputAndPhase() {
        val stripeScroll = ScrollState(0)
        val toneScroll = ScrollState(0)
        var mode by mutableStateOf(MomentoGlassMode.TINT)
        var useToneBackdrop by mutableStateOf(false)

        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(mode, crossWindowBlur = false),
                ) {
                    val backdrop = rememberMomentoBackdrop()
                    Box(Modifier.size(280.dp, 180.dp)) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .momentoBackdropSource(backdrop)
                                .background(Color.White),
                        ) {
                            if (!useToneBackdrop) {
                                Row(Modifier.fillMaxSize().horizontalScroll(stripeScroll)) {
                                    StripedBackdrop(stripeCount = 60, modifier = Modifier.fillMaxHeight())
                                }
                            } else {
                                Row(Modifier.fillMaxSize().horizontalScroll(toneScroll)) {
                                    Box(Modifier.width(280.dp).fillMaxHeight().background(Color.Black))
                                    Box(Modifier.width(280.dp).fillMaxHeight().background(Color.White))
                                }
                            }
                        }
                        MomentoGlassSurface(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(200.dp, 100.dp)
                                .testTag("freshness-surface"),
                            shape = RoundedCornerShape(momentoLargeRadius),
                            material = MomentoGlassMaterial.CHROME,
                            fillOverride = null,
                            elevated = true,
                            backdrop = backdrop,
                        ) {
                            Box(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }

        rule.waitForIdle()
        val beforeStripe = measureInnerRegion(rule.onNodeWithTag("freshness-surface").captureToImage())
        val shiftPx = with(rule.density) { 8.dp.roundToPx() }
        runBlocking { stripeScroll.scrollTo(shiftPx) }
        rule.waitForIdle()
        val afterStripe = measureInnerRegion(rule.onNodeWithTag("freshness-surface").captureToImage())
        val meanPixelPhaseDelta = beforeStripe.pixels.indices.sumOf { i ->
            abs(beforeStripe.pixels[i] - afterStripe.pixels[i])
        } / beforeStripe.pixels.size
        assertTrue(
            "Expected 8 dp stripe scroll to shift pattern phase (mean pixel delta=$meanPixelPhaseDelta)",
            meanPixelPhaseDelta > 0.05,
        )

        rule.runOnUiThread {
            useToneBackdrop = true
            mode = MomentoGlassMode.BLUR
        }
        rule.waitForIdle()
        val beforeBlur = measureInnerRegion(rule.onNodeWithTag("freshness-surface").captureToImage())
        val blurShiftPx = with(rule.density) { 280.dp.roundToPx() }
        runBlocking { toneScroll.scrollTo(blurShiftPx) }
        rule.waitForIdle()
        val afterBlur = measureInnerRegion(rule.onNodeWithTag("freshness-surface").captureToImage())
        assertTrue(
            "Expected BLUR scroll to update blurred output (before=${beforeBlur.mean}, after=${afterBlur.mean})",
            abs(afterBlur.mean - beforeBlur.mean) > 0.02,
        )
    }

    @Test
    fun nestedGlassSurfaceRendersTransparentInsideGlassContent() {
        rule.setContent {
            MomentoTheme(ThemePreference.LIGHT) {
                CompositionLocalProvider(
                    LocalMomentoGlassState provides MomentoGlassState(MomentoGlassMode.BLUR, crossWindowBlur = false),
                ) {
                    val backdrop = rememberMomentoBackdrop()
                    Box(Modifier.size(280.dp, 180.dp)) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .momentoBackdropSource(backdrop)
                                .background(Color.Black),
                        )
                        MomentoGlassSurface(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(220.dp, 120.dp)
                                .testTag("parent-glass"),
                            shape = RoundedCornerShape(momentoLargeRadius),
                            material = MomentoGlassMaterial.CHROME,
                            fillOverride = null,
                            elevated = false,
                            backdrop = backdrop,
                        ) {
                            Box(Modifier.fillMaxSize()) {
                                MomentoGlassSurface(
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .size(100.dp, 60.dp)
                                        .testTag("nested-glass"),
                                    shape = RoundedCornerShape(momentoMediumRadius),
                                    material = MomentoGlassMaterial.CHROME,
                                    fillOverride = null,
                                    elevated = true,
                                    backdrop = backdrop,
                                ) {
                                    Box(Modifier.fillMaxSize())
                                }
                            }
                        }
                    }
                }
            }
        }

        rule.waitForIdle()
        val parentMean = measureInnerRegion(rule.onNodeWithTag("parent-glass").captureToImage()).mean
        val nestedMean = measureInnerRegion(rule.onNodeWithTag("nested-glass").captureToImage()).mean
        assertTrue(
            "Expected nested glass center ($nestedMean) to match parent ($parentMean) within 0.03",
            abs(nestedMean - parentMean) <= 0.03,
        )
    }
}
