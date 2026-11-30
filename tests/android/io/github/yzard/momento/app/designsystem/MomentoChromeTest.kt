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
        glassThickContainer = Color(0xFF1C1C1E).copy(alpha = 0.84f),
        tintContainer = Color(0xFF1C1C1E).copy(alpha = 0.78f),
        tintThickContainer = Color(0xFF1C1C1E).copy(alpha = 0.88f),
        content = Color.White,
        secondaryContent = Color(0xFFE5E5EA),
        selected = Color.White.copy(alpha = 0.16f),
        outline = Color.White.copy(alpha = 0.12f),
        highlight = Color.White.copy(alpha = 0.10f),
        separator = Color.White.copy(alpha = 0.16f),
    )

    @Test
    fun idleActionChipReturnsBaseMaterialForEveryGlassMode() {
        for (mode in MomentoGlassMode.entries) {
            val base = momentoGlassFill(colors, mode, MomentoGlassMaterial.CHROME)
            assertEquals(
                base,
                momentoActionChipContainerColor(base, colors, pressed = false, enabled = true),
            )
        }
        assertEquals(
            Color.Transparent,
            momentoActionChipContainerColor(Color.Transparent, colors, pressed = false, enabled = true),
        )
    }

    @Test
    fun pressedActionChipUsesAVisibleMonochromeHighlightForEveryGlassMode() {
        val bases = MomentoGlassMode.entries.map { mode ->
            momentoGlassFill(colors, mode, MomentoGlassMaterial.CHROME)
        } + Color.Transparent
        for (base in bases) {
            val pressed = momentoActionChipContainerColor(base, colors, pressed = true, enabled = true)

            assertNotEquals(base, pressed)
            assertTrue(pressed.alpha > base.alpha)
        }
    }

    @Test
    fun disabledActionChipDimsTheActiveMaterialForEveryGlassMode() {
        val bases = MomentoGlassMode.entries.map { mode ->
            momentoGlassFill(colors, mode, MomentoGlassMaterial.CHROME)
        } + Color.Transparent
        for (base in bases) {
            val disabled = momentoActionChipContainerColor(base, colors, pressed = false, enabled = false)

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
