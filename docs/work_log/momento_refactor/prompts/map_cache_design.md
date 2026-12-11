Design a pragmatic map-cluster cache, mobile map chrome, and cache-usage display plan for Momento. Write it to /home/zyin/dev/momento/docs/map_cache_design.md. You may also specify a short addendum/update to docs/client_media_cache_design.md and the architecture docs, but the primary deliverable is docs/map_cache_design.md. Do not implement code, do not commit, do not bump versions, and do not print secrets.

Repository: /home/zyin/dev/momento, branch main, HEAD 30ca3d8 (versioned per-media client LRU cache is already shipped: docs/client_media_cache_design.md).

## Product requirements (user, t41u)

"还有map上不同zoom level的位置和thumbnails也应该cache，也受制于统一cache size limit。不能经常request，mobile client的map不需要zoom in/out 按钮因为可以用手势放大缩小。还有在settings里cache 用了多少应该显示下，不能只显示cache的limit"

Apply to ALL clients: web, Android, and iOS.

1. Map caching
   - Cache per-zoom-level marker/cluster location data AND map marker thumbnails.
   - Both count against the SAME unified client cache size limit, with LRU accounting consistent with the per-media unit design in docs/client_media_cache_design.md.
   - Map marker thumbnails must reuse the existing media units when they are the same artifact (tiny/thumbnail for the representative media id + assetVersion). Do not store a second copy of the same bytes.
   - Map *data* entries (cluster positions, counts, representative ids/versions) must be keyed so they do not need frequent requests, e.g. by zoom + tile/bbox quantization + a library version/etag from the server, so data refetches only when the library (map-relevant set) changes — not every 30 seconds, and not on every small pan.
   - Today Android caches `POST /api/v1/map/clusters` in the aux pool with `MAP_FRESH_MILLIS = 30_000` and then revalidates; that is too chatty. Web `useMapClusters` and iOS `LibraryMapView` refetch on viewport change with no persistent cache.
   - Avoid refetch on small pans and zooms: debounce viewport changes and request only missing tiles / zoom buckets. Quantize bounds (tile grid or geohash cells at the zoom's precision) so two slightly different viewports hit the same keys. Assemble the visible viewport from cached tiles plus fetches for gaps only.
   - Keep the existing server cluster semantics in docs/architecture/map.md (server clusters the user's full geotagged set; clients must not re-cluster a viewport subset). If you add a library version / ETag, prefer an additive response field and keep older clients working. Do not invent a new migration framework. `validate_database_schema` requires the live schema to match schema.sql exactly; only add a column if truly required and then update schema.sql. Prefer deriving a per-user map library version from existing data (or a cheap server-computed etag) that changes when geotagged membership, locations, or access would change cluster results — not on every unrelated write if you can do better than SQLite's connection-local data_version.
   - Reconcile with the previous aux-pool cap (budget/8 for offline JSON + face/place thumbs). Map cluster payloads must share the unified budget and must not be trapped in a tiny aux cap that forces frequent eviction and refetch. Say whether map data becomes a first-class LRU entry type alongside media units, and how eviction interacts with media units (one shared LRU over units + map tiles is acceptable; justify).

2. Remove zoom +/- buttons from the mobile map
   - Android: `NativeMapScreen.kt` already sets osmdroid `CustomZoomButtonsController.Visibility.NEVER`, but it still draws custom Zoom in / Zoom out Icon buttons (~lines 425–431). Remove those. Pinch/gesture zoom stays. Keep "Locate me".
   - iOS: do not add +/- buttons. Keep pinch. Keep the existing "Locate me" control. Do not remove MapCompass / scale unless they are literally zoom buttons.
   - Web: Leaflet `MapContainer` currently uses the default zoomControl (+/-). Hide it in the web *mobile* layout. Desktop web may keep the zoom control. Pinch/scroll zoom stays. Keep "Locate me".
   - Define how "mobile layout" is detected on web (e.g. existing breakpoint / coarse pointer / max-width) consistently with the app.

3. Settings must show current cache usage alongside the limit, on all clients
   - Format like "213 MB / 512 MB" (or MiB if that matches existing settings language — be consistent, and say which). Ideally also an item count (media units + map tiles, define what an "item" is).
   - Updated live as cache usage changes (not only on mount). Clearing the cache must immediately update the display to empty/zero.
   - Today: web Settings already shows a separate "X.X MiB used" line that is refreshed only on mount/resize/clear, not a combined used/limit string and not live. Android `MediaCacheSettingsSection` and iOS Settings only show the selected limit. Extend all three.
   - Reuse existing settings UI patterns.

## Important existing context

- Repo: Rust/Axum API, React/Vite/Leaflet web, Android Compose + osmdroid, native SwiftUI MapKit iOS (not RN/Expo). Linux cannot build or run iOS tests; still design and specify iOS sources + tests.
- Do not create a new deployable service. Do not edit Caddy. Do not invent a new OS thread pool or violate docs/architecture/execution.md.
- Cluster API: `POST /api/v1/map/clusters` with `{ bounds, zoom }` returns `{ clusters: [{ id, lat, lng, count, representativeId, representativeAssetVersion }], totalCount }`. `POST /api/v1/map/media` is for opening a cluster, not for painting the map.
- Progressive loading and per-media units from b263008 / 30ca3d8 stay in force: cache hits for thumbs are zero-network and bypass the load session.
- Do not break device-location behavior in docs/architecture/map.md.
- Keep the design practical. Prefer extending the existing client cache and a small additive API field over a new tile server.

## Deliverable

Write a concise design in English at docs/map_cache_design.md covering:

- Goals and non-goals
- Current behavior (short, per client) and why it fails
- Library version / etag model (backend + client)
- Tile/bucket quantization, debounce, and gap-only fetch
- How map data and map thumbnails join the unified LRU (reuse of media units; eviction)
- Mobile zoom-control removal (web/Android/iOS)
- Settings usage display (format, liveness, item count, clear)
- File-level implementation plan (backend if needed, web, Android, iOS, docs)
- Test plan: mandatory tests for (a) map cache hits avoiding cluster requests, (b) unified budget eviction (map tiles vs media units), (c) usage display including after clear and while usage changes. Web, Android JVM, iOS sources; backend tests if the etag/version is added. Note what cannot run on Linux.
- Risks / rollout notes (including iOS unverified on Linux, cache key migration / whether a one-time map-aux clear is acceptable, older servers without a version field)

Then stop. Do not start coding.
