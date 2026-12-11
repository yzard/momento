# t47u investigation: viewer preview is not aspect-fit to the full viewport

- Repo: `/home/zyin/dev/momento`, HEAD `7f3cc9caff2c5214d11b571e1022b03a023732fd` (main, Android 1.0.20). I did not edit, commit, or stash anything.
- Scope: investigation only. I did not implement a fix and did not run any builds or tests.

## TL;DR

The bug affects **all three clients (Android, web, iOS)**. **1.0.19** (`12cb122`, "fix viewer placeholders" / t43u) introduced it, and **1.0.20** (`7f3cc9c`, t44u cache-first) kept it.

The root cause is a **mismatch in EXIF orientation between the metadata dimensions and the preview pixels**:

1. **Backend.** It stores `media.width/height` as the **raw, unrotated** stored dimensions. Exiftool runs with `-n` and reads `ImageWidth/ExifImageWidth/SourceImageWidth`. It never asks for `Orientation` and never swaps for orientations 5–8.
2. **Preview.** The preview JPEG (and the thumbnail) is generated with ImageMagick `-auto-orient ... -strip`. Its pixels are therefore already rotated upright.
3. **Clients.** Since 1.0.19, every client sizes the viewer box from the **metadata** aspect, `width / height`, and puts the preview inside that box with *fit/contain*. Phones store portrait photos as landscape sensor data (for example 4000×3000) with Orientation 6/8. So a portrait photo gets a **landscape box**. On a portrait phone that box fills the width but is short. The upright portrait preview is then fit-shrunk inside it again. The photo ends up scaled by about `r²` of the correct size (r = short/long side), centered, with black margins on all four sides. That matches the screenshot.

On a **landscape** phone the bug is mostly invisible. Both the correct box and the swapped box are height-limited, so the portrait image is 1080 px tall either way. This explains why it looks like an "only sometimes / only portrait" problem.

## The screenshot, measured

`/home/zyin/momento_refactor/viewer_small_bug.jpg` is 1848×2448 px. I measured it on a 1510×2000 downscale (factor 1.224).

- Image rect: x 455→1056, y 524→1476 (601×952). It is centered both ways: center (755.5, 1000) is the screen center.
- Image aspect r = 601/952 = **0.631** (portrait).

Prediction from the swapped-aspect hypothesis:
- The box gets aspect 1/r and fills the screen width W, so box height = W·r.
- The image fits inside that box, so image height = W·r and image width = W·r².
- Check: W·r = 1510 × 0.631 = **953** (measured 952). W·r² = 1510 × 0.398 = **601** (measured 601).

This check has no free parameters: `imageHeight / screenWidth == imageWidth / imageHeight` (0.630 vs 0.631). The exact geometry of "landscape metadata box, then portrait preview fit inside it" reproduces the screenshot. Other candidates do not produce this relation (see the checklist).

## Evidence: backend (shared cause)

- `src/backend/processor/metadata/mod.rs:499-537` `exiftool_metadata_arguments()`: `-json -n` plus `ImageWidth, ExifImageWidth, SourceImageWidth, ImageHeight, ExifImageHeight, SourceImageHeight`. **No `Orientation`.**
- `src/backend/executor/bounded_json.rs:801-813, 864-872`: `width = first_exif_i32([image_width, exif_image_width, source_image_width])`, and height the same way. No orientation handling.
- `src/backend/processor/metadata/mod.rs:494-495`: `metadata.width = data.width; metadata.height = data.height`.
- `src/backend/processor/metadata/generation.rs:302-303`: persisted unchanged (`MetadataValuesWrite { width: metadata.width, height: metadata.height, ... }`).
- `grep -ri orient src/backend` finds only `-auto-orient` in:
  - `src/backend/processor/thumbnails.rs:348` (thumbnail and preview generation, followed by `-resize {size}>` for `AspectRatioPreview` at :359-361 and `-strip` at :364). Preview pixels are therefore upright and carry no EXIF orientation tag.
  - `src/backend/executor/process.rs:1403-1429` `inspect_storage_oriented_image_dimensions` (`-auto-orient`), used only by face detection (`processor/face_detection/mod.rs:644`). The face code already knows raw dimensions are wrong for rotated images. Media dimensions never got the same treatment.
- No client has any orientation handling (`grep -i orientation` over Android, iOS, and frontend finds only unrelated UI uses).

Before 1.0.19 this inconsistency did no harm. The viewer drew the preview with `fillMaxSize` + `ContentScale.Fit` against the whole viewport (`git show 30ca3d8:.../MomentoAsyncImage.kt`: `Box(modifier…){ … contentScale = contentScale, modifier = Modifier.fillMaxSize() }`). The metadata aspect was not used. Commit `12cb122` (version.txt 1.0.19) added the metadata-aspect box on all three clients. `7f3cc9c` (1.0.20) kept it.

## Per-client analysis

Example: a "typical portrait photo" from a phone camera, stored as 4000×3000 with Orientation 6. Metadata = 4000×3000 (aspect 1.333). The preview bitmap is upright, 3:4. If the file really is stored 3000×4000 with Orientation 1, every client is correct today.

Viewports: portrait phone 1080×2400 px, landscape phone 2400×1080 px (Android px; iOS and web behave the same in pt / CSS px).

### Android

Files: `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt`, `.../feature/viewer/ViewerScreen.kt`.

- **Viewport.** `ViewerScreen.kt:516-541`: `HorizontalPager(Modifier.fillMaxSize())` contains `ViewerMedia(modifier = Modifier.fillMaxSize())`, which calls `ProgressiveMomentoImage(viewer=true, contentScale = ContentScale.Fit, modifier = modifier…graphicsLayer(scale, pan))` (`ViewerScreen.kt:719-756`).
- **`ProgressiveMomentoImage`** (`MomentoAsyncImage.kt:209-214`): `Box(modifier…)`. When `viewer && contentScale == Fit`, it calls `ViewerImageLayers(...)`.
- **`ViewerImageLayers`** (`MomentoAsyncImage.kt:237-279`):
  - `metadataAspect = media.width / media.height`
  - `aspect = metadataAspect ?: preview aspect`. **Metadata takes priority even after the upright preview bitmap is decoded.**
  - `Box(fillMaxSize, Center) { Box(Modifier.aspectRatio(aspect).clipToBounds()) { preview Image(fillMaxSize, ContentScale.Fit); placeholder Image(fillMaxSize, ContentScale.Crop) } }`
- **Shared box.** Yes. The preview and placeholder (thumbnail) share the `aspectRatio(aspect)` box.
- **Box size.** `Modifier.aspectRatio` under the centered Box's loose constraints tries max width first, then max height. Measured that way, it *is* a correct full-viewport aspect-fit of `aspect`:
  - Correct aspect 0.75, portrait phone: 1080×1440. Landscape phone: 810×1080.
  - **Bug (aspect 1.333), portrait phone:** box 1080×810. The 3:4 preview is fit inside it at **607.5×810**, so 56% of the correct linear size, with margins on all sides. This matches the screenshot.
  - **Bug, landscape phone:** box 1440×1080. The preview is fit inside it at 810×1080, which equals the correct size. Not visible.
- **Placeholder.** The thumbnail is a center-cropped square (`CroppedThumbnail`: `-thumbnail WxH^ -gravity center -extent`, `thumbnails.rs:350-357`). Drawn with `Crop` into the landscape box, it shows a wide horizontal band of the portrait photo. It then cross-fades to the much smaller preview, so the image visibly jumps or shrinks.
- **EXIF orientation honored?** In pixels, yes: the server auto-orients and strips. In the layout, **no**: the box uses unrotated metadata.
- **Zoom/pan basis.** `graphicsLayer(scale, translation)` sits on the outer full-viewport Box. `boundedViewerPan` (`ViewerScreen.kt:248-252`) uses `viewportSize` from `onSizeChanged` on that same Box. Zoom therefore has a full-viewport basis. It magnifies whatever is drawn, here the shrunken image. It does not cause the bug. Minor, existing issue: pan bounds come from the viewport, not the fitted image, so the user can pan into the letterbox on the short axis.
- **Cache-first path (t44u).** `ViewerPreviewState(memory)` (`MomentoAsyncImage.kt:138-147, 169-172`) only changes *when* `preview` becomes non-null. The size comes from `aspect`, which is metadata-first in both the memory-hit and miss paths. Ruled out as an independent cause.

### Web

File: `src/frontend/components/viewer/Lightbox.tsx`.

- `useDisplayedMedia` (`:290-337`):
  - `aspect = currentMedia.width / currentMedia.height` (metadata only).
  - `previewUrl = image.previewUrl ?? (aspect ? image.thumbnailUrl : undefined)`
  - `showingThumbnail = !image.previewUrl`
- `LightboxStage` (`:384-409`):
  - `<button className="flex h-full w-full items-center justify-center overflow-hidden" style={{containerType:'size'}}>`
  - `<img className="max-h-full max-w-full object-contain" style={{ ...zoom.imageStyle, aspectRatio: aspect, width: 'min(100cqw, ' + 100*aspect + 'cqh)', objectFit: showingThumbnail ? 'cover' : 'contain' }}>`
  - The container is the stage (`:556` `relative flex min-h-0 min-w-0 flex-1 … p-4`), so the basis is the full available viewport minus 16 px padding.
- **Shared box.** Yes. The same `<img>` element first shows the thumbnail (cover), then the preview (contain), inside a box of `aspect`.
- **Box size.** `width = min(100cqw, aspect·100cqh)`, `height = width/aspect`. That is a correct aspect-fit of `aspect`.
  - Portrait 390×844 CSS px (ignoring padding), correct aspect 0.75: 390×520.
  - **Bug (1.333):** box 390×292.5. The upright 3:4 preview is `object-contain`-ed inside it at **219×292.5**.
  - Landscape 844×390: bug box 520×390, preview 292.5×390, which is correct. Not visible.
  - Desktop browser windows are landscape, so desktop users rarely see it. Portrait mobile web and tall windows show it.
- **EXIF.** Pixels yes (server). Layout no.
- **Zoom/pan.** CSS `transform: translate() scale(ZOOM_SCALE)` on the `<img>` (`:282-286`). Its basis is the img box, which is shrunk in the bug case. It is correct once the box is right.
- **Secondary observation (not the t47u cause).** When metadata `width/height` is missing, `aspect` is `undefined`. The img then has no explicit width and only `max-w-full max-h-full`. It renders at its **natural pixel size and never upscales**. This is the "capped at intrinsic size" pattern. It would leave a small image only if the preview's natural size is smaller than the stage. Fix it together with the main bug.

### iOS

File: `src/ios/Feature/Viewer/MediaViewer.swift`.

- `mediaAspect` (`:238-242`): metadata `width/height` first, then `image.size`. Metadata priority again.
- Body (`:251-266`):
  - `fitWidth = min(viewport.width, viewport.height * aspect)`, `width = fitWidth * zoom * magnification`, `height = width / aspect`.
  - `Color.clear.frame(width,height).overlay { image.resizable().scaledToFit() | thumbnail.resizable().scaledToFill() }.clipped()`, centered in `frame(max(width, vw), max(height, vh))` inside a 2-axis `ScrollView`.
  - `viewport` is the `GeometryReader` of the page, so the basis is the full page.
- **Shared box.** Yes. The preview (scaledToFit) and thumbnail placeholder (scaledToFill) share the `width×height` frame.
- **Box size.** Correct aspect-fit math for `aspect`.
  - Portrait 390×844 pt, correct: 390×520.
  - **Bug:** frame 390×292.5, preview fit inside at **219×292.5**.
  - Landscape 844×390: frame 520×390, preview 292.5×390, which is correct.
- **EXIF.** `UIImage(data:)` of the stripped, upright JPEG has the right pixels. Layout uses unrotated metadata.
- **Zoom/pan.** The zoom multiplies `fitWidth`, so its basis is the fitted frame. ScrollView pans. Correct once the aspect is right. The zoomed content stays the shrunken image inside a larger clear frame, so zooming does not fix the bug.

## Candidate checklist

| Candidate | Verdict | Evidence |
|---|---|---|
| Pixel dimensions from metadata used as dp / CSS px / points | **Ruled out** | All three clients use metadata only as a ratio (`aspectRatio(aspect)`, `aspectRatio` + `min(100cqw, aspect·100cqh)`, `fitWidth = min(vw, vh*aspect)`). The screenshot image is smaller than 3000/4000 dp or px would be, and it fits the r² relation instead. |
| Container capped at image intrinsic size | **Ruled out for t47u** (Android/iOS). **Web secondary risk only when metadata dims are missing** | Android box = `aspectRatio` under the full-viewport Box. iOS frame from `viewport`. Web: `width:min(100cqw,…)` when aspect is known. Without aspect, the img has only `max-w/max-h-full`, so it renders at natural size and does not upscale. |
| EXIF-rotated width/height swap (orientation 5–8) | **CONFIRMED, root cause** | Backend stores raw `ImageWidth/Height` with no `Orientation` (`metadata/mod.rs:499-537`, `bounded_json.rs:864-872`). Previews are `-auto-orient -strip` (`thumbnails.rs:348,364`). Clients size the box from metadata first (`MomentoAsyncImage.kt:239-242`, `Lightbox.tsx:305-308`, `MediaViewer.swift:238-241`). Screenshot geometry matches exactly (image h / screen w = image w / image h = 0.63). |
| wrap-content / shrink-wrapped layout instead of fill | **Ruled out** | Android: `fillMaxSize` all the way down to `aspectRatio` (which is max-constraint driven). iOS: GeometryReader frame. Web: container-query width. (Except the web no-aspect case above.) |
| Scale / density / DPR mistake | **Ruled out** | No density or DPR math in any sizing path. The Android `density` uses in `ViewerScreen.kt` (1228-1292) concern only the info-pane drag. |
| ContentScale / object-fit / scaledToFit inside a box already smaller than the viewport | **CONFIRMED as the mechanism** (consequence of the EXIF swap) | Android `ContentScale.Fit` inside `aspectRatio(1.333)` (`MomentoAsyncImage.kt:257-267`). Web `object-contain` inside the `aspect` box (`Lightbox.tsx:399-406`). iOS `scaledToFit` inside the `width×height` frame (`MediaViewer.swift:256-260`). Each fits a 3:4 image into a 4:3 box, which gives r² shrink. |
| Zoom/pan or t44u cache-first path leaving a wrong size | **Ruled out as cause** | Android zoom is a `graphicsLayer` on the full-viewport Box, with scale 1 at rest and reset when the page is inactive (`ViewerScreen.kt:708-716`). The cache-first `ViewerPreviewState` changes only timing. iOS and web zoom multiply the (wrong) fitted box but do not create the error. Note: 1.0.20 kept metadata priority (`aspect = metadataAspect ?: preview…`) instead of preferring decoded preview dimensions. |

## Recommended fix (not applied)

1. **Backend, source of truth.** Persist display-oriented dimensions in `media.width/height`.
   - Add `Orientation` to `exiftool_metadata_arguments()` (with `-n` it is numeric 1–8).
   - Parse it in `RawExifMetadata` / `ParsedExifMetadata`.
   - Swap `width`/`height` when the orientation is 5, 6, 7, or 8.
   - Alternatively, use the oriented dimensions ImageMagick already computes during thumbnail/preview generation (`inspect_storage_oriented_image_dimensions`, `executor/process.rs:1403`). That is authoritative because it is the same `-auto-orient` used for the preview, but it adds a decode/identify pass. The exiftool tag is cheaper. Either way, keep it in the scheduled metadata stage.
   - Check HEIC (`irot`/`ispe` plus EXIF Orientation) and videos (ffprobe rotation side data), for consistency of stored data. Video viewers do not use the metadata aspect today, so they are not part of t47u.
   - Existing rows keep wrong dimensions until metadata is regenerated. Per AGENTS.md there is no migration framework. The fix needs either an explicit metadata reprocess of the library or the client defense below. Do not delete user data automatically.
2. **Clients, defensive and immediate.** Once the decoded preview exists, use **its** pixel dimensions as the aspect for the shared box. Use metadata only before the preview arrives, and only if it agrees (or swap it if its reciprocal matches the preview).
   - Android `ViewerImageLayers`: `aspect = preview?.aspect ?: metadataAspect`. The `previous`-thumbnail logic must still share that box.
   - Web `useDisplayedMedia`: take the aspect from the loaded preview's `naturalWidth/naturalHeight` (on `onLoad` or via the progressive-image hook) and prefer it over metadata.
   - iOS `mediaAspect`: prefer `image?.size` over metadata.
   - This fixes the final display for old data without waiting for reprocessing. The placeholder can still be briefly wrong for old rows. Backend fix (1) removes that.
3. **One fit function per client.** Extract `fitSize(viewport, imageW, imageH) = scale·(w,h)` with `scale = min(vw/w, vh/h)`, which upscales as well as downscales. Use it for the single box that both the placeholder and the preview fill. Draw the preview with `fillMaxSize`/`width:100%`/`resizable()` inside that box; Fit/contain becomes a no-op once the aspects agree.
4. **Web no-metadata case.** When no aspect is known yet, fill the stage (`width/height:100%` + `object-contain`) instead of relying on `max-w/max-h`, so the preview never renders at its natural size.
5. **Zoom/pan.** Keep zoom relative to the fitted box (iOS already is; web transform on the img is fine). On Android, optionally clamp pan with the fitted image size rather than the viewport so the user cannot pan into the letterbox (polish, not required for t47u).

## Tests I would add

- **Backend** (`tests/backend/executor/bounded_json.rs` or the mirrored `tests/backend/processor/metadata/...`):
  - Parse exiftool JSON `{"ImageWidth":4000,"ImageHeight":3000,"Orientation":6}` and expect 3000×4000.
  - Orientations 1–4 unchanged; 5–8 swapped; missing orientation unchanged.
  - Integration test with a real tiny JPEG fixture written under `build/tmp` with `Orientation=6`: stored dims equal the dims of the generated preview (assert `preview_w/preview_h == width/height`).
- **Android:**
  - JVM unit test (`tests/android/io/github/yzard/momento/feature/viewer/` or core/ui) for the extracted `viewerFitSize`:
    - (1080×2400, 3000×4000) → 1080×1440
    - (2400×1080, 3000×4000) → 810×1080
    - (1080×2400, 4000×3000) → 1080×810
    - small image (300×400) is **upscaled** to 1080×1440
  - Instrumented test, extending `tests/android/instrumented/.../core/ui/MomentoAsyncImageInstrumentedTest.kt`. Its current fixtures use matching metadata (`width = 8, height = 2`), so the rotated case was never covered.
    - Set `Media(width = 4, height = 3)` with a 3×4 preview PNG, in a fixed portrait host size.
    - Assert the preview node's bounds equal `min(vw/3, vh/4)·(3,4)`, within a 1 px tolerance.
    - Assert the placeholder node shares those bounds.
    - Run the same test in a landscape host size.
- **Web** (`tests/frontend/components/viewer/Lightbox.test.tsx`; the existing test at :66-86 only uses matching 800×200 metadata):
  - Metadata 4000×3000, preview decodes with natural 3000×4000 (mock `naturalWidth/Height` and fire `load`). Expect `style.aspectRatio === '0.75'` and `width === 'min(100cqw, 75cqh)'`.
  - With no metadata, expect a fill style rather than intrinsic sizing.
  - Optionally a Playwright layout check: bounding box equals `min(vw/w, vh/h)·(w,h)` at a portrait 390×844 viewport and a landscape one.
- **iOS** (`tests/ios/Feature/Viewer/`): unit-test the extracted fit function, plus a test that `mediaAspect` prefers the decoded image size when metadata is the reciprocal.

## Reproduction idea

Take any phone portrait JPEG stored landscape with `Orientation=6` (most phone camera shots), or make one with `exiftool -Orientation=6 -n` on a landscape JPEG. Import it and open it in the viewer on a portrait phone or narrow browser window. Expected bug: the image is about r² of full width (≈56% for 3:4), centered, with margins on all sides. On a landscape screen it looks correct. Confirm the data side with `SELECT width, height FROM media WHERE id=?` against the preview's decoded size: they are reciprocal.

## Uncertainties

- I did not run any client, test, or build, and I did not query the user's database. The root cause rests on code reading plus the exact match with the screenshot geometry. The specific photo's stored dimensions and Orientation tag are unverified. Checking `media.width/height` against its preview size would confirm it directly.
- The screenshot is 1848×2448 (aspect 0.755). That is more tablet/foldable-like than a typical phone. It may have been rescaled. The analysis depends only on ratios, so the conclusion holds either way.
- The photo's aspect measures ≈0.63, not exactly 3:4. It may be cropped or come from a non-4:3 sensor mode. This does not affect the mechanism.
- I did not check whether exiftool's `ImageWidth` for HEIC returns the unrotated `ispe` size on every file. Verify that with a fixture when implementing the backend fix.
- I did not verify whether a metadata-regeneration path exists for existing libraries. That decides whether the client-side defense (fix 2) is mandatory or only belt-and-braces. I recommend doing it anyway.
