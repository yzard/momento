package io.github.yzard.momento.feature.viewer

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

class ViewerChromeTest {
    @Test fun compactAndRegularFilmstripsWidenOnlyTheSelectedItem() {
        assertEquals(20.dp, viewerThumbnailWidth(true, false))
        assertEquals(30.dp, viewerThumbnailWidth(true, true))
        assertEquals(30.dp, viewerThumbnailWidth(false, false))
        assertEquals(44.dp, viewerThumbnailWidth(false, true))
    }
}
