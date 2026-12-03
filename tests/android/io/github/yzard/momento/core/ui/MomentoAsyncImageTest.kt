package io.github.yzard.momento.core.ui

import io.github.yzard.momento.core.media.loading.viewerDecodeSize
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MomentoAsyncImageTest {
    @Test fun viewerPreviewDecodeBoundNeverUpscalesAndCapsLongEdge() {
        assertEquals(IntSize(4032, 3024), viewerDecodeSize(4032, 3024))
        assertEquals(IntSize(4096, 3072), viewerDecodeSize(8000, 6000))
        assertEquals(IntSize(4096, 1024), viewerDecodeSize(12000, 3000))
    }

    @Test fun uprightPreviewOverridesLandscapeMetadataAndRefitsAfterRotation() {
        val aspect = requireNotNull(viewerImageAspect(IntSize(30, 40), 4000, 3000))
        assertEquals(IntSize(1080, 1440), viewerFitSize(IntSize(1080, 2400), aspect))
        assertEquals(IntSize(810, 1080), viewerFitSize(IntSize(2400, 1080), aspect))
    }

    @Test fun landscapePreviewFillsPortraitViewportWidthWithoutMetadata() {
        val aspect = requireNotNull(viewerImageAspect(IntSize(4000, 3000), null, null))
        assertEquals(IntSize(1080, 810), viewerFitSize(IntSize(1080, 2400), aspect))
    }

    @Test fun placeholderUsesOnlyValidMediaDimensions() {
        assertEquals(0.75f, requireNotNull(viewerImageAspect(null, 3, 4)), 0f)
        assertNull(viewerImageAspect(null, 0, 4))
        assertNull(viewerImageAspect(null, 4, null))
    }
}
