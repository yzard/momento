# Viewer full-resolution loading: loader, never a blurry placeholder (t62u)

Status: design only. Baseline `main` at `cc91e02` (Android 1.0.24, API image `20261203-cc91e02`).
No code, version, build, or deploy changes are part of this document.

## 1. Request

From the user: in the mobile full-screen viewer, opening a photo whose large image is already
cached still shows a blurry low-resolution frame first and then the large image. Rotating the
device does the same thing. Wanted behavior:

1. The viewer's main image never paints the rough/blurry placeholder (thumbnail).
2. While waiting, it shows a centered loading indicator.
3. When a cached large image is available, or the download finishes, it appears immediately.
   No blur-up, no crossfade, no thumbnail first.

"Large image" here is the viewer image: the `/api/v1/{media|trash}/:id/preview` representation
(`MediaRep.preview`). The backend serves an upright, full-resolution JPEG preview or the
original (`docs/architecture/media-pipeline.md`), so a typical phone photo is 12 MP or more.

This reverses **t44u / 1.0.20 thumbnail-first on a local miss** for the full-screen viewer only.
Grid tiles, the filmstrip, map/face/place thumbnails, and the tile preview upgrade keep their
current behavior.

## 2. Findings

### 2.1 Android (Compose, Coil 2.7, `minSdk 26`)

The viewer page is `ViewerMedia` → `ProgressiveMomentoImage(viewer = true, focused = active,
contentScale = Fit)` (`feature/viewer/ViewerScreen.kt:680`). All selection logic is in
`core/ui/MomentoAsyncImage.kt` and `core/media/loading/MediaPrefetcher.kt`.

Current selection (`MomentoAsyncImage.kt:153-243`):

- `viewerState = remember(repository, namespace, previewRef, viewerPhoto, focused) {
  ViewerPreviewState(MediaPrefetcher.previewInMemory(...)) }` (line 182). A memory hit paints the
  preview on the first frame.
- Otherwise `MediaPrefetcher.viewerPreview(..., focused, onMiss)` reads the disk unit. `onMiss`
  sets `ViewerPreviewState.showThumbnail = true` (line 141-150). Unfocused pages are `localOnly`,
  so any disk miss also calls `onMiss` (`MediaPrefetcher.kt:240`).
- `allowThumbnail = !viewerPhoto || showThumbnail || previewFailed` (line 205) gates the
  thumbnail load. The thumbnail is a 400 px (`MediaLoadSession.thumbnailSize`) bitmap.
- `ViewerImageLayers` (line 257-310) draws the thumbnail with `ContentScale.Crop` in the fitted
  box. When the preview arrives it keeps the old thumbnail on top and fades it out over 150 ms
  (`tween(150)`, line 278; test tag `viewerPlaceholder`). With no image yet it draws
  `MomentoImagePlaceholder`: a full-page **`surfaceVariant` grey fill** with a 20 dp spinner.

Why a cached large image still flashes:

1. **The decoded-preview memory cache cannot hold a real preview.** `previews` is
   `LruCache(32 MiB)` sized by `allocationByteCount` (`MediaPrefetcher.kt:146`). Previews are
   decoded at full size as software ARGB_8888 (`allowHardware(false)`, no size, line 199).
   A 12 MP photo (4032×3024) is 46.5 MiB. `LruCache.put` then trims to size and evicts the new
   entry too. So `previewInMemory` **always misses** for photos of about 8 MP or more. Every
   open, every page refocus, and every rotation re-decodes from disk. During that decode the
   page shows the grey placeholder or the thumbnail.
2. **Focus change throws away a decoded preview.** `focused` is a `remember` key of
   `viewerState`. An unfocused neighbor page that already decoded its preview gets a new
   `ViewerPreviewState(null)` when the pager settles on it (memory misses per item 1). The
   sequence is preview → grey/spinner → preview.
3. **Thumbnail-first on any local miss.** If the neighbor is composed during a swipe before its
   priority-4 prefetch completes, the `localOnly` read misses. Then `onMiss` → `showThumbnail` →
   the 400 px thumbnail paints, cropped and blurry. When the page settles it becomes
   focused → state reset → thumbnail hidden → grey → preview. Assets without a version or
   namespace (`unitKey == null`) always miss, so they always go thumbnail-first. Previews larger
   than the unit cap (`budget / 8`) stream without being stored, so they also always miss.
4. **Rotation recreates the Activity.** `MainActivity` has no `configChanges`, so the viewer
   composition is rebuilt and all `remember` state is lost. Only `MediaPrefetcher`'s
   process-level caches survive. Because of item 1, nothing useful is in memory. In addition,
   `DisposableEffect(Unit) { onDispose { MediaLoadSession.begin() } }`
   (`ViewerScreen.kt:325`) cancels every queued load, including an in-flight focused preview
   download, so a cache-miss rotation restarts the download.
5. **Duplicate disk decode.** On a disk hit, the focused page (`viewerPreview`) and the
   ViewerScreen focus prefetch (`MediaPrefetcher.load(..., priority 0)`, `ViewerScreen.kt:339`)
   each call `local()` before queue de-duplication. That is two concurrent 46 MiB decodes of the
   same file, which slows down the first paint.

Latent risk found on the way, which this change also fixes: a ≥ 25 MP preview decoded at full
size exceeds the 100 MB `RecordingCanvas` bitmap limit (8000×6000×4 = 192 MB) and would crash
`Image()`.

### 2.2 iOS (SwiftUI)

`MediaViewer` → paged `TabView` → `MediaPage` (`Feature/Viewer/MediaViewer.swift:225-300`).

- `image = loadedPreview ?? (localMiss ? nil : cache.previewInMemory(previewRef))`.
- `.task(id: "\(active)-\(revision)")` calls `MediaCache.viewerPreview`. On a local miss it
  sets `localMiss = true`, and a second task loads the thumbnail. That thumbnail draws
  `scaledToFill` in the fitted frame, and the preview replaces it with
  `withAnimation(.easeOut(duration: 0.15))`.
- Inactive pages reset `localMiss = false; thumbnail = nil` and load nothing.
- **Same memory-cache defect:** `DecodedImages(budget: 32 MiB)` stores an image only if
  `cost <= budget` (`Core/Storage/MediaCache.swift:13-20, 112`). Full-size 12 MP decodes
  (`preparingForDisplay()`) are 46.5 MiB, so they are never stored. Rotation alone keeps
  `@State loadedPreview` while the page identity is stable. But whenever SwiftUI re-creates a
  page (paged `TabView` reuse, swiping back to a page, relayout during rotation), the page
  re-decodes from disk behind a `ProgressView`. A page whose local read misses shows the
  thumbnail first and then crossfades.

### 2.3 Web (`Lightbox.tsx`, mobile browsers too)

`useDisplayedMedia` (`components/viewer/Lightbox.tsx:323-366`) uses
`previewUrl = image.previewUrl ?? (aspect ? image.thumbnailUrl : undefined)` and
`objectFit: showingThumbnail ? 'cover' : 'contain'`. `useProgressiveImage`
(`hooks/useProgressiveImage.ts`) starts the thumbnail only on a focused preview miss, or as the
fallback after a preview failure. Memory and IndexedDB hits paint the preview directly (covered by
"reopens a versioned photo directly from memory and IndexedDB…"). Orientation changes do not
remount the stage. **Web therefore has the same blurry thumbnail-first frame on a cache miss,
but not the cache-hit or rotation flash.** Because requirement 1 ("never show the rough image")
is a cross-client viewer contract (t44u was specified for all three clients), web is included
as a small, separable part (§3.3). If the owner wants Android-only scope, drop §3.3 and its
tests. Nothing else depends on it.

### 2.4 Surfaces that share or do not share this path

- Android: `ProgressiveMomentoImage(viewer = true)` has one caller (`ViewerMedia`). Grid tiles
  call it with `viewer = false` (`feature/media/MediaComponents.kt:116`) and are unchanged.
- iOS: `MediaViewer` is used by Timeline, CollectionDetail (albums/places/faces), Collections,
  and the map. All go through `MediaPage`.
- Web: `Lightbox` is used by every page through `ManagedLightbox`.
- There is no shared-link or public viewer in any client. There are no live/motion photos in any
  client.

## 3. Design

Rule for the viewer's main photo, on all clients:

> Draw the decoded large image (preview) or nothing. While it is unavailable, draw only a
> centered loading indicator on the viewer's black canvas. On failure, draw an error state.
> Never draw the thumbnail, never crossfade, never draw a grey fill.

Keep the large image in memory long enough for the cache-hit, refocus, and rotation cases to
paint it on the first frame.

### 3.1 Android

**`core/ui/MomentoAsyncImage.kt`**

1. `ViewerPreviewState<T>`: delete `showThumbnail`. `resolve(load: suspend () -> T?)` has no
   miss callback.
2. In `ProgressiveMomentoImage`:
   - `viewerState = remember(repository, namespace, previewRef, viewerPhoto) { … }`. Remove
     `focused` from the keys, so a decoded preview survives the page becoming focused. The
     loader `LaunchedEffect` keeps `focused` in its keys, so a focused page still escalates from
     local-only to network.
   - Viewer preview effect: call `MediaPrefetcher.viewerPreview(context, repository, previewRef,
     focused)` (no `onMiss`).
   - The thumbnail `LaunchedEffect` returns immediately when `viewerPhoto`. Delete
     `allowThumbnail`. The `viewer && !image` case does not happen (videos use `VideoViewer`),
     so make the viewer branch condition `viewerPhoto && contentScale == ContentScale.Fit`.
     Every other case uses the unchanged tile branch.
3. Replace `ViewerImageLayers` with `ViewerPreviewImage(media: Media, preview: Bitmap?, failed:
   Boolean)`:
   - `preview != null`: keep the existing t47u geometry exactly. Use
     `viewerImageAspect(IntSize(preview.width, preview.height), media.width, media.height)`,
     `viewerFitSize`, and the existing `Modifier.layout` + `clipToBounds`, plus one
     `Image(bitmap = remember(preview) { preview.asImageBitmap() }, contentDescription =
     media.originalFilename, contentScale = ContentScale.Fit,
     modifier = Modifier.fillMaxSize().testTag("viewerImage"))`. No `alpha`, no
     `Animatable`, no `drawWithContent`/`painted`, no `ValueAnimator` check.
   - `preview == null && !failed`: `ViewerLoadingIndicator(Modifier.align(Center))` inside a
     transparent `Box(Modifier.fillMaxSize())`. The pager background stays black. **Do not use
     `MomentoImagePlaceholder`** in the viewer (it paints `surfaceVariant`).
   - `failed`: `ViewerLoadFailure()` (tokens in §3.4). No thumbnail fallback.
   - Delete the `viewerPlaceholder` tag.
4. Add `internal fun ViewerLoadingIndicator(modifier: Modifier)` to `MomentoAsyncImage.kt`
   (same module as the viewer). It is the one viewer spinner. `VideoViewer`'s loader
   (`ViewerScreen.kt:746`) switches to it, so photos and videos match.

**`core/media/loading/MediaPrefetcher.kt`**

5. Viewer decode bounds (priority 0 and 4 only; thumbnails, tiny, and priority 5 are unchanged):
   `request.size(VIEWER_PREVIEW_MAX_EDGE, VIEWER_PREVIEW_MAX_EDGE).scale(Scale.FIT)
   .precision(Precision.INEXACT).allowHardware(true)`, with
   `internal const val VIEWER_PREVIEW_MAX_EDGE = 4096`. INEXACT never upscales. A 12 MP photo
   (4032 px) decodes at its native size, so zoom detail is unchanged. Larger photos are capped at
   4096 px on the long edge: at most 64 MiB, under the 100 MB canvas limit and within the GPU
   texture limit. HARDWARE bitmaps live in graphics memory instead of the Java heap. Coil falls
   back to software on its own when hardware is not allowed.
6. Memory budget: `decodedPreviews = bitmapCache(PREVIEW_MEMORY_BYTES)` with
   `PREVIEW_MEMORY_BYTES = 160 MiB`. That fits the focused preview plus both ±1 neighbor
   previews at 12 MP (3 × 46.5 MiB).
7. Pin the focused preview, so neighbors and the ±2 idle prefetch never evict it:
   - `fun retainViewerPreview(key: String?)` stores `pinnedKey`. `previews.put` and memory
     lookups also write and read `pinned: Pair<String, Bitmap>?` when the key matches.
     `previewInMemory(ref, ns)` returns `pinned` first.
   - `reset()` clears `pinnedKey`/`pinned`.
   - All of this stays on the session main dispatcher, the existing ownership rule for this
     object.
8. Remove `onMiss` from `viewerPreview` and from the viewer use of `loadBitmap`
   (`loadAsset(key, priority, local, network)` keeps its other caller behavior with a no-op).
   Local-only (unfocused) pages return `null` on a miss and keep showing the loader.
9. De-duplicate preview disk decodes: keep
   `inflightLocal = mutableMapOf<String, Deferred<Bitmap?>>()` keyed by `loadKey` for
   `fullPreview` reads. A second `local()` for the same key awaits the first. The entry is removed
   on completion or cancellation, and the decode is cancelled only when no awaiters remain (the
   same reader-count rule as `MediaLoadQueue.load`).

**`feature/viewer/ViewerScreen.kt`**

10. In the plan `LaunchedEffect(items, settledPage, stripPixels)`: before `MediaLoadSession.begin`,
    call `MediaPrefetcher.retainViewerPreview(focusedPreviewRef?.loadKey(namespace))`, where the
    ref is the priority-0 plan entry (`null` for a video).
11. Replace `DisposableEffect(Unit) { onDispose { MediaLoadSession.begin() } }` with a version
    that checks `val activity = LocalActivity.current` (or `LocalContext` unwrapped to
    `Activity`). In `onDispose`, if `activity?.isChangingConfigurations == true` do nothing.
    Otherwise call `retainViewerPreview(null)` and then `MediaLoadSession.begin()`. A rotation
    then keeps the pinned bitmap and the in-flight focused download. The rebuilt composition's
    plan effect calls `begin(keep)` with the same keys, so nothing is lost or duplicated. The
    manifest is unchanged: no `configChanges`, because that would affect every screen.
12. The video loader uses `ViewerLoadingIndicator` (item 4). No other video change.

Result on Android:

| Case | Frame 1 | Then |
|---|---|---|
| Open, preview pinned/in memory | preview | — |
| Open, disk hit | loader | preview (one decode, no fade) |
| Open, miss | loader | preview when downloaded |
| Swipe to neighbor prefetched ±1 | preview | — |
| Swipe to neighbor still downloading | loader | preview |
| Rotate with focused preview decoded | preview (pinned survives recreation) | refit to the new viewport |
| Rotate during download | loader | preview (download not cancelled) |
| Preview fails | error state | retry on refocus or generation change (existing reset of `previewFailed`) |

### 3.2 iOS

**`Core/Storage/MediaCache.swift`**

1. `DecodedImages` becomes two instances with different rules. Thumbnails/tiny keep their own
   rules. The preview instance gets `budget: 160 * 1024 * 1024`
   (`static let previewMemoryBytes`).
2. Preview decode bound: `decodePreview(_:key:)` downsamples with
   `preparingThumbnail(of: fitted)` only when `max(pixelWidth, pixelHeight) >
   viewerPreviewMaxEdge` (`4096`), keeping the aspect. Otherwise it uses `preparingForDisplay()`.
   Cost is `bytesPerRow * height` as today. Every bounded preview then fits the budget.
3. Pin: `DecodedImages.pin(key: String?)` keeps one strong `(key, UIImage)` reference under an
   `NSLock`. `get` returns the pin first, so NSCache memory-pressure eviction cannot drop the
   focused image. `clear()` drops the pin. `MediaCache` exposes
   `nonisolated func retainViewerPreview(_ ref: MediaAssetRef?)`.
4. `viewerPreview(_:api:)` loses `onMiss` and returns `UIImage`. The `cached` flag existed only
   for the crossfade.

**`Feature/Viewer/MediaViewer.swift`, `MediaPage`**

5. Delete `@State thumbnail`, `@State localMiss`, the thumbnail `.task`, `placeholderAspect`,
   and `withAnimation`. Use `image = loadedPreview ?? model.cache?.previewInMemory(previewRef)`.
   The preview task assigns `loadedPreview = image` with `Transaction(animation: nil)`.
6. Body: `if let image, let aspect` → the existing fitted `ScrollView`/zoom block (t47u
   `ViewerImageLayout.fit` unchanged), with only `Image(uiImage:).resizable().scaledToFit()` and
   no `.transition(.opacity)`. `else if let error` → error state (§3.4). `else` → the viewer
   loader (§3.4). The image branch no longer depends on `item.width/height`, because the aspect
   comes from the decoded image.
7. `MediaViewer`: in the `.task(id: current…preview)` focus task, call
   `cache.retainViewerPreview(current.mediaType == "image" ? previewRef : nil)` before
   `prefetcher.focus`. In `.onDisappear`, call `retainViewerPreview(nil)`. Rotation does not
   trigger `onDisappear`.
8. `ViewerPrefetcher.focus` is unchanged. It already decodes previews through
   `previewImage(...)`, which now stores them because they fit the budget.

### 3.3 Web (separable; ships in the API image)

**`components/viewer/Lightbox.tsx` → `useDisplayedMedia`**

1. `variants.thumbnail = isVideo ? mediaApi.getThumbnailURL(id, 'normal') : null`. The video
   poster stays. With `thumbnail: null`, `useProgressiveImage`'s miss callback
   (`startThumbnail`) does nothing, and `expected` becomes 1, so a preview failure sets
   `state: 'error'`. No change to `useProgressiveImage.ts` is needed.
2. `previewUrl = image.previewUrl ?? undefined` (drop the thumbnail fallback).
   `isLoading = !image.previewUrl && !image.previewFailed && image.state !== 'error'`.
   Delete `showingThumbnail` and `aspect` from metadata.
3. `LightboxStage`: `aspect = decoded?.url === displayedUrl ? decoded.aspect : undefined`.
   `objectFit: 'contain'` always. Before `onLoad` the image is `100%`/`100%` with
   `object-contain`, which already letterboxes correctly (t47u). Failure keeps the existing
   "Failed to load media" text and navigation.
4. A preview miss already awaits `img.decode()` before setting `previewUrl` (focused miss path),
   so the loader stays until the decoded image paints in one frame.

### 3.4 Tokens

The viewer canvas is always black. Android forces `momentoColorScheme(darkTheme = true)`
(`ViewerScreen.kt:466`), iOS forces `.colorScheme(.dark)`, and web wraps the viewer in `.dark`.
So the light/dark app theme does not change these tokens.

| Token | Android | iOS | Web |
|---|---|---|---|
| Component | M3 indeterminate `CircularProgressIndicator` (`ViewerLoadingIndicator`) | `ProgressView()` (`.circular`) | existing `Loader2` |
| Size | 40 dp (M3 default), stroke 4 dp (`ProgressIndicatorDefaults.CircularStrokeWidth`) | `.controlSize(.large)` | `h-12 w-12` (48 px) |
| Color | `MaterialTheme.colorScheme.onBackground` = `#FFFFFF` in the viewer scheme; track transparent | `.tint(.white)` | `text-muted-foreground` (dark `0 0% 68%`, about 8.7:1 on black) |
| Position | centered in the page box (full viewport, under floating chrome) | centered in the `MediaPage` viewport | centered in the stage flexbox |
| Accessibility | `semantics { contentDescription = "Loading photo" }`, tag `viewerLoading` | `.accessibilityLabel("Loading photo")`, id `viewerLoading` | `aria-label="Loading media"` (existing) |
| Reduce motion | Spinner kept (essential status). It follows the system animator scale, so with animations off it renders static. No other motion exists any more. | System spinner kept | `animate-spin` kept (essential status) |
| Show delay | none (a memory hit is synchronous, so no loader frame) | none | none |

Error state: Android `ViewerLoadFailure` = centered `Icons.Outlined.ImageNotSupported`, 48 dp,
tint `Color.White.copy(alpha = 0.6f)`, with tag `viewerError` and content description
"Photo unavailable". iOS keeps `Text(error).foregroundStyle(.white)` with id `viewerError`.
Web keeps "Failed to load media". Image appearance has no animation on any client.

### 3.5 Videos, zoom, chrome, filmstrip

- **Videos:** unchanged. The active page plays through ExoPlayer/AVPlayer. Inactive video pages
  keep their thumbnail poster (`MediaThumbnail` / `RemoteImage`), because a poster is the video's
  still, not a placeholder for a large photo. The only change is the Android video loader token
  (§3.1 item 12). Web video `poster` is unchanged.
- **Zoom/pan:** unchanged. Android scale/pan state is per `media.id` and resets on page
  deactivation. Zoom is applied with `graphicsLayer` on the page box. A pinch during loading
  scales nothing visible, and the preview inherits the current scale when it appears. That is the
  same as today with the thumbnail. iOS zoom exists only in the image branch. Web
  `useImageZoom` is unchanged.
- **Chrome/glass, date header/capsule, pinwheel assets, safe areas:** not touched. The loader
  sits in the page, below the chrome overlays (Android `AnimatedVisibility` overlays, iOS
  `.safeAreaBar`, web `z-viewer-chrome`).
- **Filmstrip (t52u):** unchanged. `ScheduledThumbnail`, iOS `ViewerFilmstrip`, and web
  `ThumbnailStrip`/`StripImage` keep thumbnails, the tiny representation, and the selected-cell
  guard. The strip still waits for `focus.join()` on Android and `first?.value` on iOS.
- **Square mobile tiles (t50u):** `viewer = false` path untouched.

## 4. Tests

Android unit tests (JVM, `./build_android_client.sh verify`):

- `tests/android/io/github/yzard/momento/core/media/loading/MediaPrefetcherTest.kt`
  - Replace `reopenPresentsLocalPreviewBeforeThumbnailEvenWithFocusSlotOccupied` with
    `missShowsNoThumbnailAndReopenPresentsLocalPreview`. A cold open records only `"preview"`
    after the network read. A reopen from disk and from memory also records only `"preview"`,
    with one request in total. `ViewerPreviewState` has no thumbnail flag to assert.
  - `pinnedFocusedPreviewSurvivesNeighborEvictionAndReset`: an LRU smaller than three previews
    still returns the pinned key after neighbors are inserted. `retainViewerPreview(null)`
    releases it. `reset()` clears it.
  - `concurrentLocalPreviewReadsDecodeOnce`: two `local()` readers of one key share one decode.
    Cancelling one reader does not cancel the other.
- `tests/android/io/github/yzard/momento/core/ui/MomentoAsyncImageTest.kt`: keep the t47u
  geometry tests. Add `viewerPreviewDecodeBoundNeverUpscalesAndCapsLongEdge` for a pure helper
  `viewerDecodeSize(width, height)`: 4032×3024 stays the same, 8000×6000 becomes 4096×3072,
  12000×3000 becomes 4096×1024.

Android instrumented (`./build_android_client.sh instrumented-test`),
`tests/android/instrumented/io/github/yzard/momento/core/ui/MomentoAsyncImageInstrumentedTest.kt`:

- Replace `focusedThumbnailStaysVisibleUntilPreviewCompletes` with
  `cacheMissShowsLoaderThenPreviewAndNeverThumbnail`: the thumbnail endpoint returns RED and is
  counted, the preview is gated (BLUE). Until the gate opens: `viewerLoading` exists, the center
  pixel is black (not red, not `surfaceVariant`), and there were 0 thumbnail requests. After the
  gate opens: the center is BLUE, `viewerLoading` and `viewerError` do not exist, and there are
  still 0 thumbnail requests.
- `cacheHitPaintsPreviewOnFirstFrame`: seed the memory/pinned preview, use
  `mainClock.autoAdvance = false`, `setContent`, and one frame. The center is BLUE, and
  `viewerLoading` does not exist.
- `focusChangeKeepsDecodedPreview`: flip `focused` false → true with a seeded local preview.
  No frame shows the loader, and the center stays BLUE across recompositions.
- `previewFailureShowsErrorNotThumbnail`: preview returns 500. `viewerError` exists, the center
  is never RED, and there are 0 thumbnail requests.

Android instrumented, `tests/android/instrumented/io/github/yzard/momento/feature/viewer/ViewerRotationInstrumentedTest.kt`
(new):

- `rotationWithCachedPreviewShowsNoLoaderOrThumbnail`: use an `ActivityScenarioRule` /
  `createAndroidComposeRule<ComponentActivity>()` host with the viewer and a seeded pinned
  preview. Call `scenario.recreate()` (a configuration change). The first frame after recreation
  shows BLUE at the center, with no `viewerLoading` and 0 thumbnail requests. The fitted size
  matches `viewerFitSize` for the new viewport.
- `rotationDuringDownloadKeepsLoaderAndDoesNotCancel`: the gated preview is still downloading,
  then recreate. The loader is shown, the network request count stays 1, and BLUE appears after
  the gate opens.
- The existing `ViewerFilmstripInstrumentedTest` and `ViewerChromeInstrumentedTest` must pass
  unchanged (t52u / chrome).

iOS (source-only on this host; run on macOS with `xcodebuild test`):

- `tests/ios/Core/Storage/MediaCacheTests.swift`: `testLargePreviewIsBoundedAndKeptInMemory`
  (a 6000×4000 fixture decodes to a 4096 long edge and `previewInMemory` returns it).
  `testPinnedPreviewSurvivesClearOfOtherEntries`. Update
  `testReceivedPreviewCommitsBeforeCancelledDeliveryAndReopensLocally` to the new
  `viewerPreview` signature.
- `tests/ios/Feature/Viewer/MediaViewerTests.swift`: keep the t47u fit tests. Add
  `testViewerContentStateNeverOffersThumbnail`. Extract a pure
  `ViewerContent.state(image:error:) -> .image/.loading/.failed` used by `MediaPage`, and
  assert that no input produces a thumbnail state.

Web (`pnpm` vitest), `tests/frontend/components/viewer/Lightbox.test.tsx`:

- Rewrite "fits the upright preview after replacing a square thumbnail…" as
  "shows the loader on a preview miss, then the contained preview, without requesting the
  thumbnail". While `decode` is pending: `Loading media` is present, there is no
  `img[name=6701.jpg]`, and fetch has not been called for `/thumbnail/6701/normal`. After it
  resolves: the image has `objectFit: contain`, and `onLoad` 30×40 → aspect `0.75` (t47u).
- Add "shows the failure text, not the thumbnail, when the preview fails".
- Keep "reopens a versioned photo directly from memory and IndexedDB…" (cache-hit: every
  observed frame is `contain`). It still passes.
- Video tests keep `poster`.

Docs to update in the implementation change (contract text, not tests):
`docs/client_media_cache_design.md` §8 ("Only a local miss starts the focused thumbnail…",
"32 MiB budget"), `docs/architecture/android-media-cache.md` lines 64-67,
`docs/ios-client.md` lines 87-90, and the t44u row of `docs/viewer_chrome_design.md` §6.
Each should say: viewer main image = loader → preview, no thumbnail; preview memory 160 MiB,
4096 px bound, focused pin.

## 5. Evidence plan

Output: `/home/zyin/momento_refactor/t62u/{before,after}/`. `/workspace` does not exist on
this host, so the `/workspace/momento_shots/al17/` copy is skipped unless it is created.

- Android, through `./build_android_client.sh instrumented-test` only (Docker emulator, `/dev/kvm`).
  The new instrumented tests write `captureToImage()` frames as PNG to the instrumentation output
  that the script copies into `build/android/`, and from there to the t62u directory:
  - `before_cached_open_frame{0..5}.png` / `after_…`: frames 0-5 of opening a seeded cached
    preview (before: grey/spinner or thumbnail frame; after: preview on frame 0).
  - `before_rotate_frame{0..5}.png` / `after_…`: frames after `scenario.recreate()`.
  - `before_miss_*.png` / `after_miss_*.png`: miss sequence (before: red thumbnail; after:
    loader on black, then preview).
  - "Before" frames come from running the new tests against `cc91e02` in a throwaway
    worktree. They are expected to fail, and only their captured frames are kept.
  - Logs: `android-verify.log`, `android-emulator.log`, `apk-sha256.txt`.
- iOS: source-only on Linux. Record "not executed on this host" in the evidence README.
- Web: vitest log `frontend-tests.log`. An optional Playwright mobile-viewport capture of the
  miss sequence, if the playground is used. Do not use `playground/` user media without
  approval.

## 6. Release impact

- Android: changes → `src/android/version.txt` 1.0.24 → **1.0.25** in the implementation change.
- iOS: source change only, no build on this host.
- Web: if §3.3 is included, it ships with the next API image (the frontend is bundled in it).
  No backend, schema, or config change.

## 7. Out of scope

- Thumbnail-first behavior in grid tiles, the filmstrip, map, faces, and places. The tile
  preview upgrade (priority 5).
- Tiled/region decoding for deep zoom beyond 4096 px, and serving originals in the viewer.
- An explicit Retry button on the viewer error state.
- Video poster/first-frame behavior, and `configChanges` in the Android manifest.
- Backend preview generation, unit-cap policy for oversized previews, cache size options.
