package io.github.yzard.momento.feature.viewer

import io.github.yzard.momento.app.designsystem.momentoQuickTween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.selection.selectable
import io.github.yzard.momento.app.designsystem.MomentoFloatingIconButton
import io.github.yzard.momento.app.designsystem.MomentoFloatingGlassSurface
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import io.github.yzard.momento.app.designsystem.MomentoFloatingGroup
import io.github.yzard.momento.app.designsystem.MomentoFloatingGroupIconSlot
import io.github.yzard.momento.app.designsystem.momentoFloatingGlassColors
import io.github.yzard.momento.app.designsystem.momentoFloatingInset
import io.github.yzard.momento.app.designsystem.momentoViewerEdgeInset
import androidx.compose.material.icons.outlined.ArrowBackIosNew
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.Info
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.media3.exoplayer.ExoPlayer
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.app.designsystem.MomentoDropdownMenu
import io.github.yzard.momento.feature.media.MediaThumbnail
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun ViewerTopControls(
    timestamp: ViewerTimestamp,
    place: String?,
    close: () -> Unit,
    albums: () -> Unit,
    information: () -> Unit,
    share: () -> Unit,
    trash: () -> Unit,
    sharing: Boolean,
    interactionChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    fun dismissMenu() { menuOpen = false; interactionChanged(false) }
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(horizontal = momentoViewerEdgeInset, vertical = momentoFloatingInset),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MomentoFloatingIconButton(MomentoFloatingSize.REGULAR, Icons.Outlined.ArrowBackIosNew, "Close media viewer", close,
            Modifier.scale(if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f, 1f))
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            val subtitle = if (place == null) timestamp.time else listOf(timestamp.date, timestamp.time).filter { it.isNotBlank() }.joinToString("  ")
            ViewerTitlePill(place ?: timestamp.date, subtitle, information)
        }
        Box {
            MomentoFloatingIconButton(MomentoFloatingSize.REGULAR, Icons.Outlined.MoreHoriz, "More media actions", { menuOpen = true; interactionChanged(true) })
            MomentoDropdownMenu(expanded = menuOpen, onDismissRequest = ::dismissMenu) {
                DropdownMenuItem(text = { Text("Information") }, onClick = { dismissMenu(); information() })
                DropdownMenuItem(text = { Text("Add to album") }, onClick = { dismissMenu(); albums() })
                DropdownMenuItem(text = { Text("Share original") }, enabled = !sharing, onClick = { dismissMenu(); share() })
                DropdownMenuItem(text = { Text("Move to Trash") }, onClick = { dismissMenu(); trash() })
            }
        }
    }
}

@Composable
private fun ViewerTitlePill(title: String, subtitle: String, onClick: () -> Unit) {
    MomentoFloatingGlassSurface(MomentoFloatingSize.REGULAR, Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick)) {
        Column(Modifier.padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall,
                color = momentoFloatingGlassColors.secondaryContent, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun ViewerBottomControls(
    listState: LazyListState,
    media: List<Media>,
    currentIndex: Int,
    repository: MomentoRepository,
    player: ExoPlayer?,
    navigate: (Int) -> Unit,
    sharing: Boolean,
    share: () -> Unit,
    albums: () -> Unit,
    information: () -> Unit,
    trash: () -> Unit,
    userInteracted: () -> Unit,
    interactionChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val floatingColors = momentoFloatingGlassColors
    Column(
        modifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)).padding(bottom = momentoFloatingInset),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        if (player != null) {
            VideoPlaybackControls(
                player = player,
                userInteracted = userInteracted,
                interactionChanged = interactionChanged,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            )
            Spacer(Modifier.height(12.dp))
        }
        ViewerFilmstrip(
            listState = listState,
            media = media,
            currentIndex = currentIndex,
            repository = repository,
            navigate = navigate,
            interactionChanged = interactionChanged,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().padding(horizontal = momentoViewerEdgeInset)) {
            if (sharing) {
                MomentoFloatingGlassSurface(MomentoFloatingSize.LARGE, Modifier.align(Alignment.CenterStart).size(MomentoFloatingSize.LARGE.height)) {
                    CircularProgressIndicator(Modifier.size(24.dp), color = floatingColors.content)
                }
            } else {
                MomentoFloatingIconButton(MomentoFloatingSize.LARGE, Icons.Outlined.IosShare, "Share media",
                    { userInteracted(); share() }, Modifier.align(Alignment.CenterStart))
            }
            ViewerActionGroup({ userInteracted(); albums() }, { userInteracted(); information() }, Modifier.align(Alignment.Center))
            MomentoFloatingIconButton(MomentoFloatingSize.LARGE, Icons.Outlined.Delete, "Move media to Trash",
                { userInteracted(); trash() }, Modifier.align(Alignment.CenterEnd))
        }
    }
}

@Composable
internal fun ViewerActionGroup(albums: () -> Unit, information: () -> Unit, modifier: Modifier) {
    MomentoFloatingGroup(MomentoFloatingSize.LARGE, modifier) {
        MomentoFloatingGroupIconSlot(Icons.Outlined.AddPhotoAlternate, "Add to album", albums)
        MomentoFloatingGroupIconSlot(Icons.Outlined.Info, "Information", information)
    }
}

internal fun viewerThumbnailWidth(compact: Boolean, selected: Boolean): Dp =
    if (compact) { if (selected) 30.dp else 20.dp } else { if (selected) 44.dp else 30.dp }

internal fun filmstripScrollDelta(firstIndex: Int, firstOffsetPx: Int, target: Int, stridePx: Float) =
    (target - firstIndex) * stridePx - firstOffsetPx

@Composable
internal fun ViewerFilmstrip(
    listState: LazyListState,
    media: List<Media>,
    currentIndex: Int,
    repository: MomentoRepository,
    navigate: (Int) -> Unit,
    interactionChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    var userScrolling by remember(listState) { mutableStateOf(false) }
    val latestInteraction by rememberUpdatedState(interactionChanged)
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestNavigate by rememberUpdatedState(navigate)
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) {
                userScrolling = true
                latestInteraction(true)
            }
        }
    }
    LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { userScrolling && !listState.isScrollInProgress }
            .collect { settled ->
                if (!settled) return@collect
                userScrolling = false
                latestInteraction(false)
                val layout = listState.layoutInfo
                val centeredIndex = centeredFilmstripIndex(
                    viewportStartOffset = layout.viewportStartOffset,
                    viewportEndOffset = layout.viewportEndOffset,
                    items = layout.visibleItemsInfo.map { item ->
                        FilmstripItemBounds(item.index, item.offset, item.size)
                    },
                )
                if (centeredIndex != null && centeredIndex != latestCurrentIndex) latestNavigate(centeredIndex)
            }
    }

    val compact = LocalConfiguration.current.screenWidthDp < 600
    val thumbnailSize = viewerThumbnailWidth(compact, true)
    BoxWithConstraints(modifier.height(thumbnailSize)) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val stride = with(density) { (viewerThumbnailWidth(compact, false).roundToPx() + 2.dp.roundToPx()).toFloat() }
        val viewport = constraints.maxWidth
        LaunchedEffect(currentIndex, viewport, stride) {
            if (!userScrolling) {
                val delta = filmstripScrollDelta(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, currentIndex, stride)
                if (kotlin.math.abs(delta) > viewport) listState.scrollToItem(currentIndex)
                else if (delta != 0f) listState.animateScrollBy(delta, momentoQuickTween())
            }
        }
        val centeredPadding = ((maxWidth - thumbnailSize) / 2).coerceAtLeast(0.dp)
        val edgeVisibility = filmstripEdgeVisibility(
            canScrollBackward = listState.canScrollBackward,
            canScrollForward = listState.canScrollForward,
        )
        LazyRow(
            state = listState,
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = centeredPadding),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxSize().testTag("viewer-filmstrip")
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    if (edgeVisibility.left || edgeVisibility.right) {
                        val fadePx = 24.dp.toPx()
                        val fraction = if (size.width > 0f) (fadePx / size.width).coerceIn(0f, 0.5f) else 0f
                        val leftColor = if (edgeVisibility.left) Color.Transparent else Color.Black
                        val rightColor = if (edgeVisibility.right) Color.Transparent else Color.Black
                        drawRect(
                            brush = Brush.horizontalGradient(
                                0f to leftColor,
                                fraction to Color.Black,
                                (1f - fraction) to Color.Black,
                                1f to rightColor,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                },
        ) {
            itemsIndexed(media, key = { _, item -> item.id }) { index, item ->
                val width by animateDpAsState(viewerThumbnailWidth(compact, index == currentIndex), momentoQuickTween(), label = "Filmstrip thumbnail")
                MediaThumbnail(
                    media = item,
                    repository = repository,
                    trashed = false,
                    tiny = true,
                    modifier = Modifier
                        .width(width).height(thumbnailSize).testTag("viewer-filmstrip-item-${item.id}")
                        .clip(RoundedCornerShape(if (compact) 3.dp else 4.dp))
                        .selectable(selected = index == currentIndex, role = Role.Button) { navigate(index) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoPlaybackControls(
    player: ExoPlayer,
    userInteracted: () -> Unit,
    interactionChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val floatingColors = momentoFloatingGlassColors
    var seekState by remember(player) { mutableStateOf(ViewerSeekState.initial()) }
    var playing by remember(player) { mutableStateOf(player.playWhenReady) }
    var muted by remember(player) { mutableStateOf(player.volume == 0f) }
    val displayedPosition = seekState.displayedPositionMs

    LaunchedEffect(player) {
        while (isActive) {
            seekState = seekState.synchronize(
                positionMs = player.currentPosition,
                durationMs = player.duration,
            )
            playing = player.playWhenReady
            muted = player.volume == 0f
            delay(200)
        }
    }

    MomentoFloatingGroup(MomentoFloatingSize.LARGE, modifier.padding(horizontal = momentoViewerEdgeInset)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp),
        ) {
            IconButton(
                onClick = {
                    userInteracted()
                    if (player.playWhenReady) player.pause() else player.play()
                    playing = player.playWhenReady
                },
            ) {
                Icon(
                    imageVector = if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                    contentDescription = if (playing) "Pause video" else "Play video",
                )
            }
            PlaybackSeekBar(
                positionMs = displayedPosition,
                durationMs = seekState.durationMs,
                dragging = seekState.dragging,
                color = floatingColors.content,
                onValueChange = { value ->
                    userInteracted()
                    if (!seekState.dragging) interactionChanged(true)
                    seekState = seekState.dragTo(value)
                },
                onValueChangeFinished = {
                    val commit = seekState.commitDrag()
                    if (commit != null) {
                        seekState = commit.first
                        player.seekTo(commit.second)
                    }
                    interactionChanged(false)
                },
                modifier = Modifier.weight(1f),
            )
            Text(
                "${formatPlaybackTime(displayedPosition.toLong())} / ${formatPlaybackTime(seekState.durationMs)}",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
            )
            IconButton(
                onClick = {
                    userInteracted()
                    player.volume = if (player.volume == 0f) 1f else 0f
                    muted = player.volume == 0f
                },
            ) {
                Icon(
                    imageVector = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = if (muted) "Unmute video" else "Mute video",
                )
            }
        }
    }
}
