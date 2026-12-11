# t47u investigation · Photo viewer fits a portrait into a landscape box

All three clients can display an upright portrait too small because they size its box from the file’s stored width and height. A camera can store a landscape raster and use an EXIF orientation tag to display it as a portrait. Momento’s metadata path omits that tag. The viewers fit the landscape box to the viewport, then fit the upright photo inside that box. Each fit preserves its own aspect ratio. Together they can leave black space on all four sides.

The geometry change first appears in commit `12cb122` (Android 1.0.19). Its diff against `c674c05` adds the metadata ratio to all three viewers. Commit `7f3cc9c` (1.0.20) changes which image appears first and retains the same sizing calculations. The code defect is confirmed. The screenshot matches this mechanism to within one pixel. The original image and its media record were unavailable for case-specific confirmation.

## Screenshot evidence

I inspected [the supplied screenshot](/home/zyin/momento_refactor/viewer_small_bug.jpg). It measures 1848 × 2448 pixels and shows an upright restaurant photo, black margins on all four sides, and the Android gesture bar. Pixel samples place the photo at approximately x = 556–1292 and y = 641–1807, inclusive. That gives 737 × 1167 pixels, or 39.9% of the screen width.

The visible photo ratio is 737/1167 ≈ 0.63153. If the viewer uses its reciprocal, the landscape box spans 1848 × 1167. Fitting the portrait inside gives 737 × 1167, centered at the observed location. A single fit to the entire screenshot would give approximately 1546 × 2448, with space only at the sides. An inset that reduces the available height would reduce those expected dimensions proportionally. The screenshot’s own EXIF describes the screen capture.

## Why the metadata and the pixels can disagree

- The image metadata reader asks ExifTool for `ImageWidth`, `ImageHeight`, and fallback dimension tags. Its field list omits `Orientation`. The parser selects the first usable width and height separately. Metadata generation persists that pair. The response query and mapper return it directly. See `src/backend/processor/metadata/mod.rs:367–394,479–535`, `src/backend/executor/bounded_json.rs:802–815,864–873`, `src/backend/processor/metadata/generation.rs:296–304`, `src/backend/database/queries/mod.rs:1–10`, and `src/backend/models/media.rs:44–52`.
- A regular JPEG can travel through the preview endpoint as the original bytes, with its EXIF intact. For formats that need a JPEG preview, the converter applies `-auto-orient`, preserves the aspect ratio, and strips metadata. Its size check accepts an output with swapped axes. The normal thumbnail takes a different path through the same converter. It crops the upright image to a square. See `src/backend/constants.rs:90–106`, `src/backend/processor/metadata/generation.rs:174–195`, `src/backend/routes/media/mod.rs:708–741`, and `src/backend/processor/thumbnails.rs:198–229,340–369`.
- I generated a 4000 × 3000 JPEG with orientation 6 in memory. ExifTool reported width 4000, height 3000, and orientation 6. ImageMagick reported 3000 × 4000 after `-auto-orient`. This confirms the input discrepancy independently of any viewer. EXIF values 5–8 exchange axes. Values 2–4 can change the appearance without changing the aspect ratio.

## Dimensions on portrait and landscape phones

The table applies to Android, web, and iOS at resting zoom 1. The viewport here is the area actually offered to the photo, after any reserved UI. Units are Android dp, CSS pixels, or iOS points. The displayed image is 3000 × 4000 in every row. “Box” is the rectangle shared by the thumbnail placeholder and preview. “Painted photo” is the upright preview visible inside it.

| Available viewport | Metadata used for the box | Current box | Current painted photo | Required box and painted photo |
|---|---|---:|---:|---:|
| 400 × 800 portrait | 3000 × 4000, correct | 400 × 533.3 | 400 × 533.3 | 400 × 533.3 |
| 400 × 800 portrait | 4000 × 3000, axes reversed | 400 × 300 | 225 × 300 | 400 × 533.3 |
| 800 × 400 landscape | 3000 × 4000, correct | 300 × 400 | 300 × 400 | 300 × 400 |
| 800 × 400 landscape | 4000 × 3000, axes reversed | 533.3 × 400 | 300 × 400 | 300 × 400 |

In the last row, the preview reaches full height despite the defect. The placeholder still fills a box that is too wide. A landscape-only test of the final preview can therefore pass.

## Android · 1.0.20

The black viewer, pager, and photo page fill the available area. Top and bottom controls overlay the pager. An open information panel takes space beside it in landscape. The viewer passes `ContentScale.Fit` and a full-size modifier to `ProgressiveMomentoImage`. See `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt:498–551,568–605,708–755`.

In `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt:209–225,237–279`, the outer box fills the viewport. The centered inner box uses `aspectRatio(aspect)`. Positive media dimensions take priority even after the preview bitmap arrives. Only missing or invalid dimensions allow the bitmap ratio to win. Compose takes the largest rectangle satisfying that ratio and the parent’s limits. Both image layers fill it. The preview uses `Fit` and the square thumbnail uses `Crop`. With no reliable ratio or image, the viewer displays its generic loading or error surface. The thumbnail overlay fades out after the preview paints when animation is enabled. [Compose layout reference](https://developer.android.com/reference/kotlin/androidx/compose/foundation/layout/package-summary#(androidx.compose.ui.Modifier).aspectRatio(kotlin.Float,kotlin.Boolean))

For original JPEGs, Momento uses Coil 2.7.0 with its default decoder policy. Coil reads EXIF, applies the flip and rotation, and exchanges the bitmap dimensions for quarter turns. Momento converts the drawable to a bitmap. Layout then gives the raw metadata ratio priority over that bitmap’s upright ratio. Memory, disk, and network previews all reach the same composable. The pixel request used for thumbnails does not set the viewer’s layout size. See `src/android/gradle/libs.versions.toml:15`, `core/network/NetworkClient.kt:41–49`, `core/media/loading/MediaPrefetcher.kt:144–168,178–218`, and `core/ui/MomentoAsyncImage.kt:163–200` under the Android package above. [Coil decoder](https://github.com/coil-kt/coil/blob/2.7.0/coil-base/src/main/java/coil/decode/BitmapFactoryDecoder.kt) · [Coil orientation handling and supported formats](https://github.com/coil-kt/coil/blob/2.7.0/coil-base/src/main/java/coil/decode/ExifUtils.kt)

Zoom and pan retain a full-page gesture surface. The outer modifier measures the viewport and applies the transform. Scale starts at 1, clamps to 1–5, and resets with pan when the page becomes inactive. Pan limits use viewport dimensions. Zoom therefore enlarges the incorrectly fitted content, but it does not cause the small initial image. See `ViewerScreen.kt:248–255,708–755`.

## Web

`src/frontend/components/viewer/Lightbox.tsx:291–330,383–407` uses one image element for both sources. The surrounding button fills the available stage and establishes a CSS size query container. For metadata ratio r, the image width is the smaller of the container width and its height times r. CSS derives the height from the declared aspect ratio. The thumbnail uses `cover` and the preview uses `contain`. The browser normally honors embedded orientation for the displayed image. The component supplies the raw media ratio for the element and never replaces it with the preview’s natural ratio. [CSS image orientation](https://drafts.csswg.org/css-images-3/#the-image-orientation)

With missing or nonpositive dimensions, the viewer withholds the thumbnail. The preview then has only maximum width and height. A small intrinsic image can stay small on this path. This is a separate web defect. A known, correct aspect allows upscaling. The loading spinner appears before either usable source. See `Lightbox.tsx:305–310,354–364,396–405`.

The web stage can also be much smaller than the phone screen. The viewer opens inside `#app-main`. Details default to open and reserve 320 CSS pixels even on a narrow viewport. The stage has padding on all sides, and the filmstrip remains in layout when it fades out. For example, a 400-pixel-wide app main leaves about 48 pixels for the photo after the panel and two 16-pixel padding edges. A correct 3:4 portrait then occupies about 48 × 64 CSS pixels if height permits. Closing details recovers 320 pixels. This is independent of EXIF. See `src/frontend/components/layout/Layout.tsx:20–30`, `Lightbox.tsx:472,528–556,628–657`, and `src/frontend/components/viewer/ThumbnailStrip.tsx:73–86`.

The button receives zoom and drag over the whole stage. The transform acts on the image element, so 2× zoom doubles its current painted photo. Mouse drag uses CSS-pixel deltas without a viewport clamp. State resets on media change. Cache hits and misses select URLs without changing geometry. Device pixel ratio participates in a tile-upgrade decision outside the focused viewer path. See `Lightbox.tsx:38,244–288,383–405` and `src/frontend/hooks/useProgressiveImage.ts:21–25,49–96,107–124`.

## iOS

`src/ios/Feature/Viewer/MediaViewer.swift:58–82,229–276` measures the available page with `GeometryReader`. Safe-area controls and an optional wide-layout information panel affect the available space. At rest, the fitted width is the smaller of page width and page height times the media aspect. Height is that width divided by the aspect. The clear frame and its clipped overlay give both images the same rectangle. The resizable preview uses `scaledToFit()`, while the resizable square thumbnail uses `scaledToFill()`. With no usable aspect, the page displays a progress indicator or error.

The viewer takes the ratio of `item.width` and `item.height` first. Its fallback, `UIImage.size`, already accounts for display orientation. Positive raw metadata blocks that fallback. The cache decodes via `UIImage(data:)` and uses `preparingForDisplay()` when available. Memory, disk, and network use the same layout. See `MediaViewer.swift:232–254,278–295` and `src/ios/Core/Storage/MediaCache.swift:9–17,112–141`. [Apple’s UIImage size reference](https://developer.apple.com/documentation/uikit/uiimage/size)

The scroll view keeps content at least as large as the measured viewport on each axis. Pinch and double tap multiply the fitted width. The scroll view pans when content exceeds the viewport. Committed pinch zoom stays between 1 and 5. Live magnification can temporarily go below 1 during a gesture. The resting defect occurs at 1. See `MediaViewer.swift:237–276`.

## Candidate checklist

| Candidate | Finding |
|---|---|
| Pixel dimensions used as dp, CSS pixels, or points | Ruled out on all three. The dimensions enter layout as a ratio. The viewport supplies the length. |
| Container capped at intrinsic image size | Ruled out on Android and iOS, and on web with a valid ratio. Confirmed for small web previews with unavailable metadata. |
| EXIF 5–8 leave the box using the encoded axis order | Confirmed in the metadata path and all three viewers. The screenshot is consistent with this to pixel precision. Its original tag is unknown. |
| Wrap-content or shrink-wrapped viewer | Ruled out for the main stages. Web has separately reserved UI space and the intrinsic-size fallback above. |
| Density, device pixel ratio, or a default scale below 1 | Ruled out for the resting fit on all three. Each uses a dimensionless ratio and viewport-local units. |
| Fit applied inside an already incorrect box | Confirmed on Android, web, and iOS when the stored ratio disagrees with the displayed photo. |
| Zoom, pan, or the 1.0.20 cache-first path retains a wrong size | Ruled out as the source of the base-size regression. Both cached and fetched previews pass through the same metadata-first layout. |

## Recommended fix

1. Give clients a trustworthy display width and height before showing the thumbnail. Derive them from the oriented source or generated preview. Preserve the meaning of raw dimensions for existing consumers. Momento already has an oriented-dimension reader in `src/backend/executor/process.rs:1403–1433`. In particular, avoid reapplying the original rotation to an already oriented JPEG preview.
2. Keep one full available viewport for gestures and one centered fitted rectangle for both image layers. For upright dimensions Iw × Ih and viewport Vw × Vh, use `s = min(Vw/Iw, Vh/Ih)`. The rectangle is `Iw*s × Ih*s`. Allow s above 1 for small images. On web, give even the no-metadata preview an explicit viewport-based fit.
3. As soon as the preview is available, use its actual display aspect if metadata is missing, untrusted, or inconsistent. Use upright bitmap dimensions on Android, natural display dimensions on web, and `UIImage.size` on iOS. For an older record without reliable display dimensions, show a neutral loader until the preview supplies them. A square cropped thumbnail cannot supply the original aspect.
4. Draw the placeholder within the same fitted rectangle, clipped to its edges. Preserve cache-first display and placeholder removal. Apply zoom to the fitted base, keep gestures over the available viewport, and recompute the base on rotation or panel changes. On narrow web screens, overlay or collapse details and hidden chrome so they do not reserve the photo area.

## Reproduction and regression tests

- Import a disposable JPEG with a 4000 × 3000 encoded raster, orientation 6, and distinct marks on all four corners. Use an upright 3000 × 4000 JPEG with the same displayed scene as the control. Open each at 1× with a 400 × 800 photo viewport. The affected portrait paints at 225 × 300 instead of 400 × 533.3. Rotate to 800 × 400 and inspect the placeholder as well as the final preview.
- Test the backend’s display dimensions with orientations 1–8. Include a pass-through JPEG, an auto-oriented generated preview, and an existing record without trustworthy display dimensions. Use the corner marks to catch incorrect flips and double rotation.
- Test both phone orientations on every client with portrait, landscape, and small images. Compare the placeholder bounds and the painted preview bounds with the formula above to within one output pixel. Assert centering and that at least one axis reaches its viewport edge. A full-size image view can still paint a small image inside it.
- Exercise each client’s normal viewer entry point. On Android, sample the rendered Compose image edges. On web, measure the real browser stage and image element and sample the painted bounds. Cover details open and closed, hidden chrome, missing metadata, and multiple pixel densities. On iOS, measure marked image pixels inside the scroll viewport and account for safe areas. Repeat at 2×, pan, reset to 1×, and rotate.
- Delay the preview to expose the square placeholder. Repeat with a decoded memory hit and a persistent cache hit. Assert the same final bounds on every path, no stray thumbnail after the transition, and no thumbnail flash on a preview hit.

Existing tests miss this failure. The Android test samples the center and one outside point with matching metadata and preview aspect. Its outside predicate also accepts blue preview pixels. The web test checks CSS properties and source replacement. The iOS launch test checks existence and height above 100 points. None establishes that the upright photo touches a viewport edge. See `tests/android/instrumented/io/github/yzard/momento/core/ui/MomentoAsyncImageInstrumentedTest.kt:55–100`, `tests/frontend/components/viewer/Lightbox.test.tsx:66–87`, and `tests/ios/UI/App/LaunchTests.swift:420–421`.

## Limits of the investigation

I inspected the supplied screenshot, source, release diffs, and existing tests at `main` / `7f3cc9caff2c5214d11b571e1022b03a023732fd`. I measured screenshot pixels and ran the in-memory EXIF experiment. The client dimensions in the table are derived from code. I did not run the clients, inspect a shipping binary, or access the original photo, API response, or cache state. Those inputs would distinguish the precise EXIF value, file format, and preview source for this occurrence.
