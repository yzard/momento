package io.github.yzard.momento.app.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import kotlin.math.pow
import org.junit.Test

class MomentoThemeTest {
    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double =
            if (value <= 0.04045f) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    @Test fun bareTitleShadowOpposesTitleColour() {
        for (dark in listOf(false, true)) {
            val shadow = momentoBareTitleShadow(dark, androidx.compose.ui.unit.Density(1f))
            assertTrue(contrast(momentoColorScheme(dark).onBackground, shadow.color.copy(alpha = 1f)) >= 7)
            assertTrue(shadow.color.alpha >= 0.6f)
            assertTrue(shadow.blurRadius > 0f)
        }
    }

    private fun contrast(first: Color, second: Color): Double {
        val l1 = luminance(first)
        val l2 = luminance(second)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    @Test
    fun colorSchemesUseNeutralBlackAndWhiteFoundations() {
        val light = momentoColorScheme(darkTheme = false)
        val dark = momentoColorScheme(darkTheme = true)

        assertEquals(Color.White, light.background)
        assertEquals(Color.Black, light.onBackground)
        assertEquals(Color.Black, light.primary)
        assertEquals(Color.Black, dark.background)
        assertEquals(Color.White, dark.onBackground)
        assertEquals(Color.White, dark.primary)
        assertEquals(Color.Transparent, light.surfaceTint)
        assertEquals(Color.Transparent, dark.surfaceTint)
    }

    @Test
    fun navigationSelectionStaysVisibleOnTheContentBackground() {
        for (dark in listOf(false, true)) {
            val background = momentoColorScheme(dark).background
            val colors = momentoGlassPanelColors(dark)
            val selected = colors.selected.compositeOver(background)
            assertTrue(selected != background)
            assertTrue(contrast(colors.content, selected) >= 4.5)
            assertTrue(contrast(colors.content, background) >= 4.5)
        }
    }

    @Test
    fun headerBlendsIntoThePageAndKeepsTitleContrastOverBrightPhotos() {
        for (dark in listOf(false, true)) {
            val scheme = momentoColorScheme(dark)
            val colors = momentoGlassPanelColors(dark)
            for (mode in MomentoGlassMode.entries) {
                val header = momentoHeaderFill(colors, mode, scheme.background)
                val chrome = momentoGlassFill(colors, mode, MomentoGlassMaterial.CHROME)
                assertEquals(
                    "Header at rest, dark=$dark mode=$mode",
                    scheme.background,
                    header.compositeOver(scheme.background),
                )
                if (dark) {
                    assertEquals("Dark header alpha in $mode", chrome.alpha, header.alpha, 0f)
                    val overWhite = header.compositeOver(Color.White)
                    assertTrue("Dark title contrast in $mode", contrast(scheme.onBackground, overWhite) >= 4.5)
                } else {
                    assertEquals("Light header in $mode", chrome, header)
                }
            }
        }
    }

    @Test
    fun panelColorsStayReadableInEveryGlassModeAndMaterial() {
        for (dark in listOf(false, true)) {
            val colors = momentoGlassPanelColors(dark)
            for (mode in MomentoGlassMode.entries) {
                for (material in MomentoGlassMaterial.entries) {
                    val fill = momentoGlassFill(colors, mode, material)
                    for (backdrop in listOf(Color.Black, Color.White)) {
                        val composited = fill.compositeOver(backdrop)
                        assertTrue(
                            "Primary contrast failed for dark=$dark mode=$mode material=$material over $backdrop",
                            contrast(colors.content, composited) >= 4.5,
                        )
                        assertTrue(
                            "Secondary contrast failed for dark=$dark mode=$mode material=$material over $backdrop",
                            contrast(colors.secondaryContent, composited) >= 4.5,
                        )
                    }
                }
            }
            if (dark) {
                val boundary = luminance(colors.outline.compositeOver(colors.container))
                assertTrue((boundary + 0.05) / 0.05 >= 1.5)
                assertTrue("Floating controls use the deeper charcoal fill", luminance(colors.container) < 0.02)
            }
        }
    }

    @Test
    fun tintFillsStayVisiblyTranslucentAndThickerThanBlur() {
        for (dark in listOf(false, true)) {
            val colors = momentoGlassPanelColors(dark)
            for (material in MomentoGlassMaterial.entries) {
                val blurFill = momentoGlassFill(colors, MomentoGlassMode.BLUR, material)
                val tintFill = momentoGlassFill(colors, MomentoGlassMode.TINT, material)
                val solidFill = momentoGlassFill(colors, MomentoGlassMode.SOLID, material)
                assertTrue(
                    "Expected blur < tint alpha for dark=$dark material=$material",
                    blurFill.alpha < tintFill.alpha,
                )
                assertTrue(
                    "Expected tint < solid alpha for dark=$dark material=$material",
                    tintFill.alpha < solidFill.alpha,
                )
            }
            assertTrue(
                "Expected tintThickContainer alpha <= 0.90f (within 8-bit sRGB rounding) for dark=$dark",
                colors.tintThickContainer.alpha <= 0.90f + 1f / 255f,
            )
        }
    }

    @Test
    fun floatingControlsUseMonochromeContrastAndSelection() {
        val light = momentoGlassPanelColors(darkTheme = false)
        val dark = momentoGlassPanelColors(darkTheme = true)

        assertEquals(Color.Black, light.content)
        assertEquals(Color.White, dark.content)
        assertEquals(Color.Black, light.selected.copy(alpha = 1f))
        assertEquals(Color.White, dark.selected.copy(alpha = 1f))
        assertEquals(Color.Black, light.outline.copy(alpha = 1f))
        assertEquals(Color.White, dark.outline.copy(alpha = 1f))
        assertEquals(0.98f, light.container.alpha, 0.01f)
        assertEquals(0.97f, dark.container.alpha, 0.01f)
        assertEquals(0.72f, light.glassContainer.alpha, 0.01f)
        assertEquals(0.70f, dark.glassContainer.alpha, 0.01f)
        assertEquals(0.86f, light.glassThickContainer.alpha, 0.01f)
        assertEquals(0.84f, dark.glassThickContainer.alpha, 0.01f)
        assertEquals(Color(0xFF1C1C1E), dark.glassContainer.copy(alpha = 1f))
        assertEquals(Color(0xFF1C1C1E), dark.glassThickContainer.copy(alpha = 1f))
        assertEquals(0.55f, momentoMediaScrim.alpha, 0.01f)
    }

    @Test
    fun typographyScaleAndRadiiMatchSharedTokens() {
        assertEquals(34.sp, momentoTypography.displaySmall.fontSize)
        assertEquals(FontWeight.Bold, momentoTypography.displaySmall.fontWeight)
        assertEquals(28.sp, momentoTypography.headlineLarge.fontSize)
        assertEquals(22.sp, momentoTypography.headlineSmall.fontSize)
        assertEquals(20.sp, momentoTypography.titleLarge.fontSize)
        assertEquals(17.sp, momentoTypography.titleMedium.fontSize)
        assertEquals(17.sp, momentoTypography.bodyLarge.fontSize)
        assertEquals(16.sp, momentoTypography.bodyMedium.fontSize)
        assertEquals(13.sp, momentoTypography.bodySmall.fontSize)
        assertEquals(12.sp, momentoTypography.labelMedium.fontSize)
        assertEquals(11.sp, momentoTypography.labelSmall.fontSize)
        assertEquals(17.sp, momentoTypography.labelLarge.fontSize)
        assertEquals(10.dp, momentoSmallRadius)
        assertEquals(14.dp, momentoMediumRadius)
        assertEquals(20.dp, momentoLargeRadius)
        assertEquals(28.dp, momentoExtraLargeRadius)
    }
    @Test
    fun floatingGlassKeepsWhiteContentLegibleOverBrightPhotos() {
        val colors = momentoFloatingGlassColors
        assertEquals(Color(0xFF212121), colors.solid)
        assertEquals(Color.White, colors.content)
        assertTrue(momentoGlassPanelColors(false) != momentoGlassPanelColors(true))
        for (fill in listOf(colors.glass, colors.tint)) {
            val composite = fill.compositeOver(Color.White)
            assertTrue(contrast(colors.content, composite) >= 7)
            assertTrue(contrast(colors.secondaryContent.compositeOver(composite), composite) >= 4.5)
        }
    }
}
