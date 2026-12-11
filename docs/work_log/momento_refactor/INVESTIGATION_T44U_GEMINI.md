# Bug t44u Investigation Report — Viewer Large/Preview Image Caching & Placeholder Flash

- **Repository**: `/home/zyin/dev/momento`
- **Commit (HEAD)**: `12cb1221f859b62d22b55d033babe96b01200441` (`Add versioned face and place thumbnail cache and fix viewer placeholders`)
- **Android shipping version**: `1.0.19`
- **Scope**: Read-only root-cause investigation across **Android**, **Web**, and **iOS** (no repository edits made).
- **Bug report (verbatim)**:
  > "那个大图似乎没有缓存, 我打开后再切回去,还是显示模糊的缩略图然后再load 大图, 大图应该缓存住, 然后查看器先找如果有缓存下来的大图就应该直接显示大图."

---

## 1. Executive Summary

The user-visible symptom has **two independent layers** that reinforce each other—most severely on **Android**, and present in different forms on **Web** and **iOS**:

1. **Even when a preview IS cached on disk / in IndexedDB / in memory, ALL THREE viewers still display a loading spinner and/or blurry thumbnail first (and Android & iOS also play the 150 ms crossfade from `12cb122`) before showing the preview.**
   - None of the three viewers checks a synchronous memory cache or awaits a fast local disk/IDB lookup for the preview *before* loading/displaying the thumbnail placeholder.
   - Instead, all three launch `thumbnail` and `preview` loads **concurrently**. Because the thumbnail is either already decoded in RAM (Android `neighbors` LRU), skips `img.decode()` (Web), or is much smaller to read/decode from disk (iOS), the blurry thumbnail almost always wins the race and paints first, followed by the preview swapping/crossfading in.
2. **On Android specifically, many previews are NOT persisted to `DiskMediaCache` at all—even after full download and display—causing genuine re-downloads on reopen/swipe-back.**
   - `NetworkClient` disables Coil's disk and memory caches (`.diskCache(null).memoryCache(null)`), and `MediaCacheInterceptor.tee()` **only calls `editor.complete()` when `super.read(...)` returns `-1L` (EOF)**, while `close()` unconditionally calls `editor.abort()` (deleting the `.part` file).
   - Meanwhile, the backend serves **original files verbatim** on `/api/v1/media/:id/preview` for JPEG, PNG, WebP, GIF, AVIF, and BMP (`requires_jpeg_preview` is `false` for those types).
   - Because Coil streams `responseBody.source()` straight into `BitmapFactoryDecoder` (`BitmapFactory.decodeStream`) instead of draining to EOF, any image where the native decoder stops at the image end marker without issuing a trailing EOF read—most notably **modern Android/iPhone JPEGs with trailing bytes after `0xFF 0xD9` (Motion Photos, Ultra HDR gain-map / MPF JPEGs)**, **WebP** (exact RIFF length), **PNG** (`IEND`), or buffer-aligned JPEGs—closes the stream without reading `-1L`. `tee().close()` then **aborts and deletes the `.part` file**, leaving nothing on disk.
   - Additionally, `MediaPrefetcher`'s 24-bitmap in-memory LRU (`neighbors`) **explicitly excludes versioned previews (`priority == 0` and `4`)**, so Android has **zero** in-memory preview cache. Even on a disk hit, every reopen/swipe-back must re-read and full-decode the JPEG from disk (and in fact triggers up to **3 concurrent/restarted disk decodes** due to `ViewerScreen` prefetch + `MediaLoadSession.generation` churn).
3. **Across ALL THREE clients, cancelling/leaving navigation after the response bytes have been fully received still aborts/skips the cache write and discards the preview.**

---

## 2. Quick Per-Client Comparison Matrix

| Question | Android | Web | iOS |
|---|---|---|---|
| **Is the preview actually written & retained in the LRU media unit?** | **Often NO.** Plain JPEGs that cause `BitmapFactory` to underfill a read and hit `-1L` persist (if `<= budget/8`). JPEGs with trailing data after EOI (Motion Photos, Ultra HDR gain maps / MPF—served verbatim by `/preview`), WebP, PNG, or exact-buffer-multiple images close the stream before `-1L` and get **aborted/deleted** by `tee().close()`. **Zero** RAM bitmap cache for versioned previews (`neighbors` only caches priorities `1` & `3`). | **Usually YES (if not cancelled).** Persists to IndexedDB (`IdbUnitStore`) and stays in the 160 MiB in-memory `ObjectUrlCache` (`scheduler.previews`) if `<= budget/8` (`min(selected, quota/2) / 8`). | **Usually YES (if not cancelled).** Persists to disk in `MediaCache` (`units/<unitKey>/<uuid>`) if `<= limit/8`. **Zero** in-memory cache for versioned media (`memo` is only used when `assetVersion == nil`). |
| **Do preview bytes survive navigation/cancel once fully received?** | **NO.** `ViewerScreen` `onDispose` calls `MediaLoadSession.begin()` → cancels worker → closes OkHttp stream → `tee().close()` calls `editor.abort()`, deleting `.part` even if `written == expected`. | **NO.** `LoadScheduler.cancel(j)` calls `j.controller.abort()` and `void mediaCache.abort(j.writer)`. In `fetchJob()`, line 229 checks `if (j.controller.signal.aborted) throw aborted()` *after* `await response.blob()` and *before* `mediaCache.commit()` / `cache.publish()`. | **NO.** `MediaCache.fetch()` checks `try Task.checkCancellation()` (line 323) *after* `api.assetResponse(...)` has downloaded full `Data` and *before* `store(...)` (line 326). Also `defer { finish(...) }` removes a new unit when `writers` hits 0. |
| **Does the viewer check cache BEFORE showing a thumbnail placeholder?** | **NO.** Starts with `thumbnail = null, preview = null`, waits for layout (`onGloballyPositioned`), then launches `preview` and `thumbnail` concurrently. | **NO.** First resets `currentMedia` to `null` and waits for network `POST /api/v1/media/get-batch` (spinner). Then `useProgressiveImage` starts `pending` and launches `preview` + `thumbnail` concurrently; `thumbnail` skips `img.decode()` while `preview` awaits `img.decode()` even on a RAM hit. | **NO.** Starts with `thumbnail = nil, image = nil` (`ProgressView`), then launches `.thumbnail` and `.preview` `.task`s concurrently with no preview-first check. |
| **On a disk/IDB hit, does the UI still show thumbnail + crossfade?** | **YES — blurry thumbnail + 150 ms crossfade.** `thumbnail` hits `neighbors` RAM cache (~1 ms) while `preview` misses RAM and must decode from disk → `thumbnail` renders first → `ViewerImageLayers` animates placeholder opacity `1 -> 0` over `tween(150)`. | **YES (blurry thumbnail, NO crossfade) + initial spinner.** Spinner during `getBatch`, then `thumbnail` wins (`img.decode()` skipped) and renders `objectFit: 'cover'`, then swaps `src` directly to `preview` (`objectFit: 'contain'`) with no CSS crossfade. | **YES — blurry thumbnail + 150 ms crossfade.** `.thumbnail` is tiny and reads/decodes faster than `.preview` → `thumbnail` renders first (`scaledToFill`) → `withAnimation(.easeOut(duration: 0.15)) { image = decoded }` plays the 150 ms opacity crossfade. |
| **Do neighbor prefetches persist preview bytes?** | **Attempted, same bugs apply.** `ViewerScreen` prefetches priority `4` previews with `Momento-Cache-Unit`, so they go through `MediaCacheInterceptor`—but suffer the same `tee()` EOF/abort bug, cancel-on-navigation abort, and full-bitmap decode-then-discard (never added to `neighbors`). | **YES (when not cancelled).** `Lightbox` runs `viewerLoadPlan` priority `4` through `loadMediaAsset` → commits to IDB and publishes to `scheduler.previews` (`ObjectUrlCache`), then releases ref (kept warm in 160 MiB LRU). Still aborted if cancelled after `response.blob()`. | **YES (when not cancelled).** `ViewerPrefetcher` calls `cache.data(..., rep: .preview, priority: 4)` → `store(...)` writes to disk. No RAM cache; aborted if cancelled after download completes. |
| **Does a cache hit go through the async network load queue?** | **No** (`queue.loadAsset` runs `local()` before `queue.load`), **but** `local()` is async (`Dispatchers.IO` + Coil decode), uncoalesced, restarted on `generation` bump, and there is no sync memory check. | **No** (`loadMediaAsset` checks `ObjectUrlCache` then IDB before `scheduler.load`), **but** `useProgressiveImage` calls it asynchronously in `useEffect` and always awaits `img.decode()` on previews. | **No** (`MediaCache.data` checks `cached()` before `api.loads.load`), **but** `MediaCache` is an `actor` (async hop + disk `Data(contentsOf:)` + `setAttributes` mtime write) with no RAM cache for versioned media. |

---

## 3. Candidate-by-Candidate Verification

Evaluating each candidate hypothesis strictly from code:

1. **Size cap of `budget / 8`**:
   - **Present on all 3 clients**, **not the primary cause for normal photos**, but **can block large originals/Motion Photos/quota-constrained web**:
     - Android: `DiskMediaCache.kt:197-201, 254, 257, 372` (`budget / 8 - unit.cost - 512`; 64 MiB at default 512 MiB, 32 MiB at 256 MiB). Exceeding it sets `unit.blocked.add(MediaRep.preview)` persistently in `unit.meta`.
     - Web: `idbUnitStore.ts:383, 412, 443-444` + `limit.ts:30` (`budget = Math.floor(Math.min(limits[selected] * MiB, quota / 2))`). Exceeding `budget / 8` adds `'preview'` to `unit.uncacheable`. On quota-constrained browsers (private mode / Safari), `quota / 16` can be far below 64 MiB.
     - iOS: `MediaCache.swift:209, 254, 282, 290` (`limit / 8`; 64 MiB default). Exceeding it adds `.preview` to `entry.manifest.uncacheable`.
   - Because `/api/v1/media/:id/preview` serves the **original file** when `preview_path` is `None` (`src/backend/routes/media/mod.rs:712-723`, `src/backend/constants.rs:90-105`), any JPEG/PNG/WebP/Motion Photo larger than 32–64 MiB permanently hits this cap and stays uncached.

2. **Missing `assetVersion`**:
   - **Ruled out for normal imported media on current backend.**
   - Backend `map_media_response` (`src/backend/models/media.rs:38-44`) builds `asset_version = content_hash.map(|h| format!("{h}.{generation}"))`, verified across timeline, albums, places, faces, duplicates, get-batch, map media, and trash in `tests/backend/database/queries/media_versions.rs`.
   - All three clients decode `assetVersion` (`Models.kt:23`, `src/frontend/api/types.ts:29`, `src/ios/Core/Model/Models.swift:75`) and pass it to preview refs (`MomentoAsyncImage.kt:154`, `ViewerScreen.kt:373`, `Lightbox.tsx:290`, `viewerLoadPlan.ts:19,50`, `MediaViewer.swift:280`, `ViewerLoadPlan.swift:17`).
   - Only applies to unhashed/in-progress media (`content_hash == NULL`) or an older server, where clients intentionally fall back to unpersisted memory-only mode (`MediaUnitKey.kt:34`, `unitKey.ts:34`, `MediaAssetRef.swift:38-40`).

3. **Viewer using a different URL or cache key than the cache writer**:
   - **Ruled out on all 3 clients.**
   - Android: `ProgressiveMomentoImage` (`MomentoAsyncImage.kt:153-154`) computes `thumbnailPath().substringBeforeLast("/thumbnail") + "/preview"`, matching `repository.previewUrl(id)` (`MomentoRepository.kt:159, 163`) and `MediaCacheInterceptor.UNIT_PATH` (`MediaCacheInterceptor.kt:203`). Both writer (`MediaCacheInterceptor.kt:38-46, 98`) and reader (`MediaPrefetcher.kt:146-147`) call `ref.unitKey(namespace)` with `MediaRep.preview` and `CacheSubject.media`.
   - Web: `Lightbox.tsx:294`, `viewerLoadPlan.ts:21, 52`, and `loadMediaAsset.ts:17-18` all use `mediaApi.getPreviewURL(id)` + `unitIdentity(namespace, { mediaId, assetVersion })` + `rep: 'preview'`.
   - iOS: `MediaViewer.swift:280` and `ViewerLoadPlan.swift:17` both construct `MediaAssetRef(item.id, item.assetVersion, .preview)` with `rep: .preview`.

4. **Cancelled write on navigation (and non-EOF close on Android)**:
   - **CONFIRMED on all 3 clients**, plus a critical non-cancellation variant on Android:
     - Android: `MediaCacheInterceptor.kt:123-137` aborts on `close()` whenever `-1L` was never observed—both when `BitmapFactory` stops before EOF (even without navigation!) and when navigation cancels the coroutine.
     - Web: `loadScheduler.ts:142-149, 228-235` aborts `j.writer` and throws before `mediaCache.commit()` even after `response.blob()` resolves.
     - iOS: `MediaCache.swift:313, 323-326` checks `Task.checkCancellation()` after `api.assetResponse()` returns full `Data`, skipping `store(...)`, and `defer { finish(...) }` drops new units if `writers` reaches 0.

5. **Coil memory/disk cache disabled (Android)**:
   - **CONFIRMED as a direct root cause on Android** (`NetworkClient.kt:44-48`: `.diskCache(null).memoryCache(null)`).
   - Disabling Coil's `diskCache` makes Coil's `HttpUriFetcher` stream `responseBody.source()` directly into `BitmapFactoryDecoder` without draining to EOF—directly triggering the `MediaCacheInterceptor.tee()` EOF/abort bug.
   - Disabling Coil's `memoryCache` while `MediaPrefetcher.neighbors` only caches priorities `1` and `3` (`MediaPrefetcher.kt:135, 178`) leaves Android with **no in-memory preview cache whatsoever**.

6. **Viewer always rendering thumbnail placeholder first + 150 ms crossfade**:
   - **CONFIRMED on all 3 clients** (Android & iOS include the 150 ms crossfade from `12cb122`; Web shows spinner + blurry thumbnail swap with no crossfade).

7. **Cache lookup going through async load queue instead of sync memory check + fast disk/IDB lookup**:
   - **Partially confirmed (nuanced)**: Disk/IDB hits *do* bypass the network priority queue on all three clients (`MediaLoadQueue.loadAsset`, `loadMediaAsset`, `MediaCache.data`). **However**, none of the three performs a synchronous memory check before rendering, nor gates placeholder display on a fast local disk/IDB lookup—so local preview resolution still happens asynchronously *in parallel with* thumbnail resolution and loses the race.

---

## 4. Detailed Root Cause Analysis per Client

### 4.1 Android

#### Root Cause A1 — `MediaCacheInterceptor.tee()` aborts and deletes previews unless `read()` hits `-1L` (EOF)
- **Evidence**:
  - `src/android/app/src/main/java/io/github/yzard/momento/core/network/NetworkClient.kt:42-50`:
    ```kotlin
    ImageLoader.Builder(context.applicationContext)
        .okHttpClient { client }
        .diskCache(null)
        .memoryCache(null)
        .build()
    ```
  - `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaCacheInterceptor.kt:123-137`:
    ```kotlin
    override fun read(sink: Buffer, byteCount: Long): Long {
        val read = try { super.read(sink, byteCount) } catch (error: IOException) { abortCache(); throw error }
        try {
            if (!valid()) editor.abort()
            else if (read == -1L) editor.complete()
            else editor.append(sink, sink.size - read, read)
        } catch (_: IOException) { abortCache() }
        return read
    }
    override fun close() { try { super.close() } finally { abortCache() } }
    ```
  - `src/android/app/src/main/java/io/github/yzard/momento/core/cache/DiskMediaCache.kt:364-417`: `RepEditor` knows `expected` (`Content-Length`) and increments `written`, yet neither `append()` nor `close()` completes when `written == expected`. Calling `abort()` removes the editor and deletes the `.part` file (`part.delete()`).
  - `src/backend/constants.rs:90-105` & `src/backend/routes/media/mod.rs:708-723`: For `image/jpeg`, `image/png`, `image/gif`, `image/webp`, `image/avif`, and `image/bmp`, `requires_jpeg_preview` is `false`, so `preview_path` is `None` and `/api/v1/media/:id/preview` serves the **original file** directly with `Content-Length: file_size` (`src/backend/routes/file_stream.rs:100`).
- **Mechanism**:
  - With Coil `diskCache(null)`, Coil 2.7.0's `HttpUriFetcher` does not drain `responseBody.source()` into a cache file; it passes `responseBody.source()` directly to `BitmapFactoryDecoder` (`BitmapFactory.decodeStream`).
  - OkHttp's `FixedLengthSource` returns `read > 0` on the final chunk that brings `bytesRemaining` to `0`; `-1L` is only returned on an *additional* subsequent `read()` call.
  - Native Android/Skia decoders stop reading as soon as the primary image frame ends:
    - **JPEGs with trailing bytes after EOI (`0xFF 0xD9`)**—standard on Android Motion Photos (embedded MP4 trailer), Pixel/Samsung Ultra HDR gain-map JPEGs (MPF secondary image), and depth JPEGs—stop at `0xFF 0xD9` with `written < expected`. Coil closes the stream → `tee().close()` calls `editor.abort()` → **the `.part` file is deleted and never persisted**.
    - **WebP** (exact RIFF length), **PNG** (stops at `IEND`), and exact-buffer-multiple JPEGs can finish decoding at `written == expected` without triggering an extra `read()` for `-1L` → `tee().close()` STILL calls `editor.abort()` and deletes the complete `.part` file!
  - Existing unit tests (`tests/android/io/github/yzard/momento/core/cache/MediaCacheTest.kt:34, 173`) missed this because they call `it.body!!.string()`, which always drains to `-1L`.

#### Root Cause A2 — Versioned previews are NEVER cached in memory (`MediaPrefetcher.neighbors`)
- **Evidence**:
  - `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaPrefetcher.kt:131-137, 148-156, 178, 185`:
    - Line 135 (queue completion callback): `if (priority == 1 || priority == 3) neighbors.put(path, bitmap)`
    - Line 178 (disk hit callback): `if (priority == 1 || priority == 3) neighbors.put(key, bitmap)`
    - Line 185 (network hit): `if (unitKey == null) neighbors.put(key, it)` (unversioned only!)
  - Combined with Coil's `.memoryCache(null)` (`NetworkClient.kt:47`), **versioned previews (`priority == 0` focused, `priority == 4` neighbor) are NEVER stored in RAM**.
  - Meanwhile, **thumbnails (`priority == 1` focused, `priority == 3` neighbor) ARE cached in `neighbors`**.
  - Furthermore, even a `neighbors` hit in `MediaPrefetcher.load` is `suspend` and awaits `withContext(Dispatchers.IO) { readUnit(...)?.close() }` (lines 150-153) before returning; there is no synchronous memory lookup API.

#### Root Cause A3 — Viewer unconditionally races thumbnail against preview, rendering the blurry thumbnail + 150 ms crossfade even on a disk hit
- **Evidence**:
  - `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt:149-186`:
    - `thumbnail` and `preview` both initialize to `null` (no sync memory check).
    - `LaunchedEffect` (lines 157-174) waits until `onGloballyPositioned` sets `!bounds.isEmpty && pixels > 0` (at least one frame showing `MomentoImagePlaceholder(loading = true)` spinner).
    - It then launches `preview = MediaPrefetcher.load(..., previewRef(), 0, 0)` (in `launch {}`) and `thumbnail = MediaPrefetcher.load(..., thumbnailRef(), 1, pixels)` **concurrently**.
    - Because `thumbnail` hits `neighbors` RAM cache (~1 ms, no decode) while `preview` ALWAYS misses RAM and must either full-decode from disk (~30–150 ms) or re-download from network (Root Cause A1), **`thumbnail` almost always becomes non-null first**.
  - `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt:202-252` (`ViewerImageLayers`):
    - When `thumbnail` arrives first, it renders `Image(bitmap = placeholder.asImageBitmap(), contentScale = ContentScale.Crop)`.
    - When `preview` later resolves (even from disk!), line 220 captures `val previous = remember(preview) { thumbnail.takeIf { metadataAspect != null } }`, keeping the blurry thumbnail overlay, and lines 223-227 animate its `opacity` from `1f` to `0f` over **`tween(150)`** after `preview` paints.
    - Thus, **even on a 100% disk-cache hit, the user sees: spinner → blurry thumbnail → 150 ms crossfade → preview**.

#### Root Cause A4 — Generation churn & redundant/cancelled decodes on open, swipe, and close
- **Evidence**:
  - `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt:368-391, 510-523`:
    - `HorizontalPager` (line 510) uses default `beyondViewportPageCount = 0`, so swiping away disposes the previous page's `ProgressiveMomentoImage` state; swiping back recomposes it with `thumbnail = null, preview = null`.
    - When opening or settling on a page, `ViewerScreen`'s `LaunchedEffect(items, pagerState.settledPage)` calls `MediaLoadSession.begin(keep)` (line 376), bumping `MediaLoadSession.generation`.
    - `ProgressiveMomentoImage` includes `generation` in its `LaunchedEffect` key (`MomentoAsyncImage.kt:144, 157`). While `keep` preserves queued network jobs, **local disk reads/decodes (`local()` in `MediaPrefetcher.kt:169-180`) are outside `MediaLoadQueue` and uncoalesced**, so:
      1. `ProgressiveMomentoImage` starts disk decode #1,
      2. `MediaLoadSession.begin(keep)` bumps `generation`, cancelling #1 and starting disk decode #2,
      3. `ViewerScreen.kt:378-380` simultaneously launches `focus` (`priority == 0`) which misses `neighbors`, runs disk decode #3, and discards the `Bitmap`!
    - On closing the viewer, `ViewerScreen.kt:368` (`DisposableEffect(Unit) { onDispose { MediaLoadSession.begin() } }`) cancels all in-flight jobs (`cancelExcept(emptySet())`), cancelling OkHttp and aborting any preview write that hasn't hit `-1L` yet—even if bytes were already received and waiting on decode.

---

### 4.2 Web (Frontend)

#### Root Cause W1 — `useLightboxMedia` blanks the stage and forces a network `getBatch` on every open/index change
- **Evidence**:
  - `src/frontend/components/viewer/Lightbox.tsx:137-151, 593-601`:
    ```tsx
    useEffect(() => {
      const controller = new AbortController()
      setResult(null)
      ...
      void mediaApi.getBatch(ids, controller.signal).then((items) => { ... })
    ```
    - Every open and every Prev/Next navigation resets `result` to `null` and unmounts `LightboxStage`, showing `<Loader2 aria-label="Loading media" />` until `POST /api/v1/media/get-batch` completes over the network—even when returning to an item viewed moments earlier whose preview is already warm in `ObjectUrlCache` and IndexedDB.

#### Root Cause W2 — `useProgressiveImage` has no synchronous memory-cache check and forces `await img.decode()` on `preview` (but not `thumbnail`), guaranteeing thumbnail renders first even on a RAM hit
- **Evidence**:
  - `src/frontend/hooks/useProgressiveImage.ts:25-32, 48-74, 99-113`:
    - Initial state is always `{ mediaId, assetVersion, state: 'pending' }` (line 32), and `useEffect` resets it to `pending` again (line 48), including whenever `scheduler.beginGeneration()` bumps `generation` (lines 24, 120).
    - Lines 99-105 fire **both** `load(preview, 0, true)` and `load(thumbnail, priority, false)` concurrently without checking whether `preview` is already cached.
    - Inside `load()` (lines 62-66):
      ```ts
      if (large) {
        const img = new Image()
        img.src = asset.url
        await img.decode()
      }
      ```
    - `thumbnail` (`large === false`) skips `img.decode()` and calls `setImages({ thumbnailUrl: asset.url, state: 'ready' })` on the very first microtask after `loadMediaAsset` hits `ObjectUrlCache` (or IDB).
    - `preview` (`large === true`) awaits asynchronous full-image `img.decode()` **even when `loadMediaAsset` hit `scheduler.previews` (`ObjectUrlCache`) synchronously**.
    - Consequently, `Lightbox.tsx:303` (`const previewUrl = image.previewUrl ?? (aspect ? image.thumbnailUrl : undefined)`) renders `<img src={thumbnailUrl} style={{ objectFit: 'cover' }} />` first, and only swaps `src` to `previewUrl` (`objectFit: 'contain'`) after `img.decode()` resolves.
    - *(Note: Web `Lightbox` does **not** have the 150 ms opacity crossfade; it swaps `src` on a single `<img>` element.)*

#### Root Cause W3 — Navigation/close after bytes are fully received aborts IDB commit and skips `ObjectUrlCache.publish`
- **Evidence**:
  - `src/frontend/lib/mediaLoading/loadScheduler.ts:142-149, 228-238`:
    ```ts
    private cancel(j: Job) {
      ...
      j.controller.abort()
      if (j.writer) void mediaCache.abort(j.writer)
      ...
    }
    ```
    ```ts
    const blob = await response.blob()
    if (j.controller.signal.aborted) throw aborted()
    if (j.priority === 5 && blob.size > previewLimit) throw Error('Preview exceeds tile allowance')
    if (j.writer) {
      if (response.status === 200) await mediaCache.commit(j.writer, blob)
      else await mediaCache.abort(j.writer)
    }
    if (j.controller.signal.aborted) throw aborted()
    const cache = preview(j.priority) ? this.previews : this.thumbnails
    const pin = cache.publish(j.key, blob)
    ```
  - When `Lightbox` closes (`Lightbox.tsx:135`: `() => scheduler.beginGeneration()`) or jumps >2 items away, `cancel(j)` aborts `j.controller` and fires `mediaCache.abort(j.writer)` (deleting `writer.id` from `unit.reservations` in `idbUnitStore.ts:436-440`).
  - Even if `response.blob()` has already resolved with 100% of the preview bytes, line 229 throws `aborted()`, skipping both `mediaCache.commit` and `cache.publish`. Even if execution had entered `commit()`, a preceding `mediaCache.abort(j.writer)` invalidates `writer.id`, making `commit()` a no-op, and line 235 skips `cache.publish()`.
  - When fetches complete without cancellation, both focused (`priority: 0`) and neighbor prefetch (`priority: 4`, `Lightbox.tsx:154-171`) previews **do** persist to IDB and populate `scheduler.previews` (160 MiB `ObjectUrlCache`).

---

### 4.3 iOS

#### Root Cause I1 — Zero in-memory cache for versioned media (`MediaCache.memo` is only for unversioned items)
- **Evidence**:
  - `src/ios/Core/Storage/MediaCache.swift:88, 241-250, 325`:
    ```swift
    func cached(_ ref: MediaAssetRef, rep: MediaRep) -> Data? {
        guard let key = ref.unitKey(namespace: namespace) else { return memo.object(forKey: ref.path as NSString) as Data? }
        guard let record = self[media:key]?.manifest.reps[rep.rawValue] else { return nil }
        let dir = units.appending(path: key)
        guard let data = try? Data(contentsOf: dir.appending(path: record.file.uuidString)), data.count == record.size else { return nil }
        let now = Date()
        touch(key)
        try? FileManager.default.setAttributes([.modificationDate: now], ofItemAtPath: dir.appending(path: "unit.json").path)
        return data
    }
    ```
  - `memo` (`NSCache<NSString, NSData>`) is only read/written when `ref.assetVersion == nil`.
  - Every versioned preview lookup requires an async actor hop to `MediaCache`, a disk read (`Data(contentsOf:)`), a filesystem metadata write (`setAttributes`), and a fresh `UIImage(data:)` decode on `@MainActor` (`MediaViewer.swift:281`).

#### Root Cause I2 — `MediaPage` races `.thumbnail` against `.preview` and unconditionally animates a 150 ms crossfade even on a disk hit
- **Evidence**:
  - `src/ios/Feature/Viewer/MediaViewer.swift:229-288`:
    - `@State private var thumbnail: UIImage?` and `@State private var image: UIImage?` start `nil` on viewer reopen (or whenever `TabView` recreates a page), rendering `ProgressView()` (line 270).
    - Two separate `.task` modifiers run concurrently (lines 273 and 276): one fetches `.thumbnail` (`priority: 1`) and one fetches `.preview` (`priority: 0`).
    - Because `.thumbnail` is tiny (~20 KB) and reads/decodes far faster than a multi-MB `.preview`, `thumbnail` is set first while `image == nil`, rendering `Image(uiImage: thumbnail).resizable().scaledToFill()` (line 257).
    - When `.preview` finishes reading & decoding from disk, line 283 executes:
      ```swift
      withAnimation(reduceMotion ? nil : .easeOut(duration: 0.15)) { image = decoded }
      ```
      paired with `.transition(.opacity)` (lines 255, 257), causing the blurry thumbnail + 150 ms crossfade on every reopen even with 0 network traffic.
    - Additionally, `MediaViewer.swift:101-105` calls `prefetcher.focus(...)` → `api.loads.begin(...)` → `MediaLoadDisplay.shared.advance()` (`MediaLoadSession.swift:55`), bumping `revision` and cancelling/restarting both `MediaPage` `.task`s (`id: "\(active)-\(MediaLoadDisplay.shared.revision)"`).

#### Root Cause I3 — Cancellation after bytes are fully received skips `store(...)` and discards the preview
- **Evidence**:
  - `src/ios/Core/Storage/MediaCache.swift:311-335`:
    ```swift
    let incarnation = try begin(ref, rep: rep)
    let generation = epoch
    defer { finish(ref, incarnation: incarnation) }
    return try await api.loads.load(path: ref.loadKey(rep), priority: priority) {
        try await self.fetch(ref: ref, rep: rep, api: api, priority: priority, incarnation: incarnation, generation: generation)
    }
    ```
    ```swift
    let (data, http) = try await api.assetResponse(path: ref.path, priority: priority, headers: [:])
    try Task.checkCancellation()
    if epoch == generation && http.statusCode == 200 {
        if ref.assetVersion == nil { memo.setObject(...) }
        else { try? store(ref, rep: rep, data: data, contentType: http.mimeType, incarnation: incarnation) }
    }
    return data
    ```
  - If the user navigates away or closes `MediaViewer` (`onDisappear` calls `prefetcher.stop()` + `api.loads.begin()`, `MediaViewer.swift:119`) right after `api.assetResponse` finishes downloading `data`, `try Task.checkCancellation()` (line 323) throws before `store(...)` (line 326).
  - Furthermore, if the cancelled caller was the sole writer for a newly created unit, `defer { finish(...) }` (line 313 → line 268) deletes `self[media: key]` before a detached/non-cancellable `store` could commit unless `finish` is bound to the fetch task lifecycle rather than the caller's cancellation.
  - When fetches complete without cancellation, both focused (`priority: 0`) and neighbor (`ViewerPrefetcher.swift:19`, `priority: 4`) previews **do** persist to disk.

---

## 5. Recommended Fix (Do Not Apply Yet)

Aligned with the intended behavior:
- Preview bytes are written into the media unit on first load and survive navigation/cancel once fully received.
- Viewer checks the cache for preview **first** (sync memory check + fast disk/IDB lookup before deciding to show thumbnail placeholder); on a hit, display preview immediately with **no thumbnail placeholder, no crossfade, and zero network**.
- Neighbor prefetches also persist previews (and populate the bounded preview memory cache where appropriate).

### 5.1 Android

1. **Guarantee preview persistence into `DiskMediaCache` regardless of decoder EOF behavior or post-download cancellation**:
   - **In `MediaPrefetcher` / `MediaCacheStore`** (for versioned image units): Do **not** rely on Coil's streaming `BitmapFactoryDecoder` to drain OkHttp's `ResponseBody` to `-1L`. Instead, on a disk miss for a cacheable unit (`unitKey != null`), download the response body completely to EOF via `authenticatedHttpClient()` (carrying `Momento-Cache-Unit`) so `MediaCacheInterceptor` streams all bytes to EOF and publishes to `DiskMediaCache`, then decode the resulting `File` with Coil (`data(snapshot.file)`).
     - Wrap the final commit/publish step in `withContext(NonCancellable)` once all bytes have been read so navigation/close cannot abort a completed download.
     - For neighbor prefetches (`priority == 4`), downloading into `DiskMediaCache` without discarding a full-res `Bitmap` (or decoding directly into the preview memory LRU below) avoids wasted CPU and ensures neighbor previews are persisted even for Motion Photos / Ultra HDR / WebP / PNG.
   - **Defense-in-depth in `MediaCacheInterceptor.tee()` + `DiskMediaCache.RepEditor`** (`MediaCacheInterceptor.kt:123-137`, `DiskMediaCache.kt:364-417`):
     - In `RepEditor.append()`, if `expected >= 0 && written == expected` (and `valid()`), allow `tee()` to call `editor.complete()` immediately (or complete inside `close()` when `expected >= 0 && written == expected && valid()`), so any caller that reads all `Content-Length` bytes and closes without a trailing `-1L` read still commits cleanly.
2. **Add a bounded in-memory preview `Bitmap` LRU with synchronous lookup**:
   - In `MediaPrefetcher.kt`, add a separate byte-sized `LruCache<String, Bitmap>` for decoded previews (e.g., 32–64 MiB measured by `bitmap.allocationByteCount`, capped at a few full-screen bitmaps so previews don't evict the 24-entry thumbnail `neighbors` LRU).
   - Populate it on `priority == 0` (and optionally `priority == 4` if within byte budget) for both disk hits and network completions.
   - Expose a **synchronous, main-thread** `peekMemory(ref, namespace): Bitmap?` that returns the cached `Bitmap` without suspending (scheduling any disk `touch` asynchronously on `Dispatchers.IO` rather than blocking the return).
   - Expose a coalesced `loadLocalOnly(context, repository, ref, pixels): Bitmap?` (checks memory, then `DiskMediaCache.readUnit` + Coil file decode, never hitting network or `MediaLoadQueue`) so `ViewerScreen` and `ProgressiveMomentoImage` don't triple-decode the same file.
3. **Preview-first viewer state machine (no placeholder / no crossfade on cache hits)**:
   - In `ProgressiveMomentoImage` (`MomentoAsyncImage.kt:139-252`) when `viewer && focused && media.mediaType == "image"`:
     - Initialize `preview` synchronously during composition via `remember(media.assetVersion, media.id, repository, trashed) { MediaPrefetcher.peekMemory(previewRefSync, namespace) }` (using `LocalMediaOrigin` so the URL/key can be derived synchronously without `suspend repository.thumbnailUrl()`!).
     - Track `var previewFromCache by remember(...) { mutableStateOf(preview != null) }` and `var localChecked by remember(...) { mutableStateOf(preview != null) }`.
     - If `preview != null` from sync memory hit: render `preview` immediately on frame 0 — **no spinner, no thumbnail load/render, no crossfade, zero network**.
     - If `preview == null`: **first** run the fast local disk lookup (`loadLocalOnly(previewRef)`), holding off rendering the thumbnail placeholder until local check answers (or for a very short grace window, e.g. ~50–80 ms, showing a clean black stage rather than flashing a blurry thumbnail).
       - On disk hit: set `previewFromCache = true`, `preview = bitmap` → render `preview` directly with **no thumbnail placeholder and no 150 ms crossfade**.
       - On disk miss: set `localChecked = true`, now load/display `thumbnail` placeholder while fetching `preview` from network, and keep the 150 ms crossfade ONLY when `thumbnail` was actually shown before a network `preview` arrived (`!previewFromCache && previous != null`).
   - Stop cancelling local disk hits when `ViewerScreen`'s `MediaLoadSession.begin(keep)` bumps `generation` (only re-trigger on `generation` when a prior network load was cancelled, not while a local hit is decoding or already displayed).

### 5.2 Web

1. **Preserve completed downloads across navigation/cancel**:
   - In `src/frontend/lib/mediaLoading/loadScheduler.ts:142-149, 228-238`:
     - Do **not** call `mediaCache.abort(j.writer)` immediately inside `cancel(j)` once `response.blob()` has resolved (or track a `received` flag / let `fetchJob`'s `finally` handle `abort` only if `blob` was not received).
     - Once `const blob = await response.blob()` succeeds with `response.status === 200` (and passes the priority-5 size guard), **always** commit to IndexedDB (`await mediaCache.commit(j.writer, blob)`) and publish to `this.previews`/`this.thumbnails` (`cache.publish(j.key, blob).release()`), even if `j.controller.signal.aborted` became true after bytes arrived (only skip resolving aborted `listeners`, and guard against namespace change/logout).
2. **Synchronous memory-cache check + preview-first IDB lookup in `useProgressiveImage` / `Lightbox`**:
   - Expose a synchronous `peekMediaAsset(ref, rep, priority)` helper (checking `scheduler.tier(priority).acquire(key)` synchronously, touching IDB lazily) and an async `readCachedMediaAsset(ref, rep, priority)` helper (memory + IDB only, no network/queue).
   - In `useProgressiveImage.ts`:
     - When `focused && preview`: synchronously check `peekMediaAsset` in initial state/render (and release properly on unmount/change). On a synchronous `ObjectUrlCache` hit, set `previewUrl` immediately with **no `await img.decode()` gate delaying behind `thumbnail`**, and do **not** load/render `thumbnail` at all!
     - On a memory miss: await `readCachedMediaAsset` (IDB) **before** showing `thumbnailUrl`. Hold off rendering `thumbnailUrl` while the fast IDB lookup is pending (show blank stage rather than blurry thumbnail). On an IDB hit, publish to `ObjectUrlCache` and render `previewUrl` directly with no thumbnail placeholder.
     - Only on a confirmed memory + IDB **miss** should the viewer display `thumbnailUrl` while the network fetches `preview` (and run `img.decode()` before swapping from thumbnail to preview).
   - In `Lightbox.tsx`:
     - Avoid blanking the stage behind `setResult(null)` + `mediaApi.getBatch` on every open/reopen/swipe when the item's `Media` metadata (or at least `id`, `assetVersion`, `mediaType`, `width`, `height`) is already known from the caller or an in-memory session metadata map (retained across Lightbox close/reopen and window shifts, refreshed in the background if needed). Otherwise, even a synchronous `ObjectUrlCache` hit is hidden behind a `<Loader2>` spinner during the `getBatch` RTT!
     - Do not reset `images` to `pending` inside `useProgressiveImage` when `generation` increments if the current item already has its `previewUrl` displayed.

### 5.3 iOS

1. **Survive navigation/cancel once bytes are fully received**:
   - In `src/ios/Core/Storage/MediaCache.swift:311-335`:
     - Move `begin` / `finish` ownership into `fetch` (not `data()`'s caller-scoped `defer`), or keep the writer alive inside `fetch`.
     - Once `let (data, http) = try await api.assetResponse(...)` returns `200` with complete bytes (and `epoch == generation` and session namespace still matches), **always** `store(...)` into the disk unit and populate the memory cache **before** checking `try Task.checkCancellation()` to decide whether to throw to the cancelled caller.
2. **Add a bounded in-memory decoded preview/data cache (`NSCache`) for versioned media with synchronous lookup**:
   - In `MediaCache` (or a `@MainActor` / thread-safe `NSCache<NSString, UIImage>` keyed by `unitKey + "#preview"` with a byte cost limit, e.g., 32–64 MiB), store decoded viewer previews (and invalidate on `clear()` / logout).
   - Provide a synchronous `nonisolated func cachedPreviewImage(_ ref: MediaAssetRef) -> UIImage?` so `MediaPage` can check RAM synchronously in `init` / body without waiting for `.task`.
3. **Preview-first lookup & conditional crossfade in `MediaPage`**:
   - In `src/ios/Feature/Viewer/MediaViewer.swift:221-289`:
     - Check the synchronous memory cache first; if hit, initialize/set `image` directly with **no `ProgressView`, no thumbnail load, and no `withAnimation` crossfade**.
     - On a memory miss, check disk (`cache.cached(previewRef, rep: .preview)`) **first** before starting the `.thumbnail` load. Hold off showing `thumbnail` (keep black background) until the fast disk check completes (or a short grace window).
       - On disk hit: set `image = decoded` **without `withAnimation`** (no thumbnail, no 150 ms crossfade, zero network).
       - On disk miss: now load & show `thumbnail` while fetching `.preview` from network, and apply `withAnimation(reduceMotion ? nil : .easeOut(duration: 0.15))` **only** when transitioning from a visible `thumbnail` to a newly fetched `preview`.
     - Avoid cancelling an in-progress local preview hit when `MediaLoadDisplay.shared.revision` advances during `prefetcher.focus()`.

---

## 6. Reproduction Ideas & Tests to Add

### 6.1 Android (JVM unit tests — runnable via `./build_android_client.sh verify`)

1. **Reproduction & regression test for `MediaCacheInterceptor.tee()` non-EOF close (exact length & trailing-data JPEG)**:
   - Location: `tests/android/io/github/yzard/momento/core/cache/MediaCacheTest.kt`.
   - Case A (partial-read / trailing-bytes JPEG like Motion Photo / Ultra HDR): Serve a 200 response with `Content-Length: 100` where the caller reads only 80 bytes and calls `close()`. Verify current `tee()` aborts and leaves nothing on disk, whereas the downloader-drains-to-EOF path persists all 100 bytes and a second request hits disk with 0 network calls.
   - Case B (exact-length read without trailing `-1L`): Serve `Content-Length: 16` where the caller reads exactly 16 bytes (`source.read(buf, 16)`) and immediately calls `close()` without calling `read()` again for `-1L`. Verify `RepEditor` still completes and persists the 16 bytes into `DiskMediaCache`.
2. **Post-receipt cancellation persistence test**:
   - Location: `tests/android/io/github/yzard/momento/core/media/loading/MediaPrefetcherTest.kt` (or `MediaCacheTest.kt`).
   - Start a preview fetch, let the mock HTTP server finish delivering all bytes, cancel the caller coroutine immediately before/during decode/publish, then verify `DiskMediaCache.readUnit(unitKey, MediaRep.preview, now)` returns the persisted preview and a subsequent load makes **0 network calls**.
3. **Preview memory cache + open-close-reopen viewer state test (JVM)**:
   - Location: `tests/android/io/github/yzard/momento/core/media/loading/MediaPrefetcherTest.kt` and a JVM-testable viewer image state-machine helper (e.g. `ViewerImageLoadState` extracted from `ProgressiveMomentoImage` / `ViewerImageLayers` so it is testable without an emulator!).
   - Verify:
     1. First open (miss): transitions `checkingLocal -> showingThumbnail -> previewLoaded(crossfade = true)` and persists preview to disk + memory LRU (1 network preview request).
     2. Close and reopen (memory hit): `peekMemory` hits synchronously on initial state → `previewLoaded(crossfade = false)` immediately; `thumbnail` is never shown, `crossfade` is `false`, **0 network requests**.
     3. Clear memory LRU, reopen (disk hit): local disk lookup hits before placeholder is shown → `previewLoaded(crossfade = false)`; `thumbnail` is never shown, `crossfade` is `false`, **0 network requests**.
     4. Neighbor prefetch (`priority == 4`): persists preview into `DiskMediaCache` (and memory LRU if enabled), so swiping to neighbor hits cache directly with **0 network requests** and no thumbnail flash.
4. **Instrumented Compose test** (supplemental, `tests/android/instrumented/io/github/yzard/momento/core/ui/MomentoAsyncImageInstrumentedTest.kt`):
   - Open `ProgressiveMomentoImage` with `viewer = true, focused = true` and a real `DiskMediaCache` + counting OkHttp interceptor; close (remove from composition) and reopen; assert `viewerPlaceholder` test tag never appears, preview pixels render directly, and network request count stays at 1.

### 6.2 Web (Vitest + `fake-indexeddb` + Testing Library)

1. **Open-close-reopen viewer test (`tests/frontend/components/viewer/Lightbox.test.tsx`)**:
   - Activate a real namespace (`activateNamespace`) with `fake-indexeddb` + counting `fetch` stub returning distinct blobs/object-URLs for thumbnail and preview, and `Media` with `width`, `height`, and non-null `assetVersion`.
   - Open `<Lightbox>` on item 1 → wait for preview to render (`objectFit: 'contain'`, 1 preview `fetch`).
   - Unmount `<Lightbox>` (close) and re-render `<Lightbox>` on item 1 (reopen):
     - Assert **0 additional network requests** for `/preview` (and ideally no blocking spinner if metadata is cached).
     - Assert the rendered `<img>` shows the **preview URL directly** (`objectFit: 'contain'`) and **never renders the thumbnail URL (`objectFit: 'cover'`)** — even when `HTMLImageElement.prototype.decode` is held pending!
   - Clear `scheduler.clearMemory()` (simulating page reload / memory eviction while IDB still holds the preview), reopen `<Lightbox>` on item 1:
     - Assert **0 network requests** for `/preview`, and assert the thumbnail placeholder is **not** rendered while IDB lookup resolves, transitioning directly to the preview.
2. **Post-receipt cancellation persistence test (`tests/frontend/lib/mediaLoading/cache/loadMediaAsset.test.ts`)**:
   - Mock `fetch` returning a response whose `.blob()` resolves just as `scheduler.beginGeneration()` / `AbortController.abort()` cancels the viewer load.
   - Assert the preview blob is **still committed to `mediaCache` (IDB)** and published to `scheduler.previews`, so a subsequent `loadMediaAsset` call returns the preview with **0 additional `fetch` calls**.
3. **Neighbor prefetch persistence test (`tests/frontend/components/viewer/Lightbox.test.tsx`)**:
   - Open item 0 in `[0, 1]`, allow priority-4 neighbor prefetch for item 1 to complete, close/reopen or navigate to item 1, and assert **0 additional preview network requests** and direct preview display without thumbnail flash.

### 6.3 iOS (XCTest — verified on macOS Xcode)

1. **`tests/ios/Core/Storage/MediaCacheTests.swift`**:
   - Cancel caller task right after `URLProtocol` delivers the full 200 preview response → assert `cache.cached(previewRef, rep: .preview)` still returns the persisted bytes and a subsequent `cache.data(...)` makes **0 network requests**.
   - Verify versioned preview hits populate and read from the in-memory `NSCache` synchronously without touching disk on reopen.
2. **`tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift` / new `MediaViewerStateTests.swift`**:
   - Verify preview-first state resolution: memory hit and disk hit both produce `image != nil, thumbnail == nil, shouldAnimateCrossfade == false` with 0 network calls; only a local miss sets `thumbnail` and enables the 150 ms crossfade.

---

## 7. Uncertainties & Items Not Directly Runtime-Verified

1. **Exact proportion of the user's real library hitting the Android `tee()` non-EOF abort bug vs. the disk-hit thumbnail+crossfade race**:
   - Because I did not run an Android emulator/device or inspect the user's actual photo files, I verified from code that:
     - Backend serves originals verbatim on `/preview` for `image/jpeg`, `image/png`, `image/webp`, `image/gif`, `image/avif`, and `image/bmp` (`src/backend/constants.rs:90-105`, `src/backend/routes/media/mod.rs:712-723`).
     - Coil is configured with `.diskCache(null)` (`NetworkClient.kt:46`) and `MediaCacheInterceptor.tee()` only calls `editor.complete()` on `read == -1L` while `close()` calls `editor.abort()` (`MediaCacheInterceptor.kt:131-136`).
     - In Android's `JavaInputStreamAdaptor` (`BitmapFactory.decodeStream`), a plain JPEG whose final chunk underfills Skia's read buffer *can* trigger a trailing `read() == -1L` (so plain stripped JPEGs may succeed in writing to disk), whereas JPEGs with trailing MPF/Motion Photo/Ultra HDR gain-map data after `0xFF 0xD9`, WebP, PNG, or exact-buffer-multiple JPEGs do **not** read `-1L` and will be aborted.
   - Regardless of which files hit `tee().close()` abort vs. succeed on disk, **even on a 100% disk hit**, Android still exhibits the exact symptom reported by the user (blurry thumbnail renders first, followed by a visible reload/150 ms crossfade into the large image) because of Root Causes A2, A3, and A4. Both the persistence bug (A1) and the cache-first / memory-cache / placeholder-gating bugs (A2–A4) must be fixed together.
2. **Backend reverse proxy / transfer-encoding behavior in the user's deployment**:
   - Momento's Rust backend always sets `Content-Length` on `/preview` (`src/backend/routes/file_stream.rs:100`). If a reverse proxy strips `Content-Length` (chunked transfer encoding), `expected` is `-1L` in `RepEditor`, which only reinforces why draining the stream to EOF (rather than relying on `written == expected`) is the right primary fix on Android.
3. **iOS `TabView(.page)` page-retention behavior across OS versions**:
   - SwiftUI's `TabView(.page)` may retain immediate adjacent `MediaPage` `@State` while swiping ±1 (avoiding reload for immediate neighbors until evicted), whereas closing and reopening `MediaViewer` or swiping further away always recreates `MediaPage` with `image = nil, thumbnail = nil` and reliably reproduces the blurry thumbnail + 150 ms crossfade.
4. **Web `getBatch` metadata caching scope**:
   - `Lightbox.tsx` currently always calls `mediaApi.getBatch(ids)` on open and on every `windowKey` change (`Lightbox.tsx:136-148`) to obtain full `Media` metadata (including EXIF details shown in `MediaDetails`). The recommendation to avoid blanking the stage assumes either passing/caching known `Media` items across Lightbox reopen/navigation (still fetching full details in the background if missing) or seeding `LightboxStage` from already-loaded list items so a cached preview can paint immediately on frame 0.
