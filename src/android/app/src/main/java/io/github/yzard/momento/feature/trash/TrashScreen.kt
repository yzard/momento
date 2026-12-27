package io.github.yzard.momento.feature.trash

import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import io.github.yzard.momento.app.designsystem.MomentoFloatingIconButton
import io.github.yzard.momento.app.designsystem.MomentoFloatingTextButton
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import io.github.yzard.momento.app.designsystem.MomentoFloatingGroup
import io.github.yzard.momento.app.designsystem.MomentoFloatingGroupTextSlot
import io.github.yzard.momento.app.designsystem.momentoFloatingEdgeInset
import io.github.yzard.momento.app.designsystem.momentoFloatingInset
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.app.designsystem.LocalMomentoBackdrop
import io.github.yzard.momento.app.designsystem.MomentoAlertDialog
import io.github.yzard.momento.app.designsystem.momentoGridGap
import io.github.yzard.momento.app.designsystem.momentoMediaScrim
import io.github.yzard.momento.app.designsystem.MomentoPageHeaderStyle
import io.github.yzard.momento.app.designsystem.MomentoPageScaffold
import io.github.yzard.momento.app.designsystem.MomentoSelectionAction
import io.github.yzard.momento.app.designsystem.MomentoSelectionDock
import io.github.yzard.momento.app.designsystem.momentoBackdropSource
import io.github.yzard.momento.app.designsystem.rememberMomentoBackdrop
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.core.model.TrashMedia
import io.github.yzard.momento.feature.media.EmptyState
import io.github.yzard.momento.feature.media.ErrorState
import io.github.yzard.momento.feature.media.LoadingState
import io.github.yzard.momento.feature.media.SelectableMediaThumbnail
import io.github.yzard.momento.feature.media.adaptiveGridColumns
import io.github.yzard.momento.feature.media.toggleMediaSelection
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import java.time.DateTimeException
import java.time.Duration
import java.time.Instant

private enum class TrashAction { DELETE_SELECTED, EMPTY }

fun trashDaysRemaining(deletedAt: String, now: Instant): Int? {
    val deleted = try {
        Instant.parse(deletedAt)
    } catch (_: DateTimeException) {
        return null
    }
    val secondsRemaining = Duration.between(now, deleted.plus(Duration.ofDays(30))).seconds
    if (secondsRemaining <= 0) return 0
    return ((secondsRemaining + 86_399L) / 86_400L).toInt()
}

fun trashRetentionLabel(deletedAt: String, now: Instant): String =
    trashDaysRemaining(deletedAt, now)?.let { days ->
        if (days == 0) "Deleting soon" else "$days d left"
    } ?: "30-day retention"

@Composable
fun TrashScreen(repository: MomentoRepository) {
    var trashItems by remember { mutableStateOf<List<TrashMedia>?>(null) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var selecting by remember { mutableStateOf(false) }
    var confirmAction by remember { mutableStateOf<TrashAction?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    suspend fun refresh() {
        try {
            trashItems = repository.trash()
            selectedIds = emptySet()
            selecting = false
            error = null
        } catch (_: IOException) {
            error = "Could not load Trash"
        } catch (_: HttpException) {
            error = "Could not load Trash"
        } catch (_: SerializationException) {
            error = "Could not load Trash"
        }
    }

    suspend fun perform(action: TrashAction) {
        if (action == TrashAction.DELETE_SELECTED && selectedIds.isEmpty()) return
        confirmAction = null
        working = true
        try {
            when (action) {
                TrashAction.DELETE_SELECTED -> repository.deleteForever(selectedIds.toList())
                TrashAction.EMPTY -> repository.emptyTrash()
            }
            refresh()
        } catch (_: IOException) {
            error = "Could not update Trash"
        } catch (_: HttpException) {
            error = "Could not update Trash"
        } catch (_: SerializationException) {
            error = "Could not update Trash"
        } finally {
            working = false
        }
    }

    suspend fun restoreSelected() {
        if (selectedIds.isEmpty()) return
        working = true
        try {
            repository.restore(selectedIds.toList())
            refresh()
        } catch (_: IOException) {
            error = "Could not restore the selected media"
        } catch (_: HttpException) {
            error = "Could not restore the selected media"
        } catch (_: SerializationException) {
            error = "Could not restore the selected media"
        } finally {
            working = false
        }
    }

    LaunchedEffect(repository) { refresh() }

    val current = trashItems
    MomentoPageScaffold(
        onPullRefresh = { refresh() },
        title = "Trash",
        subtitle = null,
        titleAction = null,
        backContentDescription = null,
        onBack = null,
        trailingContent = null,
        headerStyle = MomentoPageHeaderStyle.BACKDROP,
        reserveBottomControls = true,
        edgeToEdgeContent = false,
        bottomContent = null,
        modifier = Modifier,
    ) { contentPadding ->
    when {
        current == null && error != null -> ErrorState(error!!, { scope.launch { refresh() } }, Modifier)
        current == null -> LoadingState("Loading Trash", Modifier)
        current.isEmpty() -> EmptyState(
            "Trash is empty",
            "Deleted memories remain here for 30 days before permanent removal.",
            Modifier,
        )
        else -> {
            val now = remember(current) { Instant.now() }
            val trashBackdrop = rememberMomentoBackdrop()
            BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                val columns = adaptiveGridColumns(maxWidth.value.toInt())
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    contentPadding = contentPadding,
                    horizontalArrangement = Arrangement.spacedBy(momentoGridGap),
                    verticalArrangement = Arrangement.spacedBy(momentoGridGap),
                    modifier = Modifier.fillMaxSize().momentoBackdropSource(trashBackdrop),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 108.dp, bottom = 12.dp)) {
                            Text("Recently deleted", style = MaterialTheme.typography.titleLarge)
                            Text(
                                "Items are permanently deleted 30 days after they enter Trash.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(current, key = { it.id }) { trashItem ->
                        Box {
                            val media = remember(trashItem) { trashItem.asMedia() }
                            SelectableMediaThumbnail(
                                media = media,
                                repository = repository,
                                trashed = true,
                                tiny = false,
                                selected = media.id in selectedIds,
                                selecting = selecting,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1f)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable {
                                        selecting = true
                                        selectedIds = toggleMediaSelection(selectedIds, media.id)
                                    },
                            )
                            Surface(
                                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                                color = momentoMediaScrim,
                                contentColor = androidx.compose.ui.graphics.Color.White,
                                shape = CircleShape,
                            ) {
                                Text(
                                    trashRetentionLabel(trashItem.deletedAt, now),
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
                CompositionLocalProvider(LocalMomentoBackdrop provides trashBackdrop) {
                    TrashSelectionControl(
                        selecting = selecting,
                        selectedCount = selectedIds.size,
                        allSelected = selectedIds.size == current.size,
                        cancel = {
                            selecting = false
                            selectedIds = emptySet()
                        },
                        start = { selecting = true },
                        selectAll = {
                            selecting = true
                            selectedIds = if (selectedIds.size == current.size) emptySet() else current.map { it.id }.toSet()
                        },
                        modifier = Modifier.align(Alignment.TopEnd).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)).padding(end = momentoFloatingEdgeInset),
                    )
                    if (!selecting) {
                        MomentoFloatingIconButton(MomentoFloatingSize.LARGE, Icons.Outlined.DeleteForever, "Empty Trash",
                            { confirmAction = TrashAction.EMPTY }, Modifier.align(Alignment.BottomEnd)
                                .windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = momentoFloatingEdgeInset, vertical = momentoFloatingInset))
                    }
                }
                if (selecting) {
                    io.github.yzard.momento.app.designsystem.PublishSelectionDock {
                        MomentoSelectionDock(
                            selectedCount = selectedIds.size,
                            actions = listOf(
                                MomentoSelectionAction(
                                    label = "Restore",
                                    icon = Icons.Default.RestoreFromTrash,
                                    enabled = !working && selectedIds.isNotEmpty(),
                                    destructive = false,
                                    perform = { scope.launch { restoreSelected() } },
                                ),
                                MomentoSelectionAction(
                                    label = "Delete forever",
                                    icon = Icons.Default.DeleteForever,
                                    enabled = !working && selectedIds.isNotEmpty(),
                                    destructive = true,
                                    perform = { confirmAction = TrashAction.DELETE_SELECTED },
                                ),
                            ),
                            clearSelection = {
                                selecting = false
                                selectedIds = emptySet()
                            },
                            clearEnabled = !working,
                            modifier = Modifier,
                        )
                    }
                }
            }
        }
    }
    }

    confirmAction?.let { action ->
        MomentoAlertDialog(
            onDismissRequest = { if (!working) confirmAction = null },
            title = if (action == TrashAction.EMPTY) "Empty Trash?" else "Delete selected media?",
            text = { Text("This permanently deletes the media and cannot be undone.") },
            confirmLabel = "Delete forever",
            confirmDestructive = true,
            confirmEnabled = !working,
            confirm = { scope.launch { perform(action) } },
            dismissLabel = "Cancel",
            dismissEnabled = !working,
            dismiss = { confirmAction = null },
        )
    }
    if (current != null && error != null) {
        MomentoAlertDialog(
            onDismissRequest = { error = null },
            title = "Trash unavailable",
            text = { Text(error!!) },
            confirmLabel = "OK",
            confirmDestructive = false,
            confirmEnabled = true,
            confirm = { error = null },
            dismissLabel = null,
            dismissEnabled = true,
            dismiss = { error = null },
        )
    }
}

@Composable
private fun TrashSelectionControl(
    selecting: Boolean,
    selectedCount: Int,
    allSelected: Boolean,
    cancel: () -> Unit,
    start: () -> Unit,
    selectAll: () -> Unit,
    modifier: Modifier,
) {
    val position = modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = momentoFloatingInset)
    val size = MomentoFloatingSize.REGULAR
    if (selecting) {
        MomentoFloatingGroup(size, position) {
            MomentoFloatingGroupTextSlot(if (allSelected) "Clear all" else "Select all", selectAll, size)
            MomentoFloatingGroupTextSlot("Done ($selectedCount)", cancel, size)
        }
    } else {
        MomentoFloatingTextButton(size, "Select", start, position)
    }
}

fun TrashMedia.asMedia(): Media = Media(
    assetVersion = assetVersion,
    id = id,
    filename = filename,
    originalFilename = originalFilename,
    mediaType = mediaType,
    mimeType = mimeType,
    width = width,
    height = height,
    fileSize = fileSize,
    durationSeconds = durationSeconds,
    dateTaken = dateTaken,
    gpsLatitude = null,
    gpsLongitude = null,
    locationCity = null,
    locationState = null,
    locationCountry = null,
    createdAt = createdAt,
)
