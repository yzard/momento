package io.github.yzard.momento.core.ui

import android.animation.ValueAnimator
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ImageNotSupported
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import io.github.yzard.momento.core.cache.CacheSubject
import io.github.yzard.momento.core.cache.MediaAssetRef
import io.github.yzard.momento.core.cache.MediaRep
import io.github.yzard.momento.core.data.AuthenticatedMediaRepository
import io.github.yzard.momento.core.media.loading.*
import io.github.yzard.momento.core.model.Media
import kotlinx.coroutines.*
import kotlin.math.roundToInt

internal val LocalMediaOrigin = staticCompositionLocalOf<String> { error("Missing media server origin") }

@Composable
fun MomentoAsyncImage(
    model: Any?,
    repository: AuthenticatedMediaRepository,
    contentDescription: String?,
    contentScale: ContentScale,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val imageSource = remember(repository) { AuthenticatedImageSource(repository) }
    val accessibleModifier = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }
    Box(accessibleModifier) {
        SubcomposeAsyncImage(
            model = imageSource.request(
                context,
                AuthenticatedImageSpec(model, null, null, allowHardware = true),
            ),
            imageLoader = imageSource.imageLoader(context),
            contentDescription = null,
            contentScale = contentScale,
            modifier = Modifier.fillMaxSize(),
            loading = { MomentoImagePlaceholder(loading = true) },
            error = { MomentoImagePlaceholder(loading = false) },
            success = { SubcomposeAsyncImageContent() },
        )
    }
}

@Composable
private fun MomentoImagePlaceholder(loading: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Icon(
                imageVector = Icons.Outlined.ImageNotSupported,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
            )
        }
    }
}

@Composable
fun ScheduledThumbnail(
    ref: MediaAssetRef,
    repository: AuthenticatedMediaRepository,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val generation by MediaLoadSession.generation.collectAsState()
    var pixels by remember { mutableIntStateOf(0) }
    var bitmap by remember(repository, ref) { mutableStateOf<Bitmap?>(null) }
    var failed by remember(repository, ref) { mutableStateOf(false) }
    LaunchedEffect(repository, ref, pixels, generation) {
        if (pixels == 0 || bitmap != null) return@LaunchedEffect
        failed = false
        try {
            bitmap = MediaPrefetcher.load(context, repository, ref, 2, pixels)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    Box(modifier.onGloballyPositioned {
        pixels = if (it.boundsInWindow().isEmpty) 0 else maxOf(it.size.width, it.size.height)
    }) {
        if (bitmap == null) MomentoImagePlaceholder(!failed)
        else AsyncImage(
            model = bitmap,
            imageLoader = repository.authenticatedImageLoader(context),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

internal class ViewerPreviewState<T>(memory: T?) {
    var image by mutableStateOf(memory)
        private set
    var showThumbnail by mutableStateOf(false)
        private set

    suspend fun resolve(load: suspend (() -> Unit) -> T?) {
        if (image == null) image = load { showThumbnail = true }
    }
}

@Composable
fun ProgressiveMomentoImage(
    media: Media, repository: AuthenticatedMediaRepository, trashed: Boolean, tiny: Boolean,
    viewer: Boolean, focused: Boolean, contentScale: ContentScale, modifier: Modifier,
) {
    val context = LocalContext.current
    val generation by MediaLoadSession.generation.collectAsState()
    val imageLoader = remember(context, repository) { repository.authenticatedImageLoader(context) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    var pixels by remember { mutableIntStateOf(0) }
    val visible = !bounds.isEmpty
    val origin = LocalMediaOrigin.current
    val namespace = repository.cacheNamespace()
    val previewRef = remember(origin, media.id, media.assetVersion, trashed) {
        val resource = if (trashed) "trash" else "media"
        MediaAssetRef("$origin/api/v1/$resource/${media.id}/preview", media.id, media.assetVersion, MediaRep.preview, CacheSubject.media)
    }
    val thumbnailRef = remember(previewRef, tiny) {
        val isTiny = tiny && !trashed
        previewRef.copy(url = previewRef.url.removeSuffix("preview") + if (isTiny) "thumbnail/tiny" else "thumbnail",
            rep = if (isTiny) MediaRep.tiny else MediaRep.thumbnail)
    }
    var thumbnail by remember(repository, namespace, thumbnailRef) {
        mutableStateOf(MediaPrefetcher.thumbnailInMemory(thumbnailRef, namespace))
    }
    var thumbnailPixels by remember(repository, namespace, thumbnailRef) {
        mutableIntStateOf(thumbnail?.let { maxOf(it.width, it.height) } ?: 0)
    }
    val viewerPhoto = viewer && media.mediaType == "image"
    var tilePreview by remember(repository, namespace, previewRef) { mutableStateOf<Bitmap?>(null) }
    val viewerState = remember(repository, namespace, previewRef, viewerPhoto, focused) {
        ViewerPreviewState(if (viewerPhoto) MediaPrefetcher.previewInMemory(previewRef, namespace) else null)
    }
    val preview = if (viewerPhoto) viewerState.image else tilePreview
    var failed by remember(media.assetVersion, media.id) { mutableStateOf(false) }
    var previewFailed by remember(media.assetVersion, media.id, repository, trashed) { mutableStateOf(false) }


    LaunchedEffect(repository, namespace, previewRef, visible, focused, generation) {
        if (!viewerPhoto || !visible) return@LaunchedEffect
        if (viewerState.image != null) {
            MediaPrefetcher.touch(context, previewRef, namespace)
            return@LaunchedEffect
        }
        previewFailed = false
        try {
            viewerState.resolve { onMiss ->
                MediaPrefetcher.viewerPreview(context, repository, previewRef, focused, onMiss)
            }
        } catch (error: CancellationException) { throw error } catch (_: Exception) {
            previewFailed = true
        }
    }
    val allowThumbnail = !viewerPhoto || viewerState.showThumbnail || previewFailed
    LaunchedEffect(repository, namespace, previewRef, tiny, generation, pixels, visible, focused, allowThumbnail) {
        if (!visible || pixels == 0 || thumbnail != null && (tiny || thumbnailPixels >= pixels)) return@LaunchedEffect
        failed = false
        if (!allowThumbnail) return@LaunchedEffect
        try {
            val priority = if (focused) 1 else if (viewer) 3 else 2
            thumbnail = MediaPrefetcher.load(context, repository, thumbnailRef, priority, pixels)
            thumbnailPixels = pixels
        } catch (error: CancellationException) { throw error } catch (_: Exception) { failed = true }
    }
    LaunchedEffect(media.assetVersion, media.id, bounds, generation, thumbnail, viewer) {
        if (!visible || viewer || tiny || thumbnail == null || preview != null) return@LaunchedEffect
        if (!UpgradePolicy.eligible(media.mediaType == "image", pixels, MediaLoadSession.thumbnailSize, UpgradePolicy.metered(context))) return@LaunchedEffect
        delay(300)
        try { tilePreview = MediaPrefetcher.load(context, repository, previewRef, 5, pixels) } catch (error: CancellationException) { throw error } catch (_: Exception) { /* Keep the displayed thumbnail. */ }
    }
    Box(modifier.onGloballyPositioned {
        pixels = maxOf(it.size.width, it.size.height)
        bounds = it.boundsInWindow()
    }) {
        if (viewer && contentScale == ContentScale.Fit) {
            ViewerImageLayers(media, thumbnail.takeIf { allowThumbnail }, preview, failed, previewFailed)
        } else {
            if (thumbnail == null && preview == null) MomentoImagePlaceholder(!failed)
            thumbnail?.let {
                Image(bitmap = remember(it) { it.asImageBitmap() }, contentDescription = media.originalFilename,
                    contentScale = contentScale, modifier = Modifier.fillMaxSize())
            }
            preview?.let {
                AsyncImage(model = it, imageLoader = imageLoader, contentDescription = media.originalFilename,
                    contentScale = contentScale, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

internal fun viewerImageAspect(preview: IntSize?, width: Int?, height: Int?): Float? {
    if (preview != null && preview.width > 0 && preview.height > 0) {
        return preview.width.toFloat() / preview.height
    }
    if (width == null || height == null || width <= 0 || height <= 0) return null
    return width.toFloat() / height
}

internal fun viewerFitSize(viewport: IntSize, aspect: Float): IntSize {
    val width = minOf(viewport.width.toFloat(), viewport.height * aspect)
    val height = minOf(viewport.height.toFloat(), viewport.width / aspect)
    return IntSize(width.roundToInt(), height.roundToInt())
}

@Composable
private fun ViewerImageLayers(
    media: Media,
    thumbnail: Bitmap?,
    preview: Bitmap?,
    thumbnailFailed: Boolean,
    previewFailed: Boolean,
) {
    val aspect = viewerImageAspect(preview?.let { IntSize(it.width, it.height) }, media.width, media.height)
    if (aspect == null || (thumbnail == null && preview == null)) {
        MomentoImagePlaceholder(loading = !(previewFailed && (aspect == null || thumbnailFailed)))
        return
    }
    // Keep only the thumbnail that was already visible when this preview arrived.
    val previous = remember(preview) {
        thumbnail.takeIf { viewerImageAspect(null, media.width, media.height) != null }
    }
    val placeholder = if (preview == null) thumbnail else previous
    var painted by remember(preview) { mutableStateOf(false) }
    val opacity = remember(preview) { Animatable(1f) }
    val reduceMotion = !ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(painted, reduceMotion) {
        if (painted && previous != null && !reduceMotion) opacity.animateTo(0f, tween(150))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(Modifier.layout { measurable, constraints ->
            val size = viewerFitSize(IntSize(constraints.maxWidth, constraints.maxHeight), aspect)
            val layers = measurable.measure(Constraints.fixed(size.width, size.height))
            layout(size.width, size.height) { layers.place(0, 0) }
        }.clipToBounds()) {
            if (preview != null) {
                Image(
                    bitmap = preview.asImageBitmap(),
                    contentDescription = media.originalFilename,
                    modifier = Modifier.fillMaxSize().drawWithContent {
                        drawContent()
                        if (!painted) painted = true
                    },
                    contentScale = ContentScale.Fit,
                )
            }
            if (placeholder != null && opacity.value > 0f && !(reduceMotion && preview != null)) {
                Image(
                    bitmap = placeholder.asImageBitmap(),
                    contentDescription = if (preview == null) media.originalFilename else null,
                    modifier = Modifier.fillMaxSize().testTag("viewerPlaceholder"),
                    contentScale = ContentScale.Crop,
                    alpha = opacity.value,
                )
            }
        }
    }
}
