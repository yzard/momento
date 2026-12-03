# Client media cache: versioned per-media units with LRU eviction

Status: design only. Applies to web, Android, and iOS. Builds on progressive loading
(`docs/progressive_loading_design.md`, b263008). It replaces the per-URL media entries in
`docs/architecture/android-media-cache.md`.

## 1. Goals and non-goals

Goals

1. A cache hit for a media thumbnail, tiny thumbnail, image preview, or cached video preview
   displays local bytes with **zero network traffic**. This means no conditional request, no
   `Momento-Load-*` headers, no `media-load/begin|end`, and no entry in the progressive-loading
   queue. If every requested item hits, the client does not open a load session.
2. Staleness is handled by the cache key, not by revalidation. The key is
   `(server, login namespace, mediaId, assetVersion)`. When the server-side bytes change, the
   listing reports a new `assetVersion`, so the client gets one miss for the new key. The old
   key is no longer requested, and LRU evicts it later.
3. The **unit** is one media item at one `assetVersion`. A unit holds the `thumbnail`, `tiny`,
   and `preview` representations (the preview is an image preview or an mp4 video preview).
   The cache accounts for a unit and evicts it as a whole. LRU recency is per unit.
4. The cache size is configurable on every client. The default is 512 MiB, and the choices are
   256 MiB, 512 MiB, 1 GiB, and 2 GiB.
5. Cache misses keep the b263008 behavior: the queue, priorities, cancellation, and load-session
   headers stay the same.

Non-goals

- Originals (ticketed or bearer), APK downloads, uploads, auth calls, mutating calls, and
  public share pages stay uncached, as they are today.
- No Service Worker, no new deployable service, no Caddy change, no schema change, and no new
  backend threads or executors. The backend change is only extra read columns.
- No push invalidation. A changed item is picked up the next time a listing reports its new
  version.
- Web and iOS video playback stays streaming and uncached (see §5.4 and §7.4).
- Face crops and place covers are not media units (see §4.5).

## 2. Current behavior and why it fails

| Client | Today | Violates |
|---|---|---|
| Web | `LoadScheduler` keeps in-memory `ObjectUrlCache`s (48 MiB of thumbnails, 160 MiB of previews), keyed by URL. Nothing persists across reloads. Every route change calls `session.begin()`, which POSTs `media-load/begin` even when every item is already in memory. | R1 (each reload refetches, and begin traffic always happens), R2, R3/R4 (per URL, not per unit), R5 (no persistence) |
| Android | `MediaCacheInterceptor` + `DiskMediaCache` store one entry per URL (SHA-256 of scope + method + URL + body). Media entries are fresh for `FRESH_MILLIS = 5 min`, after which the client sends `If-None-Match`/`If-Modified-Since`. Hits still pass through `MediaLoadQueue` (`MediaPrefetcher.load`). Every navigation calls `MediaLoadSession.begin()`, which POSTs begin. | R1 (revalidation, queue, begin), R2 (URL identity, not version), R4 (thumbnail and preview are evicted independently) |
| iOS | `MediaCache` keys files by `SHA256(path)` and never revalidates. However, `data(path:)` sends every lookup through `api.loads.load` (the queue), and `ViewerPrefetcher` always calls `loads.begin`, which POSTs begin. Eviction is per file by mtime. | R1 (queue and begin), R2 (a changed item stays stale forever), R4 |

Backend: `MediaResponse.contentHash` exists, but only `map_media_response_with_content_hash`
(map media) selects it. Timeline, album, places, faces, duplicates, get-batch, and public
share use `map_media_response`, which leaves it `null`. `contentHash` alone is not enough: a
derivative regeneration bumps `media_metadata.artifact_version` (see
`processor/metadata/generation.rs` and `UPDATE_ARTIFACT_GENERATION`) without changing the
original's hash.

## 3. Cache key and staleness model

### 3.1 `assetVersion` (backend, additive)

- Add `asset_version: Option<String>` to `MediaResponse` and serialize it as `assetVersion`.
  The value is `"{content_hash}.{artifact_version}"` when `content_hash` is non-null.
  Otherwise it is `null`. Clients treat it as an opaque string and never parse it.
- Fix the column drift in one place. `media_response_columns!` gains
  `m.content_hash, COALESCE(mm.artifact_version, 0)`. One `map_media_response` reads fixed
  indices and builds both `content_hash` and `asset_version`. Delete
  `map_media_response_with_content_hash` and the extra `m.content_hash` in
  `queries/map/mod.rs`. Every query that already uses the macro then returns both fields.
  *Implementer check:* each such query must `LEFT JOIN media_metadata AS mm` (or `JOIN` it).
  `build_select_by_ids` already does.
- Thumbnails that clients render from ids outside `MediaResponse` get a sibling field:
  - `TrashMediaResponse.assetVersion` (trash list query)
  - `Cluster.representativeAssetVersion` (map clusters)
  - `AlbumResponse.coverAssetVersion` (album list/get, wherever `cover_media_id` is returned)
- No schema change: `media.content_hash` and `media_metadata.artifact_version` already exist,
  so `validate_database_schema` is unaffected. These are reader-lane SELECT changes only.
- Compatibility: the fields are additive and optional. Older clients ignore them. A new client
  that talks to an older server sees `undefined`/`null` and uses the unversioned path in §3.3,
  so it degrades safely.

### 3.2 Key

```
namespaceKey = sha256(serverOrigin + "\n" + loginNamespace)          // per login
unitKey      = sha256(namespaceKey + "\n" + mediaId + "\n" + assetVersion)
rep          ∈ { thumbnail, tiny, preview }
```

The trash routes (`/trash/:id/thumbnail|preview`) serve the same derivatives for the same media
id, so they read and fill the same unit. After a restore, the unit still hits. The URL never
takes part in hit lookup. The URL is only used to fetch a miss.

`loginNamespace` follows the current Android behavior. It is a random UUID that is created at
login (iOS already has `SavedSession.namespace`). Token refresh keeps it. Logout deletes it,
and a new login creates a new one, so the cache cannot read another session's units. Units
from an old namespace become unreachable, and LRU evicts them. The web additionally deletes
them at logout (§5.5).

### 3.3 Unknown version (`assetVersion == null`)

`null` only occurs for media that is still importing, failed, or not yet backfilled
(`SELECT_WITHOUT_HASH` maintenance), and when talking to old servers. Such items are
**not persisted**. They take the normal miss path (queue + headers). The result is kept only in
the existing in-memory tier: web `ObjectUrlCache` keyed by URL, the Android 24-bitmap neighbor
LRU, and the iOS in-process memo. This never shows stale bytes. The cost is one fetch per app
session for a small, transient set, which is not a per-visit revalidation of every tile. When
the backfill completes, the next listing reports a version, and the item becomes cacheable.

## 4. Units, LRU, partial units, and budgets

### 4.1 Unit record

```
Unit { unitKey, namespaceKey, mediaId, assetVersion,
       reps: { thumbnail?: {bytes, contentType}, tiny?: …, preview?: … },
       reserved: bytes of in-flight writers, incarnation: u64, accessedAt }
unit cost = Σ stored rep bytes + metadata overhead + reserved
```

- **Partial units are allowed.** A unit can hold any subset of reps. A read for a rep that
  exists is a hit, even if other reps are missing or in flight. A read for a missing rep is a
  miss, and the fetched bytes are added to the same unit.
- **Recency:** reading or writing any rep touches the unit. LRU order is over units only.
- **Eviction** removes the unit record, every rep file, every in-flight writer of that unit,
  and the writers' reservations, in one critical section or transaction. Eviction also bumps
  `incarnation`. A writer captures the incarnation when it starts and commits only if the
  incarnation is unchanged. A preview that finishes after its unit was evicted therefore cannot
  recreate a lone preview. The bytes are still delivered to the waiting view; they are only not
  persisted.
- **Per-unit cap:** `budget / 8`, which is 64 MiB at the default budget. A rep that would push
  the unit over the cap is not written. It is recorded as `uncacheable` in the unit, so later
  misses stream it without trying to cache it again. This is mostly relevant to large video
  previews and to `/preview` falling back to an original when `preview_path` is null.
- **Tile allowance:** the priority-5 tile-upgrade rule (≤ 8 MiB preview) is applied on hits too,
  using the stored size. No network request is needed for that check.

### 4.2 LRU and budget

The cache trims after each commit and after a resize. It evicts least-recently-used units until
`stored + reserved ≤ budget`. A unit with a live writer is MRU because it was just touched, so
in practice only resize, clear, and logout evict in-progress units.

### 4.3 Settings

| Client | Storage of the limit | UI |
|---|---|---|
| Android | Unchanged (`MediaCacheLimit`, `momento_media_cache` prefs; 512 MiB default) | Existing Settings → Media cache |
| iOS | Unchanged (`cacheMB`, default 512) | Existing SettingsView menu |
| Web | `localStorage["momento.mediaCache.limit"]` (per browser profile; same enum names) | New "Media cache" section in `pages/Settings.tsx`. It reuses the Appearance section pattern and offers a size choice, current usage, and a "Clear media cache" button. |

Web effective budget = `min(selected, 0.5 × navigator.storage.estimate().quota)`. If the
estimate is unavailable, the selected value is used. The in-memory object-URL tiers (48 MiB
for thumbnails, 160 MiB for previews) stay unchanged as a decode/display tier above the
persistent store.

### 4.4 Android pools: media units vs. offline snapshots

One disk budget has two pools:

- The auxiliary pool holds offline JSON snapshots only. It can use up to one eighth of the budget.
- Media units, face crops, and map tiles share the remaining space. They use one recency list.

Web and iOS use no auxiliary pool.

### 4.5 Face crops and place covers

Superseded by [faces/places cache](faces_places_cache_design.md). Place covers are media units.
Face crops are versioned face-crop entries in the same LRU. Neither uses aux.

- **Tiny map thumbnails** are a rep (`tiny`) of the same unit. They are not an exception.

**4.6 Map tiles (see `docs/map_cache_design.md`).** The cache is one LRU over media units, face crops, and map tiles. A map tile is keyed by
`(namespace, mapVersion, precisionBits, x, y)`, holds only cluster data, and costs its
serialized size plus 256 bytes. Map tiles never hold thumbnail bytes. Markers use the `tiny`
and `thumbnail` reps of the representative's unit. `map/clusters` is no longer an aux or
offline-snapshot path on Android. The aux `budget / 8` cap is unchanged for the remaining aux
content. Total map-tile bytes are guarded at `budget / 4`. Settings show
`used / limit` (IEC units) and `N media · M map tiles · K faces` on every client. Settings omits the face count when it is zero.

## 5. Web

### 5.1 Storage choice: IndexedDB, no Service Worker

IndexedDB stores Blobs natively, gives atomic multi-store transactions (unit + reps + total
evict together), and works with the existing fetch-to-blob → `URL.createObjectURL` pipeline.

A Service Worker was rejected for these reasons:

- It would intercept `<img>` and `<video>` network fetches. The scheduler already uses `fetch`,
  so a worker adds no capability.
- It would see cookie-authenticated requests and need its own per-login scoping and logout
  purge.
- A stale or unregistered worker can break auth or keep serving after logout.
- It would have to implement Range responses for video.

Cache Storage was rejected because it is URL-keyed (we key by version), and it has no recency
index or atomic multi-entry eviction. `<img src={apiUrl}>` is still forbidden.

### 5.2 Schema (`momento-media-cache`, IDB version 1)

- `units` (keyPath `unitKey`) with indexes `byAccess` (`accessedAt`) and `byNamespace`
  (`namespaceKey`).
- `reps` (keyPath `[unitKey, rep]`) → `{ blob, bytes, contentType }`.
- `meta` (key `"totals"`) → `{ bytes }`. Every write and evict transaction updates it, so all
  tabs share one budget.

Commit (`put rep`) is a single readwrite transaction over `units`, `reps`, and `meta`. It checks
that the unit's `incarnation` equals the writer's captured value (or creates the unit), adds the
bytes, and then runs the LRU eviction loop over `byAccess` within the same transaction. Two
tabs therefore cannot both overshoot the budget. Touches are kept in memory and flushed in a
batched transaction at most every 5 s and on `pagehide`, so hits never wait on a write. If
IndexedDB fails to open (privacy mode, quota, corruption), the cache logs at debug level and
falls back to memory-only. Read errors count as misses.

### 5.3 Integration with `LoadScheduler` and object URLs

A new entry point, `loadMediaAsset({ ref, rep, url, priority, signal })`, lives in
`lib/mediaLoading/cache/`:

1. Memory tier: `ObjectUrlCache.acquire(unitKey#rep)` resolves synchronously.
2. Persistent tier: an IDB `reps.get`. On a hit, it calls `publish` into the `ObjectUrlCache`
   and touches the unit. This step uses no scheduler and no session.
3. Miss: `scheduler.load(url, priority, signal, { unitKey, rep, incarnation })`. The existing
   queue, priorities, 409/404 retry, the `previewLimit` check, and abort behavior are
   unchanged. On success the scheduler publishes to memory, and the cache commits the blob
   (§5.2). A cancelled or failed fetch never commits.

`useProgressiveImage`, `useScheduledAsset`, `MediaTile`, `Lightbox`, `viewerLoadPlan`,
`ClusterMarker`, and the album cover component pass `{ mediaId, assetVersion }` and call
`loadMediaAsset`. Items with `assetVersion == null` skip step 2 and never commit (§3.3).

### 5.4 Video on web

Hover and lightbox `<video>` elements keep streaming with range requests. A persisted blob
would require a full download before playback, and it would hold the whole file in memory.
Video **thumbnails** (posters) are units as usual. This exception is documented in the doc
update.

### 5.5 Namespace lifecycle

`localStorage["momento.mediaCache.namespace"] = { userId, id: uuid }`.

- `AuthContext.login` success always creates a new `id`.
- A page load with a cookie session reuses the stored id if `userId` matches. If it does not
  match, the client creates a new one.
- Logout (and `scheduler.reset()`) removes the record and deletes that namespace's rows via
  `byNamespace` in the background.
- A `storage` event from another tab that changes the namespace triggers `scheduler.reset()`.

`location.origin` is the server identity.

## 6. Android

### 6.1 `DiskMediaCache` → unit and aux owner

- Storage moves to a new directory, `cacheDir/media-cache-v2/`.
  - `units/<unitKey>/unit.meta` (Properties: mediaId, version, reps with file name, length,
    and contentType, plus incarnation)
  - `units/<unitKey>/<uuid>.data`
  - `aux/<key>.meta|.data` (today's format)
- The cache is a process-wide `@Synchronized` owner, as today. The in-memory
  `LinkedHashMap(accessOrder = true)` holds media units, face crops, and map tiles. A second map holds offline JSON snapshots.
  Persistent recency comes from the `unit.meta` mtime (today's technique). Startup rebuilds
  both maps, drops `.part` files and orphaned data, and drops reps whose length does not match.
- New API:
  - `readUnit(unitKey, rep, now): CachedMediaSnapshot?`
  - `beginRep(unitKey, mediaId, version, rep, length, contentType): Editor?`. Reservations are
    added to the unit cost, and the per-unit cap is enforced.
  - `evictUnit(unitKey)`. It aborts the unit's editors, releases their reservations, bumps the
    incarnation, and deletes the directory.
  - `resize` and `clear` apply to both pools.
- Editors keep today's immutable-file + atomic-meta publication. A `complete()` with a stale
  incarnation aborts.
- `MediaCacheStore` deletes the legacy `media-cache-v1/` directory once, on `Dispatchers.IO` at
  first use. This is a one-time cache clear (§11). It also exposes the cache for direct reads.

### 6.2 `MediaCacheInterceptor`

- The interceptor stays first in the chain, before `MediaLoadHeadersInterceptor` and
  `BearerInterceptor`, so a hit never acquires session headers or a token.
- Media asset paths (`MEDIA_PATH` minus faces and places) carry a local request header,
  `Momento-Cache-Unit: <mediaId>;<assetVersion>`. The interceptor strips it before any network
  call, following the same pattern as `Momento-Tile-Upgrade`.
  - **Hit:** `readUnit` → return `cached.response(request)` with today's Range/206/416 handling.
    There is no freshness window, no validators, and no `chain.proceed`.
  - **Miss:** proceed and tee into `beginRep` (today's `ForwardingSource`). Abort on namespace
    change, incomplete body, or close-before-EOF. The `bytes=0-` Range drop is used only when
    the expected length fits the per-unit cap. Otherwise the range streams uncached.
  - **401/403/404/410** evict the unit.
  - **Offline + miss:** fail as today. There is no stale fallback because there is nothing to
    fall back to.
- A media asset **without** the header (unversioned, §3.3) goes to the network and is never
  stored. The old per-URL media entries and `FRESH_MILLIS` for media are deleted. JSON snapshots use the auxiliary pool. Place covers and face crops follow §4.5.
- The originals/APK/upload/auth/mutation policy is unchanged.

### 6.3 Hit path bypasses the queue

`MediaPrefetcher.load` takes `MediaAssetRef(url, mediaId, assetVersion?, rep, subject)`. The order is:

1. The neighbor bitmap LRU, now keyed by `unitKey#rep`.
2. `withContext(Dispatchers.IO) { cache.readUnit(...) }`. On a hit, decode with Coil using
   `data(File)` (FileFetcher, no OkHttp) at the requested `pixels`.
3. Only on a miss: `queue.load(...)` with the Coil URL request plus the `Momento-Cache-Unit`
   header.

The viewer video `OkHttpDataSource.Factory` sets `Momento-Cache-Unit` via
`setDefaultRequestProperties`. A fully cached video preview then plays from the unit file
(206 ranges) without network, and an uncached one streams as today.

## 7. iOS

### 7.1 `MediaCache` actor (rewritten in place)

- The new root is `Application Support/media-v2/<session.namespace>/`, which contains `units/`
  and `tiles/`. Opening the cache removes the obsolete `aux/` directory. `AppModel.prepareSession` deletes the legacy `media/` tree once.
- The actor keeps an in-memory index: `[unitKey: Unit]` plus an access-ordered key list. It is
  rebuilt at init from `units/*/unit.json`, with recency from the manifest modification date.
  Files are written with `.atomic` and
  `.completeFileProtectionUntilFirstUserAuthentication`, as today.
- API:
  - `cached(_ ref: MediaAssetRef, rep:) -> Data?` (pure local)
  - `store(_ ref:, rep:, data:, incarnation:)`
  - `evict(unitKey:)`, `setLimit`, `clear`
  - Unversioned thumbnails use session memory.

### 7.2 Hit path

`data(ref:rep:api:priority:)` first calls `cached(...)`. If that returns data, it touches the
unit and returns, without calling `api.loads`. On a miss it calls
`api.loads.load(path:priority:)`, which fetches through `api.asset` (headers unchanged), and
then calls `store`, but only if the task was not cancelled and the incarnation still matches.
Unversioned refs are never stored.

### 7.3 Callers

`ViewerPrefetcher`, `ViewerLoadPlan`, grid tiles, and map markers pass
`MediaAssetRef(mediaId, assetVersion, path)`. `Media` (and the trash, cluster, and album
models) decode the optional `assetVersion`.

### 7.4 Video

iOS plays `/original` through `AuthenticatedAssetLoader`. Originals stay uncached, so iOS video
has no unit rep. Switching the iOS player to `/preview` from units is a follow-up and outside
this change.

## 8. Load sessions, cancellation, and priorities

All three clients change the session object to **lazy open**:

- `opened` becomes true when the client sends a POST begin or a miss request carrying
  `Momento-Load-*` headers. It becomes false after `end`.
- `begin(keep)` / `beginGeneration` still increments the generation and cancels local jobs
  outside `keep`. It POSTs `media-load/begin` **only if `opened`**, which cancels the server
  work of the previous generation as today. If the session is not opened, nothing is sent. The
  first miss GET of the new generation carries the newer generation, and the server treats it
  as an implicit begin (progressive design, "A GET whose generation is newer … acts as an
  implicit begin").
- `end()` POSTs only if `opened`. `reset()` and logout keep their existing rotation.
- Hits never call `headers()`, `hint()`, or `ensureOpen`, so a screen whose items all hit sends
  no media-asset HTTP and no session traffic.

The photo viewer checks preview memory first, then persistent storage. A hit displays the preview
directly. While the preview loads, the viewer shows a centered indicator on black. A failed preview shows an error.
The main photo never uses a thumbnail. Android and iOS pin the focused preview in a login-scoped 160 MiB cache.
They decode viewer previews with a maximum long edge of 4096 pixels.
Neighbor previews use the same storage and completion rules as focused previews.
During Android recreation, the restored viewer keeps the current server generation when its focus and plan match.
Backgrounding the app or closing the viewer still ends or replaces its work.

A complete response belongs to the cache writer even if the viewer closes. Android commits
known-length responses at the declared byte count. Unknown-length responses require an end-of-stream read.
The existing unit budget and writer invalidation rules still apply.

## 9. File-level plan

Backend
- `src/backend/database/queries/mod.rs`: extend `media_response_columns!`. Update the trash
  list and album list/get queries to select the cover/trash hash and `artifact_version`.
- `src/backend/database/queries/map/mod.rs`: drop the explicit `m.content_hash`, and add the
  representative version to the cluster query.
- `src/backend/models/media.rs`: add `asset_version`, use a single `map_media_response`, and
  delete `map_media_response_with_content_hash`.
- `src/backend/models/{trash,map,album}.rs` and their mappers in
  `src/backend/database/operations/mod.rs`: add the sibling version fields.

Web
- New: `src/frontend/lib/mediaLoading/cache/{unitKey,idbUnitStore,mediaCache,namespace,limit}.ts`
  and `loadMediaAsset.ts`.
- Modify: `lib/mediaLoading/{loadScheduler,loadSession,viewerLoadPlan}.ts`,
  `hooks/{useProgressiveImage,useScheduledAsset}.ts`, `components/ui/MediaTile.tsx`,
  `components/viewer/Lightbox.tsx`, `components/map/ClusterMarker.tsx`, the album cover
  component, `context/AuthContext.tsx`, `pages/Settings.tsx`, `api/types.ts`.
- Add the `fake-indexeddb` devDependency (tests only).

Android (`src/android/app/src/main/java/io/github/yzard/momento/`)
- `core/cache/{DiskMediaCache,MediaCacheInterceptor,MediaCacheStore}.kt`; new
  `core/cache/MediaUnitKey.kt` (`MediaAssetRef`, key derivation).
- `core/media/loading/{MediaPrefetcher,MediaLoadSession,MediaLoadHeadersInterceptor,ViewerLoadPlan}.kt`.
- `core/ui/MomentoAsyncImage.kt`, `feature/viewer/ViewerScreen.kt`,
  `feature/map/NativeMapScreen.kt`, the album/trash callers, model classes, and
  `core/data/MomentoRepository.kt` (URL + ref helpers).

iOS (`src/ios/`)
- `Core/Storage/MediaCache.swift` (rewrite), new `Core/Storage/MediaAssetRef.swift`,
  `Core/Network/MediaLoadSession.swift`, `Feature/Viewer/{ViewerPrefetcher,ViewerLoadPlan}.swift`,
  grid/map callers, models, and `App/AppModel.swift` (new root, legacy delete).
  `project.yml` test sources if the new test files need listing.

Docs
- Rewrite `docs/architecture/android-media-cache.md`: units, pools, no revalidation for units,
  aux exceptions, lazy session.
- Update the cache sections of `docs/ios-client.md` and `docs/progressive_loading_design.md`
  (lazy open, hits bypass the queue).
- Add a web cache paragraph and the Settings choice to the relevant web doc.
- Add an `AGENTS.md` table row only if a new cross-cutting contract is added there. Otherwise
  link from the Android doc.

## 10. Test plan

Mandatory tests on every client: (a) whole-unit LRU eviction and (b) zero network on a hit.

Web (vitest + `fake-indexeddb`, `tests/frontend/lib/mediaLoading/cache/`; existing
`browserFixture.ts` stubs `fetch`)
1. `mediaCache.test.ts` — evicting the LRU unit removes the unit row, all rep rows, and the
   totals entry. Over budget, the least recently *touched* unit goes first, and a thumbnail
   read refreshes recency for its preview too.
2. `loadMediaAsset.test.ts` — a hit for a thumbnail and a preview makes `fetch` called 0 times,
   `beginLoadSession` called 0 times, and `scheduler` has no jobs.
3. A changed `assetVersion` is a miss (exactly one fetch), and the old unit remains until LRU.
4. A partial unit (thumbnail only) serves the thumbnail as a hit, while the preview goes to the
   scheduler.
5. Evicting a unit while its preview fetch is in flight results in no unit or rep rows after
   the fetch resolves (incarnation check).
6. `loadSession.test.ts` — `beginGeneration` with all hits sends no begin or end. After a miss,
   the next generation change POSTs begin.
7. Namespace — after logout and login as another user, a lookup for the same media id and
   version misses, and the old namespace rows are deleted.
8. `assetVersion: null` is never committed to IDB.
9. IDB open failure falls back to memory-only without throwing.

Android JVM (`tests/android/io/github/yzard/momento/core/cache/MediaCacheTest.kt`,
`core/media/loading/*Test.kt`; run via `./build_android_client.sh verify`)
1. Whole-unit eviction deletes the directory, all reps, and editors, and releases reservations.
   The aux pool cap holds, and units never evict aux below its usage.
2. Interceptor hit with `Momento-Cache-Unit`: a `MockWebServer` or a counting `Interceptor.Chain`
   sees 0 requests. The response is 200, and range requests give 206.
3. A changed version is a miss. A partial unit serves the existing rep. An evicted partial unit
   leaves no files, and a late `complete()` does not republish.
4. `MediaPrefetcher.load` with a cached unit never enqueues into `MediaLoadQueue`, and
   `MediaLoadSession` sends no begin (fake `MomentoApi`).
5. A namespace change between begin and complete aborts the write, and another namespace's
   unit misses.
6. A cancelled or short body is never published. An unversioned request is never stored.
7. A legacy `media-cache-v1` directory is removed on first open.

iOS (`tests/ios/Core/Storage/MediaCacheTests.swift`,
`tests/ios/Core/Network/MediaLoadSessionTests.swift`; XCTest with a `URLProtocol` stub that
counts requests)
- The same cases as Android 1–6, plus "a hit does not enter `MediaLoadSession`". **These tests
  cannot be built or run on Linux.** They are written and specified, but they need a macOS
  Xcode run (`docs/ios-client.md` verification flow) before merge.

Backend (`tests/backend/...` mirroring the touched operations/routes)
- Timeline list, album media, places media, faces group media, duplicates, get-batch, map
  media, trash list, map clusters, and album cover return a non-null `assetVersion` for imported
  media with a hash, and `null` when the hash is null.
- Bumping `artifact_version` changes `assetVersion`.
- The existing schema validation test stays green, because there is no schema change.

## 11. Risks and rollout

- **One-time cache clear (accepted).** The old Android per-URL entries and the iOS
  `SHA256(path)` files cannot be mapped to versions, so they are deleted on first launch. This
  also drops the Android offline JSON snapshots once. They refill on the next online browse.
  The web has no prior store.
- **Server/client skew.** A new client against an old server, or listings without a version,
  falls back to memory-only and never shows stale data. An old client against a new server
  ignores the new fields.
- **Stale offline listings.** An offline Android snapshot carries old versions, so it shows the
  old unit if that unit is still cached. This is correct for offline use.
- **Browser storage.** Storage is best-effort: Safari can purge script-writable storage after
  inactivity, and quota pressure can purge it. A purge only causes misses. Multi-tab budget
  races are handled by transactional totals. A very large IDB can make the first
  `storage.estimate()` slow, so the estimate runs asynchronously and does not block hits.
- **Lazy begin.** Server demand for a new generation is registered by its first miss GET
  instead of an earlier POST. If the previous generation had opened work, begin is still eager,
  so server cancellation timing is unchanged in that case.
- **Large video previews** above the per-unit cap always stream. This is expected.
- **iOS is unverified on Linux.** Its code and tests must be validated on macOS before release.
- **Rollout order.** Ship the backend first (additive fields, verified by its tests), then the
  clients in any order. Each client is independent and degrades to memory-only without the
  fields.
