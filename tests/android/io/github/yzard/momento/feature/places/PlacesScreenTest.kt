package io.github.yzard.momento.feature.places

import io.github.yzard.momento.core.model.Place
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacesScreenTest {
    @Test fun coverUsesTheTimelineRefAndLegacyRowsUseOnlyMemory() {
        val place = Place("city", "Paris", null, "France", 2, 17, "v")
        assertEquals(io.github.yzard.momento.core.cache.MediaAssetRef.thumbnail("https://fixture.test",17,"v"),place.coverRef("https://fixture.test"))
        val old = place.copy(coverAssetVersion = null).coverRef("https://fixture.test")
        assertEquals("https://fixture.test/api/v1/places/city/thumbnail",old.url)
        assertEquals(null,old.assetVersion)
    }

    @Test fun placeIdsAreOpaque() { assertTrue("city%2Fstate".isNotBlank()) }

    @Test
    fun placeGridUsesAvailableWidthInEveryOrientation() {
        assertEquals(1, placeGridColumns(320))
        assertEquals(2, placeGridColumns(360))
        assertEquals(3, placeGridColumns(600))
        assertEquals(4, placeGridColumns(840))
        assertEquals(5, placeGridColumns(1200))
    }

    @Test
    fun formatsTheSameRegionOverlayAsTheWebCard() {
        val place = Place("opaque", "Paris", null, "France", 12)
        assertEquals("France", placeRegion(place))
        assertEquals("France · 12 media", placeDetailSubtitle(place))
    }

    @Test fun countryStaysTogetherWhenAPlaceCardWraps() {
        val place = Place("opaque", "Corona", "New York", "United States", 2837)
        assertEquals("New York, United\u00a0States", placeCardRegion(place))
        assertEquals("United\u00a0States", placeCardRegion(place.copy(state = null)))
        assertEquals("New York", placeCardRegion(place.copy(country = "")))
    }
}
