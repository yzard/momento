Design a pragmatic faces/places thumbnail cache plan for Momento. Write it to /home/zyin/dev/momento/docs/faces_places_cache_design.md. You may also specify a short addendum/update to docs/client_media_cache_design.md and the architecture docs (android-media-cache.md, ios-client.md), but the primary deliverable is docs/faces_places_cache_design.md. Do not implement code, do not commit, do not bump versions, and do not print secrets.

Repository: /home/zyin/dev/momento, branch main, HEAD c674c05 (unified media-unit LRU and map-tile cache already shipped).

## Product requirements (user, t42u)

"还要检查下faces的thumbnails有没有cache，places的thumbnails也是"

Apply to ALL clients: web, Android, and iOS.

Face thumbnails means person/group avatars and face crops in the Faces/People list and person/group detail. Place thumbnails means Places list/card covers and place-detail covers.

Goals after the fix:
- Cached in the SAME unified client LRU budget as media units (and map tiles), with ZERO network on a cache hit. No conditional revalidation on a hit.
- No frequent revalidation. Replace the 5-minute face/place revalidation with versioned keys. The server exposes a content-derived version per face/person/place grouping, e.g. a hash of the cover face/media id + crop + artifact version, so a changed grouping or cover yields a new key. No schema change if avoidable. Additive API fields; older clients keep working.
- Counted in the Settings usage display (bytes and item counts — say how face/place entries are counted; if a place cover reuses a media unit, do not double-count the bytes).
- Navigation cancellation applies (leave the page / scroll a card out of view / leave composition cancels in-flight work).
- If a face crop or place cover is the SAME artifact as a media unit's thumbnail, reuse that unit. Do not store a second copy of the same bytes.
- Hits bypass the progressive load session, same as media units. Misses may still go through the load session / scheduler if that is already how nearby media loads work; be consistent and say which.
- Keep `validate_database_schema` green: live schema must match schema.sql exactly. Prefer deriving versions from existing rows. Do not invent a new thread pool or violate docs/architecture/execution.md. Do not create a new service or edit Caddy.

## Audit findings (read and verify; do not treat as a substitute for opening the files)

A read-only audit of c674c05 found the current behavior is NOT equivalent to media-unit hits. Confirm and refine by reading the code.

### Endpoints and artifacts
- Face group avatar: `GET /api/v1/faces/groups/{id}/thumbnail` serves the representative face `crop_path` from `StorageRootId::Previews` (a face crop, not the media thumbnail). Query: `SELECT_VISIBLE_STORED_REPRESENTATIVE_CROP`.
- Face detection crop: `GET /api/v1/faces/detections/{faceId}/thumbnail` serves that detection's `crop_path` from Previews (`VISIBLE_CROP`).
- Place cover: `GET /api/v1/places/{placeId}/thumbnail` serves the chosen cover media's `thumbnail_path` from `StorageRootId::Thumbnails` (`SELECT_COVER`: best aesthetic/score, then date, then id). This IS the same file as that media item's thumbnail, but listings today do not return coverMediaId or assetVersion.
- All three use `serve_file` with `cache_control: "private"` (no max-age) and file-derived ETag / Last-Modified / 304 support.
- List/detail JSON: `FaceGroupResponse` is `{ faceGroupId, faceCount, mediaCount }` only. `PlaceSummary` is `{ placeId, city, state, country, mediaCount }` only. No version or cover-identity fields today.

### Web
- Face group cards (`FaceGroupList.tsx` `FaceGroupCard`): raw `CollectionCard` `coverUrl` = `/api/v1/faces/groups/{id}/thumbnail?revision=&retry=`. An `<img src>`. Not `useScheduledAsset`, not IndexedDB, not the load scheduler, no load-session headers. Relies only on the browser HTTP cache. `revision` query-busts after merge/reject.
- Face crops in list/detail: raw `<img src="/api/v1/faces/detections/{faceId}/thumbnail">`. Same: no app cache, no scheduler, no load session.
- Place cards (`Places.tsx` `PlaceCard`): `useScheduledAsset(path, 2, null, null, 'thumbnail')` after an IntersectionObserver sets `path` to `/api/v1/places/{id}/thumbnail`. Because `mediaId`/`assetVersion` are null, `loadMediaAsset` skips `mediaCache` / IndexedDB (`if (!unit) return scheduler.load(...)`). Memory-only (scheduler object-URL tier). Fetch uses `cache: 'default'` and DOES attach load-session headers. Leaving the viewport sets `path` to null and aborts/releases the asset, so a revisit typically fetches again (HTTP cache may 304, but it is still a network request).
- Settings usage does not include these (they are not IDB units or map tiles).

### Android
- UI loads via Retrofit: `faceThumbnail`, `faceCrop`, `placeCover` in `produceState` / `LaunchedEffect` (`FacesScreen.kt`, `PlacesScreen.kt`), then `MomentoAsyncImage` of the bytes.
- `MediaCacheInterceptor` matches `AUX_IMAGE_PATH` = `/api/v1/(faces/(groups|detections)/[^/]+/thumbnail|places/[^/]+/thumbnail)` and stores them in the aux disk pool (`media-cache-v2/aux`), capped at `budget/8`, shared with offline JSON.
- Keys are SHA-256 of namespace+method+url[+body]; face paths are prefixed `faces-`.
- Fresh for `AUX_FRESH_MILLIS = 5 minutes` with ZERO network. After 5 minutes, a conditional request (`If-None-Match` / `If-Modified-Since`) is always sent when online. 304 only refreshes `validatedAt`.
- Any successful non-read mutation increments `faceGeneration` and deletes all `faces-` aux keys (places keys are unprefixed and survive).
- These are NOT media units, do not use `assetVersion`, and do not go through `MediaLoadSession`.
- Aux bytes ARE included in the Settings usage total (from the map-cache work), but they are not first-class unit/tile items and can be evicted independently of the unified LRU recency list (aux has its own cap).
- Tests in `MediaCacheTest.kt` currently encode the 5-minute revalidation as intended behavior.

### iOS
- `RemoteImage` / `CollectionCover` call `MediaCache.auxiliary(path:)` for `places/{id}/thumbnail`, `faces/groups/{id}/thumbnail`, and `faces/detections/{id}/thumbnail`.
- Aux files under the cache `aux/` directory, also capped at `limit/8`. Fresh for 300 seconds with no network; then `If-None-Match` / `If-Modified-Since` via `refreshAuxiliary`.
- Revalidation IS wrapped in `api.loads.load` (priority 2), so a miss/revalidation participates in the load session. Hits inside 300s return immediately.
- Aux bytes are included in Settings usage; again not first-class LRU units.
- `.task` cancellation applies on view disappearance (`Task.checkCancellation`).

### What "already correct" would require (it does not hold)
Zero network on revisit after a hit, versioned keys instead of a 5-minute window, unified LRU (not aux 1/8), Settings counts, cancellation, and media-unit reuse for identical artifacts. All three clients fall short.

## Design constraints and preferences
- Prefer extending the existing client cache (web IndexedDB units store without an IDB version bump if possible, as map tiles did; Android/iOS first-class LRU entries or reuse of media units) over keeping face/place images in the aux 1/8 pool.
- Place covers should reuse the media unit keyed by cover media id + assetVersion when that is the same thumbnail artifact. Listings must then expose those fields (additive).
- Face crops are a different artifact (Preview crop files). They need their own versioned cache entries (or a small dedicated entry type in the same LRU). A version should change when the representative face, crop path/bytes, or grouping would change the served image — not on unrelated writes. A content-derived opaque digest (similar to `mapVersion` / `assetVersion`) on the list/get payloads is the preferred approach. You may also serve the version as a response header on the thumbnail GET if useful, but clients should be able to key the cache from the listing without a probe request.
- Drop `AUX_FRESH_MILLIS` / the 300s window for these images once versioned keys exist. Older servers without the new fields: specify a conservative fallback (do not keep chatting every 5 minutes if you can do better; say what you chose).
- Do not bump `src/android/version.txt` in the design work.
- Linux cannot build or run iOS tests; still design iOS sources and tests.
- Keep the design practical and concise.

## Deliverable

Write a concise design in English at docs/faces_places_cache_design.md covering:

- Goals and non-goals
- Current behavior (short, per client) and why it fails
- Version model (backend + client): what is hashed, where it is exposed, when it changes, no schema change
- How face crops and place covers join the unified LRU; reuse of media units for place covers; eviction and Settings accounting
- Load-session / cancellation behavior
- File-level implementation plan (backend, web, Android, iOS, docs)
- Test plan: mandatory tests for (a) cache hits make no requests on revisit, (b) a version change refetches and the old key is no longer used. Cover web, Android JVM, iOS sources; backend tests for the version field. Note what cannot run on Linux.
- Risks / rollout (older servers, aux migration / one-time purge of old face/place aux entries, iOS unverified on Linux)

Then stop. Do not start coding.
