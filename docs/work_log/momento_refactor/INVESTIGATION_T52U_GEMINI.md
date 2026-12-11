# Investigation Report: Bug t52u — Media Viewer Filmstrip / Slider Flicker on Swipe

- **Repo**: `/home/zyin/dev/momento`
- **Branch / HEAD**: `main` @ `10638781b824ec27696e750ac7ad1bf6cff0a5ee`
- **Shipping Android**: `1.0.22`
- **Scope**: Investigation only (no repo edits, no commits, no fix implemented).
- **Bug report (verbatim)**: `"还有就是我在进入查看器左右滑动的时候那个媒体slider会闪烁，一并改好"` — after entering the media viewer, swiping left/right to the previous/next item makes the bottom media slider (filmstrip) flicker.

---

## Executive Summary

The flicker is **not** caused by the filmstrip being parented inside the pager or torn down by a key change. Across all three clients, the filmstrip is a sibling overlay owned by the viewer and stays mounted across item changes while chrome is visible.

Instead, **the primary root cause is a shared architectural bug in how `MediaLoadSession` / `LoadScheduler` generation bumps interact with filmstrip thumbnail loaders**, amplified on Android and Web into a **guaranteed full-strip blank flash on every single swipe/navigation**, and exposed much more starkly by the `1.0.22` (`1063878`) removal of the filmstrip's backing glass panel:

1. **Android (most severe — guaranteed blank flash of every visible thumbnail on every swipe)**:
   - On every swipe settlement (`pagerState.settledPage`), `ViewerScreen` calls `MediaLoadSession.begin(keep)` (`ViewerScreen.kt:323-330`), which cancels in-flight `MediaRep.tiny` downloads (excluded from `keep`) and increments `MediaLoadSession.generation`.
   - Every visible filmstrip item (`ViewerFilmstrip` → `MediaThumbnail(..., tiny = true)` → `ProgressiveMomentoImage`) observes `generation` in a `LaunchedEffect` (`MomentoAsyncImage.kt:158, 197-205`) **without** guarding `if (thumbnail != null) return@LaunchedEffect`.
   - It re-invokes `MediaPrefetcher.load(..., priority = 2, pixels)`. Because `MediaPrefetcher` **never caches `priority == 2` in its in-memory `neighbors` LRU** when `unitKey != null` (`MediaPrefetcher.kt:149, 212, 222`), every swipe re-reads from `DiskMediaCache` and decodes a **brand-new `Bitmap` object instance**.
   - `ProgressiveMomentoImage` renders that already-decoded `Bitmap` through Coil 2.7.0's `SubcomposeAsyncImage(model = it, imageLoader = imageLoader)` (`MomentoAsyncImage.kt:220-223`), whose `ImageLoader` is configured with **`.memoryCache(null)`** (`NetworkClient.kt:44-48`) and no placeholder. Because `Bitmap` uses reference equality, Coil treats the new `Bitmap` as a fresh request, transitions synchronously to `AsyncImagePainter.State.Loading(painter = null)` (transparent/blank), and runs an async execute + subcomposition pass — **flashing every visible filmstrip thumbnail to transparent/black on every swipe**.
   - Compounded by: (a) `1.0.22` (`1063878`) removing the backing `MomentoGlassSurface` panel so transparent frames directly expose the black canvas / underlying photo; (b) no synchronous memory lookup and no `MediaRep.thumbnail` fallback (grid caches `thumbnail`, strip requests `tiny`), so newly visible or re-mounted tiles flash gray `MomentoImagePlaceholder` boxes with 20dp spinners; (c) `ViewerFilmstrip` scroll/navigation feedback loop (`ViewerChrome.kt:223-245`) where programmatic `animateScrollToItem` triggers `snapshotFlow { listState.isScrollInProgress }` and can bounce the pager during rapid swipes, plus `rememberLazyListState()` starting at index `0` on entry; (d) `LocalMomentoBackdrop` (`staticCompositionLocalOf`) toggling on photo↔video swipes (`ViewerScreen.kt:461, 497`).

2. **Web (equally severe — guaranteed 1+ frame blank flash of every thumbnail on every navigation)**:
   - On every index change, `useLightboxMedia` calls `scheduler.beginGeneration(keep)` (`Lightbox.tsx:144-152`), cancelling in-flight `'tiny'` strip fetches (excluded from `keep`) and incrementing `scheduler.generation` (`loadScheduler.ts:51-60`).
   - Every `<StripImage>` uses `useScheduledAsset`, which subscribes to `generation` and **returns `undefined` whenever `loaded.generation !== generation`** (`useScheduledAsset.ts:19, 60-66`, introduced in `12cb122`).
   - On the synchronous re-render after `beginGeneration`, **every `<img>` in `ThumbnailStrip` loses its `src` attribute (`src={undefined}`)**, then in post-paint `useEffect` cleanup releases its `ObjectUrlCache` ref and re-acquires via `async function loadMediaAsset` (never synchronously via `resolveMediaAsset`), forcing at least one blank paint frame for the entire strip even on in-memory `ObjectUrlCache` hits.
   - Compounded by: (a) when `versions?.[index]` is `undefined`, `setResult(null)` (`Lightbox.tsx:146`) makes `currentVersion === undefined`, which causes `ThumbnailStrip.tsx:115-117` to **unmount `<StripImage>`** for the newly selected item until `mediaApi.getBatch` returns (and changes the cache key between raw URL and `unitKey#tiny`); (b) abrupt post-paint `element.scrollLeft = target` snapping (`ThumbnailStrip.tsx:71-80`) fighting CSS `transition-[left,width]`; (c) `1.0.22` (`1063878`) removing the `<GlassSurface>` panel behind the strip, making the blank frame starker.

3. **iOS (moderate/situational flicker — placeholder flashes on newly entering / recycled / in-flight / chrome-reveal items + redundant main-thread re-decodes & competing animations)**:
   - On every swipe (`selected` change), `MediaViewer` calls `prefetcher.focus(...)` → `api.loads.begin(api: api, keeping: wanted)` (`MediaViewer.swift:105-109`, `ViewerPrefetcher.swift:8-15`), which cancels in-flight `.tiny` fetches (excluded from `ViewerLoadPlan`) and increments `MediaLoadDisplay.shared.revision` (`MediaLoadSession.swift:55`).
   - Every filmstrip item is `RemoteImage(ref: MediaAssetRef(item.id, item.assetVersion, .tiny), rep: .tiny)` (`MediaViewer.swift:167`). Its `.task(id:)` includes `MediaLoadDisplay.shared.revision` (`MediaGrid.swift:17`) and **lacks a `guard image == nil` check** (unlike `ProgressiveRemoteImage` at `MediaGrid.swift:62`). On every swipe, every visible filmstrip item cancels/restarts its task, hops to `actor MediaCache`, re-reads disk bytes, re-decodes `UIImage(data:)` on `@MainActor`, and reassigns `@State image`.
   - Unlike Android/Web, an **already-loaded, still-mounted** `RemoteImage` does **not** clear `image` to `nil` on revision bump (only `.onChange(of: ref)` clears `image`). However, `MediaCache` has **no synchronous in-memory decoded cache for `.tiny`** (only `DecodedPreviews` for `.preview`, `MediaCache.swift:5-20, 109-114`), so every tile scrolling into `LazyHStack`, re-realized after scrolling, cancelled mid-download by a swipe, or mounted when `controls` re-appears (`if controls { footer }`) flashes `Rectangle().fill(.quaternary)` + SF Symbol `"photo"` placeholder even when `.tiny` is already on disk.
   - Additionally, `RemoteImage` width animation (`.animation(.smooth(duration: 0.2), value: selected)`, `MediaViewer.swift:170`) competes with default-spring `withAnimation { proxy.scrollTo(id, anchor: .center) }` (`MediaViewer.swift:189-192`), and `onScrollGeometryChange` writes `@State filmstripEdges` on `MediaViewer` itself (`MediaViewer.swift:36, 178-180`), re-evaluating `MediaViewer.body` and snapping the `.mask` fade abruptly.

---

## Detailed Root-Cause Analysis by Client

### 1. Android

#### Filmstrip Component & Parenting
- **Filmstrip component**: `ViewerFilmstrip` in [ViewerChrome.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerChrome.kt#L215-L297), rendered inside `ViewerBottomControls` ([ViewerChrome.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerChrome.kt#L178-L185)).
- **Parenting relative to pager**:
  - `MomentoApplication.kt:691-700` renders `ViewerScreen` when `shellState.viewer != null` (no `key(viewer)` wrapper; `MainShellState.updateViewerIndex` at `MainShellState.kt:75-79` keeps the same `media: List<Media>` instance so `ViewerScreen` stays mounted and `remember(media)` / `rememberPagerState` are preserved).
  - Inside `ViewerScreen.kt:463-544`, a `Box(Modifier.weight(1f).fillMaxHeight())` has two sibling layers:
    1. `HorizontalPager(state = pagerState, key = { page -> items[page].id }, ...)` (`ViewerScreen.kt:464-495`) with `.momentoBackdropSource(viewerBackdrop)`.
    2. `CompositionLocalProvider(LocalMomentoBackdrop provides activeBackdrop)` (`ViewerScreen.kt:497-543`), containing two `AnimatedVisibility(visible = chromeState.visible, enter = fadeIn(), exit = fadeOut())` overlays for `ViewerTopControls` (top) and `ViewerBottomControls` → `ViewerFilmstrip` (bottom).
  - **Conclusion on parenting**: `ViewerFilmstrip` is a **sibling overlay** owned by `ViewerScreen`, **not** a child of `HorizontalPager` or `ViewerMedia`.

#### Exact Lifecycle on Swipe (What Causes the Flicker)

1. **Primary Flicker Cause — Every visible thumbnail blanks through Coil `State.Loading(null)` on every swipe settlement**:
   - When a swipe settles, `pagerState.settledPage` changes and triggers `LaunchedEffect(items, pagerState.settledPage)` ([ViewerScreen.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt#L323-L347)):
     ```kotlin
     val plan = urls(false)
     MediaLoadSession.begin(urls(true).map { it.second.loadKey(repository.cacheNamespace()) }.toSet())
     ```
   - `ViewerLoadPlan.create(...)` ([ViewerLoadPlan.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/ViewerLoadPlan.kt#L9-L19)) only produces `MediaRep.preview` and `MediaRep.thumbnail` (`tiny = false`, `ViewerScreen.kt:327`) for `[focus, focus±1, focus±2]`. It contains **zero `MediaRep.tiny` keys**.
   - `MediaLoadSession.begin(keep)` ([MediaLoadSession.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaLoadSession.kt#L32-L39)):
     - Calls `MediaPrefetcher.cancelExcept(keep)` → **aborts any in-flight `MediaRep.tiny` downloads** for the filmstrip.
     - Increments **`MediaLoadSession.generation.value = counter.incrementAndGet()`**.
   - Each filmstrip tile is `MediaThumbnail(media = item, repository = repository, trashed = false, tiny = true, ...)` ([ViewerChrome.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerChrome.kt#L284-L293)), which delegates to `ProgressiveMomentoImage(..., tiny = true, viewer = false, focused = false, contentScale = ContentScale.Crop, ...)` ([MediaComponents.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/feature/media/MediaComponents.kt#L115-L117)).
   - Inside `ProgressiveMomentoImage` ([MomentoAsyncImage.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt#L158-L205)):
     ```kotlin
     val generation by MediaLoadSession.generation.collectAsState()
     ...
     LaunchedEffect(repository, namespace, previewRef, tiny, generation, pixels, visible, focused, allowThumbnail) {
         if (!visible || pixels == 0) return@LaunchedEffect
         failed = false
         if (!allowThumbnail) return@LaunchedEffect
         try {
             val priority = if (focused) 1 else if (viewer) 3 else 2
             thumbnail = MediaPrefetcher.load(context, repository, thumbnailRef(), priority, pixels)
         } catch (error: CancellationException) { throw error } catch (_: Exception) { failed = true }
     }
     ```
     - Notice **there is no `if (thumbnail != null) return@LaunchedEffect` guard** (unlike `ScheduledThumbnail` at `MomentoAsyncImage.kt:117`, which checks `if (pixels == 0 || bitmap != null) return@LaunchedEffect`).
     - Therefore, on **every swipe**, every visible filmstrip tile re-executes `MediaPrefetcher.load(..., priority = 2, pixels)`.
   - Inside `MediaPrefetcher.loadBitmap` ([MediaPrefetcher.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaPrefetcher.kt#L133-L225)):
     - Line 185 checks `neighbors.get(key)`.
     - Lines 149, 212, and 222 only insert into `neighbors` when **`priority == 1 || priority == 3`** (or when `unitKey == null` on a network fetch). **`priority == 2` is NEVER cached in `neighbors` for versioned media!**
     - Consequently, `neighbors.get(key)` **always misses**. `local()` reads the cached `MediaRep.tiny` file from `DiskMediaCache` on `Dispatchers.IO`, runs Coil `imageLoader.execute(...)`, and calls `result.drawable.toBitmap()` — allocating a **brand-new `Bitmap` instance** every time.
   - `thumbnail = newBitmap` triggers recomposition of [MomentoAsyncImage.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt#L219-L227):
     ```kotlin
     if (thumbnail == null && preview == null) MomentoImagePlaceholder(!failed)
     thumbnail?.let {
         SubcomposeAsyncImage(model = it, imageLoader = imageLoader, contentDescription = media.originalFilename,
             contentScale = contentScale, modifier = Modifier.fillMaxSize())
     }
     ```
   - `imageLoader` in [NetworkClient.kt](file:///home/zyin/dev/momento/src/android/app/src/main/java/io/github/yzard/momento/core/network/NetworkClient.kt#L42-L50) is built with **`.diskCache(null).memoryCache(null)`**.
   - In Coil 2.7.0 (`libs.versions.toml:15`), `Bitmap` uses reference equality, so `model = newBitmap` creates a non-equal `ImageRequest`. With `memoryCache(null)` and no `placeholder`, `RealImageLoader.executeMain` invokes `onStart(null)` → `AsyncImagePainter` transitions synchronously to **`State.Loading(painter = null)`**, drawing **nothing (transparent)** for at least one frame while `SubcomposeAsyncImage` asynchronously maps the `Bitmap` and subcomposes `State.Success`.
   - **Net visible effect**: Every visible thumbnail in the bottom filmstrip flashes blank/transparent simultaneously whenever the pager settles on a new page.

2. **Secondary Cause — Cache-miss & placeholder flashes for newly visible / re-mounted tiles**:
   - Grid views (`MediaGrid` / `MediaThumbnail(..., tiny = false)`) populate `MediaRep.thumbnail`, and `ViewerLoadPlan` also prefetches `MediaRep.thumbnail` — neither populates `MediaRep.tiny`. So entering the viewer requires fresh network fetches for `MediaRep.tiny` even when the exact same items are already cached in `DiskMediaCache` under `MediaRep.thumbnail`!
   - `ProgressiveMomentoImage` starts with `thumbnail = null` (`MomentoAsyncImage.kt:163`) with no synchronous in-memory lookup (contrast `viewerState` at line 172 using `MediaPrefetcher.previewInMemory`).
   - Thus every newly composed tile (on viewer entry, while scrolling the strip, or after chrome auto-hides and `AnimatedVisibility` remounts `ViewerBottomControls`) first paints `MomentoImagePlaceholder(loading = true)` (a gray `surfaceVariant` box with a 20dp `CircularProgressIndicator` inside a 20×30dp tile), then waits for async disk/network decode, then hits `SubcomposeAsyncImage`'s blank `State.Loading(null)` frame before finally painting the image.
   - Note on `pixels` stability: `ViewerChrome.kt:283, 290` animates `width` (`20..30dp` compact, `30..44dp` regular) with fixed `height = thumbnailSize` (`30dp` / `44dp`). Since `width <= height`, `maxOf(it.size.width, it.size.height)` (`MomentoAsyncImage.kt:213`) stays equal to `height` in pixels, so width animation itself does **not** re-trigger the `LaunchedEffect` via `pixels`.

3. **Secondary Cause — Scroll centering feedback loop & entry jump (`ViewerChrome.kt:223-245`)**:
   - `val listState = rememberLazyListState()` (`ViewerChrome.kt:223`) omits `initialFirstVisibleItemIndex = currentIndex`, so opening the viewer at `initialIndex > 0` mounts the strip at index `0` and animates across to `currentIndex`.
   - Programmatic `listState.animateScrollToItem(currentIndex)` (`ViewerChrome.kt:227`) sets `listState.isScrollInProgress = true` — indistinguishable from a user drag in `snapshotFlow { listState.isScrollInProgress }` (`ViewerChrome.kt:230-244`):
     - Every swipe triggers `interactionChanged(true)` then `interactionChanged(false)` → mutates `chromeState` (`interactionRevision` increments twice per swipe).
     - During rapid swipes (`N → N+1 → N+2`), `LaunchedEffect(currentIndex)` cancels `animateScrollToItem(N+1)` mid-flight; `isScrollInProgress` flips `true → false` while `centeredFilmstripIndex` is still `N` or `N+1` (`!= latestCurrentIndex`), causing line 243 to call **`latestNavigate(centeredIndex)`** → `pagerState.animateScrollToPage(N+1)`, visibly bouncing the pager and filmstrip backward.
   - Reading `listState.canScrollBackward` / `listState.canScrollForward` directly in composition (`ViewerChrome.kt:251-254`) triggers recomposition of `BoxWithConstraints` + `LazyRow` when crossing scroll edges, snapping the edge fade instantaneously.

4. **Secondary Cause — 1.0.22 (`1063878`) glass/chrome involvement**:
   - `ViewerFilmstrip` no longer uses `MomentoGlassSurface` (commit `1063878` removed the `60.dp` translucent glass bar around `ViewerFilmstrip` and replaced it with a borderless strip using `CompositingStrategy.Offscreen` + `BlendMode.DstIn` edge fade directly over the black canvas/photo).
   - Removing the backing panel did **not** create the `SubcomposeAsyncImage` blanking bug, **but it made it dramatically more visible**: previously the translucent glass panel sat behind transparent frames; now transparent frames expose the underlying photo/black canvas directly across the entire strip.
   - Separately, on **photo ↔ video** swipes, `activeBackdrop = if (item.mediaType == "video") null else viewerBackdrop` (`ViewerScreen.kt:461`) changes `LocalMomentoBackdrop` (`staticCompositionLocalOf`, `MomentoGlass.kt:97`), forcing full subtree recomposition of `ViewerTopControls`, `ViewerBottomControls`, and `ViewerFilmstrip` (even though `ViewerFilmstrip` does not read `LocalMomentoBackdrop`). On photo ↔ photo swipes, `activeBackdrop` is unchanged.

---

### 2. Web (`src/frontend/`)

#### Filmstrip Component & Parenting
- **Filmstrip component**: `ThumbnailStrip` in [ThumbnailStrip.tsx](file:///home/zyin/dev/momento/src/frontend/components/viewer/ThumbnailStrip.tsx#L36-L133), with item component `StripImage` ([ThumbnailStrip.tsx](file:///home/zyin/dev/momento/src/frontend/components/viewer/ThumbnailStrip.tsx#L18-L34)).
- **Parenting relative to stage**:
  - `ManagedLightbox.tsx:4-16` renders `<Lightbox>` while `controller.state` is non-null.
  - Inside [Lightbox.tsx](file:///home/zyin/dev/momento/src/frontend/components/viewer/Lightbox.tsx#L572-L649), `<ThumbnailStrip>` is a **sibling** of `<LightboxStage key={mediaState.currentMedia.id} />`, positioned `absolute` at the bottom of the viewer column. `ThumbnailStrip` stays mounted across item changes, and its `<button>` elements use stable `key={`${index}-${id}`}` (`ThumbnailStrip.tsx:102`).

#### Exact Lifecycle on Navigation (What Causes the Flicker)

1. **Primary Flicker Cause — `useScheduledAsset` strips `src` off every `<img>` in `ThumbnailStrip` on every navigation**:
   - On every `mediaId` / `windowKey` change, `useLightboxMedia` ([Lightbox.tsx](file:///home/zyin/dev/momento/src/frontend/components/viewer/Lightbox.tsx#L144-L152)) executes:
     ```ts
     const keep = new Set(
       ids.flatMap((id) => [mediaApi.getPreviewURL(id), mediaApi.getThumbnailURL(id, 'normal')])
     )
     scheduler.beginGeneration(keep)
     ```
   - `keep` omits `'tiny'` URLs, so `scheduler.beginGeneration(keep)` ([loadScheduler.ts](file:///home/zyin/dev/momento/src/frontend/lib/mediaLoading/loadScheduler.ts#L51-L60)) cancels any in-flight `'tiny'` strip requests AND increments `this.generation++`, synchronously notifying all `useSyncExternalStore` subscribers.
   - Every `<StripImage>` calls `useScheduledAsset` ([useScheduledAsset.ts](file:///home/zyin/dev/momento/src/frontend/hooks/useScheduledAsset.ts#L19-L67)):
     ```ts
     const generation = useSyncExternalStore(scheduler.subscribe, scheduler.snapshot)
     ...
     return loaded &&
       loaded.path === path &&
       loaded.version === version &&
       loaded.retry === retry &&
       loaded.generation === generation
       ? loaded.url
       : undefined
     ```
   - The `loaded.generation === generation` check (added in `12cb122`) immediately evaluates to **`false`** for **every single mounted `<StripImage>`** on the synchronous render triggered by `beginGeneration`!
   - React commits **`<img src={undefined} ... />`** across the entire filmstrip, visibly blanking every thumbnail.
   - Only **after** browser paint does `useEffect` cleanup run (`held?.release()`), followed by `loadMediaAsset(...)` ([loadMediaAsset.ts](file:///home/zyin/dev/momento/src/frontend/lib/mediaLoading/cache/loadMediaAsset.ts#L50-L52)) — which is an `async function`, so even an in-memory `ObjectUrlCache` hit resolves asynchronously on a microtask and triggers a second React commit to put `src` back!
   - **Net visible effect**: Even when 100% of strip thumbnails are already in `ObjectUrlCache`, every single thumbnail in `ThumbnailStrip` blanks out for at least one paint frame on every previous/next navigation.

2. **Secondary Cause — Unmounting `<StripImage>` & cache-key churn when `versions` is absent/incomplete**:
   - `useLightboxMedia` calls `setResult(null)` on every `mediaId` change (`Lightbox.tsx:146`), making `mediaState.currentMedia === undefined` and therefore `currentVersion === undefined` (`Lightbox.tsx:641-643`) until `mediaApi.getBatch` resolves.
   - In [ThumbnailStrip.tsx](file:///home/zyin/dev/momento/src/frontend/components/viewer/ThumbnailStrip.tsx#L115-L126):
     ```tsx
     {(index !== currentIndex ||
       currentVersion !== undefined ||
       versions?.[index] !== undefined) && (
       <StripImage
         id={id}
         version={
           index === currentIndex
             ? (currentVersion ?? versions?.[index])
             : versions?.[index]
         }
       />
     )}
     ```
   - All page callers (`Timeline`, `Albums`, `Places`, `Deduplicate`, `Map`, `FaceGroupDetail`) pass `versions`, so for versioned items `versions?.[index]` is normally defined. However, if `versions` is omitted or an item has `assetVersion === undefined`, `<StripImage>` **unmounts completely** for `index === currentIndex` until `getBatch` completes; and if `versions?.[index]` is `undefined` while `currentVersion` resolves to a string, `version` toggles `undefined ↔ string` on selection change, flipping the cache key between raw URL and `${unitKey}#tiny` and forcing a reload.

3. **Secondary Cause — Newly virtualized items paint blank first + instant `scrollLeft` jump fighting CSS transitions**:
   - `useScheduledAsset` never calls synchronous `resolveMediaAsset` (neither during render/initializer nor in `useLayoutEffect`), so newly scrolled-in items render `<img src={undefined}>` on first paint even on an `ObjectUrlCache` hit.
   - As on Android, the grid caches `rep: 'thumbnail'` (`MediaTile.tsx`), while `ThumbnailStrip` requests `rep: 'tiny'`, so entering the viewer misses the existing `'thumbnail'` cache for every item until `'tiny'` is fetched.
   - In [ThumbnailStrip.tsx](file:///home/zyin/dev/momento/src/frontend/components/viewer/ThumbnailStrip.tsx#L71-L80), `element.scrollLeft = target` snaps instantaneously inside `useEffect` (post-paint) while buttons animate `transition-[left,width] duration-quick ease-standard` (`ThumbnailStrip.tsx:107`), creating a 1-frame layout mismatch followed by a scroll jump while widths are mid-transition, and an abrupt `maskImage` flip at line 87.

4. **1.0.22 (`1063878`) glass/chrome involvement**:
   - Commit `1063878` replaced `<GlassSurface material="chrome">` around `ThumbnailStrip` with a borderless `position: absolute` container + `maskImage` fade and animated `20/30px` (`30/44px` desktop) widths. Removing the glass bar made the `src={undefined}` blank frame directly expose the black/photo background, and introducing `transition-[left,width]` exposed the mismatch against instant `element.scrollLeft = target`.
   - `chromeVisible` (`useChromeAutoHide`, `Lightbox.tsx:205-245`) stays `true` during navigation (no opacity blink).

---

### 3. iOS (`src/ios/`)

#### Filmstrip Component & Parenting
- **Filmstrip component**: Inline `footer` computed property in [MediaViewer.swift](file:///home/zyin/dev/momento/src/ios/Feature/Viewer/MediaViewer.swift#L158-L212): `ScrollViewReader` → `ScrollView(.horizontal)` → `LazyHStack(spacing: ViewerChrome.thumbGap)` → `ForEach(remaining)` → `Button` → `RemoteImage(ref: MediaAssetRef(item.id, item.assetVersion, .tiny), rep: .tiny)`.
- **Parenting relative to pager**:
  - `MediaViewer.swift:62-74` puts `TabView(selection: $selected)` inside a `ZStack`, and attaches `.safeAreaBar(edge: .bottom) { if controls { footer } }` directly to that `ZStack` (sibling overlay, **not** inside `MediaPage`).
  - `MediaViewer` is presented via `.fullScreenCover(item:)` (`TimelineView.swift:162`, `CollectionsView.swift:48`, `CollectionDetail.swift:76`), and `selected` is internal `@State`, so swiping does **not** recreate `MediaViewer` or `footer` when `controls` is already `true`. (`ForEach(remaining)` uses `Media.id` + `.id(item.id)`.)

#### Exact Lifecycle on Swipe (What Causes Flicker / Jitter)

1. **Primary Cache/Reload Cause — `MediaLoadDisplay.shared.revision` restarts every visible `RemoteImage` task, cancels in-flight `.tiny` loads, and `MediaCache` has no synchronous memory cache for `.tiny`**:
   - On every swipe (`selected` change), `.task(id: current.map { MediaAssetRef($0.id, $0.assetVersion, .preview) })` (`MediaViewer.swift:105-109`) invokes `prefetcher.focus(...)` (`ViewerPrefetcher.swift:8-15`), which calls `api.loads.begin(api: api, keeping: wanted)`.
   - `wanted` comes from `ViewerLoadPlan` (`ViewerLoadPlan.swift:12-27`), which only includes `.preview` and `.thumbnail` — **not `.tiny`**. Thus `api.loads.begin` **cancels all in-flight `.tiny` filmstrip downloads** on every swipe and increments **`MediaLoadDisplay.shared.revision`** (`MediaLoadSession.swift:8, 55`).
   - Inside `RemoteImage` ([MediaGrid.swift](file:///home/zyin/dev/momento/src/ios/Feature/Library/MediaGrid.swift#L3-L29)):
     ```swift
     .onChange(of: ref) { image = nil; failed = false }
     .task(id: "\(ref.path):\(ref.assetVersion ?? ""):\(model.cache != nil)-\(active)-\(!tracksScroll || visible)-\(MediaLoadDisplay.shared.revision)") {
         guard active, !tracksScroll || visible else { return }
         do {
             if let cache = model.cache {
                 let bytes = try await cache.data(ref: ref, rep: rep, api: model.api, priority: 2)
                 try Task.checkCancellation()
                 image = UIImage(data: bytes)
             }
         } catch is CancellationError { }
         catch { failed = true }
     }
     ```
     - **Important nuance vs. Android/Web**: Because `.onChange(of: ref)` does NOT fire when `selected` changes (`ref` is unchanged), an **already-loaded, still-realized** `RemoteImage` keeps its previous `image` while the restarted task runs — so already-loaded tiles do **not** blank to `"photo"` on revision bump alone.
     - **However**, three concrete flicker/stutter defects occur:
       1. **Missing `image == nil` guard** (compare `ProgressiveRemoteImage` at `MediaGrid.swift:62`, which guards `thumbnail == nil`): on every swipe, every visible filmstrip tile cancels/restarts its task, hops into `actor MediaCache`, performs synchronous disk I/O (`Data(contentsOf:)` + `setAttributes` mtime write in `MediaCache.swift:299-302`), decodes `UIImage(data: bytes)` on `@MainActor`, and reassigns `@State image`.
       2. **No synchronous decoded memory cache for `.tiny` (or `.thumbnail`)**: `MediaCache` only provides `nonisolated func previewInMemory(_ ref:)` for `.preview` (`MediaCache.swift:5-20, 109-114`). Every newly realized `LazyHStack` tile (as the strip scrolls during swipes), every recycled tile, and every tile when `controls` flips `false → true` (`MediaViewer.swift:74, 88` mounts `footer` fresh after 4s auto-hide) initializes `@State private var image: UIImage? = nil` and **paints at least one frame of `Rectangle().fill(.quaternary)` + SF Symbol `"photo"`** even when `.tiny` is already cached on disk.
       3. **Cache rep mismatch & cancellation**: Grid tiles populate `.thumbnail`, while the filmstrip requests `.tiny`. Any `.tiny` download still in flight when the user swipes is cancelled by `api.loads.begin(keeping: wanted)` and restarted, extending placeholder flashes during rapid swiping.

2. **Secondary Cause — Competing animations and `MediaViewer`-level `filmstripEdges` state (`MediaViewer.swift:36, 160-193`)**:
   - Line 170 attaches `.animation(reduceMotion ? nil : .smooth(duration: 0.2), value: selected)` to `RemoteImage` (animating width `20 ↔ 30pt` or `30 ↔ 44pt`), while line 191 runs `withAnimation { proxy.scrollTo(id, anchor: .center) }` (SwiftUI's default spring) on `.onChange(of: selected)` — two different animation curves mutating item widths and scroll offset concurrently.
   - Line 178-180 writes `@State private var filmstripEdges` stored on `MediaViewer` itself (`MediaViewer.swift:36`), causing full `MediaViewer.body` re-evaluation and abrupt `.clear`/`.black` `.mask` transitions whenever the strip crosses leading/trailing scroll bounds.

3. **1.0.22 (`1063878`) glass/chrome involvement**:
   - Commit `1063878` removed padding/glass styling around the filmstrip, added `.animation(.smooth(duration: 0.2), value: selected)` width expansion (`ViewerChrome.thumbnail`), and added `.onScrollGeometryChange` + `.mask` edge fades. The filmstrip itself is **not** wrapped in `.glassEffect(...)` (only `GlassEffectContainer` action buttons below it are), and `TabView` sets `.scrollEdgeEffectHidden(true, for: [.top, .bottom])` (`MediaViewer.swift:69`).

---

## Candidate Checklist (Confirmed vs. Ruled Out)

| Candidate | Android | Web | iOS |
|---|---|---|---|
| **1. Strip remounting or recomposing on each page/item change** | **Recomposition only (not remount)** on photo→photo swipe; full subtree recomposition on photo↔video swipe (`staticCompositionLocalOf LocalMomentoBackdrop`, `ViewerScreen.kt:461, 497`). Full remount only if chrome auto-hides (`AnimatedVisibility`) and reappears. | **Re-render only (not remount)** of `ThumbnailStrip`. **Confirmed unmount/remount of current `<StripImage>`** only when `versions?.[index]` is `undefined` (`Lightbox.tsx:146`, `ThumbnailStrip.tsx:115-117`). | **Re-evaluation only (not remount)** when `controls == true`; full remount if `controls` was `false` and `.onChange(of: selected)` flips `controls = true` (`MediaViewer.swift:74, 88`). Also `MediaViewer.body` re-evaluates on `filmstripEdges` updates. |
| **2. Key change (item id, index, library, theme, glass surface) tearing down the strip** | **Ruled out** for strip teardown (`itemsIndexed(media, key = { _, item -> item.id })` is stable; `momentoColorScheme(true)` returns static `darkColors`). | **Ruled out** for strip/button teardown (`key={`${index}-${id}`}` is stable). | **Ruled out** for strip/item teardown (`ForEach(remaining)` uses `Media.id` + `.id(item.id)`; `.id(MediaAssetRef(...))` is only on `MediaPage`, not `footer`). |
| **3. Thumbnails reloading or losing cached images, or briefly showing placeholder/blank** | **CONFIRMED — Primary root cause.** `MediaLoadSession.generation` bump re-runs `ProgressiveMomentoImage`'s `LaunchedEffect` (no `thumbnail != null` guard); `priority == 2` is never cached in `MediaPrefetcher.neighbors`; fresh `Bitmap` passed to `SubcomposeAsyncImage` with `memoryCache(null)` transitions to `State.Loading(null)` → **every visible tile flashes blank on every swipe**. Also `MediaLoadSession.begin` cancels in-flight `tiny` loads, and newly visible tiles flash gray spinner `MomentoImagePlaceholder`. | **CONFIRMED — Primary root cause.** `scheduler.beginGeneration(keep)` increments `generation`; `useScheduledAsset.ts:60-66` returns `undefined` whenever `loaded.generation !== generation` → **every `<img>` in the strip drops `src` for 1+ frames on every navigation** even on `ObjectUrlCache` hits. Also cancels in-flight `tiny` fetches and lacks synchronous `resolveMediaAsset` hit path. | **CONFIRMED (partial/situational).** `MediaLoadDisplay.shared.revision` restarts every visible `RemoteImage.task` (missing `guard image == nil`) causing disk re-reads + `@MainActor` `UIImage(data:)` re-decodes; `api.loads.begin` cancels in-flight `.tiny` fetches; no synchronous memory cache for `.tiny`, so scrolling/recycled/re-mounted tiles flash gray `.quaternary` + `"photo"` placeholder even on disk hits. Already-loaded mounted tiles do not clear `image` to `nil`. |
| **4. Scroll re-centering / animate-to-current reset on every page change (jump, fade, or unmount)** | **CONFIRMED (secondary).** `rememberLazyListState()` starts at index `0` on viewer entry; programmatic `animateScrollToItem` triggers `snapshotFlow { isScrollInProgress }`, fighting rapid swipes via `latestNavigate(centeredIndex)` (`ViewerChrome.kt:223-245`); edge fade snaps abruptly. | **CONFIRMED (secondary).** Post-paint `element.scrollLeft = target` snaps abruptly in `useEffect` while buttons CSS-transition `left`/`width` (`ThumbnailStrip.tsx:71-80, 107`); `maskImage` snaps abruptly. | **CONFIRMED (secondary).** Default-spring `withAnimation { proxy.scrollTo(id, anchor: .center) }` (`MediaViewer.swift:191`) competes with `.animation(.smooth(duration: 0.2), value: selected)` (`MediaViewer.swift:170`) while widths change; `.mask` snaps via `@State filmstripEdges`. |
| **5. 1.0.22 glass/transparency change (borderless filmstrip, blur/tint, always-dark viewer) causing a redraw flash** | **CONFIRMED as amplifier (not primary cause).** Removing `MomentoGlassSurface` behind `ViewerFilmstrip` in `1063878` removed the translucent backdrop that previously masked `SubcomposeAsyncImage` blank frames. `LocalMomentoBackdrop` (`staticCompositionLocalOf`) only toggles on photo↔video swipes, not photo↔photo. | **CONFIRMED as amplifier (not primary cause).** Removing `<GlassSurface>` in `1063878` exposed `<img src={undefined}>` blank frames directly against dark canvas/photo, and adding `transition-[left,width]` exposed the `scrollLeft` snap mismatch. | **CONFIRMED as minor contributor.** `1063878` introduced width animation + `onScrollGeometryChange`/`.mask` edge fade, creating animation contention and body re-evaluation; filmstrip itself has no `.glassEffect`. |
| **6. Strip being a child of pager/page rather than a stable overlay owned by viewer** | **Ruled out.** Sibling overlay in `ViewerScreen.kt:519-542`. | **Ruled out.** Sibling overlay in `Lightbox.tsx:639-648`. | **Ruled out.** `.safeAreaBar(edge: .bottom)` sibling overlay in `MediaViewer.swift:74`. |
| **7. Identity of thumbnail requests changing (cache key, URL, size) so hits are missed** | **CONFIRMED (rep mismatch + memory cache exclusion).** Grid & `ViewerLoadPlan` cache `MediaRep.thumbnail` (`tiny = false`), while `ViewerFilmstrip` requests `MediaRep.tiny` (`tiny = true`, key `unitKey#tiny`), missing existing grid cache on entry. In memory, `priority == 2` is excluded from `neighbors`. (`pixels` stays constant at `thumbnailSize` px.) | **CONFIRMED (rep mismatch + optional version flip).** Grid & `viewerLoadPlan` cache `'thumbnail'`, while `ThumbnailStrip` requests `'tiny'` (`unitKey#tiny`). When `versions?.[index]` is `undefined`, `currentVersion` flips the key between raw URL and `unitKey#tiny` as selection enters/leaves an item. | **CONFIRMED (rep mismatch).** Grid & `ViewerLoadPlan` cache `.thumbnail`, while filmstrip requests `.tiny` (`unitKey`/`.tiny`), missing existing grid disk cache on entry. `MediaAssetRef` itself does not change on swipe. |

---

## Recommended Fix (Recommendation Only — Do Not Implement Here)

The fix should eliminate every blank/placeholder flash on already-cached thumbnails, prevent load-generation bumps from invalidating already-loaded strip tiles, serve filmstrip thumbnails from memory/unit cache first (reusing cached `thumbnail` as an immediate fallback when `tiny` is not yet cached), and smooth scroll centering without regressing `t43u`, `t44u`, `t47u`, `t48u`/`t49u`, `t50u`, zoom/pan, accessibility, or safe areas.

### A. Android Recommended Changes

1. **Render decoded `Bitmap`s directly with Compose `Image` instead of Coil `SubcomposeAsyncImage` / `AsyncImage`**
   - **File**: `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt` (`lines 130-137, 219-228`).
   - Replace `SubcomposeAsyncImage(model = it, ...)` (line 221) and `AsyncImage(model = it, ...)` (lines 131, 225) with `Image(bitmap = remember(it) { it.asImageBitmap() }, contentDescription = ..., contentScale = contentScale, modifier = Modifier.fillMaxSize())` — matching `ViewerImageLayers` (`lines 277-295`).
   - This permanently eliminates Coil's async `State.Loading(null)` blank frame for already-decoded bitmaps (both on first paint after decode and on any future bitmap update).

2. **Do not reload already-loaded thumbnails on `MediaLoadSession.generation` bumps; add synchronous in-memory thumbnail cache + `MediaRep.thumbnail` fallback**
   - **Files**:
     - `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaPrefetcher.kt`
     - `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt`
   - In `MediaPrefetcher.kt`:
     - Add a bounded byte-sized in-memory LRU for decoded thumbnails (e.g., `decodedThumbnails` with a ~16–24 MiB cap or expanded `neighbors` keyed by `ref.loadKey(namespace)`) that caches **`priority == 1, 2, 3`** (including `MediaRep.tiny` and `MediaRep.thumbnail`) — not just `priority == 1 || priority == 3`.
     - Expose a synchronous lookup `fun thumbnailInMemory(ref: MediaAssetRef, namespace: String?): Bitmap?` (mirroring `previewInMemory` from `t44u`).
     - Optionally provide a fallback lookup: if `MediaRep.tiny` is not yet in memory/disk cache, check `MediaRep.thumbnail` in memory/disk cache for the same `(mediaId, assetVersion)` unit so items already viewed in the grid paint **immediately with zero placeholder and zero network wait**, while `tiny` (if still desired) never blanks them. (Alternatively, if `MediaRep.thumbnail` is already cached in `DiskMediaCache` or memory for that media unit, reuse it directly for the filmstrip!)
   - In `ProgressiveMomentoImage` (`MomentoAsyncImage.kt:163-205`):
     - Compute `thumbnailRef` synchronously using `origin` (just like `previewRef` at line 166) instead of suspending inside `thumbnailPath()`, and initialize `var thumbnail by remember(...) { mutableStateOf(MediaPrefetcher.thumbnailInMemory(thumbnailRef, namespace) ?: fallbackThumbInMemory) }` so cached filmstrip items paint on **frame 0** with zero `MomentoImagePlaceholder` flash (including when scrolling new tiles into view or when chrome re-appears after auto-hide).
     - Add `if (thumbnail != null) return@LaunchedEffect` at the top of the thumbnail `LaunchedEffect` (line 198, matching `ScheduledThumbnail` at line 117) so `MediaLoadSession.generation` bumps only retry tiles that are still `null` (aborted/pending) and **never** re-read/re-decode already-displayed thumbnails.
     - Preserve `ViewerImageLayers` (`viewer && contentScale == ContentScale.Fit`) untouched to protect `t43u`, `t44u`, and `t47u`.

3. **Keep visible filmstrip `tiny` requests in `MediaLoadSession.begin(keep)`**
   - **Files**: `ViewerScreen.kt:323-330`, `ViewerLoadPlan.kt` (or a small helper).
   - Include a small filmstrip window of `MediaRep.tiny` load keys (or currently-visible strip keys) in `keep` passed to `MediaLoadSession.begin(keep)` so swiping does not cancel in-flight strip fetches for adjacent items.

4. **Fix `ViewerFilmstrip` scroll initialization, programmatic-vs-user scroll distinction, and backdrop scoping**
   - **Files**: `ViewerChrome.kt:215-297`, `ViewerScreen.kt:460-543`.
   - Initialize `val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentIndex.coerceIn(0, media.lastIndex.coerceAtLeast(0)))` (`ViewerChrome.kt:223`) so entering at index `k` opens centered on `k` without an initial scroll sweep from `0`.
   - Track programmatic centering with a flag (e.g., `var programmaticScroll by remember { mutableStateOf(false) }` or distinguish via `listState.interactionSource.collectIsDraggedAsState()`):
     - Only call `interactionChanged(true/false)` and `latestNavigate(centeredIndex)` for **user-initiated drags/flings**, never when programmatic `animateScrollToItem` finishes or is interrupted by a rapid pager swipe.
     - Always allow `LaunchedEffect(currentIndex)` to call `listState.animateScrollToItem(currentIndex)` when the user is **not** dragging the filmstrip (`!userDragging`), even if a prior programmatic `animateScrollToItem` was still running (so rapid swipes cleanly retarget instead of skipping or bouncing back).
   - Move `listState.canScrollBackward` / `listState.canScrollForward` reads into `drawWithContent` (or `remember { derivedStateOf { ... } }`) so edge-state reads don't recompose `BoxWithConstraints` + `LazyRow` unnecessarily.
   - Move `CompositionLocalProvider(LocalMomentoBackdrop provides activeBackdrop)` so it does not wrap `ViewerFilmstrip` (or keep `ViewerFilmstrip` outside the `activeBackdrop` provider since the borderless filmstrip has no glass surface), eliminating full-strip recomposition on photo↔video swipes while preserving `t48u`/`t49u` glass buttons.

### B. Web Recommended Changes

1. **Decouple already-loaded assets in `useScheduledAsset` from `beginGeneration()` and resolve memory cache hits synchronously**
   - **Files**:
     - `src/frontend/lib/mediaLoading/loadScheduler.ts`
     - `src/frontend/hooks/useScheduledAsset.ts`
   - In `LoadScheduler` (`loadScheduler.ts`):
     - Track a separate `resetGeneration` (incremented **only** on `reset()` / `clearMemory()`, when object URLs are actually retired/revoked) alongside `generation` (incremented on `beginGeneration()` / `end()`). Expose a snapshot (e.g. `resetSnapshot` or `{ generation, resetGeneration }`) and a synchronous memory-cache peek/acquire helper (already available via `resolveMediaAsset`).
   - In `useScheduledAsset.ts`:
     - Guard against blanking on `beginGeneration()`: only invalidate `loaded` when `path`, `version`, `rep`, `retry`, or **`resetGeneration`** changes — **never** when `generation` increments on `beginGeneration()` while `loaded` is already valid and `held` is pinning a live object URL!
     - Use `useLayoutEffect` (matching `useProgressiveImage.ts:43`) and call synchronous `resolveMediaAsset(...)` first (instead of `async loadMediaAsset(...)`):
       - On a synchronous `ObjectUrlCache` hit, pin the asset and keep/return its `url` **before first paint** with zero `undefined` render frame.
       - Only subscribe/retry on `generation` increments when the asset is **not yet loaded** (so cancelled in-flight fetches resume cleanly without disturbing already-loaded thumbnails).
     - Keep `held?.release()` strictly tied to unmount or actual `(path, version, rep, retry, resetGeneration)` change — not `beginGeneration()`.

2. **Reuse cached `'thumbnail'` rep immediately when `'tiny'` is absent, and keep nearby `'tiny'` URLs in `beginGeneration(keep)`**
   - **Files**: `src/frontend/components/viewer/Lightbox.tsx`, `src/frontend/components/viewer/ThumbnailStrip.tsx`, `src/frontend/lib/mediaLoading/cache/loadMediaAsset.ts`.
   - In `Lightbox.tsx:149-151`, include `mediaApi.getThumbnailURL(id, 'tiny')` for the strip neighborhood in `keep` passed to `scheduler.beginGeneration(keep)` so swiping/stepping does not cancel in-flight strip fetches.
   - In `ThumbnailStrip.tsx` (or a small helper over `resolveMediaAsset`): if `'tiny'` is not yet in `ObjectUrlCache`, check if `'thumbnail'` is already in `ObjectUrlCache` (populated by the grid!) and display it immediately so there is zero blank box while `'tiny'` loads (or use `'thumbnail'` directly if already cached locally).
   - Remove the `<StripImage>` unmounting guard (`ThumbnailStrip.tsx:115-117`) when `versions?.[index]` is `undefined` (keep `<StripImage>` mounted with stable `version`, or only upgrade `version` once resolved without unmounting or clearing the displayed URL).

3. **Synchronize `ThumbnailStrip` scrolling with `currentIndex` without post-paint snap jumps**
   - **File**: `src/frontend/components/viewer/ThumbnailStrip.tsx:71-80`.
   - On initial mount (when `width` first becomes `> 0`), set `element.scrollLeft = target` in `useLayoutEffect` (before first paint, no jump from `0`).
   - On subsequent `currentIndex` changes, use `element.scrollTo({ left: target, behavior: reducedMotion ? 'auto' : 'smooth' })` (or update `scrollLeft` smoothly in sync with the `duration-quick` transition) and let `onScroll` drive `left` (with sufficient `OVERSCAN`, e.g. `4–6`, so entering items are already mounted and painted before sliding into the visible viewport).

### C. iOS Recommended Changes

1. **Add synchronous decoded memory cache for thumbnails in `MediaCache` and guard `RemoteImage` against redundant reloads**
   - **Files**:
     - `src/ios/Core/Storage/MediaCache.swift`
     - `src/ios/Feature/Library/MediaGrid.swift`
   - In `MediaCache.swift`:
     - Add a thread-safe `NSCache<NSString, UIImage>` (like `DecodedPreviews`, e.g. `DecodedThumbnails` with a ~16–24 MiB cost limit) populated whenever `.tiny` or `.thumbnail` is decoded, with a `nonisolated func thumbnailInMemory(_ ref: MediaAssetRef, rep: MediaRep) -> UIImage?` lookup (plus optional `.thumbnail` fallback lookup when `.tiny` is requested).
   - In `RemoteImage` (`MediaGrid.swift:3-29`):
     - Compute displayed image as `image ?? model.cache?.thumbnailInMemory(ref, rep: rep)` (mirroring `MediaPage.image` at `MediaViewer.swift:261-263` from `t44u`!) so newly realized `LazyHStack` items and re-mounted `footer` views render **synchronously on frame 0** from cache with zero gray/`"photo"` placeholder flash.
     - Add `guard image == nil` at the top of `.task(id:)` (`MediaGrid.swift:18`, matching `ProgressiveRemoteImage` at line 62) so `MediaLoadDisplay.shared.revision` increments on swipe only retry tiles that are still unloaded, never re-reading disk or re-decoding already-loaded thumbnails on `@MainActor`.
     - Decode `UIImage(data:)` off the main actor (inside `MediaCache` / `DecodedThumbnails` using `preparingForDisplay()`), avoiding main-thread decode hitches during swipes.

2. **Preserve in-flight `.tiny` strip requests across swipes and align strip animation/state**
   - **Files**: `src/ios/Feature/Viewer/ViewerPrefetcher.swift`, `src/ios/Feature/Viewer/MediaViewer.swift`.
   - Keep nearby `.tiny` keys in `wanted` passed to `api.loads.begin(api: api, keeping: wanted)` (`ViewerPrefetcher.swift:13-15`) so rapid swiping does not cancel visible strip thumbnails.
   - Extract the filmstrip into its own child `struct ViewerFilmstripView: View` owning `@State private var edges = [false, false]` so `onScrollGeometryChange` does **not** re-evaluate `MediaViewer.body` (`MediaViewer.swift:36, 178-180`).
   - Align the animation curves in `ViewerFilmstripView`: use the same `.smooth(duration: 0.2)` curve for `withAnimation(.smooth(duration: 0.2)) { proxy.scrollTo(id, anchor: .center) }` (`MediaViewer.swift:191`) as the thumbnail width animation (`MediaViewer.swift:170`), and animate the edge-fade mask smoothly (or avoid abrupt state flips).
   - Preserve `t43u`/`t44u`/`t47u` in `MediaPage`, `t48u`/`t49u` `FloatingGlassButtonStyle` / `.floatingGlassGroup` in `header`/`footer`, `.environment(\.colorScheme, .dark)`, accessibility identifiers/traits, and `.safeAreaBar` safe areas.

---

## Tests to Add

### 1. Android Tests
- **Unit test (`tests/android/io/github/yzard/momento/core/media/loading/MediaPrefetcherTest.kt`)**:
  - Verify `priority == 2` (`MediaRep.tiny` and `MediaRep.thumbnail`) populates the in-memory thumbnail cache and `thumbnailInMemory(ref, namespace)` returns the same `Bitmap` instance synchronously without disk I/O or network calls.
  - Verify `MediaLoadSession.begin(keep)` with filmstrip `tiny` keys does not cancel in-flight strip loads.
- **Instrumented Compose / pixel-frame test (`tests/android/instrumented/io/github/yzard/momento/feature/viewer/ViewerChromeInstrumentedTest.kt`)**:
  - Pre-seed `DiskMediaCache` (and memory cache) with solid distinct colored bitmaps (e.g. red, green, blue, yellow) for 5 items (`id = 1..5`).
  - Render `ViewerScreen` (or `ViewerFilmstrip` + `MediaLoadSession.begin()` trigger) at index 1.
  - Wait until all visible strip tiles paint their expected non-placeholder colors.
  - Trigger swipe (`performTouchInput { swipeLeft() }`) and explicitly invoke `MediaLoadSession.begin(...)` while sampling frames (`mainClock.autoAdvance = false`, advancing frame-by-frame by `16ms` across the swipe, settle, and `generation` bump):
    - Assert via `captureToImage().toPixelMap()` at each tile's center that **no frame** ever drops to `Color.Black` (blank `SubcomposeAsyncImage` transparent frame) or `surfaceVariant` (gray `MomentoImagePlaceholder`), and that only the selected tile's width transitions (`20dp ↔ 30dp`).
  - Test rapid consecutive swipes (`1 → 2 → 3` without waiting for `animateScrollToItem` to finish): assert `pagerState.currentPage` stays at `3` and does not bounce back to `2`.
  - Test entering `ViewerScreen` at `initialIndex = 20`: assert index `20` is immediately visible in `ViewerFilmstrip` on first idle without scrolling from index `0`.

### 2. Web Tests
- **Hook unit test (`tests/frontend/hooks/useScheduledAsset.test.tsx` — new)**:
  - Render `useScheduledAsset` for a cached `tiny` asset; wait for `blob:` URL.
  - Call `scheduler.beginGeneration(new Set())` (simulating a Lightbox page change) and record **every synchronous render return value** via an array pushed during render.
  - Assert that `url` **never** becomes `undefined` across `beginGeneration()`, that `fetch` is **not** called again, and that `ObjectUrlCache` does not revoke the URL.
  - Verify that calling `scheduler.reset()` **does** invalidate the stale URL and reload on next mount/render.
  - Verify a newly mounted component requesting an already-cached `ObjectUrlCache` entry gets the `blob:` URL synchronously before first paint (no initial `undefined` render).
- **Component & DOM-mutation test (`tests/frontend/components/viewer/Lightbox.test.tsx` & `ThumbnailStrip.test.tsx`)**:
  - Open `Lightbox` on `[1, 2, 3, 4, 5]` with `versions`, wait for all visible strip `<img>` elements to have `blob:` `src`.
  - Attach a `MutationObserver` watching `{ subtree: true, childList: true, attributes: true, attributeFilter: ['src'] }` on the `ThumbnailStrip` region.
  - Navigate `0 → 1 → 2 → 1` via `ArrowRight` / `ArrowLeft` / Next button.
  - Assert:
    - Zero mutations ever remove `src` or set `src` to `""` on any existing strip `<img>`.
    - No existing `<StripImage>` / `<img>` node is unmounted and remounted (including when `versions` is omitted).
    - Zero network fetches occur for already-cached strip items.
    - `aria-current="true"` moves cleanly to the new index and widths update (`20px ↔ 30px` / `30px ↔ 44px`).

### 3. iOS Tests
- **Unit test (`tests/ios/Core/Storage/MediaCacheTests.swift`)**:
  - Store `.tiny` bytes for a versioned `MediaAssetRef`, load once, and assert `cache.thumbnailInMemory(ref, rep: .tiny)` returns a non-nil `UIImage` synchronously without actor suspension or disk reads, and returns `nil` after `cache.clear()`.
- **Viewer unit / UI test (`tests/ios/Feature/Viewer/MediaViewerTests.swift` + XCUITest if present)**:
  - Verify `ViewerLoadPlan` / `ViewerPrefetcher` preserves nearby `.tiny` keys in `wanted` across `focus(...)` transitions so in-flight strip fetches are not cancelled.
  - Verify `RemoteImage` does not re-invoke `cache.data(...)` when `MediaLoadDisplay.shared.revision` advances after `image` is already loaded.

### 4. Visual / Frame-Sequence Verification Plan (Device & Browser)
To catch compositor/GPU flickers that DOM/state tests might miss:
- **Android (emulator or physical device via `./build_android_client.sh` + screenrecord)**:
  - Record 60fps video (`adb shell screenrecord --bit-rate 16000000` on host/device outside this investigation) while entering the viewer at index 10 and performing 5 slow swipes + 5 rapid swipes + 1 photo→video→photo swipe.
  - Extract every frame (`ffmpeg -i capture.mp4 -vf fps=60 frame_%04d.png`) and crop the bottom filmstrip band.
  - Compute per-tile mean luminance / non-black pixel ratio per frame: verify **zero frames** exhibit a drop to pure black (`#000000`) or uniform placeholder gray across tiles, and verify the strip stays horizontally stable with only the active thumbnail widening smoothly.
- **Web (Playwright / Chromium DevTools frame capture)**:
  - Use Chromium CDP `Page.startScreencast` or `requestAnimationFrame` canvas/screenshot capture while pressing `ArrowRight`/`ArrowLeft` repeatedly in `Lightbox` over a seeded IndexedDB + `ObjectUrlCache`.
  - Assert zero frames contain missing/broken `<img>` elements (`img.complete && img.naturalWidth > 0`) in `[aria-label="Media thumbnails"]` on every `rAF` tick during transitions.
- **iOS (Simulator / physical iPhone screen recording)**:
  - Record 60fps video of swiping across 10 cached items and rapid-flicking in `MediaViewer`; inspect extracted frames over the bottom filmstrip to confirm zero `"photo"` SF Symbol placeholder flashes and smooth, non-jittery horizontal centering.

---

## Uncertainties / Open Questions

1. **Android GPU/Offscreen layer artifact on specific devices**:
   - `ViewerChrome.kt:262` applies `.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)` + `BlendMode.DstIn` edge fade on `LazyRow`. On some Android GPU drivers / API levels, offscreen layer reallocation when content bounds or recomposition change can occasionally cause a 1-frame artifact. While the deterministic `generation` → `priority == 2` cache miss → `SubcomposeAsyncImage` `State.Loading(null)` blanking bug is 100% confirmed in code and completely explains the reported flicker, we did **not** run a live device capture in this read-only investigation, so a secondary driver-level `Offscreen` layer glitch cannot be 100% ruled out until verified on device after fixing `SubcomposeAsyncImage` + `generation`.
2. **Android `HorizontalPager` + `momentoBackdropSource` frame timing on physical devices**:
   - `ViewerScreen.kt:470` records the entire `HorizontalPager` into `viewerBackdrop.layer` on every frame during a swipe (`MomentoGlass.kt:230-234`), which causes `BlurredGlassBackdrop` on the top/bottom floating buttons to re-blur every frame. `ViewerFilmstrip` does not sample `viewerBackdrop`, so this should not flicker the strip directly, though heavy per-frame blur recording could reduce frame rate during swipes on lower-end phones.
3. **iOS `ScrollViewReader.scrollTo` with live `LazyHStack` item width animation**:
   - SwiftUI's `ScrollViewReader.scrollTo(_:anchor:.center)` computes target content offset from `LazyHStack` geometry at invocation time; when item widths animate concurrently (`20 ↔ 30pt`), exact scroll smoothness depends on iOS 26 SwiftUI layout internals and should be verified on a real device/simulator (e.g., whether `scrollPosition(id:anchor:.center)` behaves cleaner than `ScrollViewReader` + `withAnimation`).
4. **Whether the user encountered this on Android only or also on Web/iOS**:
   - The user did not attach a screen recording or specify a single platform. Because Android (`1.0.22`) and Web both have deterministic, guaranteed full-strip blank flashes on every item change (and iOS has clear placeholder/reload/animation issues), fixing all three together is strongly recommended.
