package io.github.yzard.momento.app.designsystem

import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlin.math.pow
import org.junit.Test

class MomentoThemeTest {
    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double =
            if (value <= 0.04045f) value / 12.92 else ((value + 0.055) / 1.055).pow(2.4)
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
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
    fun floatingControlsStayReadableInBothGlassEnabledAndDisabledPaths() {
        for (dark in listOf(false, true)) {
            val colors = momentoFloatingControlColors(dark)
            for (fill in listOf(colors.container, colors.glassContainer)) {
                for (backdrop in listOf(Color.Black, Color.White)) {
                    val composited = fill.compositeOver(backdrop)
                    assertTrue(
                        "Contrast failed for dark=$dark fill=$fill over $backdrop",
                        contrast(colors.content, composited) >= 4.5,
                    )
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
    fun floatingControlsUseMonochromeContrastAndSelection() {
        val light = momentoFloatingControlColors(darkTheme = false)
        val dark = momentoFloatingControlColors(darkTheme = true)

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
        assertEquals(Color(0xFF1C1C1E), dark.glassContainer.copy(alpha = 1f))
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
        assertEquals(6.dp, momentoTileRadius)
        assertEquals(10.dp, momentoSmallRadius)
        assertEquals(14.dp, momentoMediumRadius)
        assertEquals(20.dp, momentoLargeRadius)
        assertEquals(28.dp, momentoExtraLargeRadius)
    }

    @Test
    fun glassAvailabilityHonorsApiLevelPowerSaveAndAnimatorScale() {
        assertTrue(isMomentoGlassAvailable(Build.VERSION_CODES.S, powerSaveMode = false, animatorDurationScale = 1f))
        assertFalse(isMomentoGlassAvailable(Build.VERSION_CODES.R, powerSaveMode = false, animatorDurationScale = 1f))
        assertFalse(isMomentoGlassAvailable(Build.VERSION_CODES.S, powerSaveMode = true, animatorDurationScale = 1f))
        assertFalse(isMomentoGlassAvailable(Build.VERSION_CODES.S, powerSaveMode = false, animatorDurationScale = 0f))
    }
}
