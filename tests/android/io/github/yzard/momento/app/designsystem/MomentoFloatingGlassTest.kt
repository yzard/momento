package io.github.yzard.momento.app.designsystem

import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Test

class MomentoFloatingGlassTest {
    @Test fun sizesPreserveTheMinimumTouchTarget() {
        assertEquals(listOf(48.dp, 52.dp, 40.dp), MomentoFloatingSize.entries.map { it.height })
        assertTrue(MomentoFloatingSize.entries.all { it.touch >= 48.dp && it.touch >= it.height })
    }
}
