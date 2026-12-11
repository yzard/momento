# Viewer placeholder leftover (t43u) — addendum to implement in the same 1.0.19 release

## Bug

User: "在media player里我load出大图后上下有不清晰的图，似乎是没有load出大图之前的缩略不清晰的图"

Screenshot: /home/zyin/momento_refactor/viewer_blur_bug.jpg
A portrait viewer shows a sharp landscape full image letterboxed in the middle band, with blurry, slightly offset/larger thumbnail strips visible above and below it. The system gesture bar indicates Android. Check web and iOS too.

## Confirmed Android cause (c674c05)

`ProgressiveMomentoImage` in `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt` draws both layers in a `Box`:

- thumbnail: `SubcomposeAsyncImage(..., contentScale, Modifier.fillMaxSize())`
- preview: `AsyncImage(..., contentScale, Modifier.fillMaxSize())`

In the viewer, `contentScale` is `ContentScale.Fit` (`ViewerMedia` in `ViewerScreen.kt`). Both views fill the viewport. Fit sizes each bitmap from its own intrinsic aspect. If the thumbnail’s aspect differs from the full image (cropped thumb, different generation size, orientation), the placeholder is taller/wider and peeks around the sharp preview. The thumbnail layer is never removed after the preview has painted.

Zoom/pan already wraps the whole `ProgressiveMomentoImage` with `graphicsLayer(scale, translation)`, so both layers share the transform today. Keep that (or equivalent) while the placeholder is visible.

`Media` already has `width: Int?` and `height: Int?`.

Grid tiles use `ContentScale.Crop` via `MediaThumbnail` and are not the reported bug, but do not regress them.

## Web and iOS

- Web `LightboxStage` uses a single `<img src={previewUrl ?? thumbnailUrl} className="max-h-full max-w-full object-contain">`. No stacked leftover today. Do not introduce a mismatch if you add a progressive placeholder. If a placeholder layer is added, it must follow the same rules.
- iOS `MediaPage` uses a single `Image` (`image ?? thumbnail`) with `.resizable().scaledToFit()` in the viewport frame. No stacked leftover, but a thumbnail with a different aspect can jump when the preview arrives. Apply the same metadata aspect-fit box and a short crossfade/hide once the preview has painted.

## Required fix (all clients that show a placeholder under the full image)

1. The placeholder must use exactly the same aspect-fit geometry as the full image. Size the layer (or a shared container) from the media’s real `width`/`height` metadata, centered in the viewport. Do not size from the thumbnail bitmap’s (possibly cropped) aspect. If metadata is missing, fall back to the preview’s intrinsic size once known, not the thumbnail’s.
2. Remove or fully hide the placeholder once the full image has painted, after a short crossfade (respect reduce-motion: hide immediately).
3. While the placeholder is visible, zoom/pan must apply identically to both layers (one shared transform on a common parent is fine).

## Tests

Add a feasible Compose and/or web test that the placeholder is gone after the full image loads (e.g. no thumbnail image node, or `alpha == 0` / not composed, once preview has been set). Android JVM if you can drive the composable with fake bitmaps of mismatched aspect; otherwise a focused unit/UI test. Web if the lightbox gains a placeholder layer. iOS XCTest source if the overlay is introduced or the hide path is testable.

Include this addendum in the implementation of the faces/places cache work, same commit/release (Android 1.0.19). Report t43u separately in the final report.
