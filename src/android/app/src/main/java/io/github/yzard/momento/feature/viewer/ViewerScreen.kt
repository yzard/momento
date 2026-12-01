package io.github.yzard.momento.feature.viewer

import io.github.yzard.momento.core.cache.CacheSubject
import io.github.yzard.momento.core.cache.MediaAssetRef
import io.github.yzard.momento.core.cache.MediaRep
import io.github.yzard.momento.core.media.loading.*
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Configuration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem as PlayerMediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.feature.albums.AlbumAddMediaSheet
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.app.designsystem.momentoFloatingControlColors
import io.github.yzard.momento.app.designsystem.LocalMomentoBackdrop
import io.github.yzard.momento.app.designsystem.MomentoAlertDialog
import io.github.yzard.momento.app.designsystem.MomentoDropdownMenu
import io.github.yzard.momento.app.designsystem.MomentoBottomScrim
import io.github.yzard.momento.app.designsystem.MomentoFloatingButton
import io.github.yzard.momento.app.designsystem.MomentoFloatingDock
import io.github.yzard.momento.app.designsystem.MomentoGlassMaterial
import io.github.yzard.momento.app.designsystem.MomentoGlassSurface
import io.github.yzard.momento.app.designsystem.MomentoModalBottomSheet
import io.github.yzard.momento.app.designsystem.MomentoHeaderBackdrop
import io.github.yzard.momento.app.designsystem.momentoBackdropSource
import io.github.yzard.momento.app.designsystem.momentoFloatingControlHeight
import io.github.yzard.momento.app.designsystem.momentoLargeRadius
import io.github.yzard.momento.app.designsystem.momentoViewerEdgeScrimAlpha
import io.github.yzard.momento.app.designsystem.rememberMomentoBackdrop
import io.github.yzard.momento.app.designsystem.LocalMomentoDarkTheme
import io.github.yzard.momento.feature.media.MediaThumbnail
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import androidx.compose.runtime.CompositionLocalProvider

data class ViewerTimestamp(val date: String, val time: String)
data class FilmstripItemBounds(val index: Int, val offset: Int, val size: Int)
data class FilmstripEdgeVisibility(val left: Boolean, val right: Boolean)
data class ViewerInformationPaneSizing(
    val minimumWidthDp: Float,
    val initialWidthDp: Float,
    val maximumWidthDp: Float,
)
data class PlaybackSliderGeometry(
    val thumbDiameterDp: Int,
    val trackSlotHeightDp: Int,
    val trackStrokeDp: Int,
)
enum class ViewerInformationPresentation { BOTTOM, RIGHT }

fun viewerIndex(index: Int, change: Int, size: Int): Int {
    if (size <= 0) return 0
    return (index + change).coerceIn(0, size - 1)
}

fun removeViewedMedia(media: List<Media>, index: Int): Pair<List<Media>, Int> {
    val remaining = media.filterIndexed { itemIndex, _ -> itemIndex != index }
    return remaining to index.coerceAtMost(remaining.lastIndex.coerceAtLeast(0))
}

fun viewerTimestamp(media: Media): ViewerTimestamp {
    val dateTime = parseMediaDateTime(media.dateTaken ?: media.createdAt)
        ?: return ViewerTimestamp("Unknown", "")
    return ViewerTimestamp(
        date = dateTime.format(DateTimeFormatter.ofPattern("MMM dd", Locale.ENGLISH)),
        time = dateTime.format(DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH)),
    )
}

fun viewerPlace(media: Media): String? =
    listOfNotNull(media.locationCity, media.locationState, media.locationCountry)
        .firstOrNull { it.isNotBlank() }

fun mediaMetadataRows(media: Media): List<Pair<String, String>> = listOfNotNull(
    "Media ID" to media.id.toString(),
    "Filename" to media.originalFilename,
    "Type" to media.mediaType.replaceFirstChar { it.uppercase() },
    media.mimeType?.let { "MIME type" to it },
    media.width?.let { width -> "Dimensions" to "$width x ${media.height ?: "?"}" },
    media.fileSize?.let { "File size" to formatFileSize(it) },
    media.durationSeconds?.let { "Duration" to formatDuration(it) },
    media.dateTaken?.let { "Captured" to it },
    listOfNotNull(media.cameraMake, media.cameraModel).takeIf { it.isNotEmpty() }?.let { "Camera" to it.joinToString(" ") },
    listOfNotNull(media.lensMake, media.lensModel).takeIf { it.isNotEmpty() }?.let { "Lens" to it.joinToString(" ") },
    media.iso?.let { "ISO" to it.toString() },
    media.exposureTime?.let { "Exposure" to it },
    media.fNumber?.let { "Aperture" to "f/$it" },
    media.focalLength?.let { "Focal length" to "$it mm" },
    media.focalLength35mm?.let { "35 mm equivalent" to "$it mm" },
    media.locationCity?.let { city ->
        "Location" to listOfNotNull(city, media.locationState, media.locationCountry).joinToString(", ")
    },
    media.gpsLatitude?.let { latitude ->
        media.gpsLongitude?.let { longitude -> "Coordinates" to "$latitude, $longitude" }
    },
    media.gpsAltitude?.let { "Altitude" to "$it m" },
    media.videoCodec?.let { "Video codec" to it },
    media.keywords?.takeIf { it.isNotBlank() }?.let { "Keywords" to it },
    media.contentHash?.takeIf { it.isNotBlank() }?.let { "Content hash" to it },
    "Created" to media.createdAt,
)

fun shareCacheFilename(media: Media): String {
    val safeName = media.originalFilename.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { media.filename }
    return "${media.id}-$safeName"
}

fun isExpiredShareCacheFile(lastModifiedMillis: Long, nowMillis: Long): Boolean =
    lastModifiedMillis <= 0 || nowMillis - lastModifiedMillis >= SHARE_CACHE_EXPIRY_MILLIS

fun boundedViewerPan(offset: Offset, viewportSize: IntSize, scale: Float): Offset {
    if (scale <= 1f || viewportSize.width <= 0 || viewportSize.height <= 0) return Offset.Zero
    val maximumX = viewportSize.width * (scale - 1f) / 2f
    val maximumY = viewportSize.height * (scale - 1f) / 2f
    return Offset(
        x = offset.x.coerceIn(-maximumX, maximumX),
        y = offset.y.coerceIn(-maximumY, maximumY),
    )
}

fun shouldToggleViewerChrome(maxPointerCount: Int, movedBeyondTouchSlop: Boolean): Boolean =
    maxPointerCount == 1 && !movedBeyondTouchSlop

fun boundedPlaybackPosition(positionMs: Float, durationMs: Long): Long {
    if (durationMs <= 0) return 0
    return positionMs.toLong().coerceIn(0, durationMs)
}

fun filmstripEdgeVisibility(
    canScrollBackward: Boolean,
    canScrollForward: Boolean,
): FilmstripEdgeVisibility = FilmstripEdgeVisibility(
    left = canScrollBackward,
    right = canScrollForward,
)

fun playbackProgressFraction(positionMs: Float, durationMs: Long): Float {
    if (durationMs <= 0) return 0f
    return (positionMs / durationMs.toFloat()).coerceIn(0f, 1f)
}

fun viewerInformationPresentation(landscape: Boolean): ViewerInformationPresentation =
    if (landscape) ViewerInformationPresentation.RIGHT else ViewerInformationPresentation.BOTTOM

fun viewerInformationPaneSizing(viewportWidthDp: Float): ViewerInformationPaneSizing {
    require(viewportWidthDp > 0f) { "Viewer width must be positive" }
    val minimumWidthDp = (viewportWidthDp * 0.34f).coerceIn(280f, 360f).coerceAtMost(viewportWidthDp)
    val initialWidthDp = (viewportWidthDp * 0.46f).coerceIn(minimumWidthDp, 420f).coerceAtMost(viewportWidthDp)
    return ViewerInformationPaneSizing(
        minimumWidthDp = minimumWidthDp,
        initialWidthDp = initialWidthDp,
        maximumWidthDp = viewportWidthDp,
    )
}

fun resizedViewerInformationPaneWidth(
    currentWidthDp: Float,
    horizontalDragDp: Float,
    sizing: ViewerInformationPaneSizing,
): Float = (currentWidthDp - horizontalDragDp).coerceIn(sizing.minimumWidthDp, sizing.maximumWidthDp)

fun shouldDismissViewerInformationPane(
    currentWidthDp: Float,
    minimumWidthDp: Float,
    rightwardDragDp: Float,
): Boolean = currentWidthDp <= minimumWidthDp + 0.5f && rightwardDragDp >= 56f

fun playbackSliderGeometry(dragging: Boolean): PlaybackSliderGeometry = PlaybackSliderGeometry(
    thumbDiameterDp = if (dragging) 14 else 10,
    trackSlotHeightDp = 14,
    trackStrokeDp = 2,
)

fun centeredFilmstripIndex(
    viewportStartOffset: Int,
    viewportEndOffset: Int,
    items: List<FilmstripItemBounds>,
): Int? {
    if (items.isEmpty()) return null
    val viewportCenter = (viewportStartOffset + viewportEndOffset) / 2
    return items.minByOrNull { item -> abs(item.offset + item.size / 2 - viewportCenter) }?.index
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    media: List<Media>,
    initialIndex: Int,
    repository: MomentoRepository,
    viewedIndexChanged: (Int) -> Unit,
    mediaChanged: (Long) -> Unit,
    close: () -> Unit,
) {
    var items by remember(media) { mutableStateOf(media) }
    val pagerState = rememberPagerState(
        initialPage = viewerIndex(initialIndex, 0, media.size),
        pageCount = { items.size },
    )
    var confirmTrash by remember { mutableStateOf(false) }
    var trashing by remember { mutableStateOf(false) }
    var sharing by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var chromeState by rememberSaveable(
        stateSaver = Saver(
            save = { state -> state.restorationValues() },
            restore = ::restoreViewerChromeState,
        ),
    ) { mutableStateOf(ViewerChromeState.initial()) }
    var activeVideoPlayer by remember { mutableStateOf<Pair<Long, ExoPlayer>?>(null) }
    var zoomedMediaId by remember { mutableStateOf<Long?>(null) }
    var pendingShareFile by remember { mutableStateOf<File?>(null) }
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val informationPresentation = viewerInformationPresentation(landscape)
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false)
    var informationPaneWidthDp by rememberSaveable { mutableFloatStateOf(Float.NaN) }
    val shareLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        pendingShareFile?.delete()
        pendingShareFile = null
        sharing = false
    }

    if (items.isEmpty()) {
        LaunchedEffect(Unit) { close() }
        return
    }

    val index = pagerState.currentPage.coerceIn(0, items.lastIndex)
    DisposableEffect(Unit) { onDispose { MediaLoadSession.begin() } }
    LaunchedEffect(items,pagerState.settledPage){
        val position=pagerState.settledPage
        val metered=UpgradePolicy.metered(context)
        suspend fun urls(idle:Boolean)=ViewerLoadPlan.create(items,position,idle,metered).map { load->
            load to MediaAssetRef(if(load.preview) repository.previewUrl(load.id) else repository.thumbnailUrl(load.id,false),load.id,load.assetVersion,if(load.preview) MediaRep.preview else MediaRep.thumbnail,CacheSubject.media)
        }
        val plan=urls(false)
        MediaLoadSession.begin(urls(true).map{it.second.loadKey(repository.cacheNamespace())}.toSet())
        kotlinx.coroutines.coroutineScope {
            val focus=plan.filter{it.first.priority==0}.map{(entry,url)->launch {
                try{MediaPrefetcher.load(context,repository,url,entry.priority,0)}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){}
            }}
            suspend fun prefetch(entry:ViewerLoad,url:MediaAssetRef){
                try{MediaPrefetcher.load(context,repository,url,entry.priority,if(entry.preview)0 else MediaLoadSession.thumbnailSize)}
                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(_:Exception){}
            }
            plan.filter { (entry, _) ->
                entry.priority == 3 || (entry.priority == 1 && items[position].mediaType != "image")
            }.forEach { (entry, url) -> launch { prefetch(entry, url) } }
            focus.forEach{it.join()}
            plan.filter{it.first.priority==4}.forEach{(entry,url)->launch{prefetch(entry,url)}}
            delay(1000)
            urls(true).filter{it !in plan}.forEach{(entry,url)->launch{prefetch(entry,url)}}
        }
    }
    val item = items[index]
    val timestamp = remember(item.id, item.dateTaken, item.createdAt) { viewerTimestamp(item) }

    fun recordChromeInteraction() {
        chromeState = chromeState.recordInteraction()
    }

    fun changeChromeInteraction(active: Boolean) {
        chromeState = chromeState.changeInteraction(active)
    }

    LaunchedEffect(item.id) { zoomedMediaId = null }
    LaunchedEffect(index) { viewedIndexChanged(index) }
    LaunchedEffect(chromeState, item.id) {
        if (!chromeState.visible || chromeState.sheet != null || chromeState.interactionActive) return@LaunchedEffect
        delay(3_500)
        chromeState = chromeState.hideAfterInactivity()
    }
    DisposableEffect(view) {
        val window = (view.context as Activity).window
        val insetsController = WindowCompat.getInsetsController(window, view)
        insetsController.systemBarsBehavior =
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { insetsController.show(WindowInsetsCompat.Type.systemBars()) }
    }
    LaunchedEffect(context.cacheDir) {
        val shareDirectory = File(context.cacheDir, SHARE_CACHE_DIRECTORY)
        val nowMillis = System.currentTimeMillis()
        shareDirectory.listFiles()?.forEach { cachedFile ->
            if (isExpiredShareCacheFile(cachedFile.lastModified(), nowMillis)) cachedFile.delete()
        }
    }

    suspend fun shareCurrent() {
        if (sharing) return
        sharing = true
        var sharedFile: File? = null
        var launched = false
        try {
            sharedFile = File(File(context.cacheDir, SHARE_CACHE_DIRECTORY), shareCacheFilename(item))
            repository.downloadOriginal(item.id, requireNotNull(sharedFile))
            requireNotNull(sharedFile).setLastModified(System.currentTimeMillis())
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                requireNotNull(sharedFile),
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = item.mimeType ?: if (item.mediaType == "video") "video/*" else "image/*"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TITLE, item.originalFilename)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            pendingShareFile = sharedFile
            shareLauncher.launch(Intent.createChooser(intent, "Share media"))
            launched = true
        } catch (_: IOException) {
            sharedFile?.delete()
            error = "Could not prepare this media for sharing"
        } catch (_: ActivityNotFoundException) {
            sharedFile?.delete()
            error = "No application is available to share this media"
        } finally {
            if (!launched) {
                pendingShareFile = null
                sharing = false
            }
        }
    }

    suspend fun trashCurrent() {
        if (trashing) return
        trashing = true
        confirmTrash = false
        try {
            repository.moveToTrash(listOf(item.id))
            val result = removeViewedMedia(items, index)
            items = result.first
            mediaChanged(item.id)
            if (result.first.isEmpty()) {
                close()
            } else {
                pagerState.scrollToPage(result.second)
            }
        } catch (_: IOException) {
            error = "Could not move this media to Trash"
        } catch (_: HttpException) {
            error = "Could not move this media to Trash"
        } catch (_: SerializationException) {
            error = "Could not move this media to Trash"
        } finally {
            trashing = false
        }
    }

    BackHandler {
        if (chromeState.sheet != null) {
            chromeState = chromeState.closeSheet()
        } else {
            close()
        }
    }

    CompositionLocalProvider(LocalMomentoDarkTheme provides true) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
            val paneSizing = viewerInformationPaneSizing(maxWidth.value)
            val currentPaneWidthDp = if (informationPaneWidthDp.isFinite()) {
                informationPaneWidthDp.coerceIn(paneSizing.minimumWidthDp, paneSizing.maximumWidthDp)
            } else {
                paneSizing.initialWidthDp
            }
            val viewerBackdrop = rememberMomentoBackdrop()
            val activeBackdrop = if (item.mediaType == "video") null else viewerBackdrop
            val safeDrawingPadding = WindowInsets.safeDrawing.asPaddingValues()
            val safeBottom = safeDrawingPadding.calculateBottomPadding()
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    HorizontalPager(
                        state = pagerState,
                        key = { page -> items[page].id },
                        userScrollEnabled = chromeState.sheet == null && zoomedMediaId == null,
                        modifier = Modifier
                            .fillMaxSize()
                            .momentoBackdropSource(viewerBackdrop)
                            .background(Color.Black),
                    ) { page ->
                        ViewerMedia(
                            media = items[page],
                            repository = repository,
                            active = page == index,
                            toggleChrome = { chromeState = chromeState.toggle() },
                            zoomChanged = { zoomed ->
                                val pageMediaId = items[page].id
                                if (zoomed && page == index) {
                                    zoomedMediaId = pageMediaId
                                } else if (zoomedMediaId == pageMediaId) {
                                    zoomedMediaId = null
                                }
                            },
                            playerChanged = { mediaId, player ->
                                if (player == null) {
                                    if (activeVideoPlayer?.first == mediaId) activeVideoPlayer = null
                                } else {
                                    activeVideoPlayer = mediaId to player
                                }
                            },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    CompositionLocalProvider(LocalMomentoBackdrop provides activeBackdrop) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = chromeState.visible,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        ) {
                            Box(Modifier.fillMaxWidth()) {
                                MomentoHeaderBackdrop(Modifier.matchParentSize())
                                ViewerTopControls(
                                    timestamp = timestamp,
                                    place = viewerPlace(item),
                                    close = close,
                                    albums = { chromeState = chromeState.openSheet(ViewerSheet.ALBUMS) },
                                    information = { chromeState = chromeState.toggleSheet(ViewerSheet.INFORMATION) },
                                    share = { scope.launch { shareCurrent() } },
                                    trash = { confirmTrash = true },
                                    sharing = sharing,
                                    interactionChanged = ::changeChromeInteraction,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = chromeState.visible,
                            enter = fadeIn(),
                            exit = fadeOut(),
                            modifier = Modifier.fillMaxWidth().align(Alignment.BottomCenter),
                        ) {
                            Box(Modifier.fillMaxWidth()) {
                                MomentoBottomScrim(
                                    height = safeBottom + 160.dp,
                                    color = Color.Black.copy(alpha = momentoViewerEdgeScrimAlpha),
                                    modifier = Modifier.align(Alignment.BottomCenter),
                                )
                                ViewerBottomControls(
                                    media = items,
                                    currentIndex = index,
                                    repository = repository,
                                    player = activeVideoPlayer?.takeIf { it.first == item.id }?.second,
                                    navigate = { target -> scope.launch { pagerState.animateScrollToPage(target) } },
                                    sharing = sharing,
                                    share = { scope.launch { shareCurrent() } },
                                    albums = { chromeState = chromeState.openSheet(ViewerSheet.ALBUMS) },
                                    information = { chromeState = chromeState.toggleSheet(ViewerSheet.INFORMATION) },
                                    trash = { confirmTrash = true },
                                    userInteracted = ::recordChromeInteraction,
                                    interactionChanged = ::changeChromeInteraction,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = chromeState.sheet == ViewerSheet.INFORMATION &&
                        informationPresentation == ViewerInformationPresentation.RIGHT,
                    enter = expandHorizontally(expandFrom = Alignment.End) + fadeIn(),
                    exit = shrinkHorizontally(shrinkTowards = Alignment.End) + fadeOut(),
                ) {
                    ResizableMediaInformationPane(
                        media = item,
                        width = currentPaneWidthDp.dp,
                        minimumWidth = paneSizing.minimumWidthDp.dp,
                        resize = { horizontalDragDp ->
                            val paneWidthDp = if (informationPaneWidthDp.isFinite()) {
                                informationPaneWidthDp.coerceIn(
                                    paneSizing.minimumWidthDp,
                                    paneSizing.maximumWidthDp,
                                )
                            } else {
                                currentPaneWidthDp
                            }
                            informationPaneWidthDp = resizedViewerInformationPaneWidth(
                                currentWidthDp = paneWidthDp,
                                horizontalDragDp = horizontalDragDp,
                                sizing = paneSizing,
                            )
                        },
                        interactionChanged = ::changeChromeInteraction,
                        dismiss = { chromeState = chromeState.closeSheet() },
                    )
                }
            }
        }
    }

    if (
        chromeState.sheet == ViewerSheet.ALBUMS ||
        (chromeState.sheet == ViewerSheet.INFORMATION && informationPresentation == ViewerInformationPresentation.BOTTOM)
    ) {
        MomentoModalBottomSheet(
            onDismissRequest = { chromeState = chromeState.closeSheet() },
            sheetState = sheetState,
            sheetMaxWidth = if (chromeState.sheet == ViewerSheet.INFORMATION) {
                Dp.Unspecified
            } else {
                BottomSheetDefaults.SheetMaxWidth
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            when (chromeState.sheet) {
                ViewerSheet.ALBUMS -> AlbumAddMediaSheet(
                    repository = repository,
                    mediaIds = listOf(item.id),
                    close = { chromeState = chromeState.closeSheet() },
                )
                ViewerSheet.INFORMATION -> MediaInformationContent(
                    media = item,
                    modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
                )
                null -> Unit
            }
        }
    }

    if (confirmTrash) {
        MomentoAlertDialog(
            onDismissRequest = { if (!trashing) confirmTrash = false },
            title = "Move to Trash?",
            text = { Text(item.originalFilename) },
            confirmLabel = "Move",
            confirmDestructive = true,
            confirmEnabled = !trashing,
            confirm = { scope.launch { trashCurrent() } },
            dismissLabel = "Cancel",
            dismissEnabled = !trashing,
            dismiss = { confirmTrash = false },
        )
    }

    error?.let { message ->
        MomentoAlertDialog(
            onDismissRequest = { error = null },
            title = "Media action unavailable",
            text = { Text(message) },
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
private fun ViewerMedia(
    media: Media,
    repository: MomentoRepository,
    active: Boolean,
    toggleChrome: () -> Unit,
    zoomChanged: (Boolean) -> Unit,
    playerChanged: (Long, ExoPlayer?) -> Unit,
    modifier: Modifier,
) {
    if (media.mediaType == "video") {
        LaunchedEffect(media.id, active) { if (active) zoomChanged(false) }
        VideoViewer(media, repository, active, toggleChrome, playerChanged, modifier)
        return
    }

    var scale by remember(media.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(media.id) { mutableStateOf(Offset.Zero) }
    var viewportSize by remember(media.id) { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(media.id, active) {
        if (!active) {
            scale = 1f
            panOffset = Offset.Zero
            zoomChanged(false)
        }
    }
    DisposableEffect(media.id) { onDispose { zoomChanged(false) } }
    io.github.yzard.momento.core.ui.ProgressiveMomentoImage(
        media=media,repository=repository,trashed=false,tiny=false,viewer=true,focused=active,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .viewerChromeToggle(toggleChrome)
            .onSizeChanged { viewportSize = it }
            .pointerInput(media.id) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var event: PointerEvent
                    do {
                        event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || scale > 1f) {
                            val nextScale = if (pointerCount >= 2) {
                                (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            } else {
                                scale
                            }
                            panOffset = if (nextScale <= 1f) {
                                Offset.Zero
                            } else {
                                boundedViewerPan(panOffset + event.calculatePan(), viewportSize, nextScale)
                            }
                            scale = nextScale
                            zoomChanged(scale > 1.01f)
                            event.changes.forEach { it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer(
                scaleX = scale,
                scaleY = scale,
                translationX = panOffset.x,
                translationY = panOffset.y,
            ),
    )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoViewer(
    media: Media,
    repository: MomentoRepository,
    active: Boolean,
    toggleChrome: () -> Unit,
    playerChanged: (Long, ExoPlayer?) -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    if (!active) {
        MediaThumbnail(
            media = media,
            repository = repository,
            trashed = false,
            tiny = false,
            modifier = modifier,
        )
        return
    }
    val url by produceState<String?>(null, media.id) { value = repository.previewUrl(media.id) }
    val currentUrl = url
    if (currentUrl == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.onBackground)
        }
        return
    }
    val player = remember(currentUrl,media.assetVersion) {
        val dataSourceFactory = OkHttpDataSource.Factory(repository.authenticatedHttpClient())
        MediaAssetRef(currentUrl,media.id,media.assetVersion,MediaRep.preview,CacheSubject.media).unitHeader?.let {
            dataSourceFactory.setDefaultRequestProperties(mapOf(MediaAssetRef.HEADER to it))
        }
        createViewerVideoPlayer(context, dataSourceFactory, viewerDurationHintMs(media.durationSeconds))
            .apply {
                setMediaItem(PlayerMediaItem.fromUri(currentUrl))
                prepare()
            }
    }
    var playbackError by remember(player) { mutableStateOf<String?>(null) }
    VideoScreenAwake(player = player, active = active)
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                playbackError = "This video could not be played."
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    DisposableEffect(player, lifecycleOwner) {
        var resumeOnStart = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    resumeOnStart = player.playWhenReady
                    player.pause()
                }
                Lifecycle.Event.ON_START -> {
                    if (resumeOnStart) player.play()
                    resumeOnStart = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }
    DisposableEffect(player, active) {
        if (active) {
            playerChanged(media.id, player)
        } else {
            player.pause()
        }
        onDispose {
            if (active) {
                player.pause()
                playerChanged(media.id, null)
            }
        }
    }
    Box(modifier) {
        AndroidView(
            factory = { playerContext ->
                PlayerView(playerContext).apply {
                    this.player = player
                    useController = false
                    setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize(),
        )
        Box(Modifier.fillMaxSize().viewerChromeToggle(toggleChrome))
        playbackError?.let { message ->
            Surface(
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
                color = Color(0xE6242824),
                contentColor = Color.White,
                shape = RoundedCornerShape(18.dp),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(message, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        playbackError = null
                        player.prepare()
                        player.play()
                    }) { Text("Try again", color = Color.White) }
                }
            }
        }
    }
}

@Composable
private fun ViewerTopControls(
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
    val floatingColors = momentoFloatingControlColors()
    fun dismissMenu() { menuOpen = false; interactionChanged(false) }
    Row(
        modifier
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        MomentoFloatingButton(modifier = Modifier, onClick = close) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Close media viewer")
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .height(momentoFloatingControlHeight)
                    .clickable(onClick = information)
                    .padding(horizontal = 18.dp),
            ) {
                Text(place ?: timestamp.date, style = MaterialTheme.typography.titleMedium,
                    color = floatingColors.content, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val subtitle = if (place == null) timestamp.time else "${timestamp.date}  ${timestamp.time}"
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.labelSmall,
                        color = floatingColors.secondaryContent,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box {
            MomentoFloatingButton(modifier = Modifier, onClick = { menuOpen = true; interactionChanged(true) }) {
                Icon(Icons.Default.MoreHoriz, "More media actions")
            }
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
private fun ViewerBottomControls(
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
    val floatingColors = momentoFloatingControlColors(darkTheme = true)
    Column(
        modifier = modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (player != null) {
            VideoPlaybackControls(
                player = player,
                userInteracted = userInteracted,
                interactionChanged = interactionChanged,
                modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            )
        }
        ViewerFilmstrip(
            media = media,
            currentIndex = currentIndex,
            repository = repository,
            navigate = navigate,
            interactionChanged = interactionChanged,
            modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
        )
        Box(Modifier.fillMaxWidth().height(momentoFloatingControlHeight)) {
            MomentoFloatingButton(
                modifier = Modifier.align(Alignment.CenterStart),
                onClick = { userInteracted(); share() },
            ) {
                if (sharing) {
                    CircularProgressIndicator(
                        color = floatingColors.content,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Icon(Icons.Default.Share, "Share media")
                }
            }
            ViewerActionDock(
                albums = { userInteracted(); albums() },
                information = { userInteracted(); information() },
                modifier = Modifier.align(Alignment.Center),
            )
            MomentoFloatingButton(
                modifier = Modifier.align(Alignment.CenterEnd),
                onClick = { userInteracted(); trash() },
            ) { Icon(Icons.Default.Delete, "Move media to Trash") }
        }
    }
}

@Composable
internal fun ViewerActionDock(albums: () -> Unit, information: () -> Unit, modifier: Modifier) {
    MomentoFloatingDock(modifier) {
        IconButton(onClick = albums) { Icon(Icons.Default.AddPhotoAlternate, "Add to album") }
        IconButton(onClick = information) { Icon(Icons.Default.Info, "Information") }
    }
}

@Composable
private fun ViewerFilmstrip(
    media: List<Media>,
    currentIndex: Int,
    repository: MomentoRepository,
    navigate: (Int) -> Unit,
    interactionChanged: (Boolean) -> Unit,
    modifier: Modifier,
) {
    val floatingColors = momentoFloatingControlColors(darkTheme = true)
    val listState = rememberLazyListState()
    val latestCurrentIndex by rememberUpdatedState(currentIndex)
    val latestNavigate by rememberUpdatedState(navigate)
    LaunchedEffect(currentIndex) {
        if (!listState.isScrollInProgress) listState.animateScrollToItem(currentIndex)
    }
    LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                interactionChanged(scrolling)
                if (scrolling) return@collect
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

    MomentoGlassSurface(
        modifier = modifier.height(60.dp),
        shape = RoundedCornerShape(momentoLargeRadius),
        material = MomentoGlassMaterial.CHROME,
        fillOverride = null,
        elevated = true,
        backdrop = LocalMomentoBackdrop.current,
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(vertical = 4.dp)) {
            val thumbnailSize = 32.dp
            val centeredPadding = ((maxWidth - thumbnailSize) / 2).coerceAtLeast(0.dp)
            val edgeVisibility = filmstripEdgeVisibility(
                canScrollBackward = listState.canScrollBackward,
                canScrollForward = listState.canScrollForward,
            )
            LazyRow(
                state = listState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = centeredPadding),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                    .drawWithContent {
                        drawContent()
                        if (edgeVisibility.left || edgeVisibility.right) {
                            val fadePx = 36.dp.toPx()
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
                    MediaThumbnail(
                        media = item,
                        repository = repository,
                        trashed = false,
                        tiny = true,
                        modifier = Modifier
                            .width(thumbnailSize).height(44.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .border(
                                width = if (index == currentIndex) 2.dp else 0.dp,
                                color = floatingColors.content,
                                shape = RoundedCornerShape(4.dp),
                            )
                            .clickable { navigate(index) },
                    )
                }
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
    val floatingColors = momentoFloatingControlColors(darkTheme = true)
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

    MomentoGlassSurface(
        modifier = modifier.padding(horizontal = 12.dp),
        shape = RoundedCornerShape(momentoLargeRadius),
        material = MomentoGlassMaterial.CHROME,
        fillOverride = null,
        elevated = true,
        backdrop = LocalMomentoBackdrop.current,
    ) {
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
                style = MaterialTheme.typography.labelSmall,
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

private fun Modifier.viewerChromeToggle(toggle: () -> Unit): Modifier = pointerInput(toggle) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var maxPointerCount = 1
        var movedBeyondTouchSlop = false
        var event: PointerEvent
        do {
            event = awaitPointerEvent(PointerEventPass.Initial)
            maxPointerCount = maxOf(maxPointerCount, event.changes.count { it.pressed })
            movedBeyondTouchSlop = movedBeyondTouchSlop || event.changes.any { change ->
                (change.position - down.position).getDistance() > viewConfiguration.touchSlop
            }
        } while (event.changes.any { it.pressed })
        if (shouldToggleViewerChrome(maxPointerCount, movedBeyondTouchSlop)) toggle()
    }
}

@Composable
private fun ResizableMediaInformationPane(
    media: Media,
    width: Dp,
    minimumWidth: Dp,
    resize: (Float) -> Unit,
    interactionChanged: (Boolean) -> Unit,
    dismiss: () -> Unit,
) {
    val density = LocalDensity.current
    val latestResize by rememberUpdatedState(resize)
    val latestInteractionChanged by rememberUpdatedState(interactionChanged)
    val latestWidth by rememberUpdatedState(width)
    val latestDismiss by rememberUpdatedState(dismiss)
    val swipeToDismissModifier = Modifier.pointerInput(density) {
        var rightwardDragDp = 0f
        detectHorizontalDragGestures(
            onDragStart = {
                rightwardDragDp = 0f
                latestInteractionChanged(true)
            },
            onDragEnd = {
                latestInteractionChanged(false)
                if (rightwardDragDp >= 56f) latestDismiss()
                rightwardDragDp = 0f
            },
            onDragCancel = {
                rightwardDragDp = 0f
                latestInteractionChanged(false)
            },
            onHorizontalDrag = { change, dragAmountPx ->
                change.consume()
                val dragAmountDp = dragAmountPx / density.density
                rightwardDragDp = if (dragAmountDp > 0f) rightwardDragDp + dragAmountDp else 0f
            },
        )
    }
    Surface(
        modifier = Modifier.width(width).fillMaxHeight(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Row(Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .fillMaxHeight()
                    .pointerInput(density, minimumWidth) {
                        var rightwardDragDp = 0f
                        detectHorizontalDragGestures(
                            onDragStart = {
                                rightwardDragDp = 0f
                                latestInteractionChanged(true)
                            },
                            onDragEnd = {
                                latestInteractionChanged(false)
                                if (
                                    shouldDismissViewerInformationPane(
                                        currentWidthDp = latestWidth.value,
                                        minimumWidthDp = minimumWidth.value,
                                        rightwardDragDp = rightwardDragDp,
                                    )
                                ) {
                                    latestDismiss()
                                }
                                rightwardDragDp = 0f
                            },
                            onDragCancel = {
                                rightwardDragDp = 0f
                                latestInteractionChanged(false)
                            },
                            onHorizontalDrag = { change, dragAmountPx ->
                                change.consume()
                                val dragAmountDp = dragAmountPx / density.density
                                if (dragAmountDp < 0f) {
                                    rightwardDragDp = 0f
                                } else if (latestWidth <= minimumWidth + 0.5.dp) {
                                    rightwardDragDp += dragAmountDp
                                }
                                latestResize(dragAmountDp)
                            },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(52.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)),
                )
            }
            MediaInformationContent(
                media = media,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(swipeToDismissModifier)
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            )
        }
    }
}

@Composable
private fun MediaInformationContent(
    media: Media,
    modifier: Modifier,
) {
    val rows = remember(media) { mediaMetadataRows(media) }
    LazyColumn(modifier) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Information",
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        }
        items(rows) { (label, value) ->
            ListItem(
                overlineContent = { Text(label) },
                headlineContent = { Text(value) },
            )
            HorizontalDivider()
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

private fun parseMediaDateTime(value: String): LocalDateTime? {
    try {
        return OffsetDateTime.parse(value).atZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime()
    } catch (_: DateTimeException) {
    }
    try {
        return Instant.parse(value).atZone(ZoneId.systemDefault()).toLocalDateTime()
    } catch (_: DateTimeException) {
    }
    try {
        return LocalDateTime.parse(value, DateTimeFormatter.ISO_LOCAL_DATE_TIME)
    } catch (_: DateTimeException) {
        return null
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kibibytes = bytes / 1024.0
    if (kibibytes < 1024) return String.format(Locale.ENGLISH, "%.1f KiB", kibibytes)
    return String.format(Locale.ENGLISH, "%.1f MiB", kibibytes / 1024.0)
}

private fun formatDuration(seconds: Double): String {
    val totalSeconds = seconds.toLong().coerceAtLeast(0)
    return "%d:%02d".format(Locale.ENGLISH, totalSeconds / 60, totalSeconds % 60)
}

fun formatPlaybackTime(milliseconds: Long): String {
    val totalSeconds = milliseconds.coerceAtLeast(0L) / 1_000L
    val hours = totalSeconds / 3_600L
    val minutes = totalSeconds % 3_600L / 60L
    val seconds = totalSeconds % 60L
    if (hours > 0L) return "%d:%02d:%02d".format(Locale.ENGLISH, hours, minutes, seconds)
    return "%d:%02d".format(Locale.ENGLISH, minutes, seconds)
}

private const val SHARE_CACHE_DIRECTORY = "shared_media"
private const val SHARE_CACHE_EXPIRY_MILLIS = 24L * 60 * 60 * 1_000
