# Map cluster cache, mobile map chrome, and cache usage display

Status: design only. Applies to web, Android, and iOS. Builds on
`docs/client_media_cache_design.md` (per-media units, 30ca3d8) and
`docs/progressive_loading_design.md` (b263008). Server clustering semantics in
`docs/architecture/map.md` stay authoritative.

## 1. Goals and non-goals

Goals

1. **M1 – Map data is cached per zoom precision and tile.** Cluster positions, counts, and
   representative ids/versions are stored persistently. A revisit, a small pan, or a zoom back
   to a level that was seen before sends **no** `map/clusters` request.
2. **M2 – Staleness is decided by a server map version, not by a timer.** Map data is
   refetched only when the user's map-relevant set changes (geotagged membership, location,
   capture time, representative bytes, or access). Unrelated writes do not change the version.
3. **M3 – Gap-only fetches.** Viewport changes are debounced. Bounds are quantized to a tile
   grid aligned with the server's geohash cells. Only the missing tiles are requested.
4. **M4 – One budget.** Map tiles and media units share the existing user-selected cache limit
   and one LRU. Marker thumbnails are the `tiny`/`thumbnail` reps of the existing media unit
   for `(representativeId, representativeAssetVersion)`. The bytes are never stored twice.
5. **M5 – No zoom +/- buttons on mobile maps.** Pinch and scroll zoom remain. "Locate me"
   remains.
6. **M6 – Settings show live usage next to the limit**, for example `213 MiB / 512 MiB`, plus
   an item count. Clearing the cache shows zero immediately.

Non-goals

- No tile server, no new deployable service, no Caddy change, no schema change, and no new
  backend threads, pools, or executors.
- No client-side re-clustering. Clients only select and filter server clusters.
- No push invalidation, and no prefetch of neighboring tiles or other zoom levels.
- OSM base-map raster tiles are out of scope. They stay under the platform/HTTP cache of
  Leaflet, osmdroid, and MapKit, and they do not count toward the Momento budget.
- `POST /api/v1/map/media` (opening a cluster) keeps its current behavior, including the
  Android offline aux snapshot.

## 2. Current behavior and why it fails

| Client | Today | Fails |
|---|---|---|
| Web | `useMapClusters` uses a React Query key of the exact `(bounds, zoom)` with `staleTime: 30 s` and a 10-minute in-memory `gcTime`. Every debounced (200 ms) `moveend`/`zoomend` with new bounds is a new key, so it is a new request. Nothing persists across reloads. `invalidateMediaConsumers` drops all map data after every media mutation. | M1, M2, M3 |
| Android | `MediaCacheInterceptor` stores each `map/clusters` body in the aux pool, keyed by the SHA-256 of the exact request body. It is fresh for `MAP_FRESH_MILLIS = 30 s` and is then revalidated. Every successful non-read request bumps `mapGeneration` and deletes all `map-` entries. The aux pool is capped at `budget / 8`, which it shares with offline JSON and face/place images. | M1 (exact bounds never repeat), M2 (30 s + any write), M4 (trapped in aux) |
| iOS | `LibraryMapView.onMapCameraChange(.onEnd)` calls `map/clusters` on every camera change, cancelling the previous request. No persistent cache exists. | M1, M2, M3 |

All three clients already render marker thumbnails through the unit cache (`tiny` rep, or
`thumbnail` for the selected marker) with `representativeAssetVersion`. That part stays.

Mobile chrome: Android draws custom "Zoom in"/"Zoom out" `MomentoFloatingButton`s
(`NativeMapScreen.kt` around lines 420–432) next to `CurrentLocation`, even though osmdroid's
own buttons are already `NEVER`. Web `MapContainer` uses Leaflet's default `zoomControl` on
all widths. iOS has `MapCompass`, `MapScaleView`, `MapUserLocationButton`, and the custom
"Locate me" button. None of those are zoom buttons.

Settings: web shows `X.X MiB used` and refreshes it only on mount, resize, and clear. Android
(`MediaCacheSettingsSection`) and iOS (`SettingsView`, "Local Cache Limit") show only the
selected limit.

## 3. Map version model

### 3.1 Backend: content-derived `mapVersion`

`mapVersion` is an opaque string. It is a digest of exactly the inputs that determine cluster
results for a user, at every precision:

```sql
-- queries/map/mod.rs: SELECT_MAP_VERSION_ROWS (same WHERE clause as build_clusters_query)
SELECT m.id, mm.geohash, mm.gps_latitude, mm.gps_longitude,
       COALESCE(mm.date_taken, m.created_at),          -- representative choice
       m.content_hash, COALESCE(mm.artifact_version, 0) -- representativeAssetVersion
  FROM media AS m
  JOIN media_access AS ma ON m.id = ma.media_id
  JOIN media_metadata AS mm ON m.id = mm.media_id
 WHERE ma.user_id = ?1 AND ma.deleted_at IS NULL
   AND <the same geotag predicates as build_clusters_query>
 ORDER BY m.id
```

- Rust streams the rows into `sha2::Sha256` (already a dependency), with the domain prefix
  `momento-map\n{MAP_CLUSTER_ALGORITHM}\n`. Each row is written as length-prefixed fields.
  Floats use `to_bits()`. The value is `"m1-" + hex(first 16 bytes)`.
  `MAP_CLUSTER_ALGORITHM` is a constant next to `cluster_precision_bits_for_zoom`. Bump it
  whenever the precision mapping or the cluster SQL changes, so that clients drop their tiles.
- **Why content-derived:** the value changes exactly when some cluster at some precision could
  change: membership/access, coordinates (centers), geohash (cells), capture time
  (representative), or hash/artifact version (`representativeAssetVersion`). An unrelated
  write (an album rename, AI results, a different user's import) produces the **same** string,
  so clients do not refetch. This is better than exposing `data_version`, which is
  connection-local and changes on every write.
- **Cost and caching:** `IndexedConnection` (`database/map/mod.rs`) caches up to 16
  `(user_id → mapVersion)` entries alongside its cluster indexes. They are invalidated by the
  same `(data_version, total_changes)` revision check. With no writes, the version is free.
  After any write, the next map request on that connection pays one scan of the user's
  geotagged rows. That scan is cheaper than the index rebuild it already pays, because it has
  no `GROUP BY`. All of this runs in the existing protected SQLite **reader lane** inside the
  same read transaction as the cluster query. There are no new executors, threads, or columns,
  and `schema.sql` and `validate_database_schema` are unaffected.
- **API (additive):**
  - `MapClustersResponse` gains `mapVersion: String`. It is computed in the same snapshot as
    the returned clusters, so the clusters provably belong to that version.
  - New `POST /api/v1/map/version` with body `{}` returns `{ "mapVersion": "m1-…" }`. It uses
    normal user auth and is filtered by the caller's `media_access` like the clusters. Handler:
    `routes/map/mod.rs` → `executors.sqlite.load_map_version(user_id)`.
  - Older clients ignore the field and never call the endpoint.

### 3.2 Client version policy

Per login namespace, the client persists `currentMapVersion`, the last version it adopted.

| Trigger | Action |
|---|---|
| Map screen opens | Render from cached tiles of `currentMapVersion` immediately, with zero cluster requests. In the background, send one `map/version` request. |
| App/tab returns to the foreground while the map is visible | `map/version`, throttled to at most one per 60 s |
| A local mutation that can affect the library (upload/import done, delete, restore, share accept, album access change) | `map/version`, not throttled. Web: `invalidateMediaConsumers` invalidates `queryKeys.mapVersion` instead of `mapClusters`. Android: `LibraryChange.sequence` and the interceptor's successful-mutation hook. iOS: the equivalent library-change notification. |
| The map stays visible | `map/version` every 5 min (`MAP_VERSION_RECHECK_MS = 300_000`) |
| A `map/clusters` response carries `mapVersion ≠ current` | Adopt the newer version (another writer raced) |
| Offline | No check. Serve cached tiles of `currentMapVersion`. |

**Adopting** version V2: set `currentMapVersion = V2`, keep the clusters currently on screen
in memory until V2 tiles for the viewport arrive (no blank map), fetch the visible V2 tiles,
and delete every tile entry of that namespace whose version ≠ V2 in one cache transaction.
Old-version tiles are never readable again, so eager deletion frees their budget immediately
instead of waiting for LRU.

**Older server** (`map/version` returns 404 and the response has no `mapVersion`): use the
version string `legacy` and store `fetchedAt` on each tile. A `legacy` tile older than
10 minutes counts as missing. Quantization and gap-only fetches still apply, so an old server
already gets far fewer requests than today. A 404 is remembered for the session, so the client
does not send `map/version` again.

## 4. Tile quantization, debounce, and gap-only fetch

### 4.1 Grid

Shared pure function on all clients, mirroring the server:

```
precisionBits(zoom) = min(40, 10 + 2 * max(0, zoom - 5))     // == cluster_precision_bits_for_zoom
tileBits(p)         = max(0, p - 6)                          // 8 x 8 cluster cells per tile
n                   = tileBits(p) / 2                        // p is always even → equal lon/lat bits
tileW = 360 / 2^n,  tileH = 180 / 2^n
x = clamp(floor((lng + 180) / tileW), 0, 2^n - 1)
y = clamp(floor((lat +  90) / tileH), 0, 2^n - 1)
tileId = "{p}/{x}/{y}"
```

- Keys use the **precision**, not the zoom. Zoom levels 0–5 all map to `p = 10` and share
  tiles. Each zoom step above 5 adds two bits, which halves each cell dimension exactly as the
  map scale halves. A cluster cell is therefore about 256 px wide at every zoom ≥ 5, and a tile
  (8 × 8 cells) is about 2048 px. A phone viewport touches 1–4 tiles, and a 2560 px desktop
  viewport touches at most 6.
- Geohash cells at even bit counts are lon/lat rectangles. Tile edges are cell edges, so each
  cell lies wholly inside one tile. A server cluster center is the mean of member points inside
  its cell, so it lies inside its cell and therefore inside exactly one tile. A tile holds at
  most 64 clusters, which is far below the 4,096-row response bound.
- Clients send the integer zoom they already compute (web `map.getZoom()`, Android
  `normalizedMapZoom`, iOS `log2(360 / span)`). The client derives `p` from that zoom with the
  same formula, so the request zoom and the tile key always agree.

### 4.2 Viewport assembly

1. Debounce camera-idle events by **250 ms** on all clients (web currently 200 ms, Android
   300 ms, iOS none). The value is a shared constant per client.
2. Compute the visible tile set for the normalized viewport. If `west > east` (antimeridian),
   the x range wraps.
3. Read the tile entries for `(namespace, currentMapVersion, p, x, y)`: memory first, then the
   persistent store.
4. Render the clusters from the present tiles whose **center lies inside the exact viewport
   bounds**. `totalCount` is the sum of their counts. This is the same rule the server applies
   to completed centers, so markers appear and disappear exactly as they do today. Dedupe by
   cluster `id`.
5. Fetch only the missing tiles (§4.3). Present tiles render at once, and gaps fill in when
   their responses arrive.

A small pan inside already-loaded tiles, or a return to a seen zoom level, therefore sends no
request at all.

### 4.3 Gap fetch

- Missing tiles are grouped into axis-aligned boxes in tile coordinates: the bounding box of
  the missing set, split at the antimeridian and capped at 16 tiles (at most 1,024 clusters).
  Larger sets are split by rows. Each box is one `map/clusters` request with
  `bounds = box edges` and the viewport zoom. The existing API is unchanged.
- The response is split into tiles by each cluster center using half-open intervals. A center
  exactly on the box's outer max edge is assigned to the last tile inside the box. **Every tile
  in the box is stored, including empty tiles.** Negative results are cached too. Tiles in the
  box that were already present are overwritten with identical data, which is harmless.
- In-flight dedupe: a per-namespace `Map<tileKey, Promise>` (Kotlin: `Map<String, Deferred>`;
  Swift: `[String: Task]`) prevents a second request for a tile that is already being fetched.
- Tile fetches are **not** cancelled when the viewport moves, because finished responses still
  fill the cache. They are cancelled only on unmount, logout, or namespace change. A response
  whose `mapVersion` differs from the one it was requested under triggers adoption (§3.2). It
  is stored under the response's version, never under the old one.
- Cluster requests are JSON reads. They do not use the media load session and send no
  `Momento-Load-*` headers. Marker thumbnails go through the existing unit path
  (`loadMediaAsset` / `MediaPrefetcher.load` / `MediaCache.data`), so cache hits use no
  network and misses keep their queue priority.

## 5. Map data in the unified LRU

### 5.1 Entry types

The cache becomes one LRU over **entries** of two first-class kinds:

```
MediaUnit  (unchanged from client_media_cache_design.md §4.1)
MapTile { key, namespaceKey, mapVersion, precisionBits, x, y,
          clusters: [{id, lat, lng, count, representativeId, representativeAssetVersion}],
          fetchedAt, accessedAt, bytes }
mapTileKey = sha256(namespaceKey + "\nmap\n" + mapVersion + "\n" + tileId)
tile cost  = UTF-8 length of the serialized clusters + 256 bytes overhead
```

- Reading a tile touches it in the same batched way as a unit touch. Trimming walks one recency
  order across both kinds and evicts whatever is least recently used.
- **Thumbnails are not copied into tiles.** A tile references a unit only by
  `(representativeId, representativeAssetVersion)`. A marker is drawn from the unit's `tiny`
  rep, and a selected marker from its `thumbnail` rep, which are the same bytes the grid uses.
  There is no pinning: if the unit was evicted, the marker thumbnail is an ordinary unit miss
  (queue, priority 2) and refills the unit. Displaying a tile's markers touches their units
  through those hits, so units and tiles of an area that is in use stay warm together.
- **Why one shared LRU:** tiles are tiny (≤ 64 clusters, a few KiB). A heavy user who browses
  the world at every zoom accumulates single-digit MiB. A separate small cap is exactly what
  traps map data today, while a separate large cap adds a tuning knob with no benefit. One
  recency order means a map area unused for weeks goes before yesterday's photos, and the
  reverse. Guard: total map-tile bytes are capped at `budget / 4` (128 MiB at the default).
  Above that, the LRU map tiles are evicted first. Normal use never reaches this cap. It only
  stops a pathological pan script from flushing all media.
- The per-unit cap (`budget / 8`) does not apply to tiles. A single tile is bounded by the
  server's 64 cells.
- Clear, resize, and logout (namespace deletion) cover tiles exactly as they cover units.

### 5.2 Aux pool reconciliation

- Android: `/api/v1/map/clusters` leaves the aux pool. Remove it from `OFFLINE_READ_PATHS`.
  Delete `MAP_FRESH_MILLIS` and `MAP_KEY_PREFIX`, and the map side of `mapGeneration`
  (`mapGeneration` remains for the `faces-` entries). Map requests no longer go through
  `MediaCacheInterceptor`'s aux logic. `MapTileRepository` owns them. The aux pool keeps its
  `budget / 8` cap for offline JSON snapshots (including `map/media`) and face/place images.
- iOS: map clusters were never in aux. Tiles go straight into the unit/tile index.
- Web: there is no aux pool. Tiles join the `units` store (§7.1).
- Offline Android maps get **better**: tiles of the last adopted version serve offline
  without a freshness window.

## 6. Mobile zoom controls

| Client | Change |
|---|---|
| Android | Delete the two `MomentoFloatingButton`s ("Zoom in"/"Zoom out") in `NativeMapScreen.kt`, and the `Icons.Default.Add/Remove` imports if they become unused. Keep `CurrentLocation(mapView, moved)` in the same bottom-end column. Keep `setMultiTouchControls(true)` and `CustomZoomButtonsController.Visibility.NEVER`. Android is always a mobile layout. |
| iOS | No change. Keep `MapCompass()`, `MapScaleView()`, `MapUserLocationButton()`, the custom "Locate me" button, and pinch. Do not add a zoom stepper. |
| Web | Mobile layout hides Leaflet's +/-. Desktop keeps it. Touch pinch, double-tap, and scroll-wheel zoom stay on (Leaflet defaults), and "Locate me" stays. |

Web "mobile layout" uses the breakpoint the app already uses for mobile chrome: Tailwind's
default `md` (768 px), the same as `Header` (`md:hidden`) and the mobile sidebar scrim.
Add `src/frontend/hooks/useMobileLayout.ts`:

```ts
export const MOBILE_LAYOUT_QUERY = '(max-width: 767.98px)'   // == !md
export function useMobileLayout(): boolean  // matchMedia + 'change' listener via useSyncExternalStore
```

Pointer type is deliberately not used: a narrow desktop window has the same layout as a phone,
and a touch laptop at desktop width keeps +/-, which matches the rest of the app's chrome.
react-leaflet reads `MapContainer` props only once at creation, so `MapView` sets
`zoomControl={false}` and renders `{!mobile && <ZoomControl position="topleft" />}` inside
the container. Resizing across the breakpoint then adds or removes the control without
recreating the map.

## 7. Settings usage display

### 7.1 Usage model (all clients)

```
CacheUsage { bytes, mediaItems, mapTiles, budgetBytes }
```

- `bytes` is the **accounted** total that the LRU compares with the budget: units, including
  in-flight reservations, plus map tiles plus (Android/iOS) the aux pool. It is not filesystem
  block usage. The displayed number therefore can never disagree with what eviction enforces.
- An **item** is one media unit (one media item at one `assetVersion`, with any subset of its
  reps) or one map tile. Aux entries (offline listings, face/place images) count in bytes but
  not as items, because they are internal snapshots.
- Counters are maintained incrementally inside the existing write/evict critical section
  (web: the same IDB transaction updates `meta.totals = { bytes, units, mapTiles }`; Android:
  `@Synchronized` fields in `DiskMediaCache`; iOS: actor state). No scan is needed per change.
  Web: if a `totals` record has no counts (written by 30ca3d8), the first open recounts them
  with one cursor pass and stores them. That is a cache rebuild, not a migration.

### 7.2 Format

Use **binary units with IEC labels**, which matches the existing limit labels (`256 MiB`,
`512 MiB`, `1 GiB`, `2 GiB`) and the current web `MiB used` line:

```
primary:   "{used} / {limit}"      e.g. "213 MiB / 512 MiB", "1.4 GiB / 2 GiB", "0 MiB / 512 MiB"
secondary: "{mediaItems} media · {mapTiles} map tiles"   (locale-grouped numbers; "No cached items" when both are 0)
used:      < 10 MiB → one decimal ("3.2 MiB"); < 1 GiB → integer MiB; ≥ 1 GiB → one decimal GiB
```

One shared formatter per client is unit-tested: web `lib/mediaLoading/cache/usageFormat.ts`,
Android `core/cache/CacheUsageFormat.kt`, iOS `Core/Storage/CacheUsageFormat.swift`. On web,
when the effective budget is lower than the selection because of the browser quota, the limit
shows the effective value followed by `(browser limit)`.

### 7.3 Liveness and clear

| Client | Source | UI |
|---|---|---|
| Web | `IdbUnitStore` exposes `subscribe(listener)` and `usageSnapshot()`. After each committed write, trim, touch flush, resize, or clear transaction, it emits a new snapshot, coalesced to at most one every 250 ms. It also posts `usage-changed` on `BroadcastChannel('momento.mediaCache')` so other tabs re-read the totals. `useMediaCacheUsage()` uses `useSyncExternalStore`. | `MediaCacheSettings` replaces `X.X MiB used` with the primary and secondary lines. The existing select and "Clear media cache" button stay. |
| Android | `DiskMediaCache.usage: StateFlow<CacheUsage>` is set at the end of every mutating `@Synchronized` method (a single volatile write). `MediaCacheStore.usage` opens the disk on `Dispatchers.IO` the first time it is collected. | `MediaCacheSettingsSection` collects `store.usage` with `collectAsStateWithLifecycle()`. `SettingsDropdownRow` gains an optional `supportingText: String?` shown under the title, which is filled with the primary and secondary lines. The "Clear" action and the limit dropdown stay. |
| iOS | `MediaCache` (actor) has `usageUpdates() -> AsyncStream<CacheUsage>`, which yields the current value and then each change, coalesced to one every 250 ms. `AppModel` keeps `cacheUsage` updated from a task bound to the session. | `SettingsView` "Local Cache Limit" row shows the two lines as a subtitle. The existing clear button and limit menu stay. |

Clear on every client resets the counters inside the same critical section and emits
immediately, without the 250 ms coalescing, so the display reads `0 MiB / 512 MiB` and
"No cached items" as soon as the clear completes. A browse that runs at the same time (a
thumbnail landing) can raise it again right away, and that is correct. A resize emits the new
`budgetBytes` and any evictions together.

## 8. File-level implementation plan

Backend
- `src/backend/database/queries/map/mod.rs`: `SELECT_MAP_VERSION_ROWS`. Share the geotag
  `WHERE` fragment with `build_clusters_query` (extract a constant, do not duplicate it).
- `src/backend/database/map/mod.rs`: `MAP_CLUSTER_ALGORITHM`, the version cache in
  `IndexedConnection` under the existing revision, `load_map_version(user_id)`, and
  `mapVersion` set in `load_map_clusters`.
- `src/backend/executor/sqlite.rs` and `database/operations/mod.rs`:
  `load_map_version_request` (reader lane).
- `src/backend/models/map.rs`: `MapClustersResponse.map_version`, `MapVersionResponse`.
- `src/backend/routes/map/mod.rs`: `/map/version` (POST, `CpuJson` empty body).

Web (`src/frontend/`)
- New `lib/map/tileGrid.ts` (precision, tile ids, viewport → tiles, box grouping, response
  split), `lib/map/mapTileCache.ts` (memory and persistent tile reads/writes, in-flight dedupe,
  version adoption), `lib/map/mapVersion.ts`.
- `lib/mediaLoading/cache/idbUnitStore.ts`: map-tile records live in the existing `units`
  store as `{ kind: 'mapTile', … }` with clusters inline and no reps, so the `byAccess` trim
  loop evicts both kinds without an IDB version bump. Add `putMapTile`, `readMapTile`,
  `deleteMapTilesExcept(namespace, version)` (`byNamespace` scan), the map-tile guard cap,
  counters, `subscribe`/`usageSnapshot`, and BroadcastChannel.
- New `lib/mediaLoading/cache/usageFormat.ts` and `hooks/useMediaCacheUsage.ts`.
- `hooks/useMapClusters.ts`: rewrite on top of `mapTileCache`, with the same return shape.
- `api/map.ts`: `mapVersion?` on the response, `getVersion()`.
- `lib/queryKeys.ts`: replace `mapClusters` with `mapVersion`, and update
  `invalidateMediaConsumers`.
- `components/map/MapView.tsx`: 250 ms debounce, `zoomControl={false}` plus conditional
  `<ZoomControl>`, and a loading pill only while visible gaps are pending.
- New `hooks/useMobileLayout.ts`. `pages/Settings.tsx` (`MediaCacheSettings`).

Android (`src/android/app/src/main/java/io/github/yzard/momento/`)
- `core/cache/DiskMediaCache.kt`: replace the unit-only `LinkedHashMap` with one
  access-ordered map of `sealed interface CacheEntry { Unit; MapTile }`. Tiles are stored in
  `media-cache-v2/tiles/<key>.json` plus `.meta` (version, tileId, namespace), with recency from
  the mtime. Add `readMapTile`, `putMapTile`, `deleteMapTilesExcept`, the guard cap, counters,
  and `usage: StateFlow`.
- `core/cache/MediaCacheInterceptor.kt`: drop the map caching branch (see §5.2), and keep
  signalling a successful mutation.
- `core/cache/MediaCacheStore.kt`: `usage`, a `map-` aux prefix purge once on open.
- New `core/cache/CacheUsage.kt` and `CacheUsageFormat.kt`; new `feature/map/MapTileGrid.kt`
  (pure) and `feature/map/MapTileRepository.kt` (version policy, gap fetch, in-flight
  `Deferred`s, using `Dispatchers.IO` for disk as today).
- `core/network/LibraryApi.kt`: `mapVersion()`. `core/model/CollectionModels.kt`:
  `MapClustersResponse.mapVersion: String? = null`. `core/data/MomentoRepository.kt`.
- `feature/map/NativeMapScreen.kt`: use `MapTileRepository`, a 250 ms debounce, and remove the
  zoom buttons.
- `feature/settings/{MediaCacheSettingsSection,SettingsControlRow}.kt`.

iOS (`src/ios/`)
- `Core/Storage/MediaCache.swift`: map tiles in the same index and recency list (`tiles/`
  directory, `.atomic` writes with the existing file protection), counters, `usageUpdates()`,
  and `deleteMapTiles(except:)`.
- New `Core/Storage/CacheUsageFormat.swift`, `Feature/Map/MapTileGrid.swift`, and
  `Feature/Map/MapTileStore.swift` (version policy, gap fetch, `[String: Task]` dedupe).
- `Core/Model/CollectionModels.swift`: optional `mapVersion`.
- `Feature/Map/LibraryMapView.swift`: assemble from `MapTileStore` and add the 250 ms
  debounce. The controls are unchanged.
- `App/AppModel.swift` (`cacheUsage`), `Feature/Settings/SettingsView.swift`. Update
  `project.yml` only if the new test files need listing.

Docs
- `docs/architecture/map.md`: add a "Map version and client tile cache" section (§3.1 contract
  plus a one-paragraph client summary), and state that web mobile and native clients have no
  zoom buttons.
- `docs/client_media_cache_design.md`: addendum (§11 below).
- `docs/architecture/android-media-cache.md`: map tiles are first-class LRU entries,
  `MAP_FRESH_MILLIS` is removed, and the aux pool no longer holds `map/clusters`.
- `docs/ios-client.md`: map tile cache and the Settings usage line.
- No `AGENTS.md` change. The map row in its table already points at `map.md` through the
  architecture docs.

## 9. Test plan

Mandatory on every client: **(a)** map cache hits avoid cluster requests, **(b)** unified-budget
eviction across map tiles and media units, **(c)** the usage display, including after clear
and while usage changes.

Backend (`tests/backend/database/map/mod.rs`, `tests/backend/routes/map/mod.rs`; Rust
temporary fixtures)
1. `map/clusters` and `map/version` return the same `mapVersion` for one snapshot.
2. The version **does not change** after unrelated writes: an album rename, a metadata write
   on a non-geotagged item, or another user's import.
3. The version **changes** after each of: adding/removing access to a geotagged item, a GPS
   change, a `date_taken` change, a `content_hash`/`artifact_version` bump, and trash/restore.
4. Two users with different access get different versions, and a user without geotagged media
   gets a stable version.
5. The schema validation test stays green (no schema change). The existing cluster semantics
   tests stay green.

Web (vitest + `fake-indexeddb`; `tests/frontend/lib/map/`, `tests/frontend/lib/mediaLoading/cache/`,
`tests/frontend/components/map/`, `tests/frontend/pages/`)
1. `tileGrid.test.ts`: precision parity with the server table, including zoom 0–5 sharing; the
   antimeridian wrap; box grouping ≤ 16 tiles; a center on an edge lands in exactly one tile.
2. **(a)** `mapTileCache.test.ts`: after the first load, (i) a pan inside the loaded tiles,
   (ii) zoom out and back, and (iii) a remount with a fresh in-memory state all make the
   `fetch` stub see **0** `map/clusters` calls. A pan by one tile sends exactly one request
   whose bounds equal the new tile column. Empty tiles are cached.
3. Version: the same `map/version` result causes no cluster requests. A new version causes a
   refetch of the visible tiles only, and old-version tile records are deleted. A response
   with a newer `mapVersion` is stored under the newer version. Legacy mode treats tiles older
   than 10 minutes as missing.
4. **(b)** `mediaCache.test.ts` additions: with a small budget, interleaving unit commits and
   tile puts evicts strictly by shared recency (an old tile goes before a newer unit, and an
   old unit before a newer tile). Touching a tile protects it. The map-tile guard cap evicts
   tiles only. Unit eviction never touches tile records, and the reverse.
5. A marker thumbnail for a cached unit makes 0 fetches, and no second blob is stored for the
   same `(id, version, tiny)`.
6. **(c)** `Settings.test.tsx`: shows `0 MiB / 512 MiB` and "No cached items" when empty. After
   a unit commit and a tile put, without remounting, it shows the new bytes and
   `1 media · 1 map tiles`. After "Clear media cache" it is back to zero. A BroadcastChannel
   message from another tab triggers a refresh. `usageFormat.test.ts` covers the thresholds.
7. `MapView.test.tsx`: with `matchMedia` stubbed to mobile, no `.leaflet-control-zoom`; on
   desktop it is present; "Locate me" is present in both.

Android JVM (`./build_android_client.sh verify`; `tests/android/io/github/yzard/momento/…`)
1. `feature/map/MapTileGridTest.kt`: the same grid cases as web.
2. **(a)** `feature/map/MapTileRepositoryTest.kt` (fake `LibraryApi` counting calls, temporary
   cache directory): pan inside tiles, return to a zoom, and a new repository over the same
   directory make 0 `mapClusters` calls. An unchanged version makes 0 calls, a changed version
   refetches visible tiles only and purges the old ones. Offline serves cached tiles.
3. **(b)** `core/cache/MediaCacheTest.kt` additions: shared LRU across units and tiles, as on
   web. Recency survives a restart (mtime). The aux cap is unchanged and is no longer used by
   map data. The one-time `map-` aux purge.
4. `MediaCacheInterceptor` no longer caches or revalidates `map/clusters` (counting chain:
   every call proceeds; nothing is written to aux).
5. **(c)** `core/cache/CacheUsageTest.kt`: the `usage` StateFlow emits after a commit, a tile
   put, an eviction, and a resize, and emits zero right after `clear()`.
   `CacheUsageFormatTest.kt` covers the thresholds.
6. UI (`./build_android_client.sh instrumented-test`): the map screen has no nodes with
   content description "Zoom in"/"Zoom out", and "Locate me" exists. The Settings row text
   updates after `clear()`. This is instrumented because it needs Compose rendering.

iOS (XCTest; `tests/ios/Feature/Map/MapTileGridTests.swift`, `MapTileStoreTests.swift`,
`tests/ios/Core/Storage/MediaCacheTests.swift`, `CacheUsageFormatTests.swift`; `URLProtocol`
stub that counts requests)
- The same cases as Android 1, 2, 3, and 5, plus `AppModel.cacheUsage` reaching zero after
  `clear()`. Optional UI test: `app.buttons["Zoom in"]` does not exist and "Locate me" does.
- **These cannot be built or run on Linux.** They are written to spec and need a macOS Xcode
  run (the `docs/ios-client.md` verification flow) before release.

## 10. Risks and rollout

- **Rollout order.** Ship the backend first (an additive field and endpoint, verified by
  backend tests). Clients follow in any order. A new client against an old server uses legacy
  mode (§3.2). An old client against a new server is unaffected.
- **One-time map aux purge (accepted).** Android deletes its `map-` aux entries on first open.
  They were 30-second-fresh anyway, so the cost is one refetch of the visible tiles. Media
  units are not touched. The web needs no IDB version bump: tile records are new rows in
  `units`. iOS has no prior map cache.
- **Cache key changes.** Tile keys contain `mapVersion` and `MAP_CLUSTER_ALGORITHM`. Changing
  the server clustering requires bumping the constant, otherwise clients keep old tiles. A
  backend test pins the precision table, and its failure message names the constant.
- **Version scan cost.** After writes, the first map request per pooled connection scans the
  user's geotagged rows. During heavy import, map requests are rare because clients only
  check the version on triggers. The scan runs in the reader lane under existing scheduling.
- **Mid-import churn.** Each committed geotagged import changes the version. A map left open
  during a large import refetches visible tiles at most once per check (5 min, foreground, or
  a local mutation), not continuously.
- **Grid edge cases.** Polar latitudes and the antimeridian rely on the shared grid tests.
  Because a client dedupes by id and filters by exact viewport bounds, a double-assigned edge
  cluster cannot render twice.
- **Browser storage.** Same as the unit cache: a purge only causes misses. Multi-tab access
  works through the transactional totals and BroadcastChannel.
- **iOS is unverified on Linux.** Sources and tests are specified, but compilation, MapKit
  behavior, and XCTest need macOS before release.

## 11. Addendum to apply to `docs/client_media_cache_design.md`

Add after §4.5:

> **4.6 Map tiles (see `docs/map_cache_design.md`).** The cache is one LRU over two entry
> kinds: media units and map tiles. A map tile is keyed by
> `(namespace, mapVersion, precisionBits, x, y)`, holds only cluster data, and costs its
> serialized size plus 256 bytes. Map tiles never hold thumbnail bytes. Markers use the `tiny`
> and `thumbnail` reps of the representative's unit. `map/clusters` is no longer an aux or
> offline-snapshot path on Android. The aux `budget / 8` cap is unchanged for the remaining aux
> content. Total map-tile bytes are guarded at `budget / 4`. Settings show
> `used / limit` (IEC units) and `N media · M map tiles`, live, on every client.

In §4.4 change "offline JSON snapshots (timeline/album/…/map/capabilities)" to exclude
`map/clusters` (keep `map/media`). In §6.2 delete "including map generation invalidation and
`MAP_FRESH_MILLIS`".
