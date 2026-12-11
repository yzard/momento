# T63U — Which image does the full-screen viewer load as the "large image"?

Read-only investigation. Repo `/home/zyin/dev/momento`, branch `main`, HEAD
`9f1c90773ae8e92ebed6ab07016aa1c678d34d3a` (Android 1.0.25, API image `20261203-9f1c907`).
I made no source edits, builds, commits, or deploys. All file references are at that HEAD.

User clarification: "大图" (the large image) means the server-converted image at the original
aspect ratio and full pixel resolution. It does not mean the original media file (HEIC, RAW, or
the `/original` download endpoint).

---

## TL;DR

- **All three clients load `/api/v1/media/:id/preview` as the viewer's large photo**
  (`/api/v1/trash/:id/preview` in trash). No client loads `/original` for a photo in the viewer.
  `/original` is used only by "Download original" on all three clients, and by iOS **video**
  playback (see §5).
- **The server never downscales `/preview` for photos.** When the original needs conversion
  (HEIC/HEIF, TIFF, QOI, every camera RAW), metadata generation writes a q90 JPEG with
  `-auto-orient -strip` and `-resize WxW>`, where W is the original's own long edge. That is a
  no-op resize. The code then checks that the output has the original's dimensions (or the
  swapped pair after auto-orient) and fails the job if they differ. The result is pixel-for-pixel
  and keeps the aspect ratio.
- **Exception the user should know about:** for formats browsers can decode (JPEG, PNG, GIF,
  WebP, AVIF, BMP), the server **makes no converted copy**. `/preview` then streams **the original
  file bytes** (same pixels, original EXIF, not stripped, not auto-oriented). This is a deliberate,
  documented contract, but strictly it is "the original media" served under the preview route.
  The same thing happens to a HEIC/RAW whose metadata job has not finished or has failed
  (`preview_path IS NULL`): `/preview` then returns the original HEIC/RAW bytes.
- **The 4096 px decode cap on Android and iOS** is a client-side bound. It does not change what is
  downloaded or cached on disk: the full rendition is cached. It only changes the in-memory
  bitmap. Photos with a long edge up to 4096 px (all common 12 MP phone photos) show at native
  resolution. Larger photos (24/48/50/200 MP, DSLR) appear downscaled, so at maximum zoom (5×)
  you do not see true 1:1 pixels of the converted image. Raising the cap is not safe without tiled
  decoding (§3). **Recommendation: keep the cap now.**
- **Conclusion: NO CHANGE needed for the photo viewer's client endpoint.** Every client already
  uses the preview rendition, the server does not downscale it, and the 4096 cap is a reasonable
  safety limit that does not need a release. Two items are **owner decisions, not defects in
  9f1c907**: (a) passthrough of browser-native originals and of not-yet-converted HEIC/RAW on
  `/preview`, and (b) true 1:1 deep zoom for images over 4096 px. The minimal changes for each are
  in §4. One separate **video** inconsistency on iOS is in §5.

---

## 1. Which URL each client loads and caches as the viewer's "full image"

### Android (Compose + Coil 2.7)

| Purpose | URL | Code |
|---|---|---|
| **Viewer photo (main image)** | `{origin}/api/v1/media/{id}/preview` (`/api/v1/trash/{id}/preview` in trash). `MediaRep.preview` | `core/ui/MomentoAsyncImage.kt:159-162` (`previewRef` in `ProgressiveMomentoImage`); used by `ViewerMedia` → `ProgressiveMomentoImage(viewer=true)` in `feature/viewer/ViewerScreen.kt:690` |
| Viewer focus/neighbor prefetch (priority 0/4) | `repository.previewUrl(id)` = `/api/v1/media/{id}/preview` | `ViewerScreen.kt:339`; `core/data/MomentoRepository.kt:159` |
| Thumbnail (grid, ±neighbors priority 1/3, inactive video poster) | `/api/v1/media/{id}/thumbnail` (400 px square crop) | `MomentoRepository.kt:160`, `MomentoAsyncImage.kt:163-166` |
| Tiny (filmstrip) | `/api/v1/media/{id}/thumbnail/tiny` | `ViewerScreen.kt:344` |
| Video playback (active page, ExoPlayer) | `repository.previewUrl(id)` → `/preview` | `ViewerScreen.kt:752-767` |
| Original / download | `/api/v1/media/{id}/original`, used only by `downloadOriginal` | `MomentoRepository.kt:157, 167-168` |

The disk cache stores the `preview` rep's **downloaded bytes** unchanged (`DiskMediaCache`,
`MediaCacheInterceptor.kt:41` maps the URL suffix `preview` → `MediaRep.preview`). A unit larger
than `budget / 8` is streamed but not stored (`DiskMediaCache.kt:197, 254-257`). The decoded bitmap
is kept in `ViewerPreviewCache(PREVIEW_MEMORY_BYTES = 160 MiB)` with a pin for the focused item
(`core/media/loading/MediaPrefetcher.kt:134-135, 144+, 206`).

Decode (`MediaPrefetcher.kt:259-281`, `loadBitmap.decode`): for priority 0/4:
`request.size(4096, 4096).scale(Scale.FIT).precision(Precision.INEXACT).allowHardware(true)`.
After decode, `viewerDecodeSize` (`MediaPrefetcher.kt:137-142`) is a safety net: it calls
`Bitmap.createScaledBitmap` if Coil returned a bitmap with a long edge over 4096. INEXACT never
upscales.

### iOS (SwiftUI)

| Purpose | URL | Code |
|---|---|---|
| **Viewer photo** | `media/{id}/preview` relative to the API base (`MediaRep.preview.suffix == "preview"`) | `Core/Storage/MediaAssetRef.swift:3-20`; `Feature/Viewer/MediaViewer.swift:248` (`previewRef`), `:295` (`cache.viewerPreview`) |
| Fetch + decode | `MediaCache.viewerPreview` → `previewImage(..., priority: 0)` → `data(ref:, rep: .preview)` → `decodePreview` | `Core/Storage/MediaCache.swift:200-213, 46-57` |
| Inactive video page poster | `media/{id}/thumbnail` | `MediaViewer.swift:261` |
| Download / share / save | `media/{id}/original` | `MediaViewer.swift:199` |
| **Video playback** | `media/{id}/original` through `AuthenticatedAssetLoader` (see §5) | `Feature/Viewer/AuthenticatedAssetLoader.swift:9-16`, `VideoPlayback.swift:42-46` |

`decodePreview` (`MediaCache.swift:46-57`) uses `preparingForDisplay()` (native size) when the long
edge is ≤ 4096. Otherwise it uses `preparingThumbnail(of:)` fitted to 4096. The memory budget is
`previewMemoryBytes = 160 MiB`, `viewerPreviewMaxEdge = 4096` (`MediaCache.swift:154-156`).

### Web (`Lightbox.tsx`)

| Purpose | URL | Code |
|---|---|---|
| **Viewer photo** | `/api/v1/media/{id}/preview` (`mediaApi.getPreviewURL`) | `api/media/index.ts:62-67, 85`; `components/viewer/Lightbox.tsx:331-336` (`useDisplayedMedia`, `variants.preview`); rendered as `<img src={displayed.displayedUrl}>` at `Lightbox.tsx:425` |
| Neighbor prefetch | preview for neighbors | `lib/mediaLoading/viewerLoadPlan.ts:21, 52`; keep set `Lightbox.tsx:162` |
| Thumbnail | only the video poster in the viewer (`thumbnail: isVideo ? … : null`) | `Lightbox.tsx:331` |
| Tiny | filmstrip | `ThumbnailStrip.tsx:28` |
| Video | ticketed stream URL for resource `preview` | `hooks/useMediaStreamURL.ts:27` |
| Original | "Download original" only, `getFileStreamURL(id, 'original')` | `Lightbox.tsx:63-84` |

The browser decodes the `<img>` at native resolution. The web client has no decode cap.

**Answer to Q1:** after 9f1c907, every client uses `/preview` (MediaRep/variant `preview`) as the
viewer's large photo, both for loading and for caching. Thumbnail and tiny are used only for grid,
filmstrip, and video posters. `/original` is never used for photo viewing.

---

## 2. Server: the converted full-resolution rendition

### Routes (`src/backend/routes/media/mod.rs`)

- `GET /api/v1/media/:media_id/preview` → `get_media_preview` (`:50, 481-490`) → `serve_preview`
  (`:491-525`). Authorized as `MediaAccessResource::Preview`: a Bearer token, a browser session, or
  a preview-scoped ticket. A preview ticket cannot authorize `/original`, tested in
  `tests/backend/routes/media/mod.rs:642`.
- `GET /api/v1/trash/:id/preview` → `serve_preview(..., deleted = true)`. Returns 404 if trash has
  no published preview (`:500-502`).
- `GET /api/v1/media/:media_id/original` → `serve_original` (`:44, 527-555`): always the immutable
  original bytes, `Content-Type` = stored MIME, with a download filename.
- `POST /api/v1/media/access-ticket` → returns `/api/v1/media/{id}/{preview|original}?ticket=…`
  (`:409-441`, `Cache-Control: no-store`).
- There is **no separate "display"/WebP route**. `/preview` is the only full-size rendition.
  The server never produces WebP for this purpose.

### What `/preview` returns: `resolve_preview_path` (`routes/media/mod.rs:708-740`)

```
if media.preview_path IS NULL  → (Originals root, media.file_path, Content-Type = stored mime_type)
else                           → (Previews root, preview_path, "image/jpeg" | "video/mp4")
```

`preview_path` comes from `SELECT_BINARY_MEDIA_INFO`, which does
`LEFT JOIN media_metadata` (`database/queries/mod.rs:795-808`). The value is NULL whenever no
converted preview was published, including **before metadata finishes or after it fails**.

### When a converted image preview is generated

`processor/metadata/generation.rs:178-195`: a `preview.jpg` is created for an image only if
`constants::requires_jpeg_preview(path, mime)` is true (`src/backend/constants.rs:90-107`):

- **true (converted):** all camera RAW (`.dng .cr2 .cr3 .nef .nrw .arw .rw2 .orf .raf .pef .srw
  .raw`), HEIC/HEIF, TIFF, QOI, and any unknown image MIME.
- **false (no converted copy; `/preview` streams the original):** `image/jpeg`, `image/png`,
  `image/gif`, `image/webp`, `image/avif`, `image/bmp`.

The decision is covered by `tests/backend/constants.rs:29-40`.

### Encode path and size behavior (no downscale)

`generate_metadata_artifact_batch` → `generate_image_preview_prepared(executors, original,
&preview, quality = 90, output_limits[2], …)` (`generation.rs:383-395`).

`generate_image_preview_prepared` (`processor/thumbnails.rs:179-229`):

1. `inspect_storage_image_dimensions(source)` → `(w, h)`.
2. `generate_image_variant(... maximum_size = max(w, h), variant = AspectRatioPreview ...)`.
   The comment says: "A full-resolution preview must never fall back to a reduced embedded image."
   This path deliberately does **not** use the embedded-preview fallback, which only the
   thumbnail and `generate_image_preview` use.
3. ImageMagick arguments (`thumbnails.rs:340-368`):
   `<resource limits> /proc/self/fd/10[0] -auto-orient -resize {L}x{L}> -strip -quality 90 jpg:/proc/self/fd/11`
   with `L = max(w,h)`. `>` means "only shrink if larger", so the resize does nothing. Only the
   first frame/page `[0]` is used. `-auto-orient` bakes EXIF rotation into the pixels. `-strip`
   removes EXIF/ICC/GPS.
4. It re-inspects the output and **rejects** it unless `output == (w,h)` or `output == (h,w)`
   (`thumbnails.rs:219-227`: "JPEG preview dimensions changed").

Caps:

- **Pixels:** none for the preview itself. The decode safety limit is
  `MEDIA_PROCESS_MAXIMUM_DECODED_IMAGE_PIXELS = 200_000_000` (`config/defaults.rs:35`), applied
  through ImageMagick resource arguments. Larger images fail generation; they are not downscaled.
- **Bytes:** `maximum_png_output_bytes(w,h)` = `min(w·h·16 + 1 MiB,
  maximum_normalized_image_output_bytes)`, default 512 MiB (`generation.rs:478-511`,
  `defaults.rs:34`). Exceeding it aborts generation (test
  `image_preview_aborts_when_the_generated_file_exceeds_its_bound`,
  `tests/backend/processor/thumbnails.rs:312`). It never triggers a resize.
- **Quality:** JPEG q90, fixed (`generation.rs:390`).

Tests: `thumbnail_decode_hint_preserves_crop_chain_and_full_resolution_preview`
(`tests/backend/processor/thumbnails.rs:36`), AVIF/QOI preview tests (`:171`, `:215`),
`converted_preview_uses_the_atomically_persisted_generation_path` and
`image_preview_prefers_published_preview_regardless_of_original_format`
(`tests/backend/routes/media/mod.rs:324, 594`).

The unused `generate_image_preview(max_size, …)` (`thumbnails.rs:94-123`) can downscale. It is
called only from tests, not from production metadata generation.

### Response headers (`routes/file_stream.rs`, via `serve_media_artifact` / `serve_file`)

- `Content-Type`: `image/jpeg` for a converted preview. For passthrough it is the stored MIME
  (e.g. `image/jpeg`, `image/png`, or `image/heic` for an unconverted HEIC).
- `Content-Length`, `ETag`, `Last-Modified`, `Cache-Control: private`,
  `Content-Disposition: inline` (`file_stream.rs:99-110`; 304 path `:47-49`).
- `Accept-Ranges: bytes` / Range only for video (`allow_ranges: media.media_type == "video"`,
  `routes/media/mod.rs:517`). Photo previews are always served whole.
- A missing published preview or thumbnail can queue one repair job and still returns an error
  (`routes/media/mod.rs:609-650`). It never silently falls back to the original once
  `preview_path` is set.

**Answer to Q2:** yes. A converted preview (`/preview`, q90 JPEG) keeps the exact original pixel
dimensions and aspect ratio (auto-oriented). The code verifies this and does not resize, and the
bytes are not the HEIC/RAW original. **But** `/preview` serves the untouched original file for
JPEG/PNG/GIF/WebP/AVIF/BMP, and for any HEIC/RAW whose `preview_path` is still NULL.

---

## 3. The 4096 px client decode cap

### Does it break "pixel-for-pixel full resolution"?

- **≤ 4096 px long edge** (12 MP 4032×3024, most phone defaults, and every screenshot): decoded
  at native size on Android and iOS. Pinch-zoom shows the converted rendition's real pixels.
- **> 4096 px** (24 MP 6000×4000, 48/50 MP 8064×6048 / 8160×6120, 200 MP 16320×12240, DSLRs):
  the bitmap is downscaled to 4096 on the long edge. Downloading and disk caching still use the
  full rendition. Only the in-memory bitmap is smaller. **So yes, strictly, it breaks 1:1 at deep
  zoom for those photos.**

How much you can see at maximum zoom: Android is 1–5× (`ViewerScreen.kt:705`) and iOS is 1–5×
(`MediaViewer.swift:276`).

- A landscape 4:3 photo on a 1080 px-wide portrait phone: at 5× a 4096 bitmap gives
  1080·5/4096 ≈ 1.32 screen px per bitmap px, so it is already magnified past 1:1. Native
  8000 px would be 0.68, so even native would not reach 1:1. The visible loss from the cap is
  about 1.3× linear (≈5400 visible px vs 4096). On a 1440 px-wide screen it is about 1.76×.
- A portrait photo on a portrait phone (fit to about 2400 px tall): a 4096 bitmap at 5× is
  ≈2.9 screen px per px. Native 8000 would be ≈1.5, so native would show about 2× more linear
  detail. This is the case where the cap is most visible.
- Web has no cap. The browser decodes native resolution. Zoom is a fixed 2× CSS transform
  (`Lightbox.tsx:39, 315`).

### Memory if Android decoded at native size

- `RecordingCanvas.MAX_BITMAP_SIZE` = 100 MiB (104,857,600 B). `Image()` throws
  "Canvas: trying to draw too large bitmap" above that. At ARGB_8888 that is about 26.2 MP.
  - 4096×3072 = 48 MiB and 4096×4096 = 64 MiB: safe (this is the current cap).
  - 6000×4000 = 91.6 MiB: barely under. 8000×6000 = 183 MiB, 8160×6120 = 190.5 MiB,
    16320×12240 = 762 MiB: **crash**. I am confident this applies to software bitmaps. Whether
    HWUI's size check also applies to `HARDWARE` bitmaps is not verified, but it should be
    assumed to apply.
- Heap: since API 26, bitmap pixels are stored in native memory, not the Java heap, so the
  failure is not a Java OOM. It is process RSS / low-memory-killer pressure. `HARDWARE` bitmaps
  live in gralloc/GPU memory.
- GPU texture size: `GL_MAX_TEXTURE_SIZE` is 8192–16384 on current devices, 4096 on some older or
  low-end ones. A hardware bitmap or texture upload above that limit fails, so native 16320 px is
  out of range even on many recent devices. 4096 is the one size that is safe everywhere.
- Cache: `PREVIEW_MEMORY_BYTES = 160 MiB` holds three 12 MP previews. One native 50 MP bitmap
  (190 MiB) would not fit, so it would never be cached and the t62u cache-hit/rotation flash would
  come back. iOS is the same: `DecodedImages.store` skips items with `cost > budget`
  (`MediaCache.swift:30-37`).

### Recommendation

**Keep `VIEWER_PREVIEW_MAX_EDGE = 4096` on Android and iOS.** Do not raise it. 8192 would allow
8192×6144 = 192 MiB, which is over the canvas limit and over the cache budget.

The only correct way to get 1:1 deep zoom for photos over 4096 px is **region/tiled decode while
zoomed**: Android `BitmapRegionDecoder` on the cached JPEG file, iOS `CGImageSource` subsampling
plus a tiled layer. Each draws only the visible region at native density above a zoom threshold.
This is a feature, not a fix. Do it only if the owner explicitly wants pixel-peeping of photos
larger than 12 MP. It needs no server change, because the server already provides the full-size
rendition.

---

## 4. Conclusion

**NO CHANGE (for the photo viewer after 9f1c907).**

- Android, iOS, and web all load and cache `/api/v1/media/:id/preview` as the viewer's large photo.
  None of them uses `/original` for photo viewing.
- When the server converts (HEIC/HEIF/TIFF/QOI/RAW), the `/preview` rendition is
  full-resolution, keeps the aspect ratio, is auto-oriented, and has its dimensions verified.
  It is never downscaled.
- The 4096 cap is a reasonable client-side safety limit (100 MiB canvas, GPU texture size,
  160 MiB cache). It does not need a release now. Its only cost is reduced detail at 3–5× zoom on
  photos over 12 MP.

**Owner decisions (not regressions; minimal change listed in case it is wanted):**

1. **Browser-native originals are passed through on `/preview`.** For JPEG/PNG/GIF/WebP/AVIF/BMP,
   the "large image" is the original file's bytes: pixel-identical, but with EXIF/GPS still in the
   file, orientation applied by the client, any size, and AVIF that Android 8–11 (`minSdk 26`)
   cannot decode with the platform decoder (not verified on a device). If the large image must
   always be a server-converted file, the minimal change is backend only: make
   `requires_jpeg_preview` return true for every image, or for a chosen subset such as AVIF, in
   `src/backend/constants.rs:90-107`. Update `tests/backend/constants.rs` and the passthrough
   statement in `docs/architecture/media-pipeline.md:139-142`. Existing media must have metadata
   regenerated to get `preview.jpg`. No client change and no Android release. Cost: one extra
   full-size JPEG per photo on disk, and a q90 re-encode of JPEGs that is not lossless.
2. **Unconverted HEIC/RAW before or after failed metadata.** Because `resolve_preview_path` falls
   back to the original whenever `preview_path IS NULL`, a HEIC/RAW shown in the timeline before
   its metadata job completes (timeline queries do not require metadata) returns raw HEIC/RAW
   bytes from `/preview`. The client then decodes it, or shows the error state for RAW and for
   HEIC on Chrome. Minimal fix if wanted: in `resolve_preview_path`
   (`routes/media/mod.rs:708-723`), when `media_type == "image"` and
   `requires_jpeg_preview(file_path, mime_type)` and `preview_path` is NULL, return 404 or queue
   repair instead of serving the original. Add a route test in `tests/backend/routes/media/mod.rs`.
   This ships in the API image only.
3. **True 1:1 deep zoom over 4096 px** needs region/tiled decode (§3). This is a future feature.

---

## 5. Other notes

### Videos

- Android plays `/preview` (ExoPlayer, `ViewerScreen.kt:752-767`). Web streams a ticketed
  `/preview` URL (`useMediaStreamURL.ts:27`). For video, `/preview` is the Journal-owned
  `preview.mp4` when the source needs remux or transcode, and the original MP4 otherwise. Pixels
  are never scaled (`media-pipeline.md:118-138`).
- **iOS plays `/original`**: `AuthenticatedAssetLoader` has `path = "media/\(mediaId)/original"`
  (`AuthenticatedAssetLoader.swift:9-16`), used by `VideoPlayback.load`
  (`VideoPlayback.swift:42-46`). `docs/ios-client.md:17` documents this ("Video playback streams
  the original"), but it contradicts `docs/architecture/media-pipeline.md:139-140` ("Image viewing
  and video playback both use `/preview`"). Effect: MKV/AVI/WebM, or videos with non-AAC or
  multiple audio tracks, may not play on iOS, while Android and web play the remux. This is
  outside the photo question. The minimal fix would be iOS source only: change the path to
  `media/\(mediaId)/preview` and add a test in `tests/ios/Feature/Viewer/`. It was not run on this
  Linux host.
- Inactive video pages show the 400 px thumbnail as a poster on all clients. This is intentional
  (t62u §3.5).

### Zoom/pan: what pixels you see

- Android: zoom is `graphicsLayer(scaleX/scaleY)` on the page box (`ViewerScreen.kt:679-725`),
  1–5×. It magnifies the decoded bitmap, so it is native pixels up to 4096 px and the 4096
  bitmap above that. It never re-decodes at higher resolution.
- iOS: zoom resizes the `Image(uiImage:)` frame inside a `ScrollView` (`MediaViewer.swift:264-280`),
  1–5×, double-tap 2.5×. It magnifies the same decoded `UIImage` (≤ 4096).
- Web: fixed 2× CSS `transform: scale` of an `<img>` decoded by the browser at native size
  (`Lightbox.tsx:39, 315`), so it is always the rendition's real pixels.

### Not verified / caveats

- Not run on any device or emulator. I did not build or run any test.
- Coil 2.7 `BitmapFactoryDecoder` with `Precision.INEXACT` should already return ≤ 4096. The
  `Bitmap.createScaledBitmap` fallback on a `HARDWARE` source (`MediaPrefetcher.kt:276-279`) is
  probably never reached. I did not verify whether `createScaledBitmap` accepts a HARDWARE source
  on API 26–27.
- EXIF orientation for passthrough JPEGs depends on each client honoring it: Coil's default
  `ExifOrientationPolicy`, `UIImage(data:)`, and browser `image-orientation: from-image`. This is
  believed correct but was not re-verified here. Converted previews are already upright.
- I did not check whether production has HEIC/RAW rows with completed metadata but
  `preview_path IS NULL` from before the conversion policy (`requires_jpeg_preview` dates to
  about 2026-09-07, commit `9ff4a92`). Such rows would hit caveat §4-2 permanently until their
  metadata is regenerated.
- The design doc text "the backend serves an upright, full-resolution JPEG preview or the
  original" (`docs/viewer_fullres_loading_design.md` §1) is correct. The "upright" part holds
  only for converted previews.
