package io.github.yzard.momento.feature.viewer

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerChromeTest {
    @Test fun scrollDeltaAccountsForDirectionAndInterruptedOffset() {
        assertEquals(22f, filmstripScrollDelta(30, 0, 31, 22f), 0f)
        assertEquals(-22f, filmstripScrollDelta(31, 0, 30, 22f), 0f)
        assertEquals(-9f, filmstripScrollDelta(30, 9, 30, 22f), 0f)
        assertEquals(660f, filmstripScrollDelta(0, 0, 30, 22f), 0f)
    }

    @Test fun compactAndRegularFilmstripsWidenOnlyTheSelectedItem() {
        assertEquals(20.dp, viewerThumbnailWidth(true, false))
        assertEquals(30.dp, viewerThumbnailWidth(true, true))
        assertEquals(30.dp, viewerThumbnailWidth(false, false))
        assertEquals(44.dp, viewerThumbnailWidth(false, true))
    }
}
