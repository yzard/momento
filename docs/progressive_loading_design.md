# Progressive media loading, map location, and per-user generation admission

Status: design only (no code changes). Baseline: `main` at `e215ae1`.

## 1. Goals and non-goals

Goals

1. Every media-showing page on web, Android, and iOS shows the thumbnail first, then upgrades to
   the large preview. Neither variant blocks the other's display.
2. The viewer loads the focused item first, then a bounded set of neighbors. All loading is
   asynchronous on the client. Generation of missing artifacts is asynchronous on the backend.
3. A client can supersede or end its loading session. The backend then drops that session's queued
   generation work, stops its admitted work at the next safe point, and frees that user's
   concurrency slots immediately.
4. The map annotates and centers once on the device's current location when permission and a fix
   are available. Otherwise the map keeps today's cluster viewport.
5. Thumbnail and preview generation run in parallel on the existing CPU executor and ImageMagick
   children, with a per-user admission cap. The cap has a global config default and an
   administrator-editable per-user override.

Non-goals

- No new deployable service, thread pool, process pool, Tokio task, Rayon pool, or semaphore in
  business modules. No Caddy changes. No version bumps.
- No Python changes. The Momento API is Rust (Axum). It has no GIL, and no Python process pool is
  needed. The CPU work is already done by real OS threads (`[thread_pool].cpu_workers`) and by
  supervised ImageMagick/FFmpeg child processes. llm-service (Python) never generates library
  thumbnails or previews. It receives AI input descriptors and bytes only, so it is out of scope.
- No second thumbnail pipeline. On-demand generation is a *priority claim* of the existing durable
  metadata job. It is not a new inline generator in the HTTP handler.
- No change to originals (they keep the ticketed `original` path), AI inputs, or video Range
  streaming. Neighbor prefetch never downloads video previews (MP4).
- No continuous location upload to the Momento API. Location stays on the device.
- No change to the serving path for already-published artifacts. It stays File I/O on the storage
  executor, which already runs in parallel across file workers.

## 2. Current behavior (short)

- **Artifacts.** `GET /api/v1/media/:id/thumbnail`, `/thumbnail/tiny`, and `/preview` serve
  published files (`src/backend/routes/media/mod.rs`). The preview endpoint serves the published
  preview if one exists, otherwise the original. A media item whose `thumbnail_path` is NULL
  returns `409 {"code":"thumbnail_not_ready"}` (`src/backend/error.rs`). A missing published file
  returns 404. For **videos only**, a 404 also queues a metadata repair
  (`QUEUE_MISSING_VIDEO_ARTIFACT`, which requires `m.media_type = 'video'`). Images get no repair.
- **Generation.** Thumbnails, tiny thumbnails, and previews are produced by the durable metadata job
  (`src/backend/processor/metadata_worker.rs`). `drain_metadata_window` runs up to
  `scheduler.durable_capacity()` lanes (= cpu + file + sqlite workers). Each lane acquires
  `DurableSourceId::Metadata` admission and claims the next queued job with
  `CLAIM_NEXT_QUEUED ... ORDER BY media_id`. ImageMagick conversions wait in the async FIFO memory
  quota, then take a CPU slot (`docs/magick-memory-quota.md`). Parallelism therefore already
  exists, but it is global, in `media_id` order, and has no user or request priority.
- **Metadata cancellation** is coarse. `CANCEL_ACTIVE` changes *all* processing jobs to
  `cancelling`, and the orchestration is not interrupted mid-way.
- **Web.** `useLazyImage` uses an IntersectionObserver to obtain a thumbnail URL. The browser then
  loads the image with `<img src>` and the cookie session. There is no AbortController and no
  preview follow-up. The Lightbox gets the preview through `useMediaStreamURL` (POST
  `/media/access-ticket`).
- **Android.** `MomentoAsyncImage` loads a single model through Coil and `MediaCacheInterceptor`.
  Coil's own disk and memory caches are disabled. The viewer `HorizontalPager` page loads only
  `repository.previewUrl(id)`, with no thumbnail placeholder and no explicit neighbor policy.
- **iOS.** `RemoteImage(path:)` loads one path through the `MediaCache` actor inside
  `.task(id:)`, so SwiftUI cancels the task when the view disappears. `MediaViewer` loads the
  preview for the selected tab.
- **Maps.** Web (`MapView.tsx`, Leaflet), Android (`NativeMapScreen.kt`, osmdroid), and iOS
  (`LibraryMapView.swift`, SwiftUI MapKit) show media clusters only. None requests location.
- **Admin.** `UpdateUser` has only `role` and `is_active`.

## 3. Client loading model

### 3.1 Shared model (all clients)

Clients read the local media unit before they enter the priority queue. A unit groups one media ID and asset version within a login.
A thumbnail, tiny thumbnail, or preview hit returns local bytes. An all-hit view sends zero media requests or load-session calls.
The first miss with load headers opens the session. A later generation change sends a begin request only while the session is open.
Ending an open session sends one end request. Navigation still cancels local work outside the retained set.

Each client process has one **load session**:

- `sessionId`: a random UUIDv4, created once per app process (Android, iOS) or per browser tab
  (web, in `sessionStorage`). It is not persisted across logins.
- `generation`: a monotonic integer in `1..=2^53-1`. The client increments it on every
  *navigation context change*: route change, collection or filter change, viewer focus change, or
  map open. Grid scrolling does **not** change the generation. Scrolling only changes which tiles
  are visible.

Each client has one **load scheduler**. Every request has a priority class, and only requests that
belong to the current generation stay queued:

| Class | Meaning | Default concurrency |
|------:|---------|---------------------|
| P0 | Viewer: focused item's preview (image) | 1 |
| P1 | Viewer: focused item's thumbnail, only if it is not already cached in memory or on disk | 1 |
| P2 | Visible tiles: thumbnail (tiny for map markers) | 4 |
| P3 | Viewer: neighbor thumbnails | shares P2 |
| P4 | Viewer: neighbor previews (images only) | 1 |
| P5 | Visible tiles: thumbnail → preview upgrade | 1 |

- The global in-flight cap per client is 6 requests. Previews (P0, P4, P5) are limited to 2 in
  flight together.
- A higher class always dispatches first. Inside a class, order is the visible order: top-left to
  bottom-right for grids, distance from focus for the viewer.
- P1 is dispatched in parallel with P0. The thumbnail is small and usually arrives first, so the
  user sees thumbnail then preview even though the preview has the higher priority.

**Tile upgrade policy (P5).** A visible image tile is upgraded to `/preview` only when all of
these are true:

- (a) All visible P2 requests have settled.
- (b) The tile has been visible for ≥ 300 ms and is not scrolling quickly.
- (c) The rendered size in device pixels exceeds `0.75 × thumbnails_max_size`. Otherwise the
  thumbnail is already at the display resolution, and the "large" variant for that tile is the
  thumbnail itself.
- (d) The network is not metered or Save-Data. This uses `navigator.connection.saveData` on web,
  `ConnectivityManager.isActiveNetworkMetered` on Android, and `NWPath.isExpensive` or
  `isConstrained` on iOS.
- (e) The response's `Content-Length` is ≤ 8 MiB. The client reads the headers and aborts the
  request before the body if the limit is exceeded. This matters because `/preview` may be the
  original file.

Videos never upgrade to MP4 in grids. Their large variant is the normal thumbnail, which replaces
the tiny thumbnail where a tiny one was used (map markers).

**Page coverage.**

- Timeline, album, search, duplicates, places detail, faces detail (member grid), and map media
  sheets use media tiles. They get thumbnail → preview.
- Map markers use tiny → normal thumbnail only when the marker is selected or opens a popup.
- Trash gets thumbnail → preview through a new `GET /api/v1/trash/:media_id/preview`. It serves
  the deleted item's published preview, never queues repair, and follows the access rules of the
  existing trash thumbnail.
- Face-group crops and place cover cards stay single-variant. The crop or cover is the content,
  and it is already displayed at the size it was generated for. This is a deliberate exception.

**Not-ready handling.**

- A `409 thumbnail_not_ready` response marks the tile "pending" and keeps showing the
  placeholder. The client retries after `Retry-After`, or with backoff of 2, 4, 8, 16, then 30 s.
  It retries at most 6 times per generation and only while the tile is still wanted.
- A `404` response on a media tile gets one retry after 5 s, because the server may have queued a
  repair. After that the client shows the error state.
- The client never treats a `409` or `404` response as cacheable. Android's interceptor already
  publishes only complete `200` responses.

### 3.2 Web (`src/frontend`)

- New `src/frontend/lib/mediaLoading/`:
  - `loadSession.ts`: session id and generation, `begin()` and `end()` calls.
  - `loadScheduler.ts`: priority queue, concurrency caps, retry and backoff.
  - `objectUrlCache.ts`: LRU of `Blob` object URLs with a reference count and a byte budget:
    48 MiB for thumbnails and 160 MiB for previews. `URL.revokeObjectURL` is called on eviction
    when the reference count is 0.
- Image bytes are fetched with
  `fetch(url, { credentials: 'same-origin', signal, headers: Momento-Load-* })` instead of a bare
  `<img src>`. This gives the client:
  - real abort with `AbortController`,
  - visibility of the 409 status code,
  - the `Content-Length` check for P5,
  - ordering control.

  The browser keeps versioned blobs in IndexedDB and renders object URLs. Settings → Media cache shows usage and supports resizing and clearing.
  The choices are 256 MiB, 512 MiB, 1 GiB, and 2 GiB. The default is 512 MiB.
  The browser caps the selected budget at half the estimated storage quota when an estimate exists.
  Web video playback streams range requests. The cache stores video posters.
- `useLazyImage` becomes `useProgressiveImage({ mediaId, variants, priority, rootMargin })`. It
  returns `{ targetRef, thumbnailUrl, previewUrl, state }`. On unmount or when the target leaves
  the viewport, it aborts the request if it is still queued or in flight. Tiles cross-fade from
  the thumbnail to the preview only after `img.decode()` resolves.
- `assetUrlLoader.ts` is removed. Its three loaders become variant descriptors in the scheduler,
  and callers in `MediaTile.tsx`, `Places.tsx`, and `Lightbox.tsx` are updated. Hover video
  preview (`useMediaStreamURL`) and viewer video playback keep using tickets.
- Route changes call `scheduler.beginGeneration()`. This aborts every controller of the old
  generation outside the retained set. An open session sends `POST /api/v1/media-load/begin`. For an open session, `pagehide` sends
  `POST /api/v1/media-load/end` with `fetch(..., { keepalive: true })`.

### 3.3 Android (`src/android/.../`)

- New package `core/media/loading/`:
  - `MediaLoadSession`: UUID and `AtomicLong` generation, plus `begin` and `end` calls through
    `MomentoApi`.
  - `MediaLoadHeadersInterceptor`: an OkHttp application interceptor placed *after*
    `MediaCacheInterceptor`. It adds the headers only to network requests, so cache hits never
    carry them.
  - `MediaPrefetcher`: a coroutine queue with P0–P5 classes, `Channel` plus a bounded worker count.
    It runs in a `CoroutineScope` owned by the session, not in a new thread pool. It cancels all
    jobs of a generation on `begin()`.
- `MomentoAsyncImage` gains `ProgressiveMomentoImage(mediaId, upgrade: UpgradePolicy)`. It
  composes the thumbnail `SubcomposeAsyncImage` and, once the thumbnail has succeeded and the
  policy allows it, a preview `AsyncImage` layered on top that becomes visible on success.
  Leaving composition cancels the Coil request, and Coil cancels the OkHttp `Call`. Because Coil's
  memory cache is disabled, the viewer uses the `MediaPrefetcher`-decoded thumbnail bitmap as the
  placeholder. That bitmap is held in a small process-local LRU of 24 decoded neighbor bitmaps.
  This is a memory-only presentation cache. It is not a second disk cache.
- Disk quota: `MediaCacheInterceptor` keeps its single budget. Grid P5 upgrades get a per-session
  allowance of 25% of the configured cache size, tracked by the prefetcher from `Content-Length`.
  When the allowance is exhausted, P5 stops for that session, so preview upgrades cannot evict the
  whole thumbnail working set. The existing interceptor already streams responses larger than the
  remaining budget without caching them.
- Lifecycle: `Lifecycle.ON_STOP` calls `end()`. Navigation callbacks and the viewer
  `pagerState.settledPage` change call `begin()`.

### 3.4 iOS (`src/ios`, SwiftUI, iOS 26 target)

- `Core/Storage/MediaCache.swift` keeps its actor. `APIClient` already uses
  `URLSession.data(for:)`, which throws `CancellationError` when the enclosing `Task` is cancelled.
  The change adds the `Momento-Load-*` headers to asset requests. The values come from a new
  `Core/Network/MediaLoadSession.swift` actor.
- `RemoteImage` becomes `ProgressiveRemoteImage(mediaId:variant:upgrade:)`. In its `.task(id:)` it
  awaits the thumbnail, sets it, then, if the policy allows, awaits the preview with the same task.
  View disappearance cancels both loads.
- `Feature/Viewer/ViewerPrefetcher.swift`: a `@MainActor` object that owns one `Task` per planned
  load, keyed by `(mediaId, variant)`. On a `selected` change, it calls `begin()` and cancels tasks
  that are not in the new plan.
- Planning logic lives in a pure `ViewerLoadPlan` struct so it can be unit-tested.

## 4. Viewer focus and neighbor policy

`ViewerLoadPlan(items, focusIndex, radius = 2)` is the same algorithm on all three clients. Its
output order is:

1. Focused **preview**. For images this is a fetch. For videos the player owns the stream, so there
   is no prefetch.
2. Focused **thumbnail**, only if it is not already cached. It runs concurrently with step 1 and
   is shown immediately as the placeholder.
3. Neighbor **thumbnails** at distance 1, then 2. At equal distance the forward neighbor comes
   before the backward one, because swipe-forward is more common.
4. Neighbor **previews**, images only, at distance 1. They are added only after step 1 completes,
   and on metered networks only distance 1 is used.

Distance-2 previews are added on unmetered connections when the viewer has been idle ≥ 1 s. The
radius is never more than 2, so the plan holds at most 1 + 4 + 4 entries.

A focus change increments the generation. Items that are still in the new plan keep their
in-flight request (the client re-tags it instead of cancelling it). Other requests are aborted.
This avoids throwing away a neighbor preview that just became the focused item.

## 5. Backend: asynchronous generation, parallelism, per-user admission

### 5.1 Serving (unchanged hot path)

Published artifacts are still served by `serve_file` on the File I/O executor. A request that hits
a published file never touches the demand machinery, except for reading the two optional headers.

### 5.2 Demand = prioritized claim of the existing durable metadata job

When an artifact response is not ready, and the request carries load-session headers, the handler
registers a **demand item** `(user_id, session_id, generation, media_id)`. This happens in two
cases:

- The handler would return `409 thumbnail_not_ready`.
- The handler returns `404` after a repair was queued.

The handler then wakes the metadata work signal. Registration is an in-memory operation. It does
no SQL, no file I/O, and does not wait.

Repair generalization: rename `VideoArtifactRepair` / `QUEUE_MISSING_VIDEO_ARTIFACT` to
`MediaArtifactRepair` / `QUEUE_MISSING_MEDIA_ARTIFACT` and drop the `m.media_type = 'video'`
predicate. Missing image thumbnails and previews then also requeue the metadata job once. All other
guards stay: completed status, no clean operation in progress, active `media_access`, and a
matching recorded path. *Implementer check:* run `git log -S "media_type = 'video'"` on
`src/backend/database/queries/mod.rs` to confirm there was no intentional reason for the
video-only restriction before removing it.

`process_metadata_job` changes as follows. All other parts of the lane stay the same.

```
admission = scheduler.acquire_durable(Metadata, NewClaim)          // unchanged, global capacity
if let Some(lease) = scheduler.media_demand().lease_next():        // user under cap, round-robin
    claim = sqlite.claim_demanded_metadata_job(lease.media_id)     // writer lane
    if claim is None: drop(lease); try the next demand item (bounded to 8 tries), else fall through
else / fall through:
    claim = sqlite.claim_next_metadata_job()                       // unchanged background order
generate_media_metadata(..., cancellation = lease.map(|l| l.cancellation()))
```

- `CLAIM_DEMANDED_QUEUED` has the same guards as `CLAIM_NEXT_QUEUED` (queued status,
  `available_at <= now`, no clean operation, no cancel-requested file group), but the target is
  `media_id = ?2` instead of `ORDER BY media_id LIMIT 1`. Demand **does not** bypass retry backoff
  or permanent failures. A failed or non-retryable job stays failed, and the client gives up after
  its retries.
- A job already `processing` for someone else, or `completed`, makes the claim return `None`. The
  demand item is dropped without holding a slot, and the client's next GET finds the file.
- **Real parallelism.** Each claimed job submits its ImageMagick or FFmpeg children through the
  existing CPU executor (`cpu_workers` OS threads, each supervising a child process) after the
  ImageMagick quota FIFO admits it. Independent jobs, from one user or many, run concurrently up
  to the metadata window and CPU worker counts. Nothing new is spawned.
- **Latency bound.** A demand item waits for at most one metadata lane to free. Lanes check demand
  before background work on every claim. Its children then queue in the CPU FIFO behind at most
  the work already submitted by other lanes. CPU FIFO priority is unchanged, to keep the
  scheduler simple. A note in §10 says how to revisit this if measurements require it.

### 5.3 `MediaDemandRegistry` (scheduler-owned admission state)

New file `src/backend/runtime/control/media_demand.rs`. It is owned by `SchedulerShared`, the same
way `active_claim_tokens` is. It is a scheduler admission structure, not a business-module
semaphore. It has no threads, no tasks, and no awaits. It is a `std::sync::Mutex` over:

```
users:    HashMap<user_id, UserDemand { active: usize, sessions: IndexMap<SessionId, SessionDemand> }>
SessionDemand { generation: u64, pending: VecDeque<media_id> (≤ 64, dedup), leases: HashMap<media_id, LeaseState>, touched_at }
LeaseState { cancellation: CancellationToken, slot_held: bool }
rr_cursor: user ring for round-robin fairness
```

- `lease_next()` selects the next user in round-robin order for whom
  `active < effective_limit(user)` and some session has pending items. It pops the head of that
  user's most recently touched session, increments `active`, and returns a `DemandLease`. Dropping
  the lease releases the slot if it is still held.
- `effective_limit(user)` reads the current `ConfigManager` snapshot: the override if one exists,
  else the global default. It is evaluated at lease time. A lowered limit never pre-empts running
  leases. It only blocks new ones until `active` falls below the limit.
- Bounds:
  - ≤ 4 sessions per user. Beginning a fifth ends the least recently touched session.
  - ≤ 64 pending items per session. Additional registrations are ignored, and the client retries.
  - Sessions idle for 120 s are ended lazily on the next registry access and by the existing
    maintenance cron tick.
  - Memory is bounded by users × 4 × 64.

### 5.4 Configuration and administrator override

Global default (new config field; startup template placeholder in `config/defaults.rs`):

```toml
[media_process]
# Maximum on-demand thumbnail/preview generation jobs one user's viewing sessions may have
# admitted at once. 1 <= value <= [thread_pool].cpu_workers. Background metadata is not limited.
user_generation_concurrency = 2
```

**Environment variable:** none. `docs/architecture/configuration.md` forbids new application
environment reads ("Add a config field rather than another environment setting"). Operators edit
`/data/config.toml`. The admin UI shows the effective default.

Per-user override storage: **config, not the database.**
`database/schema.rs::validate_database_schema` requires the live schema to match `schema.sql`
*exactly*, and the repository has no migration framework. Adding a nullable `users` column, or a
new table, therefore makes every existing database fail startup. Those databases would need a
fresh data directory, which fails the "existing rows and backups keep working" requirement. So the
override lives in the same TOML file, edited the documented way (typed fields, validate the
complete prospective config, `toml_edit` preserving comments, atomic replace, publish a
`ConfigManager` snapshot), exactly like the AI schedule endpoint:

```toml
[media_process.user_generation_concurrency_overrides]
# user ID = limit; absent = use user_generation_concurrency
"7" = 4
```

- User IDs are `INTEGER PRIMARY KEY AUTOINCREMENT`, so they are never reused, and a stale key
  cannot apply to a different person. `delete_user` prunes the key after the SQL delete succeeds,
  on a best-effort basis. A leftover key is ignored and logged once at startup.
- Validation, for both the default and every override: `1 <= n <= cpu_workers`, an integer, and a
  key that parses as a positive `i64`. Justification for the upper bound: one user cannot be
  allowed more admitted generation jobs than there are CPU workers, so at least the scheduling
  headroom of other users is preserved. In practice those users also share the metadata window.
  Invalid input returns `400 {"detail": ...}`, and neither the file nor the snapshot changes.
- Hot update: the registry reads the snapshot at lease time. No restart is needed.

API (admin only, `RequireAdmin`):

- `POST /api/v1/user/update-generation-concurrency` with body
  `{ "userId": 7, "generationConcurrency": 4 | null }`. `null` clears the override.
  - It is a separate operation from `/user/update` because it writes the config file, not SQLite.
    Combining the two would make a partial success possible (role updated, config write failed).
  - It returns the updated `UserResponse`. A missing user returns 404.
- `UserResponse` (list, get, update) gains `generationConcurrency: number | null` (the override)
  and `effectiveGenerationConcurrency: number`.
- `POST /api/v1/user/list` also returns the server default and maximum as
  `generationConcurrencyDefault` and `generationConcurrencyMaximum`, so the UI can validate.

Web admin UI (`components/admin/UserManagement.tsx`): the user edit dialog gets a "Generation
concurrency" number field. The placeholder shows `Default (N)`. A "Use default" button sends
`null`. The client validates `1..maximum` and still displays server errors.

## 6. Cancellation protocol

### 6.1 Wire format

Request headers, valid on `GET /api/v1/media/:id/{thumbnail,thumbnail/tiny,preview}` and
`/trash/:id/preview`:

| Header | Value | Notes |
|--------|-------|-------|
| `Momento-Load-Session` | UUIDv4, 36 chars | Scoped to the authenticated user; never crosses users |
| `Momento-Load-Generation` | decimal integer `1..=9007199254740991` | Monotonic per session |

- No query parameters are used, so URL cache keys stay identical. This matters for the Android
  interceptor cache and the browser cache.
- Malformed headers are **ignored**: the artifact is still served and no demand is registered. A
  hint must never break image loading.
- `Vary` is not needed because the headers never change a `200` body.

Operations (POST, typed JSON, camelCase, user Bearer token or browser session, no admin needed):

- `POST /api/v1/media-load/begin` with `{ "sessionId", "generation" }`. Response:
  `{ "sessionId", "generation", "current": true|false, "cancelled": n }`.
  - A newer generation atomically ends all older work of that session (§6.2) and makes the new
    generation current.
  - An equal generation is a no-op (`current: true`, `cancelled: 0`), so retries are idempotent.
  - An older generation is ignored (`current: false`). It is a stale or reordered request, not an
    error.
- `POST /api/v1/media-load/end` with `{ "sessionId" }`. Response: `{ "cancelled": n }`.
  - It ends every generation and removes the session.
  - An unknown session returns `200` with `cancelled: 0`, so it is idempotent.

A GET whose generation is newer than the session's current generation acts as an implicit
`begin`. This covers reordering where the GET arrives before `begin`. A GET with an older
generation is served normally but registers no demand.

Capabilities: the existing capability response gains `mediaLoadSessions: true`. Clients check it
before sending headers or calls. An older server simply never sees them. An older client never
sends them, and its not-ready items continue in background `media_id` order, as today.

### 6.2 What cancellation does, by state

When a session's generation is superseded, or the session is ended, each demand item is handled
according to its state:

| Item state | Effect | Slot | ImageMagick quota | Disk |
|------------|--------|------|-------------------|------|
| Pending, not leased | Removed from the registry. The durable job stays `queued` in normal background order, because the library still needs it. | none held | none | none |
| Leased, claim not yet made | Lease dropped; the claim attempt sees `cancelled()` and does not claim. | **released immediately** | none | none |
| Claimed; orchestration waiting in the quota FIFO or the CPU FIFO | The token wakes the waiting `select!`. The quota or CPU wait future is dropped, which releases a quota reservation that was waiting (documented behavior). The claim finishes as **demand-released** (§6.3). | **released immediately** | waiting reservation released | staged outputs rolled back by the existing claim/Journal failure path |
| Claimed; a child is **running** (dispatched) | The registry releases the slot immediately. The executor keeps owning the child and its reservation until the child exits (`magick-memory-quota.md`). This cannot be interrupted safely. When the child returns, the orchestration checks the token at that child boundary, dispatches no further children, and finishes as demand-released. | **released immediately** | held by the executor until the child exits, then freed | same rollback |
| Already published | Nothing to cancel. The artifact stays on disk and is served to the next request. | — | — | kept |
| HTTP response already streaming a file | The client abort closes the connection. Axum drops the body, and the File I/O read session closes at the next chunk boundary. This is unrelated to generation slots. | — | — | — |

Cancellation checks happen only at **child boundaries**: before quota admission, before CPU
submission, and after each child returns. The child itself is never killed. This keeps the existing
executor ownership invariant intact. Because the slot is released right away while a dispatched
child is still running, the user's *admitted* jobs never exceed the cap, but their CPU occupancy
can briefly exceed it. The excess is at most the children that were running at cancellation time,
and each of those is a single conversion (§10).

### 6.3 Demand-released outcome (idempotent)

Add `FinishMetadataJob.outcome = DemandReleased`, with a new named query `MARK_DEMAND_RELEASED`.
It sets `status='queued'`, `claim_token=NULL`, `attempts = attempts - 1` (undoing the claim's
increment), and `available_at = datetime('now')`. It applies only
`WHERE media_id=? AND claim_token=? AND status='processing'`.

- If the job was moved to `cancelling` concurrently by the admin "cancel metadata" action, the
  existing finish path wins, and the job becomes `cancelled`.
- A repeated finish with a stale token changes 0 rows. This is the existing idempotency of
  claim-token guards.
- If the finish fails transiently, the existing `MetadataClaimGuard` handoff retries it. The user
  slot is not involved, because it was already released by the registry.

### 6.4 Client behavior on cancellation

- Web: `AbortController.abort()` for every request of the old generation, then `begin(new)`.
- Android: cancel the prefetch `Job`s (OkHttp `Call.cancel()` via Coil and coroutine
  cancellation), then `begin(new)`.
- iOS: `Task.cancel()` (which cancels the URLSession task), then `begin(new)`.
- `begin` is fire-and-forget. Failure is logged at debug level and not retried, because idle TTL
  ends the session anyway. The client never waits on `begin` before issuing the new generation's
  GETs. The implicit `begin` in GET handling covers that ordering.

## 7. Map current-location behavior

Common rules for all clients:

- Permission is requested **when the map opens**, only if it is not yet determined. The map, tiles,
  and clusters render immediately and never wait for location.
- The client takes **one fix** with a 10 s timeout. The device's last known location is used
  first if it is no older than 2 minutes.
- On a fix, the client shows a distinct "current location" marker (blue dot plus accuracy circle)
  that is never part of cluster data and never opens media. The map recenters **once**, keeping the
  current zoom or using zoom 12 if the current zoom is lower, *unless the user has already panned
  or zoomed* since the map opened.
- A "locate me" button repeats the one-shot fix and recenters.
- Denied, restricted, unavailable, insecure context (web), timeout, or error: no marker, the
  existing saved or cluster viewport stays, and an unobtrusive non-modal hint is shown once per
  session for denied permission. Nothing blocks the map.
- Why one-shot instead of a watch: the feature is "where am I relative to my photos", not
  navigation. One fix avoids continuous GPS battery use and background permission questions. The
  button covers the case where the user moves.
- Location is never sent to Momento.

Per platform:

- **Web** (`components/map/MapView.tsx` plus new `hooks/useCurrentLocation.ts`):
  `navigator.geolocation.getCurrentPosition(ok, err, { enableHighAccuracy: false, timeout: 10000, maximumAge: 120000 })`.
  It is guarded by `'geolocation' in navigator && window.isSecureContext`. A Leaflet
  `CircleMarker` plus `Circle` for accuracy sits in its own pane above tiles and below clusters.
  `map.setView` is called once, guarded by a `userMovedRef` set in `movestart` when the move is
  user-initiated. The saved viewport restore still runs first. On permission `denied` the hook
  returns `{ status: 'denied' }`.
- **Android** (`feature/map/NativeMapScreen.kt` plus new `feature/map/CurrentLocation.kt`):
  - Add `ACCESS_COARSE_LOCATION` and `ACCESS_FINE_LOCATION` to `AndroidManifest.xml`. Request
    both with `rememberLauncherForActivityResult(RequestMultiplePermissions)`. Approximate
    location is accepted.
  - Get the fix with `LocationManagerCompat.getCurrentLocation` (AndroidX Core, no Play Services,
    consistent with osmdroid) on the best enabled provider, with a `CancellationSignal` cancelled
    on dispose.
  - Render the location as a separate osmdroid `Marker` with a dot drawable, not clickable, and
    excluded from cluster overlays. `MyLocationNewOverlay` is not used, because it starts
    continuous updates.
- **iOS** (`Feature/Map/LibraryMapView.swift` plus new `Feature/Map/CurrentLocationProvider.swift`):
  - Add `NSLocationWhenInUseUsageDescription` to `Resources/Info.plist`.
  - `CLLocationManager.requestWhenInUseAuthorization()`, then `requestLocation()` (one-shot)
    through a delegate bridged to `async`.
  - Render with `UserAnnotation()` inside `Map`. It is the system blue dot, distinct from cluster
    `Annotation`s.
  - Set `camera = .region(...)` once, guarded by a flag set from user camera changes. Add
    `MapUserLocationButton()` in `.mapControls`.

## 8. File-level implementation plan

**Backend (Rust)**

- `src/backend/runtime/control/media_demand.rs` (new): registry, `DemandLease`, round-robin,
  bounds, TTL. Wire it into `SchedulerShared`, and expose `SchedulerHandle::media_demand()` in
  `runtime/control/mod.rs`.
- `src/backend/config/{settings.rs,defaults.rs,default.toml,mod.rs}`: add
  `user_generation_concurrency` and `user_generation_concurrency_overrides`, with validation
  against `thread_pool.cpu_workers`. Add a `toml_edit` writer for the override table next to the
  AI schedule writer.
- `src/backend/database/queries/mod.rs`:
  - Rename `QUEUE_MISSING_VIDEO_ARTIFACT` to `QUEUE_MISSING_MEDIA_ARTIFACT` and drop the video
    predicate.
  - Add `CLAIM_DEMANDED_QUEUED` and `MARK_DEMAND_RELEASED`.
- `src/backend/database/operations/mod.rs`:
  - Rename `VideoArtifactRepair` to `MediaArtifactRepair`.
  - Add `claim_demanded_metadata_job` and the `DemandReleased` finish outcome.
- `src/backend/executor/sqlite.rs` and the `executor/sqlite/` op enum: matching typed operations
  on the writer lane.
- `src/backend/processor/metadata_worker.rs`: demand-first claim in `process_metadata_job`, and
  pass the optional cancellation into generation. The guard's resolution maps a cancelled outcome
  to `DemandReleased`.
- `src/backend/processor/metadata/generation.rs` and `processor/thumbnails.rs`:
  - Accept an explicit `Option<&DemandCancellation>` argument (no global state).
  - Check it at child boundaries, and `select!` it against the quota wait and the CPU
    queued-submission wait.
  - Update all callers, including face-crop and inspection call sites that pass `None`.
- `src/backend/executor/cpu.rs` / `process.rs`: confirm, and add a test proving, that dropping a
  *queued* CPU submission removes it from the FIFO and releases its quota reservation, and that
  dropping a *dispatched* one leaves the executor to finish it. This is the documented contract;
  the work is to verify it in tests.
- `src/backend/routes/media/mod.rs`:
  - Parse the optional headers into a `LoadHint` extractor (new `routes/media_load/hint.rs`).
  - Register demand on `ThumbnailNotReady` and on repaired 404s, for both images and videos.
  - Add `Retry-After: 2` to the 409 response in `error.rs`.
- `src/backend/routes/media_load/mod.rs` (new): `begin` and `end`, registered in `routes/mod.rs`.
- `src/backend/routes/trash/mod.rs`: `GET /trash/:media_id/preview`, using `resolve_preview_path`
  and `serve_media_artifact` with `deleted: true`, so no repair is queued.
- `src/backend/routes/users.rs`:
  - `update_generation_concurrency` handler.
  - Extend `UserResponse` and the list response.
  - Prune the override in `delete_user`.
- Capability response: add `mediaLoadSessions`.

**Web**

- New `lib/mediaLoading/{loadSession,loadScheduler,objectUrlCache,viewerLoadPlan,upgradePolicy}.ts`
  and `hooks/useProgressiveImage.ts`.
- `hooks/useLazyImage.ts` and `utils/assetUrlLoader.ts` are removed. Update the callers
  `components/ui/MediaTile.tsx`, `pages/Places.tsx`, `components/viewer/Lightbox.tsx`, and the
  thumbnail strip, and move their tests.
- `api/media/index.ts` and `api/trash/index.ts`: add `getTrashPreviewURL`, `beginLoadSession`, and
  `endLoadSession` through `apiClient`.
- `hooks/useCurrentLocation.ts` (new) and `components/map/MapView.tsx`.
- `api/admin.ts` (or the users API module) and `components/admin/UserManagement.tsx`.

**Android**

- New `core/media/loading/{MediaLoadSession,MediaLoadHeadersInterceptor,MediaPrefetcher,ViewerLoadPlan,UpgradePolicy}.kt`.
- `core/ui/MomentoAsyncImage.kt` gains `ProgressiveMomentoImage`.
- `core/data/AuthenticatedMediaRepository.kt`: add the interceptor to the client chain after the
  cache interceptor, plus `begin` and `end`.
- `feature/viewer/ViewerScreen.kt`: thumbnail placeholder and the plan on `settledPage`.
- Grid screens (timeline, albums, places, faces, trash, duplicates, map sheet) switch to the
  progressive image.
- `feature/map/{NativeMapScreen,CurrentLocation}.kt` and `AndroidManifest.xml`.
- `feature/admin`: the override field, if Android exposes user admin. If it does not, nothing
  changes there.

**iOS**

- `Core/Network/MediaLoadSession.swift` (new) and `Core/Network/APIClient.swift` (headers).
- `Feature/Library/MediaGrid.swift`: `ProgressiveRemoteImage`.
- `Feature/Viewer/{MediaViewer,ViewerPrefetcher,ViewerLoadPlan}.swift`.
- `Feature/Map/{LibraryMapView,CurrentLocationProvider}.swift` and `Resources/Info.plist`.
- `Feature/Admin/AdminView.swift` and `Core/Model/AdminModels.swift`: the override field.

**Docs (same change)**

- `architecture/execution.md`: a demand admission paragraph.
- `architecture/media-pipeline.md`: image repair, demand claims, demand-released.
- `architecture/configuration.md`: the new fields and the override writer.
- `architecture/android-media-cache.md`: progressive loading and the P5 allowance.
- `architecture/map.md`: the device-location section.
- Delete this design document, or fold it into the architecture topics, once the change is
  implemented.

## 9. Test plan

Rust tests mirror their source paths under `tests/backend/`. Fixtures use
`src/test_support/temporary.rs` under `build/tmp/`.

**Registry unit tests** (`tests/backend/runtime/control/media_demand.rs`). These are pure and
deterministic, with no executor.

- A user at cap gets no lease, while another user under cap still gets leases (cross-user
  progress).
- Round-robin across three users with backlog.
- Cancelling a session holding a lease decrements `active` synchronously. The next `lease_next`
  for that user succeeds immediately ("cancelled job frees a slot for the next request").
- A newer generation supersedes the older one. An equal generation is a no-op. An older generation
  is ignored and registers nothing. A GET with a newer generation acts as an implicit begin.
- `end` of an unknown session returns 0 and is idempotent. A double drop of a lease does not
  double-decrement.
- Bounds: the fifth session evicts the least recently touched one, the 65th pending item is
  ignored, and idle TTL expiry ends the session and frees its slots.
- Limit resolution: override, default, lowered limit without pre-emption, raised limit admits
  immediately.

**Metadata worker integration tests** (`tests/backend/processor/metadata_worker.rs`):

- A demand item for a queued job is claimed before a lower `media_id` background job.
- A demand claim for a `processing` or `completed` job returns `None` and releases the slot.
- Cancel while waiting on the magick quota: hold the quota with a test reservation, then cancel.
  The quota waiter is gone, the user slot is freed, the job is `queued` with unchanged `attempts`,
  and the staged files are rolled back.
- Cancel while a child is running, using a controllable fake CPU op or a sleeping child fixture.
  The slot is freed at once. The reservation is freed only after the child exits. No further child
  is dispatched. The final state is demand-released.
- A concurrent admin `CancelActiveMetadataJobs` racing with demand release ends in `cancelled`.
- A stale claim token makes demand-released a no-op.
- Per-user cap end to end: user A with cap 1 and 3 not-ready items never has more than 1 demand
  claim, while user B's items proceed in parallel.

**Route tests:**

- `tests/backend/routes/media_load/mod.rs`: begin and end JSON shapes, validation (bad UUID,
  generation out of range gives 400), cross-user isolation (user B cannot end user A's session
  with the same UUID), and auth required.
- `tests/backend/routes/media/mod.rs`:
  - 409 with headers registers demand. 409 without headers registers nothing.
  - Malformed headers are ignored and the image is still served.
  - A missing image thumbnail now queues repair.
  - `Retry-After` is present on 409.
- `tests/backend/routes/trash/...`: preview of deleted media is served and never queues repair.
- `tests/backend/routes/users.rs`:
  - Admin sets, reads, and clears the override.
  - Non-admin gets 403. Bounds are enforced (0, `cpu_workers + 1`). Unknown user gives 404.
  - The config file keeps its comments and unrelated values, and a failed write leaves the
    snapshot unchanged.
  - Delete prunes the override.
- `tests/backend/config/...`: default validation and the startup template contains the field.
- `tests/backend/executor/cpu.rs`: dropping a queued submission versus a dispatched one (§8).

**Web** (Vitest, `tests/frontend/...` mirrored):

- `lib/mediaLoading/loadScheduler.test.ts`:
  - Priority order and concurrency caps.
  - Retry and backoff on 409, with no retry after the generation changes.
  - Abort on `beginGeneration`.
  - The `Content-Length` cap aborts P5.
- `lib/mediaLoading/viewerLoadPlan.test.ts`: order focus preview → focus thumbnail → neighbor
  thumbnails (±1, ±2, forward first) → neighbor previews; videos are excluded from preview
  prefetch; items surviving a focus change are kept.
- `hooks/useProgressiveImage.test.tsx`: the thumbnail renders before the preview, and an
  unmount aborts the fetch (assert `signal.aborted`). A preview error keeps the thumbnail.
- `objectUrlCache.test.ts`: byte budget and revoke at reference count 0.
- `hooks/useCurrentLocation.test.ts` and `components/map/MapView.test.tsx`: success adds a marker
  and centers once; user pan before the fix means no recenter; denied, timeout, missing
  geolocation, and insecure context give no marker and no crash.
- `components/admin/UserManagement.test.tsx`: shows the default placeholder, sets and clears the
  override, and shows a server 400.

**Android** (JVM tests under `tests/android/io/github/yzard/momento/...`, run only via
`./build_android_client.sh verify`):

- `core/media/loading/ViewerLoadPlanTest.kt`, `MediaPrefetcherTest.kt` (priority, generation
  cancel cancels jobs, P5 allowance), `MediaLoadHeadersInterceptorTest.kt` (MockWebServer: headers
  on network requests, none on cache hits), and `UpgradePolicyTest.kt` (metered network, tile size).
- `feature/map/NativeMapScreenTest.kt`: location states are mapped to marker and viewport through
  a fake `CurrentLocationSource`.
- Instrumented tests (`./build_android_client.sh instrumented-test`): the permission-denied flow
  renders the map without a marker. A Compose test checks that the progressive image swaps the
  thumbnail to the preview.

**iOS** (sources under `tests/ios/...`, which belong to the existing `MomentoTests` target in
`project.yml`):

- `Feature/Viewer/ViewerLoadPlanTests.swift`, `Feature/Viewer/ViewerPrefetcherTests.swift`
  (selection change cancels tasks), `Feature/Map/CurrentLocationProviderTests.swift` (with a fake
  manager: authorized, denied, timeout), and `Core/Network/APIClientTests.swift` (load headers).
- **These tests cannot be built or run on this Linux host.** They must be run on macOS with
  Xcode before merge.

## 10. Risks and rollout notes

- **Schema compatibility.** Storing the override in config avoids a schema change, which would be
  breaking here because the schema manifest must match exactly. Trade-off: overrides are not in
  SQLite backups. They live in `config.toml`, which operators already back up with the data
  directory. Document this in `configuration.md`.
- **Running children after cancel.** The user slot is freed while a dispatched child still runs.
  Repeated rapid navigation can therefore keep up to roughly cap × (sessions churned) single
  conversions running briefly. This is bounded by the global metadata window and CPU workers, and
  every such child stops the job at its boundary. Watch the metric
  `media_demand_released_with_running_child`. If abuse shows up, count running released children
  against the user until they exit. That would be stricter than the requirement, so it is not done
  by default.
- **Rollback churn.** A released claim discards partial outputs, so the job regenerates later from
  the start. This is acceptable because demand items are seconds of work. Logs at INFO include
  `media_id`, user, session prefix, and stage.
- **CPU FIFO is not prioritized.** Demand children can queue behind bulk import children. If p95
  focused-preview latency during large imports is unacceptable, the follow-up is a two-class CPU
  FIFO inside the executor (still no new threads). Measure before adding it.
- **Bandwidth.** Web blob caching and Android P5 add preview traffic. It is mitigated by the size
  gate, the 8 MiB cap, metered-network checks, and the Android 25% allowance. P5 can be disabled
  per client in settings if needed.
- **Web memory.** Object URLs must be revoked. The reference-count LRU and the tests cover this.
  Safari keeps decoded images longer, so test on it manually.
- **Location.** Android needs new manifest permissions, which appear in the install and update
  permission list. The web needs a secure context (the Caddy deployment is HTTPS; plain-HTTP LAN
  access silently degrades). The iOS usage string needs a review.
- **iOS is unverified on Linux.** Swift sources and tests are written blind and must be compiled
  and run on macOS (Xcode, `MomentoTests` and `MomentoUITests`) before release.
- **Rollout order.**
  1. Backend: registry, config, image repair, endpoints, capability flag. This is harmless for old
     clients.
  2. Web.
  3. Android.
  4. iOS.

  Every client feature-detects `mediaLoadSessions` and otherwise loads progressively without
  sending headers or session calls.
