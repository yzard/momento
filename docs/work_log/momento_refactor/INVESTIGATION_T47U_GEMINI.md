# Investigation Report: Bug t47u — Viewer Large/Preview Image Not Scaled to Maximum Viewport Fit

- **Repository**: `/home/zyin/dev/momento`
- **Branch / HEAD**: `main` @ `7f3cc9caff2c5214d11b571e1022b03a023732fd`
- **Shipping Android Version**: `1.0.20` (`12cb122` was `1.0.19`, `7f3cc9c` bumped to `1.0.20`)
- **Screenshot Analyzed**: `/home/zyin/momento_refactor/viewer_small_bug.jpg`
- **Regression Origin**: Commit `12cb122` (*"Add versioned face and place thumbnail cache and fix viewer placeholders"*, Android `1.0.19` / t43u), preserved unchanged in `7f3cc9c` (Android `1.0.20` / t44u).

---

## Executive Summary

Bug **t47u** is caused by a **two-part interaction** introduced in commit `12cb122` across **all three clients (Android, Web, and iOS)** combined with **unoriented EXIF dimensions persisted by the backend**:

1. **Backend stores raw, unoriented pixel dimensions (`width`, `height`) without honoring EXIF `Orientation` (values 5–8)**:
   - `exiftool_metadata_arguments()` (`src/backend/processor/metadata/mod.rs:499-537`) never requests `Orientation`.
   - `parse_exif_metadata()` (`src/backend/executor/bounded_json.rs:802-814, 864-873`) saves raw sensor `ImageWidth` / `ImageHeight` directly into SQLite `media.width` / `media.height`.
   - Smartphone portrait photos typically store sensor pixels in landscape (`W > H`) with EXIF `Orientation = 6` or `8` (90°/270° rotation). Meanwhile, `/api/v1/media/:id/preview` either runs ImageMagick `-auto-orient` (for HEIC/RAW/TIFF previews in `src/backend/processor/thumbnails.rs:348`) or serves the original JPEG/WebP bytes whose EXIF orientation is honored by Coil (Android), browser `<img>` (Web), and `UIImage(data:)` (iOS). As a result, **the API metadata reports a landscape aspect ratio `1/r`, while the decoded preview renders upright with portrait aspect ratio `r`**.
2. **All three clients lock the viewer box to `media.width / media.height` even after the oriented preview loads, and then aspect-fit the preview inside that wrong-shaped box**:
   - **Android** (`MomentoAsyncImage.kt:242`): `val aspect = metadataAspect ?: preview?.let { it.width.toFloat() / it.height }`
   - **Web** (`Lightbox.tsx:305-308, 402-404`): `aspectRatio: displayed.aspect` and `width: min(100cqw, 100 * aspect cqh)` computed exclusively from `currentMedia.width / currentMedia.height`, never updated from `naturalWidth / naturalHeight`.
   - **iOS** (`MediaViewer.swift:238-242`): `mediaAspect` returns `CGFloat(item.width) / CGFloat(item.height)` before checking `image?.size`.
   - On a portrait screen of width $V_w$, locking the container box to the inverted landscape ratio $1/r$ caps the box height to $B_h = V_w \cdot r$. Fitting the upright portrait preview (aspect $r$) inside that $V_w \times (V_w \cdot r)$ box via `ContentScale.Fit` / `object-fit: contain` / `.scaledToFit()` shrinks the photo a second time to $(V_w \cdot r^2) \times (V_w \cdot r)$ — leaving large black margins on all four sides.

### Mathematical Verification Against `/home/zyin/momento_refactor/viewer_small_bug.jpg`

Direct pixel measurement of the screenshot:

| Measurement | Observed Value |
|---|---|
| Screenshot viewport (`Vw × Vh`) | `1848 × 2448` px (portrait foldable/tablet, aspect `0.7549`) |
| Rendered photo bounds | `x = 556..1292` (`Iw = 737` px), `y = 641..1807` (`Ih = 1167` px) |
| Centering margins | Left `556` / Right `555`; Top `641` / Bottom `640` (centered within 0.5 px) |
| Rendered photo aspect `r = Iw / Ih` | `737 / 1167 = 0.63153` (`~12:19` portrait) |
| Height fraction of viewport width `Ih / Vw` | `1167 / 1848 = 0.63149` |
| **Predicted `Iw = Ih² / Vw` under EXIF-swap model** | **`1167² / 1848 = 736.95 px` vs observed `737 px` (0.05 px error!)** |

Explanation of the exact pixels in the screenshot:
- The photo's upright aspect ratio is $r \approx 0.6315$, so its unoriented EXIF metadata aspect is $1/r \approx 1.5835$.
- `Box(Modifier.aspectRatio(1.5835))` inside `1848 × 2448` lays out as **`1848 × 1167`** (`y = 641..1807`).
- `Image(..., modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)` fits the upright `0.6315` portrait bitmap into `1848 × 1167`, producing **`737 × 1167`** (`x = 556..1292`, `39.88%` of viewport width, `47.67%` of viewport height).
- Properly fitted to `1848 × 2448`, this same portrait photo should render at **`1546 × 2448`** (touching top and bottom edges).

### Secondary Web-Only Sizing Bug Found

On **Web** (`src/frontend/components/viewer/Lightbox.tsx:396-407`), when `currentMedia.width` or `currentMedia.height` is missing (`displayed.aspect === undefined`), `width` and `aspectRatio` are both omitted, leaving only `className="max-h-full max-w-full select-none object-contain"`. Any image whose natural dimensions are smaller than the stage viewport is capped at its intrinsic CSS pixel size instead of scaling up to fill the viewport.

---

## Backend Root Cause (Shared Across All Clients)

### Evidence
1. **`src/backend/processor/metadata/mod.rs:499-537`** (`exiftool_metadata_arguments`):
   - Runs `exiftool -json -n` with explicit tag allow-list: `ImageWidth`, `ExifImageWidth`, `SourceImageWidth`, `ImageHeight`, `ExifImageHeight`, `SourceImageHeight`, etc.
   - **`Orientation` is not requested.**
2. **`src/backend/executor/bounded_json.rs:802-814, 864-873`** (`RawExifMetadata`, `parse_exif_metadata`):
   - Reads raw unoriented `ImageWidth`/`ExifImageWidth`/`SourceImageWidth` into `width` and `ImageHeight`/`ExifImageHeight`/`SourceImageHeight` into `height`.
   - No `Orientation` field is deserialized and no width/height swap is performed for EXIF orientations `5`, `6`, `7`, or `8`.
3. **`src/backend/processor/thumbnails.rs:346-369`** (`generate_image_variant`) and **`src/backend/processor/thumbnails.rs:224`** (`generate_image_preview_prepared`):
   - Generated previews (HEIC, RAW, TIFF via `requires_jpeg_preview` in `src/backend/constants.rs:90-107`) invoke ImageMagick with `-auto-orient`, rotating pixels upright. Line 224 explicitly tolerates swapped output dimensions (`output_dimensions != (dimensions.1, dimensions.0)`), yet `generation.rs:302-303` still persists the unoriented `exiftool` `metadata.width` / `metadata.height`.
   - Native formats (JPEG, WebP, PNG, AVIF, BMP, GIF) are served directly from `Originals` by `resolve_preview_path()` (`src/backend/routes/media/mod.rs:708-723`), retaining their EXIF `Orientation` tag, which all three client image decoders apply on decode/render.
4. **Video note (`src/backend/executor/bounded_json.rs:907-993`)**:
   - `RawFfprobeStream` also reads raw `width` and `height` without checking display-matrix rotation tags/side-data. While videos do not use the photo aspect-ratio box in the viewer, video dimensions in metadata sheets have the same unoriented behavior.
5. **Existing database rows**:
   - Production SQLite databases already contain unoriented `width` and `height` for previously imported EXIF-rotated photos, and `media_metadata_sources` only stored the filtered `exiftool` JSON without `Orientation`. Therefore, **clients cannot rely solely on a backend fix**; clients must also prefer the decoded preview's actual oriented dimensions once available.

---

## Per-Client Analysis

### 1. Android

#### Code Evidence
- `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt:499-543, 693-757`
- `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt:150-280`
- `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaPrefetcher.kt:166-225`
- `src/android/app/src/main/java/io/github/yzard/momento/core/network/NetworkClient.kt:42-50`

#### Root Cause
In `ViewerImageLayers` (`MomentoAsyncImage.kt:237-279`), added in commit `12cb122`:
```kotlin
val width = media.width
val height = media.height
val metadataAspect = if (width != null && width > 0 && height != null && height > 0) {
    width.toFloat() / height
} else null
val aspect = metadataAspect ?: preview?.let { it.width.toFloat() / it.height }
...
Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Box(Modifier.aspectRatio(aspect).clipToBounds()) {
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
```
1. `metadataAspect` is always chosen over `preview.width / preview.height` whenever `media.width` and `media.height` are positive.
2. Coil 2.7.0 (`NetworkClient.kt:44-48`, `MediaPrefetcher.kt:190-200`) decodes the preview via `BitmapFactoryDecoder` with default `ExifOrientationPolicy.RESPECT_PERFORMANCE`, rotating JPEG/WebP/HEIC bitmaps upright (and backend auto-orients HEIC/RAW/TIFF previews). So `preview` is an upright portrait bitmap (`preview.width < preview.height`).
3. Because `media.width` and `media.height` are unoriented for EXIF orientations 5–8, `aspect` is inverted (`W/H > 1` instead of `H/W < 1`).
4. `Box(Modifier.aspectRatio(aspect).clipToBounds())` receives loose viewport constraints `(0..Vw, 0..Vh)` from `Box(Modifier.fillMaxSize())` and uses Compose Foundation's `AspectRatioNode.findSize()` (`tryMaxWidth()` then `tryMaxHeight()`), sizing the shared box to the inverted landscape rectangle.
5. `Image(bitmap = preview.asImageBitmap(), modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)` then fits the portrait bitmap inside that shorter landscape box, shrinking it a second time.

#### Detailed Behavior Checklist (Android)
- **How viewer sizes preview and placeholder**:
  - `ViewerScreen` gives `HorizontalPager` → `ViewerMedia` → `ProgressiveMomentoImage` `Modifier.fillMaxSize()`.
  - `ViewerImageLayers` places an inner `Box(Modifier.aspectRatio(aspect).clipToBounds())` centered inside `Box(Modifier.fillMaxSize())`.
  - Preview uses `Image(..., Modifier.fillMaxSize(), contentScale = ContentScale.Fit)` inside that inner box; placeholder uses `Image(..., Modifier.fillMaxSize(), contentScale = ContentScale.Crop)` inside that same inner box.
- **Do preview and placeholder share a box?**: **Yes**, both sit inside `Box(Modifier.aspectRatio(aspect).clipToBounds())`.
- **Box & rendered size for a `3000 × 4000` portrait photo (`r = 0.75`)**:
  - *If EXIF Orientation = 1 (`media = 3000 × 4000`, `aspect = 0.75`)*:
    - Portrait phone (`1080 × 2400`): shared box = **`1080 × 1440`**, preview = **`1080 × 1440`** (fills width).
    - Landscape phone (`2400 × 1080`): shared box = **`810 × 1080`**, preview = **`810 × 1080`** (fills height).
  - *If EXIF Orientation = 6 or 8 (`media = 4000 × 3000`, `aspect = 1.3333`, preview decoded `3000 × 4000`)*:
    - Portrait phone (`1080 × 2400`): shared box = **`1080 × 810`** (landscape strip!). Preview (`ContentScale.Fit`) shrinks to **`607.5 × 810`** (`56.25%` width, `33.75%` height, large black margins on all 4 sides). Placeholder (`ContentScale.Crop`) occupies the full `1080 × 810`, leaving `236 px` horizontal thumbnail wings on each side during the 150 ms crossfade.
    - Landscape phone (`2400 × 1080`): shared box = **`1440 × 1080`**. Preview (`ContentScale.Fit`) renders at **`810 × 1080`** (touches top/bottom), while placeholder fills `1440 × 1080` (`315 px` thumbnail wings on left/right during crossfade). Conversely, an EXIF-rotated **landscape** photo (`media = 3000 × 4000`, decoded `4000 × 3000`) on landscape `2400 × 1080` gets box `810 × 1080` and shrinks the preview to **`810 × 607.5`** with margins on all 4 sides.
- **Is EXIF orientation honored?**: **On decode, yes** (Coil `RESPECT_PERFORMANCE` for JPEG/WebP/HEIC; backend `-auto-orient` for HEIC/RAW/TIFF). **In layout sizing, NO** — `ViewerImageLayers` overrides the decoded bitmap's oriented dimensions with unoriented `media.width / media.height`.
- **Does zoom/pan still have a full-viewport basis?**: **Yes.** `ViewerMedia` (`ViewerScreen.kt:719-755`) applies `.onSizeChanged { viewportSize = it }`, `.pointerInput(...)`, and `.graphicsLayer(scaleX = scale, scaleY = scale, translationX = panOffset.x, translationY = panOffset.y)` on the outer `Modifier.fillMaxSize()` `ProgressiveMomentoImage`, and `boundedViewerPan()` (`ViewerScreen.kt:248-256`) bounds translation using full `viewportSize`. However, zooming scales the already-shrunk `607.5 × 810` rendering rather than a full-viewport fitted `1080 × 1440` image.

---

### 2. Web

#### Code Evidence
- `src/frontend/components/viewer/Lightbox.tsx:244-409, 531-658`
- `src/frontend/hooks/useProgressiveImage.ts:43-144`
- `src/frontend/components/viewer/ThumbnailStrip.tsx:73-115`
- `src/frontend/components/layout/Layout.tsx:10-33`

#### Root Cause
In `useDisplayedMedia` and `LightboxStage` (`Lightbox.tsx:305-309, 383-408`), changed in commit `12cb122`:
```tsx
const aspect =
  currentMedia?.width && currentMedia.height && currentMedia.width > 0 && currentMedia.height > 0
    ? currentMedia.width / currentMedia.height
    : undefined
...
<button
  type="button"
  className="flex h-full w-full items-center justify-center overflow-hidden"
  style={{ containerType: 'size' }}
  ...
>
  <img
    src={displayed.displayedUrl}
    alt={media.originalFilename}
    className="max-h-full max-w-full select-none object-contain"
    style={{
      ...zoom.imageStyle,
      aspectRatio: displayed.aspect,
      width: displayed.aspect ? 'min(100cqw, ' + 100 * displayed.aspect + 'cqh)' : undefined,
      objectFit: displayed.showingThumbnail ? 'cover' : 'contain',
    }}
    draggable={false}
  />
</button>
```
1. **Primary bug (EXIF orientation)**: `displayed.aspect` is computed purely from `currentMedia.width / currentMedia.height`. In CSS Box Sizing Level 4, an explicit `aspect-ratio: <number>` (without `auto`) on a replaced element (`<img>`) **overrides** the image's natural aspect ratio. Even after the browser decodes the preview with `image-orientation: from-image` (upright `naturalWidth < naturalHeight`), the `<img>` element box remains forced to the unoriented landscape ratio (`4/3`), and `objectFit: 'contain'` shrinks the upright portrait bitmap inside that landscape box.
2. **Secondary bug (missing metadata dimensions)**: If `currentMedia.width` or `currentMedia.height` is null/0 (`displayed.aspect === undefined`), `width` and `aspectRatio` are both `undefined`, leaving only `max-h-full max-w-full`. An image smaller than the viewport (e.g., `400 × 600` in a `1200 × 800` stage) is capped at its intrinsic pixel size and never upscaled to fill the viewport.
3. **Note on viewport chrome**: `Lightbox.tsx:556` wraps the stage in `p-4` (`16px` padding on all sides), `ThumbnailStrip` (`h-14 + py-2` = `72px`) remains in flex flow even when faded out (`opacity-0`), and `showDetails` defaults to `true` (`useState(true)` at line 472) with a fixed `w-[320px] shrink-0` sidebar (line 640), which significantly narrows the stage on narrow viewports unless toggled off.

#### Detailed Behavior Checklist (Web)
- **How viewer sizes preview and placeholder**:
  - The stage `<button>` has `h-full w-full` and `containerType: 'size'`.
  - A single `<img>` renders either the thumbnail URL (`objectFit: 'cover'`) or the preview URL (`objectFit: 'contain'`), sized with `aspectRatio: displayed.aspect` and `width: min(100cqw, 100 * aspect cqh)`.
- **Do preview and placeholder share a box?**: **Yes** — they literally reuse the same `<img>` element, switching `src` and `objectFit` (`'cover'` → `'contain'`).
- **Box & rendered size for a `3000 × 4000` portrait photo (`r = 0.75`)** (assuming `showDetails = false`, `p-4` padding + `72px` strip):
  - *If EXIF Orientation = 1 (`media = 3000 × 4000`, `aspect = 0.75`)*:
    - Portrait phone viewport `390 × 844` (stage `358 × 740`): `<img>` box = **`358 × 477.3`**, preview = **`358 × 477.3`**.
    - Landscape phone viewport `844 × 390` (stage `812 × 286`): `<img>` box = **`214.5 × 286`**, preview = **`214.5 × 286`**.
  - *If EXIF Orientation = 6 or 8 (`media = 4000 × 3000`, `aspect = 1.3333`, preview natural `3000 × 4000`)*:
    - Portrait phone viewport `390 × 844` (stage `358 × 740`): `<img>` box = `min(358, 1.3333 * 740) = 358` wide × `358 / 1.3333 = 268.5` tall → **`358 × 268.5`**. Preview (`objectFit: 'contain'`) shrinks to **`201.4 × 268.5`** (`56.25%` of stage width, `36.3%` of stage height, large black margins on all 4 sides).
    - Landscape phone viewport `844 × 390` (stage `812 × 286`): `<img>` box = **`381.3 × 286`**. Preview renders at **`214.5 × 286`** (touches top/bottom), while placeholder filled `381.3 × 286` and jumps inward on swap. An EXIF-rotated landscape photo (`media = 3000 × 4000`, natural `4000 × 3000`) on landscape `812 × 286` gets box `214.5 × 286` and shrinks to **`214.5 × 160.9`** with margins on all 4 sides.
- **Is EXIF orientation honored?**: **By browser image decode/paint, yes** (CSS default `image-orientation: from-image` and backend `-auto-orient` for converted formats). **In layout sizing, NO** — inline `aspectRatio` and `width` override natural orientation with unoriented `currentMedia.width / currentMedia.height`.
- **Does zoom/pan still have a full-viewport basis?**: **Partially / degraded by the shrunk box.** `useImageZoom` (`Lightbox.tsx:244-289`) applies `transform: translate(offset.x, offset.y) scale(2)` directly to the `<img>` inside the `overflow-hidden` full-stage `<button>`. Pan is unbounded pixel translation (not clamped to a wrong size), and clipping is against the full stage `<button>`, **but** `scale(2)` scales from the shrunk `<img>` box (`201.4 × 268.5` → `402.8 × 537`) instead of from the full-viewport fitted size (`358 × 477.3` → `716 × 954.6`).

---

### 3. iOS

#### Code Evidence
- `src/ios/Feature/Viewer/MediaViewer.swift:56-82, 221-298`
- `src/ios/Core/Storage/MediaCache.swift:5-20, 112-142`

#### Root Cause
In `MediaPage` (`MediaViewer.swift:238-277`), changed in commit `12cb122`:
```swift
private var mediaAspect: CGFloat? {
    if let w = item.width, let h = item.height, w > 0, h > 0 { return CGFloat(w) / CGFloat(h) }
    if let size = image?.size, size.height > 0 { return size.width / size.height }
    return nil
}
...
} else if let aspect = mediaAspect, image != nil || (localMiss && thumbnail != nil) {
    let fitWidth = min(viewport.size.width, viewport.size.height * aspect)
    let width = fitWidth * zoom * magnification
    let height = width / aspect
    ScrollView([.horizontal, .vertical]) {
        Color.clear.frame(width: width, height: height)
            .overlay {
                ZStack {
                    if let image {
                        Image(uiImage: image).resizable().scaledToFit().transition(.opacity)
                    } else if localMiss, let thumbnail {
                        Image(uiImage: thumbnail).resizable().scaledToFill().transition(.opacity)
                    }
                }
            }.clipped()
            .frame(width: max(width, viewport.size.width), height: max(height, viewport.size.height))
```
1. `mediaAspect` checks `item.width` / `item.height` **before** `image?.size`.
2. In `MediaCache.swift:10-12`, `UIImage(data: data)` decodes EXIF orientation into `UIImage.imageOrientation` and exposes oriented dimensions via `image.size` (preserved by `preparingForDisplay()`). For an EXIF Orientation 6/8 portrait photo, `image.size` is `3000 × 4000` (`0.75`), while `item.width / item.height` is `4000 / 3000` (`1.3333`).
3. Because `item.width` and `item.height` are non-nil, `mediaAspect` returns `1.3333`, sizing `Color.clear.frame(width: width, height: height)` to a landscape box on portrait screens.
4. `Image(uiImage: image).resizable().scaledToFit()` inside `.overlay` fits the upright `0.75` `UIImage` into that shorter landscape frame, shrinking it on all four sides.

#### Detailed Behavior Checklist (iOS)
- **How viewer sizes preview and placeholder**:
  - `MediaPage` reads `viewport.size` from `GeometryReader` inside `TabView`. (Note: `MediaViewer.swift:62-71` does not apply `.ignoresSafeArea()` to `TabView` and attaches `.safeAreaBar` for `header`/`footer` when `controls == true`, so `viewport.size` is the safe-area-available viewport, expanding when chrome auto-hides.)
  - Computes `fitWidth = min(viewport.size.width, viewport.size.height * aspect)`, `width = fitWidth * zoom * magnification`, `height = width / aspect`.
  - Renders `Color.clear.frame(width: width, height: height).overlay { ZStack { preview (.scaledToFit()) | thumbnail (.scaledToFill()) } }.clipped()`, centered inside `.frame(width: max(width, viewport.size.width), height: max(height, viewport.size.height))`.
- **Do preview and placeholder share a box?**: **Yes**, both sit in the same `Color.clear.frame(width: width, height: height).overlay { ... }.clipped()`.
- **Box & rendered size for a `3000 × 4000` portrait photo (`r = 0.75`)** (using chrome-hidden viewport sizes):
  - *If EXIF Orientation = 1 (`item = 3000 × 4000`, `aspect = 0.75`)*:
    - Portrait iPhone (`393 × 852` pt): shared box = **`393 × 524` pt**, preview = **`393 × 524` pt**.
    - Landscape iPhone (`852 × 393` pt): shared box = **`294.75 × 393` pt**, preview = **`294.75 × 393` pt**.
  - *If EXIF Orientation = 6 or 8 (`item = 4000 × 3000`, `aspect = 1.3333`, `image.size = 3000 × 4000`)*:
    - Portrait iPhone (`393 × 852` pt): shared box = `fitWidth = min(393, 852 * 1.3333) = 393`, `height = 393 / 1.3333 = 294.75` → **`393 × 294.75` pt**. Preview (`.scaledToFit()`) shrinks to **`221.06 × 294.75` pt** (`56.25%` width, `34.6%` height, margins on all 4 sides).
    - Landscape iPhone (`852 × 393` pt): shared box = **`524 × 393` pt**. Preview renders at **`294.75 × 393` pt** (touches top/bottom), while placeholder filled `524 × 393` pt and jumps inward. Conversely, an EXIF-rotated landscape photo (`item = 3000 × 4000`, `image.size = 4000 × 3000`) on landscape `852 × 393` gets box `294.75 × 393` and shrinks to **`294.75 × 221.06` pt** with margins on all 4 sides.
- **Is EXIF orientation honored?**: **On decode, yes** (`UIImage(data:)` and backend `-auto-orient`). **In layout sizing, NO** — `mediaAspect` prioritizes unoriented `item.width / item.height` over oriented `image?.size`.
- **Does zoom/pan still have a full-viewport basis?**: **No when `mediaAspect` is wrong; yes once `mediaAspect` is fixed.** Because `width = fitWidth * zoom * magnification` and `height = width / aspect`, an inverted `aspect` corrupts the base fitted dimensions for zoom and creates dead horizontal letterbox padding inside the scrollable `Color.clear` box even when zoomed (`zoom > 1`). Once `aspect` matches the oriented image, `fitWidth` and `fitWidth / aspect` equal `min(Vw / imageW, Vh / imageH)` applied to both axes, and `ScrollView` + `zoom * magnification` pan/zoom cleanly from that exact full-viewport fitted size.

---

## Candidate Checklist

| # | Candidate | Status | Code Evidence & Reasoning |
|---|---|---|---|
| 1 | Pixel dimensions from metadata used as dp / CSS px / points | **Ruled out** (all 3 clients) | All 3 clients only divide `width / height` into a dimensionless float ratio (`MomentoAsyncImage.kt:240`, `Lightbox.tsx:307`, `MediaViewer.swift:239`). Dimensions are never passed as `.dp`, `px`, or `pt`. |
| 2 | Container capped at image's intrinsic size instead of filling viewport | **Ruled out** on Android & iOS; **Confirmed (secondary edge case)** on Web | Android `Modifier.aspectRatio` expands to `maxWidth`/`maxHeight` and `ContentScale.Fit` upscales bitmaps. iOS `fitWidth = min(Vw, Vh * aspect)` and `.resizable().scaledToFit()` upscales images. **Web** (`Lightbox.tsx:399-405`) omits `width`/`aspectRatio` when `media.width`/`media.height` are null/0, leaving `max-h-full max-w-full`, which caps small images at their intrinsic CSS pixel size. |
| 3 | EXIF-rotated width/height swap (orientation 5–8) so box is computed from unoriented size | **CONFIRMED (Primary Root Cause)** across backend + Android, Web, iOS | `exiftool_metadata_arguments()` (`src/backend/processor/metadata/mod.rs:499-537`) omits `Orientation`; `parse_exif_metadata()` (`src/backend/executor/bounded_json.rs:864-873`) stores raw unoriented `width`/`height`; all 3 clients (`MomentoAsyncImage.kt:242`, `Lightbox.tsx:305-308,402-403`, `MediaViewer.swift:238-242`) lock the viewer box to `metadataAspect` even after the oriented preview loads. Matches `viewer_small_bug.jpg` (`1848 × 2448` → `737 × 1167`, `1167² / 1848 = 736.95 px`) to **0.05 px**. |
| 4 | `wrap-content` / `wrapContent` / shrink-wrapped layout instead of fill | **Ruled out** (all 3 clients) | Android uses `Modifier.fillMaxSize()` through `ViewerScreen` → `HorizontalPager` → `ViewerMedia` → `ProgressiveMomentoImage` → `ViewerImageLayers`, and Compose `Modifier.aspectRatio()` fills `maxWidth`/`maxHeight`. Web `<button>` uses `h-full w-full` with `containerType: 'size'`. iOS `MediaPage` uses `GeometryReader` full `viewport.size`. |
| 5 | Scale, density, or device-pixel-ratio mistake | **Ruled out** (all 3 clients) | Android `MediaPrefetcher.kt:192` skips `.size(pixels, pixels)` for priorities `0`/`4`, and `Image(..., Modifier.fillMaxSize(), ContentScale.Fit)` scales independent of `Bitmap.density`. Web uses CSS `cqw`/`cqh` and dimensionless ratio (`devicePixelRatio` is only used in `useProgressiveImage.ts:91` for grid tile upgrades). iOS `UIImage.size` aspect ratio is scale-invariant and `.resizable().scaledToFit()` ignores `UIImage.scale`. |
| 6 | `ContentScale` / `object-fit` / `scaledToFit` applied inside a box already smaller than viewport | **CONFIRMED (Direct Mechanism)** across Android, Web, iOS | Directly caused by Candidate 3: `ContentScale.Fit` (`MomentoAsyncImage.kt:266`), `objectFit: 'contain'` (`Lightbox.tsx:404`), and `.scaledToFit()` (`MediaViewer.swift:260`) fit the upright portrait preview inside the wrong-shaped (landscape) `aspect` box whose height is already capped at `Vw * r < Vh`, causing double shrinking to `(Vw * r²) × (Vw * r)`. |
| 7 | Zoom/pan or t44u (`7f3cc9c`) cache-first path leaving a wrong size | **Ruled out as root cause** | Regression was introduced in `12cb122` (t43u / 1.0.19), not `7f3cc9c` (t44u / 1.0.20). Both cached and network-fetched previews hit the same `metadataAspect`-first logic. Zoom/pan initializes to `1` / `(0,0)` on all 3 clients and does not cause the shrink (though Web and iOS zoom inherit the wrong base box). |

---

## Reproduction Ideas

1. **End-to-end (any client)**:
   - Create a `4000 × 3000` (or `400 × 300`) JPEG with EXIF `Orientation = 6` ("Rotate 90 CW", so it displays upright as `3000 × 4000` portrait).
   - Import it into Momento (or mock `Media` metadata with `width = 4000, height = 3000` while `/preview` serves either that EXIF-6 JPEG or an upright `3000 × 4000` PNG/JPEG).
   - Open it in the viewer on a portrait viewport (`1080 × 2400` or `390 × 844`).
   - Observe the photo rendered centered at `56.25%` width (`607.5 × 810` on `1080 × 2400`) with black margins on all four sides instead of `1080 × 1440`.
2. **Direct unit/UI reproduction (no real EXIF file needed)**:
   - Pass `Media(width = 4000, height = 3000)` with a decoded upright `300 × 400` portrait bitmap/image into `ProgressiveMomentoImage` (Android), `Lightbox` (Web), or `MediaViewer`/`MediaPage` (iOS) inside a portrait container, and measure the rendered image bounds vs `min(Vw / 300, Vh / 400)`.

---

## Recommended Fix (Not Applied)

Fixing **both** the backend and all three clients is required:
- The **backend fix** ensures accurate oriented `width`/`height` for newly imported media so the **placeholder thumbnail** (before preview loads) and metadata info sheets have the right orientation.
- The **client fixes** ensure the **preview and shared box** always use the decoded preview's true oriented aspect ratio — immediately fixing all **existing** libraries whose SQLite rows already hold unoriented `width`/`height`, and preventing any mismatch if a preview's real aspect ever differs from metadata.

### 1. Backend — Extract EXIF Orientation and Store Display-Oriented Dimensions
- **`src/backend/processor/metadata/mod.rs:499-537`** (`exiftool_metadata_arguments`):
  - Add `"Orientation"` to the requested ExifTool tag list (since `-n` is already passed, ExifTool outputs the numeric EXIF orientation `1..=8`).
- **`src/backend/executor/bounded_json.rs:800-880`** (`RawExifMetadata`, `parse_exif_metadata`):
  - Deserialize `#[serde(rename = "Orientation")] orientation: Option<ExifScalar>`.
  - After resolving `(width, height)`, if `orientation.and_then(ExifScalar::as_i32)` is `Some(5 | 6 | 7 | 8)`, swap `(width, height)`.
  - (Optional consistency improvement for videos: also check `ffprobe` stream `side_data_list` display-matrix rotation / `tags.rotate` for ±90°/±270° and swap `(width, height)`.)
- Note: Verified all backend callers of `metadata.width`/`metadata.height` (`generation.rs:144` only multiplies `width * height` for byte bounds, which is commutative; `generation.rs:302` persists to SQLite). No schema change is required.

### 2. Android — Prefer Decoded Preview Aspect Ratio in `ViewerImageLayers`
- **`src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt:230-280`**:
  - Compute:
    ```kotlin
    val previewAspect = preview?.takeIf { it.width > 0 && it.height > 0 }?.let {
        it.width.toFloat() / it.height
    }
    val metadataAspect = if (width != null && width > 0 && height != null && height > 0) {
        width.toFloat() / height
    } else null
    val aspect = previewAspect ?: metadataAspect
    ```
  - Because `previewAspect` takes precedence as soon as `preview != null`, `Box(Modifier.aspectRatio(aspect).clipToBounds())` immediately sizes to the exact full-viewport aspect-fit of the oriented preview (`min(Vw / imageW, Vh / imageH)` applied to both axes).
  - The placeholder (`ContentScale.Crop`) and preview (`ContentScale.Fit`) remain in the same shared `Box(Modifier.aspectRatio(aspect).clipToBounds())`. If a stale DB row caused `metadataAspect` to differ from `previewAspect` before preview arrived, snapping `aspect` to `previewAspect` on preview arrival crops the fading placeholder cleanly inside the exact preview bounds (or skip crossfade when `metadataAspect` and `previewAspect` differ by more than a small tolerance).
  - Optional: consider configuring `BitmapFactoryDecoder.Factory(exifOrientationPolicy = ExifOrientationPolicy.RESPECT_ALL)` in `NetworkClient.kt` if EXIF-tagged PNG/AVIF originals should also auto-orient.

### 3. Web — Prefer Loaded Preview Natural Aspect & Fix Missing-Metadata Upscaling
- **`src/frontend/components/viewer/Lightbox.tsx:291-409`** (and optionally `src/frontend/hooks/useProgressiveImage.ts`):
  - Track the decoded preview's oriented natural dimensions (`naturalWidth`, `naturalHeight`) via `onLoad` on the preview `<img>` (and/or return them from `useProgressiveImage` when `img.decode()` completes, resetting on `media.id` change).
  - Compute `aspect` with preview precedence:
    ```ts
    const previewAspect =
      !displayed.showingThumbnail && naturalSize && naturalSize.width > 0 && naturalSize.height > 0
        ? naturalSize.width / naturalSize.height
        : undefined
    const effectiveAspect = previewAspect ?? displayed.aspect
    ```
  - Size the shared `<img>` (or a shared wrapper box) using `effectiveAspect`:
    - When `effectiveAspect` is defined: `aspectRatio: effectiveAspect`, `width: min(100cqw, ${100 * effectiveAspect}cqh)` (and optionally `height: min(100cqh, ${100 / effectiveAspect}cqw)`), so both placeholder (`objectFit: 'cover'`) and preview (`objectFit: 'contain'`) share the exact full-viewport aspect-fit box, and `scale(2)` zooms from that fitted size.
    - While `effectiveAspect` is undefined and showing preview (before `onLoad` fires on metadata-less media): use `h-full w-full object-contain` instead of `max-h-full max-w-full` so small images are never capped at intrinsic size.

### 4. iOS — Prefer Decoded `UIImage.size` Over Unoriented Metadata in `MediaPage`
- **`src/ios/Feature/Viewer/MediaViewer.swift:238-242`**:
  - Flip `mediaAspect` precedence so oriented `image?.size` always wins over `item.width / item.height`:
    ```swift
    private var mediaAspect: CGFloat? {
        if let size = image?.size, size.width > 0, size.height > 0 {
            return size.width / size.height
        }
        if let w = item.width, let h = item.height, w > 0, h > 0 {
            return CGFloat(w) / CGFloat(h)
        }
        return nil
    }
    ```
  - Extract a pure layout helper (e.g., `viewerFittedSize(viewport:aspect:) -> CGSize`) computing `scale = min(viewport.width / imageWidth, viewport.height / imageHeight)` (equivalently `fitWidth = min(viewport.width, viewport.height * aspect)` and `fitHeight = fitWidth / aspect`) so both portrait and landscape fitting and zoom basis can be unit-tested directly without requiring full UI layout.

---

## Tests to Add

### Backend (`tests/backend/executor/mod.rs` and metadata integration tests)
1. **EXIF orientation swap unit tests (`parse_exif_metadata_durable`)**:
   - Orientation `1`..`4`: `ImageWidth: 4000, ImageHeight: 3000` → preserves `(4000, 3000)`.
   - Orientation `5`, `6`, `7`, `8`: `ImageWidth: 4000, ImageHeight: 3000` → swaps to `(3000, 4000)`.
   - Missing or invalid `Orientation`: falls back to unswapped `(4000, 3000)`.
2. **ExifTool argument / end-to-end metadata test**:
   - Verify `exiftool_metadata_arguments()` includes `-Orientation`, and extracting metadata from a real JPEG fixture with EXIF `Orientation = 6` stores oriented portrait `(width < height)` in SQLite.

### Android (`tests/android/instrumented/io/github/yzard/momento/core/ui/MomentoAsyncImageInstrumentedTest.kt` + JVM unit test if helper extracted)
1. **Portrait photo (`3000 × 4000` / `30 × 40`) with unoriented metadata (`width = 4000, height = 3000`) on portrait viewport** (e.g., `100.dp × 200.dp`):
   - Assert the rendered preview image node bounds equal `100.dp × 133.33.dp` (`min(Vw / 30, Vh / 40)` applied to both axes, within 1 px rounding), NOT `56.25.dp × 75.dp`.
   - Assert rendered pixels fill horizontally to the left/right edges of the viewport.
2. **Portrait photo (`30 × 40`) on landscape viewport** (e.g., `200.dp × 100.dp`):
   - Assert bounds equal `75.dp × 100.dp` (fills full height), with both oriented and swapped metadata.
3. **Landscape photo (`40 × 30`) with swapped metadata (`width = 3000, height = 4000`) on landscape viewport** (`200.dp × 100.dp`):
   - Assert bounds equal `133.33.dp × 100.dp` (fills full height), NOT `75.dp × 56.25.dp`.
4. **EXIF Orientation 6 JPEG fixture through Coil**:
   - Serve an actual `40 × 30` JPEG carrying EXIF `Orientation = 6` with `Media(width = 40, height = 30)` and verify it displays upright at full portrait viewport-fit bounds.
5. **Placeholder & preview shared box**:
   - With correctly oriented metadata (`width = 3000, height = 4000`), assert placeholder (`viewerPlaceholder`) bounds while loading equal the preview bounds after load (`min(Vw / 3000, Vh / 4000)` on both axes).

### Web (`tests/frontend/components/viewer/Lightbox.test.tsx`)
1. **EXIF-swapped metadata overridden by preview `naturalWidth` / `naturalHeight`**:
   - Mock `Media` with `width: 4000, height: 3000`, fire `load` on the preview `<img>` with `naturalWidth = 3000, naturalHeight = 4000` (simulating browser `image-orientation: from-image`).
   - Assert `img.style.aspectRatio` updates to `String(3000 / 4000)` (`0.75`) and `img.style.width` updates to `min(100cqw, 75cqh)` — matching `min(Vw / 3000, Vh / 4000)` on both portrait (`390 × 844`) and landscape (`844 × 390`) containers.
2. **Portrait & landscape fitted-size formula assertion**:
   - Verify for a `3000 × 4000` photo that the computed width/height expression yields `Vw × (Vw * 4/3)` when `Vw / Vh < 0.75` (portrait) and `(Vh * 3/4) × Vh` when `Vw / Vh > 0.75` (landscape), and that placeholder and preview share that box when metadata is oriented.
3. **Missing metadata dimensions (`width: null, height: null`)**:
   - Verify a small preview (`400 × 533`) still scales up to viewport-constrained size (via `naturalWidth / naturalHeight` or `h-full w-full object-contain`) instead of staying capped at `400 × 533`.
4. **Zoom from fitted size**:
   - Double-click toggles `scale(2)` while preserving the oriented `aspectRatio` and `width` formula.

### iOS (`tests/ios/Feature/Viewer/` unit tests + UI test)
1. **Pure sizing helper & aspect resolution unit tests**:
   - Given `viewport = 393 × 852`, `item = (width: 4000, height: 3000)`, and oriented `UIImage` with `size = 3000 × 4000`: assert resolved aspect is `0.75` and fitted size equals `393 × 524` (`min(393 / 3000, 852 / 4000)` applied to both axes).
   - Given `viewport = 852 × 393` (landscape) and same portrait image: assert fitted size equals `294.75 × 393`.
   - Given landscape `UIImage` (`4000 × 3000`) with swapped metadata (`3000 × 4000`) on landscape `852 × 393`: assert fitted size equals `524 × 393` (not `294.75 × 221.06`).
   - With `zoom = 2.5`: assert zoomed dimensions equal `2.5 × fittedSize` (`982.5 × 1310` on portrait).
   - Before preview loads (`image == nil`) with oriented metadata (`3000 × 4000`): assert placeholder uses the exact same `393 × 524` (portrait) / `294.75 × 393` (landscape) box.
2. **EXIF Orientation 6 JPEG decode test**:
   - Construct an in-memory JPEG with `kCGImagePropertyOrientation = 6` (`40 × 30` pixels), decode via `UIImage(data:)` / `MediaCache`, and assert `image.size == CGSize(width: 30, height: 40)` yields portrait aspect `0.75`.

---

## Uncertainties & Open Notes

1. **Exact source dimensions of the photo in `viewer_small_bug.jpg`**:
   - We do not have the original photo file from the user's library, only the `1848 × 2448` screenshot. The measured `737 × 1167` bounds yield `r = 0.6315` (`~12:19`), and the identity `Ih² / Vw = 1167² / 1848 = 736.95 px ≈ 737 px` confirms the inverted-aspect-box + `ContentScale.Fit` mechanism to 0.05 px. This could arise either from an EXIF Orientation 6/8 photo with `~19:12` sensor aspect or any photo whose DB `width`/`height` are swapped relative to the decoded preview.
2. **Existing databases after backend fix**:
   - Because `media_metadata_sources` only stored the filtered ExifTool payload (without `Orientation`), already-imported EXIF-rotated photos in existing SQLite databases will continue to have swapped `width`/`height` in the DB unless metadata is re-extracted. The client-side fixes (preferring decoded preview dimensions) fully eliminate the small-image bug for already-imported photos once the preview loads, though an uncached placeholder would briefly use the stale DB aspect until the preview arrives (and the Info panel would still display the old `W × H` until re-extracted).
3. **Web mobile viewport chrome (`showDetails` default & `ThumbnailStrip` layout space)**:
   - On Web, `Lightbox.tsx:472` initializes `showDetails` to `true` (`w-[320px] shrink-0` sidebar), and `ThumbnailStrip` stays in flex flow (`72px`) even when hidden via `opacity-0`. On a narrow mobile web browser, the 320 px details sidebar leaves almost no horizontal space until closed. This is separate from t47u's aspect-box bug, but worth knowing if testing web on a phone-sized viewport.
4. **iOS `safeAreaBar` / `TabView` safe area**:
   - In `MediaViewer.swift:60-71`, `TabView` stays inside safe area and `.safeAreaBar` reserves top/bottom bar height while `controls == true`. The image aspect-fits the available `GeometryReader` viewport (expanding when chrome hides), which is distinct from the t47u shrinking bug, though worth confirming against product expectations for edge-to-edge full-screen viewing.
5. **Rare non-JPEG/WebP/HEIC EXIF-rotated originals on Android**:
   - Coil 2.7.0 defaults to `ExifOrientationPolicy.RESPECT_PERFORMANCE`, which handles JPEG, WebP, and HEIC (and backend `-auto-orient` handles HEIC/RAW/TIFF previews). If a user imports a PNG or AVIF with an EXIF orientation chunk (`requires_jpeg_preview` is `false` for PNG/AVIF in `src/backend/constants.rs:95-106`), Coil would not rotate it unless `ExifOrientationPolicy.RESPECT_ALL` is enabled or backend/decoder handles it.
