# t52u investigation: the viewer filmstrip flickers on a left/right swipe (reviewer)

- Repo `/home/zyin/dev/momento`, `main` at `10638781b824ec27696e750ac7ad1bf6cff0a5ee`. Android
  ships 1.0.22.
- This is an investigation only. No code was changed, built, or run. No recording was made.
- Request (verbatim): "还有就是我在进入查看器左右滑动的时候那个媒体slider会闪烁，一并改好"
- "媒体slider" is the bottom thumbnail filmstrip: web `ThumbnailStrip`, Android
  `ViewerFilmstrip`, and iOS `MediaViewer.footer` → `viewerFilmstrip` (viewer_chrome_design.md §1).
- I read the Codex and Gemini reports and checked each claim I use below against the source
  myself. Where I disagree with them or limit what they claim, I say so.

Paths: `A/` = `src/android/app/src/main/java/io/github/yzard/momento/`, `W/` = `src/frontend/`,
`I/` = `src/ios/`.

---

## 1. Summary

The strip is **not** remounted per page on any client. On every client it is a sibling of the
pager or stage and is owned by the viewer. The flicker comes from three other things:

1. **Ready thumbnails are thrown away or repainted on every page change (main cause).** Each page
   change starts a new media-load *generation*. The generation is a counter that cancels obsolete
   downloads. The strip's image code also uses it as a "reload now" signal.
   - **Web:** the hook returns `undefined` for every ready URL. Every strip `<img>` loses its
     `src`, and then gets the same blob URL back asynchronously. The whole strip goes blank.
     **Certain from the code.**
   - **Android:** every visible cell reloads. Priority 2 is never kept in memory, so each cell
     reads the tiny from disk and decodes a new `Bitmap`. That new `Bitmap` is passed to Coil
     `SubcomposeAsyncImage` as a new model, and Coil has no memory cache here. Coil goes through
     `Loading` with no placeholder painter and draws nothing until the new request finishes.
     The whole strip goes blank at each page settle. The reload is certain from the code. The
     blank frame follows from Coil 2.7.0 behavior. I could not confirm that behavior on this
     host, so a frame capture must confirm it.
   - **iOS:** every visible cell re-reads and re-decodes on the main actor. The cell keeps its old
     `UIImage` until the new one is assigned, so there is **no blank**. The cost is main-thread
     decode work at the moment the page settles, which can cause a hitch.
2. **Fresh cells start as placeholders even when the tiny is cached.** No client can paint a
   cached strip thumbnail synchronously. A cell that is newly composed or re-created starts with
   a gray box, a spinner, or an icon. That happens when it scrolls into view, when the strip is
   recreated after the controls auto-hide (iOS on swipe, Android on tap), and on viewer entry.
3. **The scroll motion is not coordinated with the selection animation.**
   - **Web:** `scrollLeft` jumps by one stride instantly, while the cells' left and width
     transition over `duration-quick`. The strip jumps, then the cells slide.
   - **Android:** `animateScrollToItem` (spring) runs over the per-cell `animateDpAsState`
     width tween. Programmatic scrolls also feed the "user scrolled the strip, navigate to the
     centered item" handler. When the viewer opens, the strip sweeps from item 0 to the opening
     item.
   - **iOS:** `withAnimation` (default spring) for `scrollTo` runs over a 0.2 s `.smooth` width
     animation.

The 1.0.22 restyle (`1063878`) did **not** add any of these code paths. They predate it: the
Android generation-keyed reload since `7f3cc9c`, and the web generation gate since `12cb122`.
The restyle removed the glass panel behind the strip (web `GlassSurface`, Android
`MomentoGlassSurface`). Before that, a blank cell showed a uniform panel. Now it shows the black
canvas or the photo itself, with narrower cells and 2-unit gaps. That makes the same blank
frames much easier to see. This is the likely reason the user first noticed it now.

---

## 2. Per-client evidence

### 2.1 Web

| # | Evidence | Effect |
|---|---|---|
| W1 | `W/components/viewer/Lightbox.tsx:146,152`. On every `mediaId`/`windowKey` change: `setResult(null)`, then `scheduler.beginGeneration(keep)`. `keep` = preview + normal thumbnail URLs only | Generation +1 on every navigation. In-flight `tiny` jobs are cancelled |
| W2 | `W/lib/mediaLoading/loadScheduler.ts` `beginGeneration`: `this.generation++`, then all observers are notified synchronously | Every `useScheduledAsset` subscriber re-renders |
| W3 | `W/hooks/useScheduledAsset.ts:19` subscribes to `generation`. `:59` puts `generation` in the effect deps. `:60–66` returns `loaded.url` only if `loaded.generation === generation` | Every strip `<img>` renders `src={undefined}` in the same commit. React removes the attribute. The effect cleanup releases the held asset. The new effect calls the **async** `loadMediaAsset`, so even an `ObjectUrlCache` hit is restored only after a microtask, a state update, and a new commit. With `decoding="async"`, the browser can also delay painting the re-set `src`. **Every visible strip thumbnail goes blank on every navigation** |
| W4 | `W/lib/mediaLoading/cache/loadMediaAsset.ts:16` `resolveMediaAsset` already returns memory hits **synchronously** ("so the viewer can pin the URL before its first paint"). `StripImage` never uses it | A fix can be built from existing parts |
| W5 | `W/components/viewer/ThumbnailStrip.tsx:115–117`. The selected cell renders `StripImage` only if `currentVersion !== undefined \|\| versions[index] !== undefined`. W1 sets `currentVersion` to `undefined` until `getBatch` resolves | When the caller gives no `versions` (restored collections, `useCollectionLightbox.ts`), the **selected** cell unmounts its image on every navigation, even if it showed that image as a neighbor a moment before. That is a t44u rule ("the filmstrip waits for the focused version"), and it must keep working without dropping pixels that are already shown |
| W6 | `ThumbnailStrip.tsx:71–80`. A `useEffect` sets `element.scrollLeft = target` (instantly) on every index change. Cells use `transition-[left,width] duration-quick` | The strip jumps by one stride in one frame, then the old and new selected cells resize over ~150 ms. The selected cell is briefly off-center. This reads as a jolt |
| W7 | The same effect is a `useEffect`, not a `useLayoutEffect` | On open, the first paint is at `scrollLeft = 0`, and the next frame jumps to the opening item. This is the "进入查看器" frame |
| W8 | `Lightbox.tsx:392–420`. The stage `<button>` has mouse handlers only. There is no touch-swipe handler | Web has no swipe-to-page. The same flicker happens on every navigation (arrow keys, the ‹ › buttons, a strip tap) |

Ruled out on web: the strip is a sibling of `<LightboxStage key={currentMedia.id}>` and is never
keyed per item. Cell keys `${index}-${id}` are stable for a normal navigation. Strip opacity
follows `chromeVisible`, not the index. Nothing in the glass CSS reacts to the index.

### 2.2 Android

| # | Evidence | Effect |
|---|---|---|
| A1 | `A/feature/viewer/ViewerScreen.kt:323–330`. `LaunchedEffect(items, pagerState.settledPage)` calls `MediaLoadSession.begin(keep)`. `keep` holds only preview + thumbnail keys (`ViewerLoadPlan`) | Generation +1 at every page settle. In-flight `tiny` loads are cancelled |
| A2 | `A/core/ui/MomentoAsyncImage.kt:158,197–205`. `ProgressiveMomentoImage` collects `generation` and keys the thumbnail `LaunchedEffect` on it. The effect has **no** `thumbnail != null` guard. Compare `ScheduledThumbnail` at `:117`, which has the guard | Every visible strip cell calls `MediaPrefetcher.load(…, priority = 2, …)` again at every settle |
| A3 | `A/core/media/loading/MediaPrefetcher.kt:149,212,222`. The `neighbors` LRU stores only priority 1/3, or unversioned network results. Priority 2 for versioned media is **never** in memory | Each reload is a disk read + Coil decode, which makes a **new `Bitmap` instance** |
| A4 | `MomentoAsyncImage.kt:220–223` draws it with `SubcomposeAsyncImage(model = it, imageLoader = imageLoader)`. `A/core/network/NetworkClient.kt:44–47` builds that loader with `.memoryCache(null)`. Coil is 2.7.0 (`libs.versions.toml:15`) | A new `Bitmap` model is a new request. `AsyncImagePainter` resets to `State.Loading(placeholder = null)`, which draws nothing, until fetch/decode returns. Fetch/decode runs on Coil's fetcher dispatcher (IO), so it can't finish within the same frame. **Every visible strip cell is transparent for ≥ 1 frame at each settle.** Since 1.0.22, transparent shows the black canvas or the photo under the strip |
| A5 | `MomentoAsyncImage.kt:163,219`. `thumbnail` starts as `null`. There is no synchronous memory lookup for thumbnails. Compare `viewerState`, which uses `previewInMemory` | Any newly composed cell shows `MomentoImagePlaceholder` (a `surfaceVariant` box + 20 dp spinner), then A4's blank frame, then the image, even on a disk hit |
| A6 | `A/feature/viewer/ViewerChrome.kt:223` `rememberLazyListState()` starts at index 0. `:226–228` calls `animateScrollToItem(currentIndex)` | On entry at index N the strip animates from 0 to N and shows A5 placeholders along the way. This is the "进入查看器" sweep |
| A7 | `ViewerChrome.kt:229–245`. `snapshotFlow { isScrollInProgress }` treats **every** scroll stop as a user drag: it calls `interactionChanged` and then `navigate(centered)` when the centered item ≠ current. A6's programmatic scroll sets `isScrollInProgress` too | In fast swipes, a programmatic scroll that is cancelled mid-flight can stop on a neighbor. The handler then animates the pager back. The strip and the pager bounce. This is possible in the code; a trace would confirm how often it happens |
| A8 | `ViewerChrome.kt:283`. Each cell's width is `animateDpAsState(momentoQuickTween())`, while A6 scrolls with the default spring | Two motions with different curves and durations. The selected cell drifts off-center and then settles |
| A9 | `ViewerScreen.kt:519–543`. The bottom controls sit in `AnimatedVisibility`, which **disposes** them after the 3.5 s auto-hide | The next tap re-creates the strip at index 0, so A6 and A5 happen again. A swipe does not reveal the chrome on Android, so this is a reveal flash, not a swipe flash |
| A10 | `ViewerScreen.kt:321`. The strip follows `pagerState.currentPage`, which changes at 50 % of a drag | A drag that crosses half-way and comes back moves the selection forward and back. This is expected feedback, not a flash. It is kept |

Ruled out on Android: the strip is a sibling of `HorizontalPager`, not a page child. Its
`itemsIndexed` key is `item.id`. The `width` animation does not change `pixels`
(`max(w, h) = h`), so it does not restart loads. The `if (player != null)` video bar above the
strip is its own group, so the strip keeps its identity. `LocalMomentoBackdrop` switching on
photo↔video recomposes the strip but does not remount it, and the strip does not read it. The
edge-fade `canScrollBackward/Forward` reads only flip at the ends.

### 2.3 iOS

| # | Evidence | Effect |
|---|---|---|
| I1 | `I/Feature/Viewer/MediaViewer.swift:105–108`. The `.task(id: current preview ref)` calls `prefetcher.focus`, then `api.loads.begin(keeping: wanted)`, then `MediaLoadDisplay.shared.advance()` (`I/Core/Network/MediaLoadSession.swift:55`) | Revision +1 at every selection. In-flight `.tiny` loads are cancelled (they are not in `ViewerLoadPlan`) |
| I2 | `I/Feature/Library/MediaGrid.swift:17`. `RemoteImage.task(id:)` includes `revision` and has **no** `image == nil` guard. Compare `ProgressiveRemoteImage` at `:62` | Every visible strip cell re-reads its bytes (`MediaCache` actor) and runs `UIImage(data:)` on the main actor. The old image stays until it is replaced, so this is **not blank**. The cost is about 10–20 main-thread decodes at each settle, which can hitch the strip and the page animation |
| I3 | `MediaGrid.swift:14–16`. A fresh `RemoteImage` draws `.quaternary` + the `photo` symbol. `I/Core/Storage/MediaCache.swift:5–20,108` has a decoded memory cache for `.preview` only | A fresh cell in the `LazyHStack` (`MediaViewer.swift:162`) shows a placeholder until its async read finishes, even on a disk hit |
| I4 | `MediaViewer.swift:74` `.safeAreaBar(edge: .bottom) { if controls { footer } }`. `:88` `onChange(of: selected) { controls = true }`. The photo auto-hide fires after 4 s | **A swipe after the auto-hide inserts a new footer.** Every cell is fresh (I3 placeholders), and `onAppear { proxy.scrollTo(selected, .center) }` (`:188`) positions it. The whole strip pops in gray and then fills. This is the main iOS swipe flash |
| I5 | `MediaViewer.swift:189–191` uses `withAnimation { proxy.scrollTo(id, anchor: .center) }` (default spring). `:170` animates the width with `.smooth(duration: 0.2)` | Two different curves, as on Android (A8) |
| I6 | `MediaViewer.swift:178–180` writes `@State filmstripEdges` on the whole `MediaViewer` | The whole body is re-evaluated when the edges flip. This is minor and only at the ends |

Ruled out on iOS: the footer is outside the `TabView` pages, and only `MediaPage` has the
preview-ref `.id`. Cell `.id(item.id)` is stable. The glass action group is a sibling of the
scroll view. iOS cannot be built or run on this Linux host. Everything here comes from reading
the source.

---

## 3. Candidate checklist

| Candidate | Web | Android | iOS |
|---|---|---|---|
| Strip remounted/recomposed per page | **Ruled out** (sibling of the keyed stage) | **Ruled out** for paging. It recomposes, but `LazyRow` and cell state survive. Disposed on auto-hide (A9) | **Ruled out** while the controls are visible. **Confirmed** after the auto-hide: a swipe re-inserts the footer (I4) |
| Thumbnails reload / lose cached images | **Confirmed, main cause** (W1–W3): every ready `src` is dropped | **Confirmed, main cause** (A1–A4): reload + new Bitmap + Coil blank | **Confirmed reload, not blank** (I1–I2); hitch only |
| Placeholder flash on a cache hit | Selected cell on unknown version (W5) | **Confirmed** for fresh cells (A5) | **Confirmed** for fresh cells (I3, I4) |
| Scroll re-centering resets | **Confirmed**: instant `scrollLeft` jump (W6), first paint at 0 (W7) | **Confirmed**: entry sweep from 0 (A6), programmatic scroll → navigate feedback (A7), curve mismatch (A8) | **Confirmed**: curve mismatch (I5), re-center on re-insert (I4) |
| Key changes | Ruled out (`${index}-${id}`) | Ruled out (`item.id`) | Ruled out (`.id(item.id)`) |
| 1.0.22 glass/transparency | **Amplifier only**: the panel behind the strip was removed (`1063878`), so blank cells show the canvas/photo | Same. Backdrop switch on video recomposes without a remount | Glass group is a sibling. No direct trigger |
| Strip is a child of the pager | Ruled out | Ruled out | Ruled out |
| Cache-key / request-identity change | Ruled out for a known version. **Possible** if the version becomes known after an unversioned load (URL key → `unitKey#tiny`) | Ruled out (same namespace/id/version/rep). Only the generation changes | Ruled out (same ref). Only the revision changes |

## 4. Where I differ from the other reports

- **Gemini** says iOS clears nothing, and I agree. Its "guaranteed blank" for Android depends on
  Coil 2.7.0's `AsyncImagePainter` going through `Loading(null)` for a new `Bitmap` model. I
  agree that this is how Coil 2.x is written, but I could not confirm it on this host (no Coil
  sources or emulator here). The design therefore removes Coil from this path completely, so the
  fix does not depend on that question.
- **Codex** marks the Android empty frame as "unmeasured". I treat A4 as the most likely
  per-swipe cause, and the frame plan must confirm it. Codex also proposes scrolling only when
  the selection leaves the viewport. I keep the **centered** selection, because t48u
  (viewer_chrome_design.md §11.4) keeps `centeredFilmstripIndex` and "settle-to-center"
  navigation, which need the selected item to be at the center. "Only the selection moves" is
  then met by one coordinated glide of exactly one stride, with no repaint, as described in §5.
- I found one cause neither report gave as primary: **iOS footer re-insertion after the 4 s
  auto-hide, triggered by the swipe itself** (I4). On iOS this is the most visible strip flash.

## 5. Recommended fix

1. **Keep ready pixels across generations (all clients).** The generation cancels pending work
   and retries work that was cancelled. It never invalidates an image already shown for the same
   identity (account namespace, media id, version, rep).
   - Web: rewrite `useScheduledAsset`. It holds the asset while the identity is the same, seeds
     from `resolveMediaAsset` synchronously, and re-runs only if the last attempt was aborted.
   - Android: skip the reload when a large-enough bitmap is held, and draw the `Bitmap` with
     `Image` instead of `SubcomposeAsyncImage`.
   - iOS: skip the reload when an image is held.
2. **Paint fresh cells from memory on the first frame.**
   - Android: a bounded decoded strip-tiny LRU, read synchronously in composition.
   - iOS: a `DecodedTinies` NSCache next to `DecodedPreviews`, with a `nonisolated tinyInMemory`
     lookup that seeds `@State image` in `init`.
   - Web: a synchronous `ObjectUrlCache` acquire.
   - Warm the visible strip window ± 8 into memory, and keep those tiny loads out of the
     generation cancel.
   - Fall back to a same-version cached normal `thumbnail` for the first paint when the tiny is
     not cached yet.
3. **One motion per selection change.** Scroll by exactly the delta to center the new item, with
   the same duration and curve as the width change, and cancel any earlier motion.
   - Web: an rAF tween with the `duration-quick`/`ease-standard` values, plus `useLayoutEffect`
     for the initial position.
   - Android: `animateScrollBy(delta, momentoQuickTween())` and
     `rememberLazyListState(initialFirstVisibleItemIndex = index)`, hoisted so it survives the
     hide.
   - iOS: `.scrollPosition(id:anchor: .center)` changed inside
     `withAnimation(.smooth(duration: 0.2))`.
   - Reduce motion means instant on all clients.
4. **No feedback (Android).** Only a real user drag (`DragInteraction.Start` on the `LazyRow`'s
   interaction source) may end in `navigate(centered)` or `interactionChanged`. Programmatic
   scrolls never do.
5. **Strip state survives hidden controls.**
   - Android: hoist the `LazyListState` into `ViewerScreen`. Memory seeding (2) makes
     re-composition invisible.
   - iOS: keep the footer's scroll position in `MediaViewer` state. Memory seeding makes
     re-insertion paint immediately. Do not change when the controls show or hide.

Full file-level design: `docs/period_locate_design.md` Part B (t52u).

## 6. Uncertainties

- The user did not say which client or entry point. The t51u screenshots are Android, so Android
  is the most likely client.
- I could not measure the Android Coil `Loading(null)` frame on this host. The fix does not
  depend on it, but the "before" recording should show it.
- How often the A7 feedback bounce happens depends on swipe speed. It needs a trace.
- iOS is source-only. It cannot be built or recorded on Linux.
- Web stage: `setResult(null)` also shows a spinner on the **stage** until `getBatch` resolves.
  That is t44u territory and not the strip. I did not investigate it further, and it is not
  part of t52u.
