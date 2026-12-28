package io.github.yzard.momento.feature.timeline

import io.github.yzard.momento.app.designsystem.MomentoFloatingTextButton
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.yzard.momento.app.designsystem.MomentoAlertDialog
import io.github.yzard.momento.app.designsystem.MomentoModalBottomSheet
import io.github.yzard.momento.app.designsystem.MomentoPageHeaderStyle
import io.github.yzard.momento.app.designsystem.MomentoPageScaffold
import io.github.yzard.momento.app.designsystem.MomentoPageTitleAction
import io.github.yzard.momento.app.designsystem.MomentoSelectionAction
import io.github.yzard.momento.app.designsystem.MomentoSelectionDock
import io.github.yzard.momento.app.designsystem.momentoGridGap
import io.github.yzard.momento.app.navigation.LibraryChange
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.data.RequestResult
import io.github.yzard.momento.core.data.runRequest
import io.github.yzard.momento.core.data.userMessage
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.core.model.TimelineGroup
import io.github.yzard.momento.feature.albums.AlbumAddMediaSheet
import io.github.yzard.momento.feature.media.EmptyState
import io.github.yzard.momento.feature.media.ErrorState
import io.github.yzard.momento.feature.media.LoadingState
import io.github.yzard.momento.feature.media.PageState
import io.github.yzard.momento.feature.media.SelectableMediaThumbnail
import io.github.yzard.momento.feature.media.adaptiveGridColumns
import io.github.yzard.momento.feature.media.toggleMediaSelection
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

enum class TimelinePage(
    val label: String,
    val mediaType: String?,
    val classification: String?,
) {
    TIMELINE("Timeline", null, null),
    PHOTOS("Photos", "image", null),
    VIDEOS("Videos", "video", null),
    SCREENSHOTS("Screenshots", "image", "screenshot"),
    DOCUMENTS("Documents", "image", "document"),
}

enum class TimelinePeriod(val label: String, val groupBy: String) {
    DAY("Day", "day"),
    WEEK("Week", "week"),
    MONTH("Month", "month"),
    YEAR("Year", "year"),
}

data class TimelineMediaItem(val period: String, val media: Media)
data class TimelineScrollPosition(val index: Int, val offset: Int)

private val timelineScrollPositions = mutableMapOf<String, TimelineScrollPosition>()

private const val TIMELINE_PREFETCH_VIEWPORTS = 3
private const val MINIMUM_TIMELINE_PREFETCH_ITEMS = 24

fun normalizedTimelineSearchQuery(value: String): String = value.trim()

fun timelineScrollKey(page: TimelinePage, period: TimelinePeriod, search: String): String =
    "${page.name}:${period.name}:$search"

fun timelinePrefetchDistance(visibleItemsCount: Int): Int {
    if (visibleItemsCount <= 0) return 0
    return maxOf(
        visibleItemsCount.saturatingMultiply(TIMELINE_PREFETCH_VIEWPORTS),
        MINIMUM_TIMELINE_PREFETCH_ITEMS,
    )
}

private fun Int.saturatingMultiply(other: Int): Int =
    toLong().times(other).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

fun shouldAppendTimeline(
    lastVisibleItemIndex: Int,
    totalItemsCount: Int,
    visibleItemsCount: Int,
    hasOlder: Boolean,
    loading: Boolean,
): Boolean {
    if (!hasOlder || loading || lastVisibleItemIndex < 0 || totalItemsCount <= 0) return false
    val prefetchDistance = timelinePrefetchDistance(visibleItemsCount)
    return prefetchDistance > 0 && totalItemsCount - lastVisibleItemIndex - 1 <= prefetchDistance
}

fun shouldPrependTimeline(
    firstVisibleItemIndex: Int,
    visibleItemsCount: Int,
    hasNewer: Boolean,
    loading: Boolean,
): Boolean {
    if (!hasNewer || loading || firstVisibleItemIndex < 0) return false
    val prefetchDistance = timelinePrefetchDistance(visibleItemsCount)
    return prefetchDistance > 0 && firstVisibleItemIndex <= prefetchDistance
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TimelineScreen(
    repository: MomentoRepository,
    page: TimelinePage,
    period: TimelinePeriod,
    search: String,
    libraryChange: LibraryChange?,
    openMedia: (List<Media>, Int) -> Unit,
) {
    val normalizedSearch = normalizedTimelineSearchQuery(search)
    key(page, period, normalizedSearch) {
        TimelinePageContent(repository, page, period, normalizedSearch, libraryChange, openMedia)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TimelinePageContent(
    repository: MomentoRepository,
    page: TimelinePage,
    period: TimelinePeriod,
    search: String,
    libraryChange: LibraryChange?,
    openMedia: (List<Media>, Int) -> Unit,
) {
    var pagingState by remember { mutableStateOf(TimelinePagingState.initial()) }
    var requestGeneration by remember { mutableStateOf(0L) }
    var selecting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var confirmTrash by remember { mutableStateOf(false) }
    var addingToAlbum by remember { mutableStateOf(false) }
    var selectionError by remember { mutableStateOf<String?>(null) }
    var showPeriodPicker by remember { mutableStateOf(false) }
    var pickerInitialDate by remember { mutableStateOf(LocalDate.now(ZoneOffset.UTC)) }
    var anchorDate by remember { mutableStateOf(Instant.now().toString()) }
    var refreshVersion by remember { mutableStateOf(0) }
    val scrollKey = remember(page, period, search) { timelineScrollKey(page, period, search) }
    val restoredPosition = remember(scrollKey) { timelineScrollPositions[scrollKey] ?: TimelineScrollPosition(0, 0) }
    val gridState = rememberLazyGridState(restoredPosition.index, restoredPosition.offset)
    val scope = rememberCoroutineScope()

    suspend fun load(reset: Boolean, direction: TimelineDirection) {
        if (reset) requestGeneration += 1
        val generation = requestGeneration
        val requestCursor = pagingState.cursor(direction)
        val loadingState = pagingState.begin(reset, direction) ?: return
        pagingState = loadingState
        when (val requestResult = runRequest {
            repository.timelinePage(
                cursor = if (reset) null else requestCursor,
                groupBy = period.groupBy,
                search = search,
                mediaType = page.mediaType,
                classification = page.classification,
                direction = direction.wireValue,
                anchorDate = anchorDate,
            )
        }) {
            is RequestResult.Success -> {
                if (generation != requestGeneration) return
                pagingState = pagingState.complete(requestResult.response, reset, direction)
            }
            is RequestResult.Failure -> {
                if (generation != requestGeneration) return
                pagingState = pagingState.fail(
                    direction,
                    requestResult.error.userMessage("Could not load timeline"),
                )
            }
        }
    }

    suspend fun moveSelectedToTrash() {
        if (selectedIds.isEmpty()) return
        confirmTrash = false
        when (val requestResult = runRequest { repository.moveToTrash(selectedIds.toList()) }) {
            is RequestResult.Success -> {
                val groups = (pagingState.page as? PageState.Ready)?.content.orEmpty()
                pagingState = pagingState.copy(
                    page = PageState.Ready(
                        removeTimelineMedia(groups, selectedIds),
                        refreshing = false,
                    ),
                )
                selectedIds = emptySet()
                selecting = false
            }
            is RequestResult.Failure -> {
                selectionError = requestResult.error.userMessage("Could not move the selected media to Trash")
            }
        }
    }

    fun refreshTimeline() {
        requestGeneration += 1
        anchorDate = Instant.now().toString()
        refreshVersion += 1
    }

    LaunchedEffect(page, period, search, anchorDate) { io.github.yzard.momento.core.media.loading.MediaLoadSession.begin() }
    LaunchedEffect(repository, page, period, search, anchorDate, refreshVersion, libraryChange?.sequence) {
        load(reset = true, direction = TimelineDirection.OLDER)
    }

    TimelinePagingEffect(gridState, pagingState) { direction ->
        load(reset = false, direction = direction)
    }

    DisposableEffect(scrollKey, gridState) {
        onDispose {
            timelineScrollPositions[scrollKey] = TimelineScrollPosition(
                index = gridState.firstVisibleItemIndex,
                offset = gridState.firstVisibleItemScrollOffset,
            )
        }
    }

    val readyGroups = (pagingState.page as? PageState.Ready)?.content
    val timelineMedia = remember(readyGroups) { readyGroups?.let(::flattenTimelineGroups).orEmpty() }
    val leadingItemCount = if (pagingState.failedDirection?.wireValue == "newer") 1 else 0
    val visiblePeriod by remember(timelineMedia, gridState, leadingItemCount) {
        derivedStateOf {
            if (timelineMedia.isEmpty()) {
                null
            } else {
                timelinePeriodAtIndex(
                    timelineMedia,
                    (gridState.firstVisibleItemIndex - leadingItemCount).coerceAtLeast(0),
                ) ?: timelineMedia.last().period
            }
        }
    }
    val choosePeriod: (String) -> Unit = { currentPeriod ->
        pickerInitialDate = timelinePeriodInitialDate(
            period = period,
            label = currentPeriod,
            fallback = LocalDate.now(ZoneOffset.UTC),
        )
        showPeriodPicker = true
    }

    MomentoPageScaffold(
        onPullRefresh = null,
        title = visiblePeriod ?: page.label,
        subtitle = if (visiblePeriod != null) page.label else null,
        titleAction = visiblePeriod?.let { currentPeriod ->
            MomentoPageTitleAction(
                contentDescription = "Choose period",
                icon = Icons.Default.CalendarMonth,
                testTag = "timeline-date-control",
                perform = { choosePeriod(currentPeriod) },
            )
        },
        backContentDescription = null,
        onBack = null,
        trailingContent = if (pagingState.page is PageState.Ready && timelineMedia.isNotEmpty()) {
            {
                TimelineSelectionControl(
                    selecting = selecting,
                    startSelecting = { selecting = true },
                    cancelSelecting = {
                        selecting = false
                        selectedIds = emptySet()
                    },
                    modifier = Modifier,
                )
            }
        } else {
            null
        },
        headerStyle = MomentoPageHeaderStyle.BACKDROP,
        reserveBottomControls = true,
        edgeToEdgeContent = true,
        bottomContent = null,
        modifier = Modifier,
    ) { contentPadding ->
        when (val pageState = pagingState.page) {
            is PageState.Failed -> ErrorState(
                pageState.message,
                { scope.launch { load(reset = true, direction = TimelineDirection.OLDER) } },
                Modifier,
            )
            PageState.Loading -> LoadingState("Loading timeline", Modifier)
            is PageState.Ready -> PullToRefreshBox(
                isRefreshing = pageState.refreshing,
                onRefresh = {
                    if (pagingState.loadingDirection != null) return@PullToRefreshBox
                    if (pagingState.hasNewer) {
                        scope.launch { load(reset = false, direction = TimelineDirection.NEWER) }
                    } else {
                        refreshTimeline()
                    }
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                ContinuousTimelineGrid(
                    timelineMedia = timelineMedia,
                    repository = repository,
                    gridState = gridState,
                    loadingOlder = pagingState.loadingDirection == TimelineDirection.OLDER,
                    loadingNewer = pagingState.loadingDirection == TimelineDirection.NEWER,
                    error = pagingState.message,
                    failedDirection = pagingState.failedDirection?.wireValue,
                    selecting = selecting,
                    selectedIds = selectedIds,
                    contentPadding = contentPadding,
                    cancelSelecting = {
                        selecting = false
                        selectedIds = emptySet()
                    },
                    toggleSelection = { mediaId -> selectedIds = toggleMediaSelection(selectedIds, mediaId) },
                    requestTrash = { confirmTrash = true },
                    requestAddToAlbum = { addingToAlbum = true },
                    retryOlder = { scope.launch { load(reset = false, direction = TimelineDirection.OLDER) } },
                    retryNewer = { scope.launch { load(reset = false, direction = TimelineDirection.NEWER) } },
                    openMedia = openMedia,
                )
            }
        }
    }

    if (confirmTrash) {
        MomentoAlertDialog(
            onDismissRequest = { confirmTrash = false },
            title = "Move to Trash?",
            text = { Text("Move ${selectedIds.size} selected item${if (selectedIds.size == 1) "" else "s"} to Trash?") },
            confirmLabel = "Move",
            confirmDestructive = true,
            confirmEnabled = true,
            confirm = { scope.launch { moveSelectedToTrash() } },
            dismissLabel = "Cancel",
            dismissEnabled = true,
            dismiss = { confirmTrash = false },
        )
    }
    if (addingToAlbum) {
        MomentoModalBottomSheet(
            onDismissRequest = { addingToAlbum = false },
        ) {
            AlbumAddMediaSheet(
                repository = repository,
                mediaIds = selectedIds.toList(),
                close = {
                    addingToAlbum = false
                    selectedIds = emptySet()
                    selecting = false
                },
            )
        }
    }
    selectionError?.let { message ->
        MomentoAlertDialog(
            onDismissRequest = { selectionError = null },
            title = "Trash unavailable",
            text = { Text(message) },
            confirmLabel = "OK",
            confirmDestructive = false,
            confirmEnabled = true,
            confirm = { selectionError = null },
            dismissLabel = null,
            dismissEnabled = true,
            dismiss = { selectionError = null },
        )
    }
    if (showPeriodPicker) {
        TimelinePeriodPicker(
            period = period,
            initialDate = pickerInitialDate,
            dismiss = { showPeriodPicker = false },
            select = { selectedDate ->
                requestGeneration += 1
                pagingState = TimelinePagingState.initial()
                anchorDate = timelinePeriodAnchorDate(period, selectedDate)
                refreshVersion += 1
                showPeriodPicker = false
                scope.launch { gridState.scrollToItem(0) }
            },
        )
    }
}

@Composable
private fun ContinuousTimelineGrid(
    timelineMedia: List<TimelineMediaItem>,
    repository: MomentoRepository,
    gridState: LazyGridState,
    loadingOlder: Boolean,
    loadingNewer: Boolean,
    error: String?,
    failedDirection: String?,
    selecting: Boolean,
    selectedIds: Set<Long>,
    contentPadding: PaddingValues,
    cancelSelecting: () -> Unit,
    toggleSelection: (Long) -> Unit,
    requestTrash: () -> Unit,
    requestAddToAlbum: () -> Unit,
    retryOlder: () -> Unit,
    retryNewer: () -> Unit,
    openMedia: (List<Media>, Int) -> Unit,
) {
    if (timelineMedia.isEmpty()) {
        EmptyState("No media yet", "Imported memories will appear here when they are ready.", Modifier)
        return
    }
    val allMedia = remember(timelineMedia) { timelineMedia.map { it.media } }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = adaptiveGridColumns(maxWidth.value.toInt())
        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(momentoGridGap),
            verticalArrangement = Arrangement.spacedBy(momentoGridGap),
            modifier = Modifier.fillMaxSize(),
        ) {
            if (failedDirection == "newer") {
                item(key = "newer", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(
                            onClick = retryNewer,
                            enabled = !loadingNewer,
                        ) {
                            Text("Could not load newer media. Retry")
                        }
                    }
                }
            }
            items(timelineMedia, key = { it.media.id }) { timelineItem ->
                SelectableMediaThumbnail(
                    media = timelineItem.media,
                    repository = repository,
                    trashed = false,
                    tiny = false,
                    selected = timelineItem.media.id in selectedIds,
                    selecting = selecting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable {
                            if (selecting) {
                                toggleSelection(timelineItem.media.id)
                            } else {
                                openMedia(allMedia, allMedia.indexOfFirst { it.id == timelineItem.media.id })
                            }
                        },
                )
            }
            if (loadingOlder) {
                item(key = "older-loading", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
            } else if (error != null && failedDirection == "older") {
                item(key = "older-error", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = retryOlder) { Text("Could not load older media. Retry") }
                    }
                }
            }
        }
        if (selecting) {
            io.github.yzard.momento.app.designsystem.PublishSelectionDock {
                MomentoSelectionDock(
                    selectedCount = selectedIds.size,
                    actions = listOf(
                        MomentoSelectionAction(
                            label = "Add to album",
                            icon = Icons.Default.AddPhotoAlternate,
                            enabled = selectedIds.isNotEmpty(),
                            destructive = false,
                            perform = requestAddToAlbum,
                        ),
                        MomentoSelectionAction(
                            label = "Move to Trash",
                            icon = Icons.Default.Delete,
                            enabled = selectedIds.isNotEmpty(),
                            destructive = true,
                            perform = requestTrash,
                        ),
                    ),
                    clearSelection = cancelSelecting,
                    clearEnabled = true,
                    modifier = Modifier,
                )
            }
        }
    }
}

@Composable
internal fun TimelineSelectionControl(
    selecting: Boolean,
    startSelecting: () -> Unit,
    cancelSelecting: () -> Unit,
    modifier: Modifier,
) {
    MomentoFloatingTextButton(MomentoFloatingSize.REGULAR, if (selecting) "Done" else "Select",
        if (selecting) cancelSelecting else startSelecting, modifier.testTag("timeline-selection-control"))
}

fun mergeTimelineGroups(existing: List<TimelineGroup>, next: List<TimelineGroup>): List<TimelineGroup> =
    (existing + next).groupBy { it.date }.map { (date, dateGroups) ->
        TimelineGroup(date, dateGroups.flatMap { it.media }.distinctBy { it.id })
    }

fun flattenTimelineGroups(groups: List<TimelineGroup>): List<TimelineMediaItem> =
    groups.flatMap { group -> group.media.map { media -> TimelineMediaItem(group.date, media) } }

fun timelinePeriodAtIndex(timelineMedia: List<TimelineMediaItem>, index: Int): String? =
    timelineMedia.getOrNull(index)?.period

fun removeTimelineMedia(groups: List<TimelineGroup>, mediaIds: Set<Long>): List<TimelineGroup> =
    groups.mapNotNull { group ->
        val remaining = group.media.filterNot { it.id in mediaIds }
        if (remaining.isEmpty()) null else TimelineGroup(group.date, remaining)
    }
