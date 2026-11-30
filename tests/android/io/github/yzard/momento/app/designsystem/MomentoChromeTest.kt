package io.github.yzard.momento.app.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MomentoChromeTest {
    private val colors = FloatingControlColors(
        container = Color(0xF01C1C1E),
        glassContainer = Color(0xFF1C1C1E).copy(alpha = 0.70f),
        content = Color.White,
        selected = Color.White.copy(alpha = 0.16f),
        outline = Color.White.copy(alpha = 0.12f),
    )

    @Test
    fun idleActionChipUsesTheAppropriateMaterialForGlassEnabledAndDisabled() {
        assertEquals(
            colors.container,
            momentoActionChipContainerColor(colors, pressed = false, enabled = true, glassEnabled = false),
        )
        assertEquals(
            colors.glassContainer,
            momentoActionChipContainerColor(colors, pressed = false, enabled = true, glassEnabled = true),
        )
    }

    @Test
    fun pressedActionChipUsesAVisibleMonochromeHighlightForBothGlassPaths() {
        for (glassEnabled in listOf(false, true)) {
            val base = if (glassEnabled) colors.glassContainer else colors.container
            val pressed = momentoActionChipContainerColor(colors, pressed = true, enabled = true, glassEnabled = glassEnabled)

            assertNotEquals(base, pressed)
            assertTrue(pressed.alpha > base.alpha)
        }
    }

    @Test
    fun disabledActionChipDimsTheActiveMaterialForBothGlassPaths() {
        for (glassEnabled in listOf(false, true)) {
            val base = if (glassEnabled) colors.glassContainer else colors.container
            val disabled = momentoActionChipContainerColor(colors, pressed = false, enabled = false, glassEnabled = glassEnabled)

            assertEquals(base.alpha * 0.55f, disabled.alpha, 0.01f)
        }
    }

    @Test
    fun mediaViewerReservesBlackTopChromeAndBottomControls() {
        assertEquals(104.dp, momentoMediaViewerContentPadding.calculateTopPadding())
        assertEquals(104.dp, momentoMediaViewerContentPadding.calculateBottomPadding())
        assertEquals(0.dp, momentoMediaViewerContentPadding.calculateLeftPadding(LayoutDirection.Ltr))
        assertEquals(0.dp, momentoMediaViewerContentPadding.calculateRightPadding(LayoutDirection.Ltr))
    }
}
