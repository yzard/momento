# Unified q90 JPEG `/preview` for every image (t66u / t67u)

Status: design only. Baseline `main` at `9f1c907` (Android 1.0.25, API image `20261203-9f1c907`).
This change adds no source, version, build, deploy, or production-data changes.

**Schema: none.** The design needs no DDL. It adds no column, index, or table. Exact-schema
validation and existing databases remain valid.

**Lag verdict (§3): driven by file size, not by pixel count.** This is not a STOP. The
evidence follows in §3.

User decisions (authoritative):

- t66u: the viewer's large image is a server-converted unified JPEG that keeps the original
  pixel dimensions (W×H unchanged). Only the format and quality change.
- t67u: "按这个改，因为我发现现在读jpg有的太大会导致程序很卡" (make this change, because some JPEGs
  are so large that reading them makes the app lag).

---

## 1. Current behavior at 9f1c907 (what changes)

- `src/backend/constants.rs:90-107` `requires_jpeg_preview(path, mime)` returns `false` for
  `image/jpeg|png|gif|webp|avif|bmp`. `processor/metadata/generation.rs:178-195` then sets
  `preview_relative = None`, so these images never get a `preview.jpg`.
- `src/backend/routes/media/mod.rs:708-740` `resolve_preview_path`: when `preview_path IS NULL`,
  it serves `(Originals, media.file_path, stored mime)`. The original bytes go out unchanged,
  not stripped and not auto-oriented. The same fallback serves raw HEIC/RAW bytes while metadata
  is pending or has failed.
- The conversion path already exists and is correct: `processor/thumbnails.rs:179-229`
  `generate_image_preview_prepared` → `generate_image_variant(AspectRatioPreview)` with the args
  `<limits> fd/10[0] -auto-orient -resize LxL> -strip -quality 90 jpg:fd/11`, where `L = max(w,h)`
  (a no-op resize). It then verifies that the output is `(w,h)` or `(h,w)`.
- Clients already handle one pending-asset contract: `AppError::ThumbnailNotReady`, which is
  `409` with `{"detail":"Thumbnail is not ready","code":"thumbnail_not_ready"}`, `Retry-After: 2`,
  and `Cache-Control: no-store` (`src/backend/error.rs:154-165`). Android
  (`MediaLoadHeadersInterceptor.kt:21-26` → `PendingThumbnail` → `MediaLoadQueue.retryDelay`,
  `MediaPrefetcher.kt:76-86`), iOS (`APIClient.swift:183-186` → `AssetWait.pending` →
  `MediaLoadSession.retryDelay`, `MediaLoadSession.swift:105-116`), and web
  (`loadScheduler.ts:192-204`) retry it at most **6** times and then fail.

## 2. Required behavior

### 2.1 Conversion policy (backend)

Every image (`media.media_type = 'image'`) gets `previews/media/<id>/v<N>-<claim>/preview.jpg`
from the existing metadata generation. This includes JPEG, PNG, GIF, WebP, AVIF, BMP, HEIC/HEIF,
TIFF, QOI, RAW, and any unknown image MIME.

Exact output, produced by `generate_image_variant` with `ImageVariant::AspectRatioPreview` only:

```
<image_magick_resource_arguments> /proc/self/fd/10[0] -auto-orient
  -background white -alpha remove -alpha off +repage
  -resize LxL> -strip -quality 90 -sampling-factor 4:2:0 -interlace none jpg:/proc/self/fd/11
```

- **W×H:** unchanged, or swapped by `-auto-orient`. The existing check
  (`thumbnails.rs:219-227`) stays and fails the job on any other size. No downscale.
- **Orientation:** `-auto-orient` bakes the rotation into the pixels. **Metadata:** `-strip`
  removes EXIF, GPS, ICC, XMP, and comments.
- **Animation (GIF, animated WebP, AVIF sequences, multi-page TIFF):** the first frame/page
  (`[0]`), as today. Mobile clients already showed only the first frame (Coil without a GIF
  decoder, `UIImage(data:)`). The web viewer `<img>` and the web GIF hover preview were the only
  places that animated (see §5.3). `+repage` drops any GIF frame page offset, so the output is the
  frame's own `%w×%h`. That is exactly what `inspect_storage_image_dimensions` (`-ping
  -format "%w %h"` on `[0]`, `executor/process.rs:1375-1381`) reports, so the dimension check
  still holds.
- **Alpha (PNG, GIF transparency, WebP, AVIF, HEIC with alpha):** flatten onto **opaque white
  `#FFFFFF`**. Reason: without flattening, JPEG output keeps whatever RGB values sit under
  transparent pixels. I verified this on Arch ImageMagick: a fully transparent black PNG becomes
  `gray(0)` and a transparent white PNG becomes `gray(255)`. That output is undefined from the
  user's point of view. White is the conventional page color and keeps dark logos, text, and
  stickers readable. Black would match the viewer canvas but would hide exactly that content.
  The flatten applies **only** to `AspectRatioPreview`. Thumbnails stay as they are, as required.
- `-sampling-factor 4:2:0 -interlace none` pin a baseline 4:2:0 JPEG. This is ImageMagick's q90
  default already. Pinning it means a 4:4:4 original (every large D810 file in §3 is `1x1,1x1,1x1`)
  does not carry 4:4:4 into the output, and progressive decode cost is never introduced.
- Quality stays the existing literal `90` at `generation.rs:390`. Promote it to
  `pub(crate) const IMAGE_PREVIEW_JPEG_QUALITY: u8 = 90;` in `processor/metadata/generation.rs`.
- Byte bound is unchanged (`maximum_png_output_bytes`, 512 MiB cap). Pixel bound is unchanged
  (`maximum_decoded_image_pixels = 200_000_000`).
- **Videos are unchanged.** `preview.mp4` is created only when the FFprobe plan requires it.
  Compatible MP4 keeps `preview_path IS NULL`, and `/preview` keeps streaming the original with
  Range support. Nothing in the lag report involves video, and changing it would transcode about
  140 GiB of video.

Code changes:

1. `src/backend/constants.rs`: **delete** `requires_jpeg_preview`. Its only caller is
   `generation.rs:182`. Keep `is_camera_raw_image` (thumbnail decode hints use it).
2. `src/backend/processor/metadata/generation.rs:178-195`: replace the condition with
   `let preview_relative = if video_preview || media_type == "image" { … }`, with the file name
   `"preview.jpg"` for images. Callers of `metadata_artifact_output_limits` already pass
   `preview_relative.is_some() && !video_preview`. No signature change.
3. `src/backend/processor/thumbnails.rs` `generate_image_variant`: in the `AspectRatioPreview`
   arm, insert the args above (`-background white -alpha remove -alpha off +repage` before
   `-resize`, and `-sampling-factor 4:2:0 -interlace none` after `-quality`). `CroppedThumbnail`
   is untouched.
4. The unused `generate_image_preview(max_size, …)` (`thumbnails.rs:94-123`, called only from
   tests) gets the same arm automatically.
5. `src/backend/processor/metadata_worker.rs` `verify_ai_inputs` path: before `Completed`, return
   a non-retryable `MetadataGenerationError` if `media_type == "image"` and the generation
   produced no preview. This is a defensive invariant, so a completed image always has
   `preview_path`.

### 2.2 `/preview` never falls back to original bytes for images

Change `routes/media/mod.rs` `serve_preview` and `resolve_preview_path`. Add the job status to the
existing per-request read. It is a primary-key join, so it does not add a query:

```sql
-- database/queries/mod.rs SELECT_BINARY_MEDIA_INFO and SELECT_DELETED_BINARY_MEDIA_INFO: add
     , j.status AS metadata_job_status
  ...
  LEFT JOIN media_metadata_jobs AS j ON j.media_id = m.id
```

`BinaryMediaRecord` (`database/operations/mod.rs:1250`) gets
`pub metadata_job_status: Option<String>`. Every constructor and test helper must be updated.

Decision table for `GET /api/v1/media/:id/preview`, after authorization (unchanged):

| media_type | preview_path | job status | Response |
|---|---|---|---|
| image | set | any | 200 `image/jpeg` from Previews. Missing file → existing repair + 404 (unchanged) |
| image | NULL | `queued` / `processing` | **409 `preview_not_ready`**. Register the load hint (`hint.register(state, user_id, media_id)`, same as `serve_thumbnail:569-575`) |
| image | NULL | `completed` | Call `queue_preview_conversion_request` (below), register the hint, **409 `preview_not_ready`** |
| image | NULL | `failed` / `cancelled` / `cancelling` / no row | **404** `{"detail":"Preview is unavailable"}` (`AppError::NotFound`) |
| video | any | any | unchanged (published `preview.mp4` or the original MP4 with ranges) |
| trash (`deleted = true`) | NULL | any | unchanged 404 "Trash preview is unavailable". Trash never queues work |

New error variant in `src/backend/error.rs`, next to `ThumbnailNotReady`:

```rust
AppError::PreviewNotReady => (
    StatusCode::CONFLICT,
    [(header::RETRY_AFTER, "2"), (header::CONTENT_TYPE, "application/json"),
     (header::CACHE_CONTROL, "no-store")],
    r#"{"detail":"Preview is not ready","code":"preview_not_ready"}"#,
).into_response()
```

Why 409 and not 202 or 404:

- 409 with a JSON `code` is the existing pending-asset contract that all three clients already
  parse before treating the body as image bytes.
- A 202 would arrive as a success, and its JSON body would be cached or decoded as an image.
- A 404 makes Android's `MediaCacheInterceptor` evict, triggers only one 5-second retry on every
  client, and cannot be told apart from a real missing item.
- `no-store` keeps it out of every HTTP cache. ETag and Last-Modified are not sent.

`queue_preview_conversion_request(media_id, user_id)` is a new writer-lane `SqliteOperation`
(`executor/sqlite.rs`, name `"queue_preview_conversion"`). It runs one statement in its own
short transaction:

```sql
-- database/queries/metadata_jobs/mod.rs
pub const QUEUE_PREVIEW_CONVERSION: &str = r#"
UPDATE media_metadata_jobs
   SET status = 'queued', attempts = 0, available_at = datetime('now'),
       completed_at = NULL, last_error = NULL, updated_at = datetime('now')
 WHERE media_id = ?1
   AND status = 'completed'
   AND NOT EXISTS (SELECT 1 FROM metadata_clean_operations)
   AND (SELECT COUNT(*) FROM media_metadata_jobs
         WHERE status IN ('queued','processing','cancelling')) < ?3
   AND EXISTS (
       SELECT 1 FROM media AS m
         JOIN media_access AS ma ON ma.media_id = m.id
         JOIN media_metadata AS mm ON mm.media_id = m.id
        WHERE m.id = ?1 AND m.media_type = 'image' AND m.import_state = 'imported'
          AND ma.user_id = ?2 AND ma.deleted_at IS NULL AND mm.preview_path IS NULL)
"#;
```

- `?3 = PREVIEW_ON_DEMAND_QUEUE_LIMIT = 8`, in `processor/metadata/preview_backfill.rs`.
- This cap means that grid scrolling with tile upgrades (priority 5 also requests `/preview`)
  cannot queue hundreds of unthrottled full-concurrency metadata jobs. When the queue is busy,
  the request still answers 409 and the client's next poll retries the requeue.
- The count uses the covering `idx_media_metadata_jobs_claim (status=?)`. On production it took
  0.03 ms.
- After a row changes, call `scheduler.wake_metadata()`. Return `Some(wake)` the same way as
  `queue_missing_media_artifact_request`, so the hint `register_current` path is reused. The
  demand registry (`MediaDemandRegistry`, 8 demanded claims tried per lane) then claims the
  focused item ahead of backfill rows.

Docs: `docs/architecture/media-pipeline.md` §"Prepared input contract". Replace "otherwise the
original" and "A compatible original uses no generated preview" for images. Add the
`preview_not_ready` contract to §"Requests for missing artifacts".

## 3. Lag root cause: measured read-only on production (2026-12-03)

Sources:

- `sqlite3 -readonly` on `/data/docker/data/momento/database.sqlite`.
- 10 sample originals read through `docker exec momento-api cat` into a tmpfs directory
  `/tmp/momento_t67u_samples*` on the NAS. That directory was removed by an exit trap and its
  removal was verified.
- NAS host ImageMagick 7.1.2-35 and `djpeg` (libjpeg-turbo).

### 3.1 Library

| MIME | n | preview_path NULL (passthrough today) | total GiB | avg MiB | max MiB |
|---|---|---|---|---|---|
| image/jpeg | 7 428 | **7 428** | 11.4 | 1.57 | 39.9 |
| image/heic | 5 764 | 0 | 11.0 | 1.96 | 12.4 |
| image/png | 483 | **483** | 0.8 | 1.68 | 12.2 |
| image/gif | 36 | **36** (142-frame animations, up to 15.5 MiB) | 0.1 | 3.66 | 15.5 |
| image/webp | 4 | **4** | 0.0 | 0.08 | 0.2 |
| image/x-adobe-dng | 3 | 0 | 0.0 | 14.0 | 21.9 |
| AVIF, BMP, TIFF, QOI | 0 | – | – | – | – |

- **7 951 images are passthrough today.** **7 940** are backfill candidates: completed job and at
  least one active (non-trash) access. The other 11 are 2 `failed` JPEGs
  (`decoder_unsupported`, media 14994 and 15915) and media whose access is all trashed (10 rows
  have no active access).
- No HEIC/RAW row has `preview_path IS NULL`. Metadata jobs: 13 716 image completed, 2 image
  failed, 5 220 video completed, and none queued.

Thresholds (all images):

| MIME | >5 MiB | >10 MiB | >20 MiB | >50 MiB | long edge >4096 | >26.2 MP | >50 MP |
|---|---|---|---|---|---|---|---|
| jpeg | 240 | 77 | **31** | 0 | 504 | 223 | 1 |
| heic (already converted) | 69 | 3 | 0 | 0 | 574 | 10 | 6 |
| png | 36 | 2 | 0 | 0 | 0 | 0 | 0 |
| gif | 8 | 4 | 0 | 0 | 0 | 0 | 0 |

JPEG file-size buckets: ≤1 MiB 4 103 · 1–3 MiB 2 440 · 3–5 MiB 645 · 5–10 MiB 163 ·
10–20 MiB 46 · >20 MiB 31.

JPEG pixel buckets: ≤2 MP 1 057 · 2–8 MP 5 098 · 8–12.6 MP 771 · 12.6–16.8 MP 21 ·
16.8–26.2 MP 258 · 26–50 MP 222 (avg 9.1 MiB, max 39.9) · >50 MP 1.

**All 31 JPEGs over 20 MiB are 36.2 MP Nikon D810 files at q99 with 4:4:4 chroma, about
0.6–1.16 bytes per pixel.** Ordinary 36–42 MP files run 0.42–0.47 B/px (Galaxy Z Fold8 q95),
and the existing HEIC q90 previews run 0.2–0.3 B/px.

### 3.2 Sample re-encode (server-equivalent args, single thread, `nice -n 10`)

| Sample | Format | Original | q90 same W×H | Ratio | Encode (1 thread) | djpeg full / ½-scale, original → q90 |
|---|---|---|---|---|---|---|
| 18856 D810 4912×7360 | q99 4:4:4 | 41.8 MB | 16.0 MB | 0.38 | 1.87 s | 0.53/0.47 → 0.30/0.22 s |
| 2862 D810 7360×4912 | q99 4:4:4 | 30.1 MB | 10.3 MB | 0.34 | 1.55 s | 0.43/0.35 → 0.25/0.17 s |
| 3961 D810 | q99 4:2:2 | 21.3 MB | 5.0 MB | 0.23 | 1.34 s | 0.30/0.26 → 0.16/0.10 s |
| 18479 D810 | q99 4:4:4 | 16.5 MB | 5.6 MB | 0.34 | 1.34 s | 0.31/0.24 → 0.19/0.13 s |
| 17805 Fold8 8160×5152 | q95 4:2:0 | 17.9 MB | 12.8 MB | 0.72 | 1.45 s | 0.28/0.20 → 0.22/0.16 s |
| 18840 phone 4032×3024 | q96 | 2.52 MB | 1.75 MB | 0.69 | 0.37 s | 0.07/0.04 → 0.05/0.05 s |
| 18812 phone 4032×3024 | q93 | 2.00 MB | 1.89 MB | 0.94 | 0.39 s | 0.06/0.04 → 0.05/0.05 s |
| 6619 PNG 1170×2532 | PNG | 12.8 MB | 1.36 MB | 0.11 | 0.23 s | – |
| 12911 GIF 340×605 | 142 frames | 16.3 MB | 0.07 MB | 0.004 | 0.03 s | – |
| 11459 WebP 1400×933 | WebP | 0.22 MB | 0.34 MB | 1.52 | 0.07 s | – |

All outputs kept their exact W×H.

### 3.3 Verdict: driven by file size

- **At a fixed pixel count, decode time follows bytes.** The four D810 files are all 36.2 MP.
  Their originals of 16.5 → 41.8 MB take 0.24 → 0.47 s at ½-scale decode, which is the path
  Android takes with `inSampleSize` under the 4096 cap. After q90 they take 0.13–0.22 s.
  Entropy decoding of a q99 4:4:4 stream costs the same whatever the output scale, so the 4096
  cap does not help those files. Re-encoding does. Phones are about 3–5× slower than the NAS
  CPU, so the gap is about 0.7–2 s per open.
- **Bytes also drive download and cache behavior.** A 30–42 MB file on every open or swipe
  (focused item plus ±1 neighbor prefetch is about 100 MB) is several seconds even on good
  Wi-Fi. With Android's 256 MiB cache setting, the unit cap is `budget/8 = 32 MiB`
  (`DiskMediaCache.kt:197,257`). Those D810 files then **never get stored** and are downloaded
  again on every open. Web previews over the 8 MiB tile allowance are refused as tile upgrades.
- **Some lag sources have nothing to do with pixels.** The 12.8 MB PNG is only 3 MP. The
  16.3 MB GIF is 0.2 MP, yet the web `<img>` decodes all 142 frames.
- **Pixel memory is already bounded** on Android and iOS by the 4096 decode cap, which stays. The
  remaining pixel cost of a 36 MP q90 file (0.17–0.22 s at ½-scale on the NAS) is about 4× a
  12 MP phone photo. That is the residual that re-encoding does not remove. Downscaling is
  excluded by decision, so it is out of scope.

How the change fixes it:

- The >20 MiB tail shrinks to 5–16 MB.
- 4:4:4 and q99 entropy cost is removed.
- PNG and GIF bytes drop by 10–200×.
- Previews fit Android cache units under every cache setting, so a second open is a disk hit.
- Everything ships as baseline JPEG, which is the fastest-decoding format on all three clients.

## 4. Backfill of existing items

### 4.1 Mechanism: the existing metadata job rerun, throttled

There is no new job type and no schema change. A backfill item is a completed
`media_metadata_jobs` row moved back to `queued`. The existing metadata worker then claims it with
its normal durable admission and demand rules, regenerates thumbnails, the preview, and AI input
descriptors, and commits through `persist_metadata_generation` in one short `IMMEDIATE`
transaction. Retired artifacts are cleaned by committed-cleanup journals.

Consequences, all accepted by design:

- `artifact_version` increments, so the asset version `content_hash.artifact_version` changes.
  **This is required.** Every client cache keys units by asset version, so a client holding the
  old passthrough bytes under the old version must miss and fetch the new JPEG. Thumbnails are
  regenerated with unchanged policy, which means one 400 px plus tiny re-download per item on
  clients. Thumbnail generation itself does not change.
- AI results are untouched. `insert_eligible` (`queries/ai/jobs.rs`) excludes media that already
  have results, and photo descriptors still point at the unchanged canonical original. This is
  covered by a test (§6).

Candidate predicate (`preview_path IS NULL`): existing converted previews (all HEIC and DNG) are
never redone.

### 4.2 Driver

New module `src/backend/processor/metadata/preview_backfill.rs`, with tests mirrored at
`tests/backend/processor/metadata/preview_backfill.rs`. It is a pass function with no
threads or tasks. `src/backend/main.rs` runs it inside the existing `scheduler.spawn_control`
pattern, the same way the maintenance loop does (`main.rs:72-125`).

```rust
pub const PREVIEW_BACKFILL_POLL: Duration = Duration::from_secs(1);
pub const PREVIEW_BACKFILL_IDLE_RECHECK: Duration = Duration::from_secs(3600);
pub const PREVIEW_BACKFILL_START_DELAY: Duration = Duration::from_secs(60);
pub const PREVIEW_BACKFILL_LOG_EVERY: u64 = 100;
pub const PREVIEW_ON_DEMAND_QUEUE_LIMIT: i64 = 8;
```

Config, hot-reloaded through `ConfigManager` snapshots and read on every step:

```toml
[metadata]
# Maximum metadata jobs in flight before the preview backfill adds more (0 pauses it).
preview_backfill_concurrency = 2
```

- `MetadataConfig.preview_backfill_concurrency: usize`, default
  `defaults::PREVIEW_BACKFILL_CONCURRENCY = 2`.
- Validate `0..=cpu_workers/2`, with startup failure on an invalid value.
- Add it to `src/backend/config/default.toml` and `docs/architecture/configuration.md`.

Loop (in main.rs, after startup recovery):

```
sleep(START_DELAY); cursor = 0; queued_total = 0
loop:
  window = config.metadata.preview_backfill_concurrency
  if window == 0 { sleep(POLL * 10); continue }
  permit = scheduler.acquire_durable(DurableSourceId::Maintenance, NewClaim)  // throttled background lane
  outcome = sqlite.queue_preview_backfill_batch_durable(cursor, window)        // writer lane, one short txn
  drop(permit)
  match outcome:
    Busy                        -> sleep(POLL)
    Queued { ids, next_cursor } -> scheduler.wake_metadata(); cursor = next_cursor; log; sleep(POLL)
    Exhausted                   -> log summary; cursor = 0; sleep(IDLE_RECHECK)
```

`queue_preview_backfill_batch(cursor, window)` is a new writer-lane `SqliteOperation` named
`"queue_preview_backfill_batch"`. It runs one `BEGIN IMMEDIATE` transaction:

1. `active = SELECT COUNT(*) FROM media_metadata_jobs WHERE status IN ('queued','processing','cancelling')`.
   If `active >= window` or `EXISTS (SELECT 1 FROM metadata_clean_operations)`, commit and
   return `Busy`. The backfill therefore yields completely to imports, repairs, and on-demand
   conversions, and never adds more than `window − active` rows.
2. Select the next candidates:
   ```sql
   -- queries/metadata_jobs/mod.rs SELECT_PREVIEW_BACKFILL_CANDIDATES
   SELECT m.id
     FROM media AS m
     JOIN media_metadata AS mm ON mm.media_id = m.id
     JOIN media_metadata_jobs AS j ON j.media_id = m.id
    WHERE m.import_state = 'imported' AND m.id > ?1
      AND m.media_type = 'image' AND mm.preview_path IS NULL AND j.status = 'completed'
      AND EXISTS (SELECT 1 FROM media_access AS ma
                   WHERE ma.media_id = m.id AND ma.deleted_at IS NULL)
    ORDER BY m.id
    LIMIT ?2                                   -- window - active
   ```
   Order by `m.id` (not `j.media_id`), so `idx_media_import_state (import_state, id)` provides
   the order with no temp B-tree. On production the `j.media_id` form used a temp B-tree:
   147 ms cold and 0.9 ms warm.
3. For each id, run `REQUEUE_COMPLETED_FOR_PREVIEW`. It is `QUEUE_PREVIEW_CONVERSION` without
   the user and count clauses: `WHERE media_id=?1 AND status='completed'` and `preview_path IS
   NULL` re-checked through `EXISTS`.
4. Return `Queued { ids, next_cursor: max(id) }`. If no rows were found, return `Exhausted`.

Each step holds the writer for a few milliseconds: at most 1 count, 1 indexed page, and 2
updates. That is at most one such transaction per second.

Logging (`tracing::info!`):

- On every `LOG_EVERY` queued items: `Preview backfill progress queued_total, cursor, window`.
- On `Exhausted`: `Preview backfill pass finished queued_total`.

Failures are logged by the existing metadata worker paths. No per-item log is needed.

Rules:

- **Not via "Generate Metadata".** `QUEUE_INCOMPLETE` stays unchanged. Adding the predicate there
  would queue all 7 940 rows at once at full durable concurrency, which is
  cpu+file+sqlite = 18 lanes on production.
- **Effective concurrency** is at most `window` (2) backfill jobs in flight. Each job runs its
  ImageMagick and exiftool children one after another, and every ImageMagick child is already
  `-limit thread 1` (`executor/process.rs:1316-1337`). So the backfill uses at most 2 of the 8
  CPU workers, about 25 % of the NAS CPU. ImageMagick memory is bounded by the existing
  `magick_memory_quota_bytes` (4 GiB) admission.
- **No nice/ionice.** Child spawning is a shared CPU-executor contract, and per-module priority
  changes would violate `docs/architecture/execution.md`. The concurrency window is the throttle.
- **Failures:**
  - Retryable failures go back to `queued` with a 30 s delay (existing `MARK_FAILURE`).
  - Non-retryable failures become `failed`, which the predicate excludes, so they never loop.
    `/preview` then returns 404.
  - An admin cancel turns in-flight backfill rows `cancelled`, which are excluded until
    "Generate Metadata".
- **Resume after restart** is stateless:
  - `RECOVER_ORPHANED_CLAIMS` requeues jobs that were processing.
  - Finished items have `preview_path` set and drop out of the predicate.
  - The in-memory cursor restarts at 0, and the indexed scan skips finished rows cheaply.
  - There is nothing to persist.

### 4.3 Expected time, disk, writer impact

- **Time:**
  - Single-thread preview encode is about 0.25–0.4 s for typical 2–12 MP files and about
    1.4–1.9 s for 36 MP (§3.2).
  - Add exiftool (Perl start, about 0.3–0.5 s), two thumbnails (with the JPEG decode-size hint),
    identify probes, SHA-256 of the original, and one commit. That is about 1.0–1.5 s per
    typical item and about 3–4 s per large one.
  - 7 717 typical × 1.25 s plus 223 large × 3.5 s, over 2 lanes, is about 5 200 s.
  - The poll floor is 2 items/s, which is about 66 minutes minimum.
  - **Expect about 1.5–2.5 h total**, longer while imports are running, because the backfill
    pauses then.
- **Disk:** candidate originals total 12.35 GiB. Estimated q90 sum:
  - normal JPEG: 9.45 GiB × about 0.8 ≈ 7.6 GiB
  - large JPEG: 1.97 GiB × about 0.4 ≈ 0.8 GiB
  - PNG: 0.79 GiB × about 0.3 ≈ 0.25 GiB
  - GIF and WebP: about 0.01 GiB

  That is **about 8.7 GiB (range 7–11 GiB). Plan for ≤ 15 GiB**, because small low-quality JPEGs
  (4 103 files ≤ 1 MiB) and WebP can grow when re-encoded at q90. That growth is inherent in the
  "always re-encode" decision. Free space on `/data` is 18 TB (53 T size, 68 % used), so this
  is negligible. Thumbnails are replaced, so the net change is about 0. Transient files stay
  under `/data/tmp` and the per-generation directory until commit.
- **Writer:**
  - Backfill steps: at most 1 short transaction per second.
  - Per item: claim, artifact-group journal writes, one `persist_metadata_generation`
    transaction, and committed-cleanup groups. Each is short.
  - About 8 k items add about 16 k `file_operation_groups`. The AL-16 maintenance fixes (`e2c8139`)
    compact and prune them in bounded pages.
  - No transaction scans the library, and no single writer hold grows with library size.

### 4.4 Monitoring (read-only)

```sql
-- remaining backfill (production now: 7940)
SELECT COUNT(*) FROM media m JOIN media_metadata mm ON mm.media_id=m.id
  JOIN media_metadata_jobs j ON j.media_id=m.id
 WHERE m.import_state='imported' AND m.media_type='image' AND mm.preview_path IS NULL
   AND j.status='completed'
   AND EXISTS (SELECT 1 FROM media_access a WHERE a.media_id=m.id AND a.deleted_at IS NULL);
-- in flight and failures
SELECT status, COUNT(*) FROM media_metadata_jobs GROUP BY status;
SELECT media_id, substr(last_error,1,200) FROM media_metadata_jobs
 WHERE status='failed' ORDER BY updated_at DESC LIMIT 20;
```

- Logs: `docker logs momento-api | grep -E 'Preview backfill|metadata processing failed'`.
- CPU: `docker stats momento-api` should stay around 200 % or below (2 single-threaded children)
  while backfilling.
- Writer thread: sample `/proc/<pid>/task/<tid>/stat` for the first `momento-sqlite-` thread
  every 2 s, as in `al16_samples/window.sh`. Expect short spikes only, and no sustained 100 %.
- Disk: `df -h /data`.
- To pause: set `preview_backfill_concurrency = 0` in `config.toml`. It is hot-reloaded, so no
  restart is needed.

## 5. Clients: pending → loader → image

Shared rule:

- On `409` with `code == "preview_not_ready"` for viewer priorities **0 (focused) and 4
  (neighbor)**, retry without an attempt cap while the job is still retained by the current load
  plan. The delay is `clamp(Retry-After ?? 2, 1, 10)` seconds.
- For priority **5** (tile upgrade), fail immediately with no retry, and the tile keeps its
  thumbnail.
- Leaving the page cancels the job through the existing `cancelExcept` / `beginGeneration` /
  `cancel(except:)` paths, so polling stops.
- The viewer keeps the t62u centered loader the whole time. No thumbnail and no error.
- `thumbnail_not_ready` behavior is unchanged (6 attempts).
- A real 404 ("Preview is unavailable") keeps the existing single 5 s retry and then the error
  state.

### 5.1 Android (ships as 1.0.26)

- `core/media/loading/MediaPrefetcher.kt:42`: add
  `internal class PendingPreview(val retryAfter: Long?) : IOException("Preview is pending")`.
- `MediaLoadQueue.retryDelay` (`MediaPrefetcher.kt:76-86`): first branch
  `if (error is PendingPreview && (work.priority == 0 || work.priority == 4)) return (error.retryAfter ?: 2L).coerceIn(1L, 10L)`.
  This branch does not increment `pendingAttempts`. Work waiting in `retry` occupies no dispatch
  lane (`dispatch` skips `retry != null`), and `cancelExcept` cancels `retry`.
- `core/media/loading/MediaLoadHeadersInterceptor.kt:21-26`: read `code` once from `peekBody`.
  - `thumbnail_not_ready` → `PendingThumbnail` (unchanged).
  - `preview_not_ready` → if `upgrade` (the request had `Momento-Tile-Upgrade`), close and throw
    `IOException("Tile preview is pending")`. Otherwise throw `PendingPreview(Retry-After)`.

  The interceptor sits inside `MediaCacheInterceptor` (`NetworkClient.kt:25-26`), so a 409 never
  reaches the disk cache.
- No UI change. `ProgressiveMomentoImage(viewer = true)` keeps `ViewerLoadingIndicator` while
  `MediaPrefetcher.viewerPreview` suspends. Unfocused pages stay `localOnly`, so they show the
  loader and the focused page polls. `previewFailed` and `ViewerLoadFailure` are reached only for
  terminal errors.
- `src/android/version.txt` 1.0.25 → **1.0.26**.

### 5.2 iOS (source only)

- `Core/Network/APIClient.swift:127`: `enum AssetWait: Error { case pending(Double?); case previewPending(Double?) }`.
- `APIClient.swift:183-186`: decode `PendingAsset` once.
  - `thumbnail_not_ready` → `.pending` (unchanged).
  - `preview_not_ready` → for `priority == 5`, throw `ClientError.message("Preview is pending.")`.
    Otherwise throw `.previewPending(Retry-After)`.
- `Core/Network/MediaLoadSession.swift:105`: first branch
  `if case APIClient.AssetWait.previewPending(let s) = error, [0, 4].contains(jobs[index].priority) { return min(10, max(1, (s?.isFinite == true ? s! : 2))) }`.
  It does not touch `pendingAttempts`. `cancel(except:)` and `detach` already cancel the sleeping
  retry task.
- `Feature/Viewer/MediaViewer.swift:293-299`: no change. `cache.viewerPreview` simply awaits
  longer, and the `else` branch shows the viewer `ProgressView` (`viewerLoading`).

### 5.3 Web (ships in the API image)

- `lib/mediaLoading/loadScheduler.ts` `fetchJob` (`:192-204`): on 409, parse `code` once.
  - `thumbnail_not_ready` and `attempts < 6` → unchanged.
  - `preview_not_ready`:
    - priority 5 → `throw Error('Preview is pending')` (`useProgressiveImage.ts:96` ignores it,
      and the tile keeps its thumbnail)
    - priority 0 or 4 → `delay = clamp(Retry-After ?? 2, 1, 10)` with no cap
  - Any other 409 → falls through to `!response.ok`.

  `beginGeneration` cancels jobs that are not kept, including their `timer`.
- `components/viewer/Lightbox.tsx`: no change. `useProgressiveImage` keeps `isLoading` (the
  `Loader2` spinner) until `load(preview, 0)` resolves.
- `components/ui/MediaTile.tsx:141-152`: **remove the GIF hover preview** (`isGif` in
  `shouldPreview` and `gifPreview`). `/preview` is now a static first-frame JPEG that looks the
  same as the thumbnail, so the hover would only download a duplicate. Video hover is unchanged.
  This is the one user-visible loss: GIFs no longer animate on web (hover or viewer). Mobile
  never animated them.

## 6. Tests

Backend (`tests/backend/…` mirrors; fixtures via `src/test_support/temporary.rs` under
`build/tmp/`):

- `processor/thumbnails.rs`, `generate_image_preview_prepared`. For each fixture assert the
  output starts with `FF D8`, `identify` reports format JPEG, and W×H equals the input:
  - JPEG with EXIF orientation 6 (2×3 → 3×2, upright pixel check), no EXIF or ICC left
    (`identify -format '%[EXIF:*]%[profiles]'` is empty)
  - PNG RGBA with a transparent black region → that pixel is white (≥ 250)
  - 3-frame GIF whose frame 0 is red and frames 1–2 are blue → output is red, one frame
  - GIF whose frame 0 has a page offset → output W×H equals frame `%w×%h`
  - animated WebP → frame 0
  - AVIF (extends the existing `:171` test)
  - BMP
  - 4:4:4 q99 JPEG input → output sampling `2x2,1x1,1x1`, non-interlaced
- `processor/metadata/mod.rs` (generation): an `image/jpeg` and an `image/png` import each
  publish `preview.jpg`, and `media_metadata.preview_path` is set.
- `processor/metadata_worker.rs`: completing an image with no preview is a non-retryable
  failure.
- `constants.rs`: delete `jpeg_preview_is_required_only_for_browser_unsupported_formats`.
- `routes/media/mod.rs`:
  - `image_preview_without_published_jpeg_is_pending_not_original`: JPEG, PNG, and HEIC with
    `preview_path NULL` and job `queued` → 409, code `preview_not_ready`, `Retry-After: 2`,
    `Cache-Control: no-store`, body is not the original bytes.
  - `completed_job_without_preview_is_requeued_once_and_capped`: job `completed` → 409 and the
    job becomes `queued`. With 8 active jobs → 409 and the job stays `completed`. A trashed
    access → no requeue.
  - `failed_metadata_preview_is_unavailable`: `failed` or `cancelled` → 404.
  - Update `preview_tickets_hide_conversion_and_cannot_authorize_original_downloads`: the image
    case with `converted = false` now expects 409, and the video case is unchanged.
  - The trash test `missing_image_requeues_once_and_trash_only_serves_published_preview` stays
    unchanged.
- `processor/metadata/preview_backfill.rs`:
  - The window bounds requeues: with 7 candidates and `window = 2`, step 1 queues 2. With 2
    active it returns `Busy`. After they complete, it queues the next 2 in id order.
  - Exclusions: video, existing `preview_path`, `failed`/`cancelled`, trash-only access, and a
    `metadata_clean_operations` row → `Busy`.
  - `window = 0` queues nothing.
  - Resume: simulate a restart (`RECOVER_ORPHANED_CLAIMS` plus cursor 0). Already-finished rows
    are skipped and no row is queued twice.
  - Re-running metadata for a media with AI results leaves `llm_jobs` and result tables
    unchanged, and `insert_eligible` queues nothing new.
  - `EXPLAIN QUERY PLAN` for `SELECT_PREVIEW_BACKFILL_CANDIDATES` contains no `TEMP B-TREE`.
- `config`: `preview_backfill_concurrency` default 2. A value greater than `cpu_workers/2` fails
  startup validation.

Android (`./build_android_client.sh verify` and `instrumented-test`):

- `tests/android/…/core/media/loading/MediaLoadHeadersInterceptorTest.kt`:
  - `preview_not_ready` → `PendingPreview(2)`
  - the same response with `Momento-Tile-Upgrade` → plain `IOException`
  - `thumbnail_not_ready` is unchanged
- `MediaPrefetcherTest.kt`:
  - `pendingPreviewRetriesBeyondSixAttemptsUntilImage`: 10 × `PendingPreview` and then a bitmap
    resolves at priority 0, with virtual time.
  - `pendingPreviewAtTilePriorityFailsImmediately`
  - `cancelExceptStopsPendingPreviewPolling`
- `tests/android/instrumented/…/core/ui/MomentoAsyncImageInstrumentedTest.kt`:
  `pendingPreviewShowsLoaderThenImage`. The server returns 409 `preview_not_ready` three times and
  then BLUE. `viewerLoading` is present, `viewerError` is absent, and there are 0 thumbnail
  requests until BLUE.

iOS (source only; `xcodebuild test` on macOS):

- `tests/ios/Core/Network/APIClientTests.swift`:
  - `testPreviewNotReadyMapsToPreviewPending`
  - `testTilePreviewNotReadyIsTerminal`
- `tests/ios/Core/Network/MediaLoadSessionTests.swift`:
  - `testPreviewPendingPollsBeyondSixAttempts`
  - `testCancelStopsPreviewPolling`

Web (vitest):

- `tests/frontend/lib/mediaLoading/loadScheduler.test.ts`:
  - priority 0 polls ten 409 `preview_not_ready` responses with fake timers and then resolves
  - priority 5 rejects on the first
  - `beginGeneration` without the URL clears the timer
- `tests/frontend/components/viewer/Lightbox.test.tsx`: "keeps the loader while the preview is
  pending, then shows the contained image". No `/thumbnail` fetch and no failure text.
- `tests/frontend/components/ui/MediaTile.test.tsx`: a GIF hover does not request `/preview`, and
  the video hover is unchanged.

## 7. Release impact

- **Backend image: always.** It carries the conversion policy, the pending contract, the
  backfill, the config field, and the web bundle. Deploying it starts the backfill 60 s after
  startup.
- **Android 1.0.26:** yes. The interceptor and queue change. Older Android builds receive 409
  `preview_not_ready` as a plain error. That is safe, but they show the error state and not the
  loader until the backfill reaches the item.
- **iOS:** source only.
- **Web:** yes, inside the API image.
- llm-service: unaffected. Schema: unchanged. Config: one new optional key with a default.
- Docs to update in the implementation:
  - `docs/architecture/media-pipeline.md` (passthrough text, the `preview_not_ready` contract)
  - `docs/architecture/configuration.md` (the new key)
  - `docs/viewer_fullres_loading_design.md` §1 ("JPEG preview or the original" becomes "always
    a JPEG preview")

## 8. Owner-visible trade-offs

- The 2 `failed` JPEGs (14994, 15915, `decoder_unsupported`) and any future non-retryable
  conversion failure show "Photo unavailable" in the viewer instead of the original. Download
  Original still works.
- GIF and animated WebP are static in every viewer (first frame). The web GIF hover is removed.
- Re-encoding small, low-quality JPEGs and WebP at q90 can make them slightly larger than the
  original (sample WebP: 1.52×). Pixel dimensions and quality never go down.
- One thumbnail re-download per item on clients, because the asset version bumps.

## 9. Out of scope

- Downscaling, tiled or region deep zoom beyond 4096 px, and changing the 4096 client decode cap.
- Thumbnails and the tiny rendition (sizes, quality, alpha handling), and the grid, filmstrip, and
  tile-upgrade policies other than the priority-5 pending rule.
- Video previews, and iOS video playing `/original` (T63U §5).
- Trash preview behavior. Trash still returns 404 without a published preview and never queues
  work.
- Lossless passthrough exceptions (for example "already baseline q≤90 JPEG"), WebP or AVIF
  outputs, and an admin UI for backfill progress.
- Any schema change, including indexes on `media_metadata.preview_path`.
