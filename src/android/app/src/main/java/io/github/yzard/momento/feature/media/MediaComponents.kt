package io.github.yzard.momento.feature.media

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.app.designsystem.MomentoSelectionMark
import io.github.yzard.momento.app.designsystem.momentoGridGap
import io.github.yzard.momento.app.designsystem.momentoMediaScrim
import io.github.yzard.momento.app.designsystem.momentoTileRadius
import io.github.yzard.momento.core.data.AuthenticatedMediaRepository
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.core.ui.MomentoAsyncImage
import java.util.Locale

@Composable
fun MediaGrid(
    media: List<Media>,
    repository: AuthenticatedMediaRepository,
    selectedMediaIds: Set<Long>,
    selecting: Boolean,
    contentPadding: PaddingValues,
    headerContent: (@Composable () -> Unit)?,
    footerContent: (@Composable () -> Unit)?,
    modifier: Modifier,
    select: (Media) -> Unit,
) {
    LazyMediaGrid(
        entries = media,
        entryKey = { mediaItem -> mediaItem.id },
        entrySelected = { mediaItem -> mediaItem.id in selectedMediaIds },
        contentPadding = contentPadding,
        headerContent = headerContent,
        footerContent = footerContent,
        modifier = modifier,
    ) { mediaItem, selected ->
        SelectableMediaThumbnail(
            media = mediaItem,
            repository = repository,
            trashed = false,
            tiny = false,
            selected = selected,
            selecting = selecting,
            modifier = Modifier
                .aspectRatio(1f)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { select(mediaItem) },
        )
    }
}

@Composable
internal fun <GridEntry> LazyMediaGrid(
    entries: List<GridEntry>,
    entryKey: (GridEntry) -> Any,
    entrySelected: (GridEntry) -> Boolean,
    contentPadding: PaddingValues,
    headerContent: (@Composable () -> Unit)?,
    footerContent: (@Composable () -> Unit)?,
    modifier: Modifier,
    entryContent: @Composable (GridEntry, Boolean) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(MINIMUM_MEDIA_CELL_SIZE),
        modifier = modifier,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(momentoGridGap),
        verticalArrangement = Arrangement.spacedBy(momentoGridGap),
    ) {
        headerContent?.let { header ->
            item(
                key = MEDIA_GRID_HEADER_KEY,
                span = { GridItemSpan(maxLineSpan) },
            ) {
                header()
            }
        }
        items(entries, key = entryKey) { gridEntry ->
            entryContent(gridEntry, entrySelected(gridEntry))
        }
        footerContent?.let { footer ->
            item(
                key = MEDIA_GRID_FOOTER_KEY,
                span = { GridItemSpan(maxLineSpan) },
            ) {
                footer()
            }
        }
    }
}

@Composable
fun MediaThumbnail(media: Media, repository: AuthenticatedMediaRepository, trashed: Boolean, tiny: Boolean, modifier: Modifier) {
    val url by produceState<String?>(null, media.id, trashed, tiny) {
        value = if (trashed) repository.trashThumbnailUrl(media.id) else repository.thumbnailUrl(media.id, tiny)
    }
    MomentoAsyncImage(
        model = url,
        repository = repository,
        contentDescription = media.originalFilename,
        contentScale = ContentScale.Crop,
        modifier = modifier,
    )
}

@Composable
fun SelectableMediaThumbnail(
    media: Media,
    repository: AuthenticatedMediaRepository,
    trashed: Boolean,
    tiny: Boolean,
    selected: Boolean,
    selecting: Boolean,
    modifier: Modifier,
) {
    val tileShape = RoundedCornerShape(momentoTileRadius)
    Box(
        modifier
            .clip(tileShape)
            .semantics {
                stateDescription = if (selected) "Selected" else "Not selected"
            },
    ) {
        val innerModifier = if (selected) {
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = 0.94f
                    scaleY = 0.94f
                }
                .clip(tileShape)
                .border(2.dp, MaterialTheme.colorScheme.onBackground, tileShape)
        } else {
            Modifier.fillMaxSize()
        }
        MediaThumbnail(media, repository, trashed, tiny, innerModifier)
        if (media.mediaType == "video") {
            val seconds = (media.durationSeconds ?: 0.0).toLong().coerceAtLeast(0L)
            val durationLabel = String.format(Locale.ENGLISH, "%d:%02d", seconds / 60L, seconds % 60L)
            Text(
                text = durationLabel,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(momentoMediaScrim, CircleShape)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            )
        }
        if (selecting) {
            MomentoSelectionMark(
                selected = selected,
                contentDescription = if (selected) "Selected" else "Not selected",
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
            )
        }
    }
}

fun toggleMediaSelection(selectedIds: Set<Long>, mediaId: Long): Set<Long> =
    if (mediaId in selectedIds) selectedIds - mediaId else selectedIds + mediaId

private val MINIMUM_MEDIA_CELL_SIZE = 112.dp
private const val MEDIA_GRID_HEADER_KEY = "media-grid-header"
private const val MEDIA_GRID_FOOTER_KEY = "media-grid-footer"
