package io.github.yzard.momento.feature.map

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.SideEffect
import io.github.yzard.momento.app.designsystem.momentoFloatingBottomSideClearance
import io.github.yzard.momento.app.designsystem.momentoFloatingInset
import io.github.yzard.momento.app.designsystem.MomentoFloatingSize
import io.github.yzard.momento.app.designsystem.MomentoFloatingBottomCorner
import io.github.yzard.momento.app.designsystem.momentoFloatingEdgeInset
import io.github.yzard.momento.core.cache.CacheSubject
import io.github.yzard.momento.core.cache.MediaAssetRef
import io.github.yzard.momento.core.cache.MediaRep
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.withClip
import androidx.core.content.edit
import androidx.core.view.doOnLayout
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.yzard.momento.BuildConfig
import io.github.yzard.momento.core.data.MomentoRepository
import io.github.yzard.momento.app.designsystem.LocalMomentoBackdrop
import io.github.yzard.momento.app.designsystem.MomentoPageHeaderStyle
import io.github.yzard.momento.app.designsystem.MomentoPageScaffold
import io.github.yzard.momento.app.designsystem.momentoBackdropSource
import io.github.yzard.momento.app.designsystem.rememberMomentoBackdrop
import io.github.yzard.momento.app.navigation.LibraryChange
import io.github.yzard.momento.core.model.BoundingBox
import io.github.yzard.momento.core.model.MapCluster
import io.github.yzard.momento.core.model.Media
import io.github.yzard.momento.core.media.loading.MediaPrefetcher
import kotlinx.coroutines.flow.drop
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.serialization.SerializationException
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.Marker
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.roundToInt

fun initializeOpenStreetMap(context: Context) {
    val baseDirectory = File(context.cacheDir, "osmdroid")
    val tileDirectory = File(baseDirectory, "tiles")
    baseDirectory.mkdirs()
    tileDirectory.mkdirs()

    Configuration.getInstance().apply {
        load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        userAgentValue = "${context.packageName}/${BuildConfig.VERSION_NAME}"
        osmdroidBasePath = baseDirectory
        osmdroidTileCache = tileDirectory
    }
}

fun visibleMapBounds(north: Double, south: Double, east: Double, west: Double): BoundingBox? {
    val coordinates = listOf(north, south, east, west)
    if (coordinates.any { !it.isFinite() }) return null
    if (north !in -90.0..90.0 || south !in -90.0..90.0 || north <= south) return null
    if (east !in -180.0..180.0 || west !in -180.0..180.0) return null
    return BoundingBox(north, south, east, west)
}

fun mapViewport(
    north: Double,
    south: Double,
    east: Double,
    west: Double,
    zoom: Int,
): MapViewport? {
    val bounds = visibleMapBounds(north, south, east, west) ?: return null
    return MapViewport(bounds, zoom)
}

private data class MapClusterSelection(
    val cluster: MapCluster,
    val bounds: BoundingBox,
    val viewportRequest: MapViewportRequest,
)

data class MapViewport(
    val bounds: BoundingBox,
    val zoom: Int,
)

data class MapViewportRequest(
    val generation: Long,
    val viewport: MapViewport,
)

class MapViewportRequestTracker {
    private val latestGeneration = AtomicLong(0)

    fun createRequest(viewport: MapViewport): MapViewportRequest =
        MapViewportRequest(latestGeneration.incrementAndGet(), viewport)

    fun isCurrent(request: MapViewportRequest): Boolean =
        request.generation == latestGeneration.get()
}

fun <T> removedMapMarkerIds(currentIds: Set<T>, incomingIds: Set<T>): Set<T> =
    currentIds - incomingIds

fun mapClusterThumbnailChanged(existing: MapCluster?, incoming: MapCluster): Boolean =
    existing == null ||
        existing.representativeId != incoming.representativeId || existing.representativeAssetVersion != incoming.representativeAssetVersion

data class MapPosition(
    val latitude: Double,
    val longitude: Double,
    val zoom: Int,
)

fun parseMapPosition(serializedPosition: String?): MapPosition? {
    val fields = serializedPosition?.split(',')
    if (fields?.size != 3) return null
    val latitude = fields[0].toDoubleOrNull() ?: return null
    val longitude = fields[1].toDoubleOrNull() ?: return null
    val zoom = fields[2].toIntOrNull() ?: return null
    if (!latitude.isFinite() || latitude !in -90.0..90.0) return null
    if (!longitude.isFinite() || longitude !in -180.0..180.0) return null
    if (zoom !in MINIMUM_MAP_ZOOM..MAXIMUM_MAP_ZOOM) return null
    return MapPosition(latitude, longitude, zoom)
}

fun serializeMapPosition(position: MapPosition): String =
    "${position.latitude},${position.longitude},${position.zoom}"

fun normalizedMapZoom(zoom: Double): Int? {
    if (!zoom.isFinite()) return null
    return zoom.roundToInt().coerceIn(MINIMUM_MAP_ZOOM, MAXIMUM_MAP_ZOOM)
}

fun representativeMediaIndex(media: List<Media>, representativeId: Long): Int {
    val index = media.indexOfFirst { candidate -> candidate.id == representativeId }
    return index.coerceAtLeast(0)
}

private data class RenderedMapCluster(
    val cluster: MapCluster,
    val marker: Marker,
    val thumbnail: Bitmap?,
    val librarySequence: Int?,
)

internal fun mapAttributionOffsetPx(density: Float, safeRightPx: Int, safeBottomPx: Int) = IntOffset(
    safeRightPx + (momentoFloatingBottomSideClearance.value * density).roundToInt(),
    safeBottomPx + ((momentoFloatingInset + MomentoFloatingSize.LARGE.height / 2 - 4.dp).value * density).roundToInt(),
)

private data class OwnedMapView(
    val attribution: CopyrightOverlay,
    val view: MapView,
    val listener: MapListener,
)

@OptIn(FlowPreview::class)
@Composable
fun NativeMapScreen(
    repository: MomentoRepository,
    libraryChange: LibraryChange?,
    showMedia: (List<Media>, Int) -> Unit,
) {
    var error by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val store = remember(context) { io.github.yzard.momento.core.cache.MediaCacheStore.get(context) }
    val tiles = remember(repository,store,scope,repository.cacheNamespace()) {
        MapTileRepository(scope,{store.disk},repository::mapNamespace,repository::mapVersion,repository::mapClusters,store::online)
    }
    DisposableEffect(tiles) { onDispose { tiles.close() } }
    val viewportRequests = remember { Channel<MapViewportRequest>(Channel.CONFLATED) }
    val viewportRequestTracker = remember { MapViewportRequestTracker() }
    val clusterSelections = remember { Channel<MapClusterSelection>(Channel.CONFLATED) }
    val currentShowMedia by rememberUpdatedState(showMedia)
    val lifecycleOwner = LocalLifecycleOwner.current

    fun requestViewport(viewport: MapViewport) {
        viewportRequests.trySend(viewportRequestTracker.createRequest(viewport))
    }

    val moved=remember { mutableStateOf(false) }
    val ownedMapView = remember(context) {
        val savedPosition = loadMapPosition(context) ?: DEFAULT_MAP_POSITION
        val attribution = CopyrightOverlay(context).apply { setAlignRight(true); setAlignBottom(true) }
        val view = MapView(context).apply {
            setOnTouchListener { _,event -> if(event.actionMasked==android.view.MotionEvent.ACTION_MOVE)moved.value=true;false }
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            isVerticalMapRepetitionEnabled = false
            setScrollableAreaLimitLatitude(
                MapView.getTileSystem().maxLatitude,
                MapView.getTileSystem().minLatitude,
                0,
            )
            minZoomLevel = MINIMUM_MAP_ZOOM.toDouble()
            maxZoomLevel = MAXIMUM_MAP_ZOOM.toDouble()
            controller.setZoom(savedPosition.zoom.toDouble())
            controller.setCenter(GeoPoint(savedPosition.latitude, savedPosition.longitude))
            overlays.add(attribution)
        }
        val listener = object : MapListener {
            override fun onScroll(event: ScrollEvent): Boolean {
                view.viewport()?.let(::requestViewport)
                return false
            }

            override fun onZoom(event: ZoomEvent): Boolean {
                view.viewport()?.let(::requestViewport)
                return false
            }
        }
        view.addMapListener(listener)
        view.doOnLayout { view.viewport()?.let(::requestViewport) }
        OwnedMapView(attribution, view, listener)
    }
    val mapView = ownedMapView.view
    val density = LocalDensity.current
    val safe = WindowInsets.safeDrawing
    val offset = mapAttributionOffsetPx(density.density, safe.getRight(density, LayoutDirection.Ltr), safe.getBottom(density))
    SideEffect {
        ownedMapView.attribution.setOffset(offset.x, offset.y)
        mapView.invalidate()
    }
    val renderedClusters = remember(mapView) { mutableMapOf<Long, RenderedMapCluster>() }

    LaunchedEffect(mapView) {
        repeat(INITIAL_VIEWPORT_RETRIES) {
            val viewport = mapView.viewport()
            if (viewport != null) {
                viewportRequests.send(viewportRequestTracker.createRequest(viewport))
                return@LaunchedEffect
            }
            delay(INITIAL_VIEWPORT_RETRY_DELAY_MS)
        }
    }

    suspend fun checkVersion(throttled: Boolean) {
        try {
            if (tiles.check(throttled)) mapView.viewport()?.let(::requestViewport)
        } catch (_: IOException) { /* The last adopted tiles remain available offline. */ }
        catch (_: HttpException) { /* Retry the version on the next trigger. */ }
        catch (_: SerializationException) { error = "The server returned an invalid map version" }
    }
    var lastLibrarySequence by remember(tiles) { mutableStateOf(libraryChange?.sequence) }
    LaunchedEffect(tiles,libraryChange?.sequence) {
        if (lastLibrarySequence != libraryChange?.sequence) {
            lastLibrarySequence = libraryChange?.sequence
            checkVersion(false)
        }
    }
    LaunchedEffect(tiles) {
        io.github.yzard.momento.core.cache.MediaCacheInterceptor.mutationSequence.drop(1).collect { checkVersion(false) }
    }
    LaunchedEffect(tiles,mapView) { tiles.adoptedVersion.collect { mapView.viewport()?.let(::requestViewport) } }
    LaunchedEffect(tiles,lifecycleOwner) {
        tiles.firstRead.await()
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            checkVersion(true)
            while (true) { delay(300_000); checkVersion(false) }
        }
    }
    val currentLibraryChange by rememberUpdatedState(libraryChange)
    LaunchedEffect(tiles, mapView) {
        viewportRequests.receiveAsFlow().debounce(VIEWPORT_DEBOUNCE_MS).collectLatest { request ->
            val viewport = request.viewport
            mapView.position()?.let { position -> saveMapPosition(context, position) }
            try {
                tiles.load(viewport.bounds, MapTileGrid.clusterZoom(viewport.zoom)) render@{ clusters ->
                    if (!viewportRequestTracker.isCurrent(request)) return@render

                    val incomingClusters = clusters.associateBy { cluster -> cluster.representativeId }
                    val clustersNeedingThumbnails = clusters.filter { cluster ->
                        renderedClusters[cluster.representativeId].let { existing ->
                            mapClusterThumbnailChanged(existing?.cluster, cluster) ||
                                existing?.thumbnail == null || existing.librarySequence != currentLibraryChange?.sequence
                        }
                    }
                    val loadedThumbnails = mutableMapOf<Long, Bitmap?>()
                    clustersNeedingThumbnails.chunked(THUMBNAIL_LOAD_BATCH_SIZE).forEach { clusterBatch ->
                        val loadedBatch = coroutineScope {
                            clusterBatch.map { cluster ->
                                async {
                                    cluster.representativeId to loadClusterThumbnail(
                                        context,
                                        repository,
                                        tiny = true,
                                        representativeId = cluster.representativeId,
                                        version = cluster.representativeAssetVersion,
                                    )
                                }
                            }.awaitAll()
                        }
                        if (!viewportRequestTracker.isCurrent(request)) return@render
                        loadedThumbnails.putAll(loadedBatch)
                    }

                    // Commit the new viewport only after its marker visuals are ready. A cancelled
                    // zoom request therefore leaves the previous complete marker set on screen.
                    if (!viewportRequestTracker.isCurrent(request)) return@render
                    removedMapMarkerIds(renderedClusters.keys, incomingClusters.keys).forEach { representativeId ->
                        renderedClusters.remove(representativeId)?.let { renderedCluster ->
                            mapView.overlays.remove(renderedCluster.marker)
                        }
                    }

                    incomingClusters.forEach { (representativeId, cluster) ->
                        val existing = renderedClusters[representativeId]
                        val marker = existing?.marker ?: Marker(mapView).also { newMarker ->
                            newMarker.setAnchor(CLUSTER_MARKER_ANCHOR_X, CLUSTER_MARKER_ANCHOR_Y)
                            mapView.overlays.add(newMarker)
                        }
                        val thumbnail = loadedThumbnails[representativeId] ?: existing?.thumbnail
                        marker.position = GeoPoint(cluster.lat, cluster.lng)
                        marker.title = "${cluster.count} photos"
                        if (existing == null || thumbnail !== existing.thumbnail) {
                            marker.icon = clusterMarkerDrawable(context, thumbnail, cluster.count)
                        } else if (existing.cluster.count != cluster.count) {
                            (marker.icon as ClusterMarkerDrawable).updateCount(cluster.count)
                        }
                        marker.setOnMarkerClickListener { _, _ ->
                            if (!viewportRequestTracker.isCurrent(request)) return@setOnMarkerClickListener true
                            clusterSelections.trySend(
                                MapClusterSelection(
                                    cluster = cluster,
                                    bounds = viewport.bounds,
                                    viewportRequest = request,
                                ),
                            )
                            true
                        }
                        val renderedCluster = RenderedMapCluster(cluster, marker, thumbnail, currentLibraryChange?.sequence)
                        renderedClusters[representativeId] = renderedCluster
                    }
                    mapView.invalidate()
                    error = null
                }
            } catch (_: IOException) {
                error = "Could not load map photos"
            } catch (_: HttpException) {
                error = "Could not load map photos"
            } catch (_: SerializationException) {
                error = "The server returned invalid map data"
            }
        }
    }

    LaunchedEffect(repository) {
        var selectedRepresentative: Long? = null
        clusterSelections.receiveAsFlow().collectLatest { selection -> coroutineScope {
            try {
                val representative = selection.cluster.representativeId
                if (selectedRepresentative != representative) {
                    selectedRepresentative?.let(renderedClusters::get)?.let { previous ->
                        previous.marker.icon = clusterMarkerDrawable(context, previous.thumbnail, previous.cluster.count)
                        mapView.invalidate()
                    }
                    selectedRepresentative = representative
                }
                launch {
                    val normal = loadClusterThumbnail(context, repository, false, representative, selection.cluster.representativeAssetVersion) ?: return@launch
                    val rendered = renderedClusters[representative] ?: return@launch
                    if (viewportRequestTracker.isCurrent(selection.viewportRequest)) {
                        rendered.marker.icon = clusterMarkerDrawable(context, normal, rendered.cluster.count)
                        mapView.invalidate()
                    }
                }
                val media = repository.mapMedia(selection.bounds, clusterPrefixes(selection.cluster.id))
                if (!viewportRequestTracker.isCurrent(selection.viewportRequest)) return@coroutineScope
                if (media.isNotEmpty()) {
                    currentShowMedia(media, representativeMediaIndex(media, selection.cluster.representativeId))
                }
                error = null
            } catch (_: IOException) {
                error = "Could not load photos from this area"
            } catch (_: HttpException) {
                error = "Could not load photos from this area"
            } catch (_: SerializationException) {
                error = "The server returned invalid map data"
            }
        } }
    }

    MomentoPageScaffold(
        onPullRefresh = null,
        title = "Map",
        subtitle = null,
        titleAction = null,
        backContentDescription = null,
        onBack = null,
        trailingContent = null,
        headerStyle = MomentoPageHeaderStyle.BARE_TITLE,
        reserveBottomControls = true,
        edgeToEdgeContent = false,
        bottomContent = null,
        modifier = Modifier,
    ) { contentPadding ->
        val mapBackdrop = rememberMomentoBackdrop()
        AndroidView(
            modifier = Modifier.fillMaxSize().testTag("map-view").momentoBackdropSource(mapBackdrop),
            factory = { mapView },
            onRelease = { releasedView ->
                releasedView.removeMapListener(ownedMapView.listener)
                releasedView.overlays.clear()
                releasedView.onDetach()
            },
        )

        CompositionLocalProvider(LocalMomentoBackdrop provides mapBackdrop) {
            MomentoFloatingBottomCorner(Alignment.BottomEnd, Modifier) {
                CurrentLocation(mapView, moved)
            }
        }

        error?.let { message ->
            Surface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = contentPadding.calculateTopPadding(), start = 12.dp, end = 12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.large,
                shadowElevation = 4.dp,
            ) {
                TextButton(onClick = { error = null; mapView.viewport()?.let(::requestViewport) }) {
                    Text("$message. Retry")
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            mapView.onResume()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
        }
    }
}

private fun MapView.viewport(): MapViewport? {
    val box = boundingBox
    val zoom = normalizedMapZoom(zoomLevelDouble) ?: return null
    return mapViewport(box.latNorth, box.latSouth, box.lonEast, box.lonWest, zoom)
}

private fun MapView.position(): MapPosition? {
    val center = mapCenter
    val zoom = normalizedMapZoom(zoomLevelDouble) ?: return null
    return parseMapPosition("${center.latitude},${center.longitude},$zoom")
}

private fun loadMapPosition(context: Context): MapPosition? =
    parseMapPosition(
        context.getSharedPreferences(MAP_PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getString(MAP_POSITION_KEY, null),
    )

private fun saveMapPosition(context: Context, position: MapPosition) {
    context.getSharedPreferences(MAP_PREFERENCES_NAME, Context.MODE_PRIVATE)
        .edit { putString(MAP_POSITION_KEY, serializeMapPosition(position)) }
}

fun clusterPrefixes(clusterId: String): List<String> = listOf(clusterId)

private suspend fun loadClusterThumbnail(
    context: Context,
    repository: MomentoRepository,
    tiny: Boolean,
    representativeId: Long,
    version: String?,
): Bitmap? {
    return try {
        MediaPrefetcher.load(context, repository, MediaAssetRef(repository.thumbnailUrl(representativeId, tiny),representativeId,version,if (tiny) MediaRep.tiny else MediaRep.thumbnail,CacheSubject.media), 2, CLUSTER_THUMBNAIL_REQUEST_PX)
    } catch (error: kotlinx.coroutines.CancellationException) {
        throw error
    } catch (_: Exception) { null }
}

private fun clusterMarkerDrawable(context: Context, thumbnail: Bitmap?, mediaCount: Long): Drawable =
    ClusterMarkerDrawable(context.resources.displayMetrics.density, thumbnail, mediaCount)

private class ClusterMarkerDrawable(
    private val density: Float,
    private val thumbnail: Bitmap?,
    private var mediaCount: Long,
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun updateCount(count: Long) {
        mediaCount = count
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val width = CLUSTER_MARKER_WIDTH_DP * density
        val thumbnailTop = CLUSTER_THUMBNAIL_TOP_DP * density
        val thumbnailSize = CLUSTER_THUMBNAIL_SIZE_DP * density
        val thumbnailBounds = RectF(
            bounds.left.toFloat(),
            bounds.top + thumbnailTop,
            bounds.left + thumbnailSize,
            bounds.top + thumbnailTop + thumbnailSize,
        )
        val cornerRadius = CLUSTER_THUMBNAIL_CORNER_DP * density

        paint.color = Color.rgb(241, 245, 249)
        paint.setShadowLayer(6f * density, 0f, 3f * density, Color.argb(80, 15, 23, 42))
        canvas.drawRoundRect(thumbnailBounds, cornerRadius, cornerRadius, paint)
        paint.clearShadowLayer()
        if (thumbnail != null) {
            val clip = Path().apply {
                addRoundRect(thumbnailBounds, cornerRadius, cornerRadius, Path.Direction.CW)
            }
            val source = centerCropBounds(thumbnail.width, thumbnail.height)
            canvas.withClip(clip) {
                drawBitmap(
                    thumbnail,
                    Rect(source.left, source.top, source.right, source.bottom),
                    thumbnailBounds,
                    paint,
                )
            }
        }
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f * density
        paint.color = Color.WHITE
        canvas.drawRoundRect(thumbnailBounds, cornerRadius, cornerRadius, paint)
        paint.style = Paint.Style.FILL

        if (mediaCount > 1) {
            val label = mediaCount.toString()
            paint.typeface = Typeface.DEFAULT_BOLD
            paint.textSize = 12f * density
            paint.textAlign = Paint.Align.CENTER
            val badgeHeight = 26f * density
            val badgeWidth = maxOf(badgeHeight, paint.measureText(label) + 12f * density)
            val badgeBounds = RectF(
                bounds.left + width - badgeWidth,
                bounds.top.toFloat(),
                bounds.left + width,
                bounds.top + badgeHeight,
            )
            paint.color = Color.rgb(17, 24, 39)
            canvas.drawRoundRect(badgeBounds, badgeHeight / 2, badgeHeight / 2, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f * density
            paint.color = Color.WHITE
            canvas.drawRoundRect(badgeBounds, badgeHeight / 2, badgeHeight / 2, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            val textY = badgeBounds.centerY() - (paint.ascent() + paint.descent()) / 2
            canvas.drawText(label, badgeBounds.centerX(), textY, paint)
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Android")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth(): Int = (CLUSTER_MARKER_WIDTH_DP * density).toInt()

    override fun getIntrinsicHeight(): Int = (CLUSTER_MARKER_HEIGHT_DP * density).toInt()
}

data class CropBounds(val left: Int, val top: Int, val right: Int, val bottom: Int)

fun centerCropBounds(width: Int, height: Int): CropBounds {
    require(width > 0 && height > 0) { "Image dimensions must be positive" }
    if (width == height) return CropBounds(0, 0, width, height)
    if (width > height) {
        val left = (width - height) / 2
        return CropBounds(left, 0, left + height, height)
    }
    val top = (height - width) / 2
    return CropBounds(0, top, width, top + width)
}

private const val THUMBNAIL_LOAD_BATCH_SIZE = 12
private const val MINIMUM_MAP_ZOOM = 2
private const val MAXIMUM_MAP_ZOOM = 20
private const val CLUSTER_MARKER_WIDTH_DP = 68f
private const val CLUSTER_MARKER_HEIGHT_DP = 60f
private const val CLUSTER_THUMBNAIL_SIZE_DP = 52f
private const val CLUSTER_THUMBNAIL_REQUEST_PX = 96
private const val CLUSTER_THUMBNAIL_TOP_DP = 8f
private const val CLUSTER_THUMBNAIL_CORNER_DP = 10f
private const val CLUSTER_MARKER_ANCHOR_X = 26f / CLUSTER_MARKER_WIDTH_DP
private const val CLUSTER_MARKER_ANCHOR_Y = 34f / CLUSTER_MARKER_HEIGHT_DP
private const val INITIAL_VIEWPORT_RETRIES = 20
private const val INITIAL_VIEWPORT_RETRY_DELAY_MS = 50L
private const val VIEWPORT_DEBOUNCE_MS = 250L
private const val MAP_PREFERENCES_NAME = "momento_map"
private const val MAP_POSITION_KEY = "viewport"
private val DEFAULT_MAP_POSITION = MapPosition(latitude = 20.0, longitude = 0.0, zoom = 3)
