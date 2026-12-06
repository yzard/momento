package io.github.yzard.momento.app.navigation

import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.feature.timeline.TimelinePeriod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class MainShellStateTest {
    @Test fun permanentNavigationUsesWindowAndSmallestWidths() {
        // Widths are in dp. The height in each label describes the forced window.
        assertTrue("Fold inner 750×832", permanentNavigation(750, 750))
        assertTrue("Fold inner 832×750", permanentNavigation(832, 750))
        assertFalse("Cover 344×882", permanentNavigation(344, 344))
        assertFalse("Cover landscape 882×344", permanentNavigation(882, 344))
        assertFalse("Phone 411×914", permanentNavigation(411, 411))
        assertFalse("Phone landscape 914×411", permanentNavigation(914, 411))
        assertTrue("Tablet portrait 600×900", permanentNavigation(600, 600))
        assertTrue("Tablet landscape 960×552 with system bars", permanentNavigation(960, 600))
        assertTrue("Tablet landscape 1280×800", permanentNavigation(1280, 800))
        assertFalse("Split window 700×400", permanentNavigation(700, 400))
        assertFalse("Split window 599×832", permanentNavigation(599, 599))
        assertFalse("Half Fold 411×750", permanentNavigation(411, 411))
        assertFalse("Current width below 600", permanentNavigation(599, 600))
        assertFalse("Smallest width below 600", permanentNavigation(840, 599))
    }

    @Test fun largeViewerNavigatesExistingCollectionWithoutReloadingOrTruncatingIt() {
        val state = MainShellState()
        val media = (1L..2000L).map(::media)
        state.openViewer(media, 1500)
        assertSame(media, state.viewer!!.media)
        for (index in listOf(1501, 1999, 0, 999)) {
            state.updateViewerIndex(index)
            assertSame(media, state.viewer!!.media)
            assertEquals(index, state.viewer!!.index)
            assertEquals((index + 1).toLong(), state.viewer!!.media[index].id)
        }
        state.closeViewer()
        assertNull(state.viewer)
    }

    @Test fun navigationAndTimelineChoicesStayInOneStateOwner() {
        val state = MainShellState()

        state.navigate(Destination.ALBUMS)
        state.selectTimelinePeriod(TimelinePeriod.MONTH)
        state.updateTimelineSearchQuery("lake")

        assertEquals(Destination.ALBUMS, state.destination)
        assertEquals(TimelinePeriod.MONTH, state.timelinePeriod)
        assertEquals("lake", state.timelineSearchQuery)
    }

    @Test fun viewerUsesTheRouteStackAndPublishesExplicitLibraryChanges() {
        val state = MainShellState()
        val media = listOf(media(1), media(2))

        state.openViewer(media, 1)
        assertEquals(MainRoute.Viewer(media, 1), state.viewer)
        state.updateViewerIndex(0)
        state.markMediaChanged(2)
        state.closeViewer()
        state.closeViewer()

        assertNull(state.viewer)
        assertEquals(LibraryChange(1, 2), state.libraryChange)
        assertEquals(listOf(MainRoute.Collection(Destination.TIMELINE)), state.routeStack)
    }

    @Test(expected = IllegalArgumentException::class)
    fun viewerRejectsAnInvalidStartingIndex() {
        MainShellState().openViewer(listOf(media(1)), 2)
    }

    @Test fun detailsAndViewerFormOneOrderedBackStack() {
        val state = MainShellState()
        state.navigate(Destination.ALBUMS)
        state.openAlbum(42)
        state.openViewer(listOf(media(1)), 0)

        assertEquals(MainRoute.Viewer(listOf(media(1)), 0), state.currentRoute)
        state.closeViewer()
        assertEquals(MainRoute.AlbumDetail(42), state.currentRoute)
        state.closeDetail()
        assertEquals(MainRoute.Collection(Destination.ALBUMS), state.currentRoute)
    }

    private fun media(id: Long) = Media(
        id = id,
        filename = "$id.jpg",
        originalFilename = "$id.jpg",
        mediaType = "photo",
        createdAt = "2026-01-01T00:00:00Z",
    )
}
