# Investigation t44u: viewer preview is not shown from the cache on reopen

- Repo: `/home/zyin/dev/momento`, branch `main`, HEAD `12cb1221f859b62d22b55d033babe96b01200441` (unchanged; working tree clean; no edits, no commits, stash untouched)
- Android shipping: 1.0.19 (includes the t43u 150 ms crossfade from commit 12cb122)
- Scope: investigation only. I read the code and did not run it. Nothing was implemented.

User report (verbatim): "那个大图似乎没有缓存, 我打开后再切回去,还是显示模糊的缩略图然后再load 大图, 大图应该缓存住, 然后查看器先找如果有缓存下来的大图就应该直接显示大图."

---

## TL;DR

The defect occurs on all three clients and has one shared cause: **every viewer is "thumbnail first, preview later" by design.** No client checks for a cached preview before it chooses what to paint. On every client the viewer page:

1. mounts with empty image state, so the first frames show a spinner or placeholder;
2. starts the thumbnail lookup and the preview lookup at the same time, asynchronously;
3. receives the thumbnail first, because it is smaller, comes from a memory LRU, and needs no full-size decode, and paints it;
4. receives the preview later, from a disk/IDB read plus a full decode, and crossfades over the thumbnail (Android and iOS: 150 ms; web: an instant swap after `img.decode()`).

This means **a perfect cache hit still looks exactly like the bug report**: blurry thumbnail first, then the large image. The "load large image" step is a local disk read plus decode, not a network request, but the user cannot tell the difference.

Two secondary defects make the hit slower or less reliable:

- **Android has no in-memory preview cache.** Coil's memory and disk caches are disabled. The app's decoded-bitmap `LruCache(24)` stores only thumbnails (priorities 1 and 3), never previews (priorities 0 and 4). So every reopen or swipe-back fully decodes the preview JPEG again from disk, which makes the thumbnail window longer. On a disk hit the focused preview is also decoded twice in parallel (by the screen-level plan and by the page).
- **Android only commits to the disk cache when the decoder reads to EOF.** The OkHttp tee calls `editor.complete()` only when a read returns `-1`, and `close()` aborts the editor. If Coil/BitmapFactory stops reading after the JPEG EOI marker without one more read that returns `-1`, or if the load is cancelled after the last byte but before that read, **a preview whose bytes were fully received is discarded.** I could not prove from the source in this repo whether Coil 2.7's decoder reads to EOF (the Coil sources are not available locally). This is the most likely reason an Android preview might not persist at all, and it must be verified on a device or with a test.

On web and iOS the bytes are persisted reliably, except for a narrow "fully received, then cancelled" window. On those clients the problem is only the render order: thumbnail first, preview later.

---

## 1. Android (1.0.19)

### 1.1 Files and evidence I read

- `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt`
  - `ProgressiveMomentoImage` (lines 138–199):
    - `thumbnail` and `preview` are `remember(...) { mutableStateOf<Bitmap?>(null) }`, so they start as `null` every time the pager page composes.
    - `LaunchedEffect(..., generation, pixels, visible, focused)` (l.157) returns early while `!visible || pixels == 0`. Nothing loads until the first layout pass reports `onGloballyPositioned` (l.181–184). The first frame is therefore always the placeholder.
    - When `focused`, it runs `launch { preview = MediaPrefetcher.load(context, repository, previewRef(), 0, 0) }` (l.160–169) **in parallel with** `thumbnail = MediaPrefetcher.load(..., thumbnailRef(), priority, pixels)` (l.170–173).
  - `ViewerImageLayers` (l.201–252):
    - if `thumbnail == null && preview == null`, it shows `MomentoImagePlaceholder(loading = true)` (spinner, l.215–217);
    - once the thumbnail arrives it is drawn (`placeholder = if (preview == null) thumbnail else previous`, l.221);
    - when the preview arrives, `previous = remember(preview) { thumbnail }` keeps the thumbnail **on top** of the preview at alpha 1, then animates it to 0 over `tween(150)` after the preview's first draw (l.220–227, 241–249). This is the t43u crossfade.
  - Because the layer is keyed on `remember(preview)`, **any new `Bitmap` instance for the same preview restarts the crossfade**. This happens when the `generation` key relaunches the effect and the preview is decoded again from disk, because previews are never memory-cached (see 1.2). The result is a thumbnail flash over an already-sharp preview.

- `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaPrefetcher.kt`
  - `private val decoded = lazy { LruCache<String, Bitmap>(24) }` (l.131). The queue's completion callback stores bitmaps only when `priority == 1 || priority == 3` (l.134–136), which are thumbnails.
  - In `load()` (l.143–188):
    - The memory shortcut `neighbors.get(key)` (l.148–156) can only hit thumbnails.
    - The local path (`queue.loadAsset(local = …)`, l.169–180) reads the unit file with `disk.readUnit(...)` on `Dispatchers.IO`, then **fully decodes it with Coil** (`decode(it.file, priority)`; for priorities 0 and 4 it calls no `request.size`, so the image is decoded at full resolution with `allowHardware(false)`). After that, `if (priority == 1 || priority == 3) neighbors.put(key, bitmap)` stores thumbnails only.
    - The network path (l.181–187) stores in `neighbors` only when `unitKey == null`.
  - `MediaLoadQueue.loadAsset` = `local() ?: load(...)` (l.114–115). The disk lookup does **not** go through the queue, which is good. But `local()` is not deduplicated: two concurrent callers for the same preview each read and decode the file.

- `src/android/app/src/main/java/io/github/yzard/momento/core/network/NetworkClient.kt` l.41–49: the image loader is built with `.diskCache(null).memoryCache(null)`. **Coil's memory and disk caches are both disabled.** `docs/architecture/android-media-cache.md` l.19 documents this as intentional.

- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaCacheInterceptor.kt`
  - `unitResponse` (l.97–121): on a hit, `cache.readUnit(key, ref.rep, now())` serves the file. On a miss it calls `prepare` → `chain.proceed` → `beginRep(ticket, rep, length, type)` → `tee(...)`.
  - `tee` (l.123–141) runs this logic inside `read()`:
    ```kotlin
    if (!valid()) editor.abort()
    else if (read == -1L) editor.complete()
    else editor.append(sink, sink.size - read, read)
    ...
    override fun close() { try { super.close() } finally { abortCache() } }
    ```
    **The commit happens only when the consumer issues a read that returns -1.** If the consumer closes the body after it has received every byte but before that final read, `close()` aborts the editor and deletes the `.part` file.
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/DiskMediaCache.kt`
  - `RepEditor.append` / `complete` / `abort` (l.364–418): `complete()` publishes only when `written == expected`. `append` never auto-completes when `written` reaches `expected`. `abort()` after `complete()` does nothing, so EOF followed by close is safe.
  - The per-unit cap is `budget / 8` (`beginRep` l.197; `append` l.372). With the default 512 MiB that is 64 MiB per unit, which does not limit a JPEG preview. The cap only matters if the user picks a small limit or the preview is the original file.

- `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt`
  - l.368: `DisposableEffect(Unit) { onDispose { MediaLoadSession.begin() } }`. Closing the viewer calls `MediaPrefetcher.cancelExcept(emptySet())` (see `MediaLoadSession.begin`). This cancels every in-flight preview worker: the Coil call and the OkHttp call are cancelled, so the tee aborts.
  - l.369–390: `LaunchedEffect(items, pagerState.settledPage)` runs the `ViewerLoadPlan`:
    - the focused preview at priority 0;
    - thumbnails at priorities 1 and 3;
    - after the focused preview completes, neighbor previews at priority 4;
    - after a 1 s delay, the idle ±2 neighbor previews.
    The decoded bitmaps from this prefetch are **thrown away**: `prefetch` ignores the return value, and priority 4 is never stored in `neighbors`.
  - l.717: each page is `ProgressiveMomentoImage(..., viewer = true, focused = active)`, where `active = page == index`. A neighbor page that is not focused loads only its thumbnail (priority 3). Its preview load starts **only after the page becomes `active`**, so a swipe always passes through the thumbnail.
- `MediaAssetRef.loadKey` / `unitKey` (`core/cache/MediaUnitKey.kt` l.35–41): the key is `unitKey#rep`, built from the namespace, origin, id, and assetVersion. Both the writer (the interceptor, through the `Momento-Cache-Unit` header from `ref.unitHeader`) and the reader (`MediaPrefetcher`, `previewRef()`) derive it the same way from `/api/v1/media/{id}/preview`. **There is no URL or key mismatch.** The server always provides `assetVersion` once a content hash exists (`src/backend/models/media.rs` l.39–43). If `assetVersion` is null, nothing is persisted, and the preview is not even memory-cached (`unitKey == null` → `neighbors.put` only on the network path).

### 1.2 Answers for Android

| Question | Answer |
|---|---|
| Is the preview written and retained? | It is written to the disk unit only if the decoder's read loop observes EOF before `close()` (`MediaCacheInterceptor.kt` l.131, l.136). It is **never** retained in memory: the `neighbors` LRU stores only priorities 1 and 3, and Coil's memory cache is `null`. When the disk write succeeds, it is retained under the normal LRU and `budget/8` rules. |
| On a disk hit, does the UI still show thumbnail + crossfade? | **Yes.** The first frame shows the spinner placeholder (`pixels == 0` gate). The thumbnail usually arrives first from the `neighbors` memory LRU, the preview follows after `readUnit` plus a full Coil decode, and `ViewerImageLayers` then runs the 150 ms crossfade from the thumbnail. A repeated `generation` relaunch decodes a new `Bitmap` and restarts the crossfade. |
| Is the cache lookup on the async queue? | No. `loadAsset` calls `local()` before queuing. But `local()` is still async (IO dispatch, then a Coil decode) and starts only after layout. There is no synchronous memory check for previews because no preview memory cache exists. |
| Do neighbor prefetches persist preview bytes? | They go through the same interceptor tee, so they persist exactly as reliably as focused loads, which depends on the EOF behavior. The decoded neighbor bitmap is discarded, so swiping to the neighbor decodes it again. |
| Write cancelled after the bytes are fully received? | **The bytes are lost** if the cancellation lands before the read that returns `-1`. Coroutine cancellation (viewer close → `MediaLoadSession.begin()` → `cancelExcept(empty)`, or a page leaving the plan) closes the body, and `close()` calls `abortCache()`. A decoder that never issues the final read also loses the bytes on a successful decode. |

### 1.3 Unverified: does Coil 2.7 read the preview body to EOF?

My reading of Coil 2.x is that `HttpUriFetcher` with `diskCache == null` returns a streaming `ImageSource(body.source())`, and `BitmapFactoryDecoder` passes `bufferedSource.inputStream()` to `BitmapFactory.decodeStream` and then closes it. Whether Skia's JPEG decoder issues one more read after the EOI marker depends on buffer alignment and is not guaranteed. I could not confirm this here: the Coil sources are not available locally, and Android builds must run in Docker. Thumbnails use the same path, so if this fails, thumbnail persistence also fails silently. That would be masked by the `neighbors` memory LRU during a session.

**Device check:** open one photo, close the viewer, and wait. Then look at Settings → cache usage: does the media item count or the byte count grow by roughly the preview size? Or run `./build_android_client.sh shell` and list `units/<key>/*.data` in the app's cache directory. Also check with the network turned off: does reopening the photo still show the sharp image?

---

## 2. Web

### 2.1 Files and evidence I read

- `src/frontend/hooks/useProgressiveImage.ts`
  - The initial state is `{ mediaId, assetVersion, state: 'pending' }` with no URLs (l.25–32). The effect runs after the first paint and immediately calls `setImages({ ..., state: 'pending' })` again (l.48), clearing any URLs.
  - For a focused viewer, `load(preview, 0, true)` and `load(thumbnail, priority, false)` start concurrently (l.92–106).
  - `load()` awaits `loadMediaAsset(...)` (l.50–56). For the preview it then also awaits `new Image(); img.src = asset.url; await img.decode()` (l.62–66) before calling `setImages`. The thumbnail has no decode step and sets `thumbnailUrl` as soon as its asset resolves. **Even when both are memory hits, the thumbnail renders before the preview.**
  - Deps include `generation` (l.112) from `scheduler.snapshot`. Every `beginGeneration()` re-runs the effect and resets to `'pending'`.
- `src/frontend/components/viewer/Lightbox.tsx`
  - `useLightboxMedia` (l.125–193): on every `mediaId` change it calls `setResult(null)` → `scheduler.beginGeneration(keep)` → **a network `POST /api/v1/media/get-batch`** → only then `setResult(...)` and the plan loads. While waiting, the Lightbox shows `Loader2` (l.600–601). **Every open or swipe makes a metadata network round trip before the image cache is even consulted.**
  - `LightboxStage` is keyed by `mediaState.currentMedia.id` (l.594–599), so it remounts per item. `useDisplayedMedia` (l.286–328) produces `previewUrl = image.previewUrl ?? (aspect ? image.thumbnailUrl : undefined)` and `showingThumbnail: !image.previewUrl` (`objectFit: cover` while the thumbnail shows, l.388). `isLoading` → `Loader2` (l.339–345).
  - `useEffect(() => () => scheduler.beginGeneration(), [])` (l.135): closing the viewer cancels all scheduler jobs.
  - The web has no CSS crossfade. The swap from thumbnail to preview is instant, but the thumbnail is still painted first.
- `src/frontend/lib/mediaLoading/cache/loadMediaAsset.ts` (l.14–40): this is the right order of checks, but it is async. It runs `tier.acquire(key)` (memory `ObjectUrlCache`, synchronous), then `await mediaCache.read(unitKey, rep)` (IDB), then `scheduler.load(...)`. The key is `unitKey#rep` from `unitIdentity(namespace, {mediaId, assetVersion})`, and the reader and the writer (`viewerLoadPlan`, `loadScheduler` target) use the same key. **There is no key mismatch.** The IDB lookup does **not** go through the load queue.
- `src/frontend/lib/mediaLoading/loadScheduler.ts`
  - The previews memory tier is `new ObjectUrlCache(160 MiB)` (l.39). It survives viewer close: `beginGeneration` cancels jobs but does not clear memory. Only `reset()` clears memory, on logout or namespace changes.
  - `fetchJob` (l.199–244): `mediaCache.begin` runs before the fetch, then `reserve`, then `response.blob()` (l.228). **After `blob()`, `if (j.controller.signal.aborted) throw aborted()` (l.229) runs before `mediaCache.commit` (l.232).** If `cancel()` fires after all bytes have arrived but before l.229 runs, the bytes are dropped, and `cancel()` has already called `mediaCache.abort(j.writer)`. When the abort races an in-flight `commit`, the result is safe: the IDB readwrite transactions serialize, and `update()` ignores a writer whose reservation is already gone. The window is narrow, a microtask gap. In practice, cancelled downloads that are still in progress are what get lost, and that is expected.
- `src/frontend/lib/mediaLoading/cache/idbUnitStore.ts`: the per-unit cap is `budget()/8` (l.412, l.443). The default 512 MiB gives 64 MiB, but `budget = min(limit, quota/2)` (`limit.ts` l.30), so browsers with a small quota (Safari private or ephemeral storage) can mark large previews `uncacheable`. This is not the general cause.
- `src/frontend/lib/mediaLoading/viewerLoadPlan.ts`: neighbor previews use priority 4 with `ref` + `rep: 'preview'`. They go through `scheduler.load` with a target and are committed to IDB **and** published to the memory preview tier. **Web neighbor prefetch does persist previews.**

### 2.2 Answers for web

| Question | Answer |
|---|---|
| Is the preview written and retained? | Yes. It is committed to IDB (`commit` l.232) and kept in the 160 MiB in-memory preview tier, which survives viewer close within the tab. |
| On a cache hit, is the thumbnail shown first? | **Yes.** First render → `Loader2` (and before that, the `get-batch` spinner). The effect then resolves both reps; the thumbnail commits first because the preview waits for `img.decode()`. Result: thumbnail (cover) → preview. There is no crossfade, but the blurry frame appears. |
| Is the lookup on the async queue? | No, but it is async (effect after paint → `loadMediaAsset` → IDB read). There is no synchronous memory read during render. |
| Does neighbor prefetch persist? | Yes. |
| Write cancelled after the bytes are fully received? | The bytes are dropped if the abort happens between `blob()` resolving and the l.229 check. This window is very narrow. If the abort happens after `commit` has started, the bytes persist. |

---

## 3. iOS

### 3.1 Files and evidence I read

- `src/ios/Feature/Viewer/MediaViewer.swift`, `MediaPage` (l.221–288)
  - `@State thumbnail: UIImage?`, `@State image: UIImage?` start as nil. Pages are recreated per `.id(MediaAssetRef(item.id, item.assetVersion, .preview))` (l.64).
  - Body: when both are nil → `ProgressView()` (l.270). If `image != nil`, it shows `Image(uiImage: image).scaledToFit().transition(.opacity)`. Otherwise, if `thumbnail != nil`, it shows the thumbnail `scaledToFill().transition(.opacity)` (l.254–258).
  - Two independent `.task(id: "\(active)-\(MediaLoadDisplay.shared.revision)")` blocks:
    - thumbnail: `cache.data(... .thumbnail, priority: 1)` → `thumbnail = UIImage(data:)` (l.273–275);
    - preview: `guard active, ..., image == nil` → `cache.data(... .preview, priority: 0)` → `UIImage(data:)` → `withAnimation(reduceMotion ? nil : .easeOut(duration: 0.15)) { image = decoded }` (l.276–287).
  - Both tasks require `active`, so a page that is being swiped in shows `ProgressView` until the selection settles. It then shows the thumbnail, then a **150 ms opacity crossfade** to the preview.
  - `revision` advances on every `MediaLoadSession.begin` (`Core/Network/MediaLoadSession.swift` l.55). `ViewerPrefetcher.focus` calls `begin` on every selection change (`Feature/Viewer/ViewerPrefetcher.swift` l.15). This restarts both tasks, and an in-flight preview task can be cancelled and requeued.
- `src/ios/Core/Storage/MediaCache.swift` (actor)
  - `data(ref:rep:api:priority:)` (l.304–317) checks `cached(ref, rep)` first, which is a synchronous `Data(contentsOf:)` disk read **on the actor**, then falls back to the load queue. A disk hit therefore never touches the network or the queue. However, **there is no in-memory cache for versioned units**: `memo` (NSCache) is used only when `assetVersion == nil` (l.242, l.325). No decoded `UIImage` cache exists either.
  - `fetch` (l.319–335): `let (data, http) = try await api.assetResponse(...)`, then **`try Task.checkCancellation()` (l.323) before `store(...)`**. If the shared work task is cancelled after the bytes have been received, the bytes are dropped.
  - The per-unit cap is `limit / 8` (`begin` l.254, `store` l.282–290). Same as the other clients; it does not limit a normal preview.
- `src/ios/Core/Network/MediaLoadSession.swift`
  - `load(...)` deduplicates by path. Each `Work.task` is its own `Task`.
  - `detach` cancels the work when the last client leaves (l.85–90). `cancel(except:)` cancels work outside the keep set (l.91–97).
  - `MediaViewer.onDisappear` calls `model.api.loads.begin(api:)` with an empty keep set (`MediaViewer.swift` l.119), which cancels every in-flight preview on close.
- `src/ios/Feature/Viewer/ViewerLoadPlan.swift` + `ViewerPrefetcher.swift`: neighbor previews (priority 4) call `cache.data(ref: MediaAssetRef(id, version, .preview), rep: .preview, ...)` with the same ref and key as `MediaPage`. **iOS neighbor prefetch persists previews to disk.** It keeps no decoded image.

### 3.2 Answers for iOS

| Question | Answer |
|---|---|
| Is the preview written and retained? | Yes, to the disk unit (`store`), unless it is cancelled at l.323. It is not kept in memory. |
| On a disk hit, is the thumbnail + crossfade shown? | **Yes.** `ProgressView` → thumbnail (smaller read and decode, and its task is usually scheduled first on the actor) → 150 ms `.opacity` crossfade to the preview. A page being swiped in shows `ProgressView` until it becomes active. |
| Is the lookup on the async queue? | No. The disk lookup happens before the queue, but it is an actor hop plus a synchronous file read, and only after the page's `.task` starts. There is no memory check during `body`. |
| Does neighbor prefetch persist? | Yes, the bytes are persisted. No decoded image is kept. |
| Write cancelled after the bytes are fully received? | **Dropped.** `try Task.checkCancellation()` runs before `store` (l.323). Closing the viewer (`onDisappear` → `begin` with an empty keep set) or a `revision`-driven task restart can cause this. |

---

## 4. Candidate checklist (confirmed or ruled out)

| Candidate | Android | Web | iOS |
|---|---|---|---|
| Size cap `budget/8` blocks the preview | Ruled out at the default 512 MiB (64 MiB per unit). Possible only with a tiny limit or very large original-as-preview | Ruled out at default. Possible when `quota/2` is small | Ruled out at default |
| Missing `assetVersion` | Persists only when present. The server sets it once `content_hash` exists. If null: no persistence and no preview memory cache | When null: memory tier only | When null: `memo` only |
| Viewer and writer use different URLs/keys | Ruled out (`unitKey#rep` on both sides) | Ruled out | Ruled out |
| Write cancelled on navigation | **Confirmed**: tee aborts on close before EOF. Cancellation after full receipt loses the bytes | Narrow window (l.229 before commit) | **Confirmed** (l.323 before store) |
| Coil memory/disk cache disabled | **Confirmed** (`NetworkClient.kt` l.46–47). The app LRU excludes previews | n/a | n/a (no decoded cache) |
| Viewer always renders the thumbnail placeholder first, then resolves the preview asynchronously (includes the t43u crossfade) | **Confirmed: primary cause.** Plus the `pixels == 0` first frame, the 150 ms crossfade, and the crossfade restarting on every new preview bitmap | **Confirmed: primary cause** (thumbnail is not gated by decode; preview waits for `img.decode()`) | **Confirmed: primary cause** (two independent tasks + 150 ms opacity transition) |
| Cache lookup goes through the async load queue | Ruled out (`loadAsset` local-first). The lookup is still async, starts after layout, and is not deduplicated | Ruled out (memory → IDB → queue), but runs after paint | Ruled out (`cached` before queue), but runs on the actor after `.task` starts |

---

## 5. Reproduction / test ideas

### Web (Vitest + jsdom + `fake-indexeddb`, which existing tests already use)

`tests/frontend/components/viewer/Lightbox.test.tsx` (or `tests/frontend/hooks/useProgressiveImage.test.tsx`):

1. Stub `fetch` to count `/preview` and `/thumbnail` GETs and to answer `get-batch`. Stub `URL.createObjectURL` → `blob:thumb` / `blob:preview`. Make `HTMLImageElement.prototype.decode` resolve on demand.
2. Render the Lightbox for media 1 with an `assetVersion`. Wait for `img[src="blob:preview"]`. Unmount, which closes the viewer.
3. Render it again for media 1. Assert:
   - `fetch` was not called again for `/api/v1/media/1/preview` or `/thumbnail`;
   - **no rendered frame** contains `blob:thumb` or the `cover` placeholder (record every committed `img.src` with a `MutationObserver`, or with a render-spy wrapper around `LightboxStage`);
   - the first `<img>` src is `blob:preview`.
4. Variant: clear the in-memory tier (`scheduler.clearMemory()`) before reopening, to force an IDB hit. Assert the same, with the spinner allowed but no thumbnail.
5. Variant: neighbor prefetch. Open item 1, let the priority-4 load for item 2 finish, swipe to item 2, and assert no preview GET and no thumbnail frame.
6. Scheduler unit test (`tests/frontend/lib/mediaLoading/loadScheduler.test.ts`): resolve `response.blob()`, call `scheduler.beginGeneration()` in the same tick, and assert that `mediaCache.read(unit, 'preview')` returns the blob. This test fails today if the abort lands before l.229.

Against current code, steps 3–5 fail: the thumbnail is committed before the preview because of the `img.decode()` gap.

### Android (JVM, `tests/android/...`; no Robolectric or Compose in the JVM tests)

1. `tests/android/io/github/yzard/momento/core/cache/MediaCacheTest.kt`, **decoder-style partial read**: use MockWebServer or the existing `client(cache) { response(...) }` helper with an `ETag`/`Content-Length` body. Read exactly `contentLength` bytes with `source.require(n); source.readByteArray(n)` **without** reading to EOF, then `close()`. Assert that `cache.readUnit(key, MediaRep.preview, clock)` is non-null. **I expect this to fail against current code**, because the tee commits only on `-1`. A second case: read all bytes, then cancel the call, and assert that the unit persists.
2. `tests/android/io/github/yzard/momento/core/media/loading/MediaPrefetcherTest.kt`: once the decision logic is extracted into a pure function, assert that a preview present in the decoded memory tier or on disk is returned by a **non-suspending/immediate** lookup, and that `MediaLoadQueue` is never invoked (the queue is already generic `<T>`, which is easy to test with `Int` payloads like the existing test does).
3. Instrumented (`./build_android_client.sh instrumented-test`, next to `MomentoAsyncImageInstrumentedTest.focusedThumbnailStaysVisibleUntilPreviewCompletes`): seed the disk unit with a preview, compose `ProgressiveMomentoImage(viewer = true, focused = true)`, and assert that `viewerPlaceholder` **never** exists (check with `mainClock.autoAdvance = false` and step frame by frame). Also assert that the fake `ImageLoader`/interceptor saw zero network requests.

### iOS (`tests/ios/Core/Storage/MediaCacheTests.swift`)

1. Create a `MediaCache` with a stub `APIClient` whose `assetResponse` returns data. Cancel the calling task after `assetResponse` returns but before `store`, then assert that `cached(ref, .preview)` is non-nil. This test fails today because of l.323.
2. Once a synchronous memory lookup exists (see 6), test that a stored preview is returned without the actor's disk read or `api` call. A UI test in `tests/ios/UI` can check that `viewerImage` is the preview on the first appearance after a close and reopen.

---

## 6. Recommended fix (not applied)

The shared principle is to **resolve the cached preview first and decide what to paint afterwards.** A placeholder or thumbnail is allowed only after the cache answers with a miss.

### Android

1. **Make preview persistence independent of decoder EOF.** In `MediaCacheInterceptor.tee`, call `editor.complete()` as soon as `written == contentLength` (known length) inside `read()`, not only on `-1`. Alternatively, make `close()` drain any remaining bytes and complete when the expected length was reached, so that only a truly short or invalid body aborts. Either way, once the bytes are fully received, cancellation must not drop them.
2. **Add a decoded preview memory tier.** Extend `MediaPrefetcher` with a byte-bounded `LruCache<String, Bitmap>` for previews (sized by `bitmap.allocationByteCount`), populated by priorities 0 and 4, including neighbor prefetch, the local path, and the network path. This lets a reopen or swipe-back hit memory synchronously. Keep the thumbnail LRU as it is.
3. **Check the cache before choosing the placeholder in `ProgressiveMomentoImage` / `ViewerImageLayers`.**
   - Initialize `preview` synchronously from the memory tier: `remember(...) { MediaPrefetcher.cachedPreview(ref) }`. This needs a non-suspending lookup using `repository.cacheNamespace()` and a URL that does not suspend. Today `previewRef()` is `suspend` because of `settingsStore.settings.first()`, so the origin must be passed in or cached.
   - On a memory miss, start the disk lookup **without waiting for `pixels`/layout**. Show **nothing** (black or transparent, no spinner, no thumbnail) until it answers or a short budget expires (for example 2–3 frames, about 50 ms).
   - If the disk hit arrives inside the budget, show the preview with no placeholder and no crossfade.
   - Start the thumbnail and the crossfade only on a real miss or after the budget expires.
   - Key the crossfade on "the placeholder was actually visible", not on `remember(preview)`, so that a new decode of the same preview never shows the thumbnail again.
4. Deduplicate the concurrent `local()` decode between the `ViewerScreen` plan and the page, for example by putting it under the same `MediaLoadQueue` key or an in-flight map.

### Web

1. In `useProgressiveImage`, for `focused` + `preview`, **initialize state synchronously** from the preview memory tier. This needs a sync `scheduler.tier(0).acquire(unitKey#preview)` exposed as, for example, `peekMediaAsset(ref, rep)`, with a matching release. Do not reset to `'pending'` when the preview is already held.
2. On a memory miss, call `mediaCache.read(unit, 'preview')` **before** starting the thumbnail. Hold the thumbnail (render nothing, or the plain background) until IDB answers or a small budget expires (for example `requestAnimationFrame` ×2 or about 50 ms). On a hit, publish and render the preview directly.
3. Do not let the preview's `img.decode()` lose the race to an already-resolved thumbnail. When the preview is a cache hit, set `previewUrl` without showing the thumbnail first, or delay the thumbnail until the decode settles within the budget.
4. In `loadScheduler.fetchJob`, once `response.blob()` has resolved, **commit before checking abort** (move the l.229 check after `commit`). The fully received bytes then persist even if navigation cancels the job. Optionally still skip `publish` to memory when aborted.
5. (Related) `useLightboxMedia` makes `get-batch` network calls before every item. Seed `currentMedia` from data already loaded by the caller, or from a small `Media` cache, so that a cached preview can render without waiting on metadata.

### iOS

1. In `MediaCache.fetch`, **store before `Task.checkCancellation()`**. The l.323 check should only gate the return to a cancelled caller, not persistence.
2. Add a decoded memory tier: an `NSCache<NSString, UIImage>` for the preview keyed by `loadKey(.preview)`, outside the actor or `nonisolated` behind its own lock, so that `body` or `MediaPage.init` can read it synchronously. Neighbor prefetch should fill it, decoding with `UIImage.preparingForDisplay()` off the main thread.
3. In `MediaPage`, initialize `image` from the memory tier (`_image = State(initialValue: …)`). Otherwise run the preview disk lookup first. Render neither `ProgressView` nor the thumbnail until it answers or a short budget expires. On a hit, set `image` without `withAnimation`. Start the thumbnail task only after a miss. Allow loading for non-`active` pages adjacent to the selection, so a swiped-in page is already sharp.
4. Avoid restarting the preview task on `revision` bumps when the same preview is already loading or loaded. Use a task id based on the ref, not on `revision`, and keep `revision` only for retries.

---

## 7. Tests to add (summary)

- **Web:** `Lightbox` open → close → reopen shows `blob:preview` as the first and only image src, with zero preview or thumbnail GETs. Repeat with the memory tier cleared (IDB hit) and for a neighbor reached after prefetch. Add a scheduler test where a cancel after `blob()` still persists to IDB.
- **Android JVM:** an interceptor test showing that a body read to exactly `Content-Length` and then closed, without an EOF read, persists the unit. A test showing that a call cancelled after full receipt persists. Prefetcher or decision-function tests: a memory or disk preview hit returns immediately and never enqueues or requests.
- **Android instrumented:** a seeded unit means `viewerPlaceholder` never appears and no network request is made on composition.
- **iOS:** `MediaCacheTests` for store-before-cancellation. Memory hit without an actor disk read or API call. Optionally a UI test for reopen.

---

## 8. Uncertainties

1. **Whether Coil 2.7 / BitmapFactory reads the HTTP body to `-1` on Android.** This decides whether Android previews (and thumbnails) persist at all on first load. The code makes persistence depend on it, but I could not confirm the actual decoder behavior from sources available locally. The partial-read JVM test in §5 shows the interceptor's fragility either way. A device check (cache usage, or reopening offline) will confirm whether this is happening in 1.0.19.
2. I did not run any client. The ordering claims ("the thumbnail usually wins") follow from the code: smaller bytes, a memory LRU hit for thumbnails, the preview awaiting a full decode or `img.decode()`. They are not measured timings. On a very fast device the gap may be one or two frames, but the thumbnail frame is still structurally possible on every client.
3. iOS SwiftUI `TabView(.page)` may keep off-screen page state alive longer than I assumed. If it does, swiping back without closing could keep `image`. Closing and reopening the viewer always recreates `MediaPage` state, which matches the report.
4. Web `budget = min(limit, quota/2)`: on browsers with a small quota, `budget/8` could mark a large preview `uncacheable` for that unit. This is not the general cause, but it is a possible per-browser variant.
5. Android previews served from originals (no `preview_path`, served as `mime_type`) could exceed `budget/8` with a small cache limit and would then be marked `blocked`. This is an edge case.
