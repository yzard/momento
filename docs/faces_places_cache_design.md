# Faces and places thumbnail cache

Status: implemented. Baseline: `main` at c674c05. That commit already ships the
unified media-unit LRU and the map-tile cache ([client media cache](client_media_cache_design.md),
[map cache](map_cache_design.md)).

Requirement (t42u): check that faces and places thumbnails are cached. This applies to web,
Android, and iOS.

## 1. Goals and non-goals

Goals:

- G1. Face avatars and crops, and place covers, live in the **same unified client LRU** as media
  units and map tiles. A hit sends **zero** network requests and no conditional revalidation.
- G2. **Versioned keys** replace the 5-minute (Android) and 300 s (iOS) freshness windows. The
  server derives each version from existing rows. The API change adds fields only. There is no
  schema change.
- G3. **No duplicate bytes.** A place cover *is* a media thumbnail, so it reuses that media unit.
  A group avatar *is* a face crop, so it reuses that face-crop entry.
- G4. Settings counts the entries: face crops get their own count, and place covers count as
  media items (never twice).
- G5. Navigation cancellation applies: leaving the page, scrolling a card out of view, or
  leaving the composition stops the work.
- G6. Hits bypass the progressive load session. Misses use the same scheduler, queue, and
  session path as nearby media loads on every client (§6).

Non-goals:

- No new endpoint, service, thread pool, executor, Caddy change, or IndexedDB version bump.
- No change to `serve_file` cache headers. They stay `private` with an ETag. Clients key from
  the listing, so the server does not need a version response header.
- No place-detail hero cover. No current client renders one: the web, Android, and iOS place
  detail screens show only the media grid, which already uses media units. If a hero cover is
  added later, it uses the same `coverMediaId`/`coverAssetVersion` unit.
- No offline pre-fetch of face crops or covers beyond what the user has viewed.

## 2. Current behavior and why it fails

Backend (verified):

| Image | Endpoint | Artifact | Query |
|---|---|---|---|
| Group avatar | `GET /api/v1/faces/groups/{id}/thumbnail` | representative face `crop_path`, `Previews` root | `visible_representative_crop` (`processor/face_detection/mod.rs`): `SELECT_VISIBLE_STORED_REPRESENTATIVE_CROP`, then a per-user fallback over `SELECT_VISIBLE_GROUP_REPRESENTATIVE_CANDIDATES` |
| Face crop | `GET /api/v1/faces/detections/{faceId}/thumbnail` | that face's `crop_path`, `Previews` | `face_rejections::VISIBLE_CROP` |
| Place cover | `GET /api/v1/places/{placeId}/thumbnail` | the cover media's `mm.thumbnail_path`, `Thumbnails` root, which is the same file as `/api/v1/media/{id}/thumbnail` | `places::select_cover_query()` |

All three use `cache_control: "private"` with a file ETag and `Last-Modified`. The payloads
carry no cover identity. `FaceGroupResponse` is `{faceGroupId, faceCount, mediaCount}`,
`FaceDetectionResponse` has no version, and `PlaceSummary` is
`{placeId, city, state, country, mediaCount}`.

| Client | Today | Failure against the goals |
|---|---|---|
| Web | Group cards and the merge picker use a raw `<img src=…/groups/{id}/thumbnail?revision=&retry=>`. Detection crops use a raw `<img>`. Place cards use `useScheduledAsset(path, 2, null, null)`, which has no unit, so they get the scheduler memory tier only. Scrolling a card out of view releases it. | The browser HTTP cache is the only cache, and it revalidates. The raw `<img>` tags skip the scheduler, session, and cancellation. Nothing is in IndexedDB, and Settings shows nothing. A place revisit fetches again. |
| Android | Retrofit `faceThumbnail`, `faceCrop`, and `placeCover` responses are stored in the aux pool (`budget/8`) by `MediaCacheInterceptor` `AUX_IMAGE_PATH`. Entries are fresh for `AUX_FRESH_MILLIS` (5 min), then sent as conditional requests. Any mutation drops the `faces-*` keys. | Revalidation every 5 minutes. Aux has its own LRU. These images are not units and do not use `MediaLoadSession` or the queue. Place covers duplicate media thumbnail bytes. |
| iOS | `MediaCache.auxiliary(path:)` keeps an `aux/` file per path (`limit/8`). The file is fresh for 300 s, then `refreshAuxiliary` sends a conditional request inside `api.loads.load`. | Revalidation every 300 s. These images are not first-class LRU entries. Place covers duplicate media thumbnail bytes. |

## 3. Version model

### 3.1 Place cover: reuse `assetVersion`

Add to `PlaceSummary` (used by `places/list` and `places/get`):

```text
coverMediaId: number | null
coverAssetVersion: string | null   // same formula as MediaResponse.assetVersion
```

`coverAssetVersion` is `m.content_hash || '.' || COALESCE(mm.artifact_version, 0)`, the
existing album/map expression. It changes only when the chosen cover media changes, or when that
media's thumbnail is regenerated. A new media item in the place, a later aesthetics score, or an
access change can move the cover. Each of these changes `coverMediaId`, and therefore the key.
Unrelated writes change nothing.

The place listing computes its cover through a window function over the existing `candidates`
CTE, following the album `thumbnail_rank` pattern (`queries/mod.rs` ~1892):

```sql
ROW_NUMBER() OVER (PARTITION BY city, state, country ORDER BY <COVER_ORDER>) AS cover_rank
... MAX(CASE WHEN cover_rank = 1 THEN id END), MAX(CASE WHEN cover_rank = 1 THEN asset_version END)
```

Extract `COVER_ORDER` (`has_aesthetics DESC, cover_score DESC, COALESCE(date_taken,'') DESC,
id ASC`) into one constant. `SELECT_COVER`, `SELECT_PAGE`, and `SELECT_SUMMARY` all use it, so
the listing and `/places/{id}/thumbnail` cannot drift apart. `candidates` gets `m.content_hash`
and `mm.artifact_version`. `PlaceRecord` and the CPU `build_place_summaries` pass the two fields
through.

The client loads `/api/v1/media/{coverMediaId}/thumbnail` as the `thumbnail` rep of unit
`(coverMediaId, coverAssetVersion)`. This is the same file, the same unit, and the same key that
a timeline tile of that media uses.

### 3.2 Face crop: `cropVersion`

Face rows are never edited in place. A detection rerun runs `DELETE_MEDIA_FACES` and inserts new
rows with new `AUTOINCREMENT` ids, so `(faceId, crop_path)` already identifies an immutable crop.
The version hashes that identity plus its source:

```text
cropVersion = base64url_nopad( SHA-256( "face-crop\n" + FACE_CROP_ARTIFACT_VERSION + "\n"
                                       + faceId + "\n" + crop_path + "\n" + media.content_hash ) )[..22]
```

`FACE_CROP_ARTIFACT_VERSION` is a Rust constant, starting at `1`. Bump it only if the crop
encoder changes and existing crops are regenerated in place. One helper,
`face_crop_version(face_id, crop_path, content_hash)`, sits next to `FaceDetectionResponse` in
`models/ai/mod.rs` and is the only implementation. It uses the `sha2` crate, which the backend
already depends on, and it runs inside the existing SQLite-executor row mapping, the same place
`asset_version` is built today. The digest is opaque: clients only compare it.

Additive fields:

- `FaceDetectionResponse.cropVersion: string` (in `faces/groups/get`).
  `face_rejections::VISIBLE_FACES` (mapped in `processor/face_detection/rejections.rs::visible_faces`) additionally selects `f.crop_path` and `m.content_hash`.
- `FaceGroupResponse.representativeFaceId: number | null` and
  `representativeCropVersion: string | null` (in `faces/groups/list`, `faces/groups/get`, and the
  `faces/groups/merge` response).

### 3.3 Group avatar = the representative's face crop

The group avatar key is the face-crop entry of `representativeFaceId`. Clients fetch it from
`/api/v1/faces/detections/{representativeFaceId}/thumbnail`, not the group endpoint. Reasons:

- Dedup. A group avatar and the same face in the detail selection panel are one entry.
- No key/bytes race. The group endpoint resolves the representative again at fetch time. If a
  regroup happened between the listing and the fetch, it would serve a different face's bytes
  under the old key. The detection endpoint for a fixed `faceId` serves only that immutable crop.
- The version changes exactly when the served image changes: a new representative (merge,
  reject, regrouping, or a new generation) gives a new `faceId`, and a re-detected crop gives a
  new `faceId` and path. Count-only changes, renames, album edits, or other groups do not
  change it.

The representative must equal what `GET /faces/groups/{id}/thumbnail` serves for that user:

- Refactor `visible_representative_crop` to return `Option<(face_id, crop_path, content_hash)>`.
  The group thumbnail route uses `.crop_path`.
- `LIST_GROUPS` and `SELECT_GROUP` add the stored-representative lookup as a correlated
  subquery. It is the same `COALESCE(active-generation representative,
  face_groups.representative_face_id)` that is visible through `media_access`, returning
  `id, crop_path, content_hash`.
- The rare null rows, where the stored representative is not visible to this user, call the
  existing Rust fallback (`SELECT_VISIBLE_GROUP_REPRESENTATIVE_CANDIDATES` +
  `select_representative`). It is bounded by the page limit (≤200). It needs `FaceGroupConfig`,
  so `FaceGroupsPageQuery` and `FaceGroupQuery` gain `config: FaceGroupConfig`, taken from the
  `ConfigManager` snapshot as the thumbnail route already does.
- The merge route runs this same helper inside the merge write transaction for the requesting
  admin (`RequireAdmin(user)`), and `MergeFaceGroupsOutcome::Merged` carries the result.

Everything stays in the existing SQLite reader lane (list/get) or writer lane (merge). No new
work item, thread, or pool. The schema does not change, so `validate_database_schema` stays
green.

### 3.4 Old server or missing version

A client detects support by field presence. On a field that is absent (old server) or null (for
example `content_hash` IS NULL), it uses a **session-memory-only** fallback through the existing
path:

- Web: `useScheduledAsset(path, 2, null, null)` uses the scheduler object-URL tier.
- Android: the `MediaPrefetcher` decoded LRU (the `unitKey == null` path).
- iOS: the `MediaAssetRef` with `assetVersion == nil` uses `memo` (`NSCache`).

The fallback path is the legacy group, detection, or place thumbnail endpoint. Nothing is
persisted, and there is no periodic revalidation: the client fetches at most once per item per
app session while memory holds the item. Merge and reject still bump the web `revision`, and
the Android `faceRevision` re-keys the memory entry. We prefer this over keeping the aux pool
for one release. It removes the aux code completely, and the monorepo ships server and clients
together, so old servers are transitional.

## 4. Entries in the unified LRU

| Image | Entry | Key domain | Count in Settings |
|---|---|---|---|
| Place cover | existing media unit `(coverMediaId, coverAssetVersion)`, rep `thumbnail` | `H(ns, mediaId, assetVersion)` (unchanged) | media item, never counted again |
| Face crop / group avatar | new **face-crop entry** `(faceId, cropVersion)` with one `thumbnail` rep | `H(ns, "face", faceId, cropVersion)` | face crops |

The literal `"face"` segment keeps face keys out of the media key space: media keys hash
`ns\n<digits>\n…`. A face-crop entry reuses the unit machinery: the same reps storage,
reservation/commit, incarnation, `budget/8` per-entry cap, recency, and namespace deletion. It
differs only in `kind` and in the id it carries. Its cost is the crop bytes plus the
per-entry metadata cost (web: the 256 B `overhead`; Android/iOS: the manifest size).

Eviction is one recency list over media units, face-crop entries, and map tiles. The map-tile
`budget/4` guard is unchanged. Face crops get no guard of their own: they are small (tens of KB)
and bounded by what the user has viewed. Old versions are never looked up again and age out
through LRU, so no explicit invalidation is needed. A 401/403/404/410 on a miss evicts the
entry, as it does for units.

Settings secondary line: `N media · M map tiles · K faces` (`K faces` is omitted when zero). One
face count is one cached `(faceId, cropVersion)`, however many cards show it. Usage bytes are
unchanged in meaning. Bytes and items both drop the aux contribution for these images.

Aux pools after the change:

- Android: aux keeps only offline JSON snapshots (`budget/8`).
- iOS: aux held only these images. Delete the `aux/` directory and its accounting.

## 5. Per-client changes

### 5.1 Web

- `cache/unitKey.ts`: add `FaceCropRef {faceId, cropVersion}` and `type AssetRef = MediaRef |
  FaceCropRef`. `unitIdentity(ns, ref)` returns `{kind: 'unit'|'faceCrop', unitKey,
  namespaceKey, mediaId? | faceId?, version}`, where the face key is
  `digest([ns,'face',faceId,cropVersion].join('\n'))`.
- `cache/idbUnitStore.ts`: `Unit.kind?: 'unit' | 'faceCrop'`. `Totals` gains `faceCrops`.
  `remove()`, `begin()`, `readTotals()`, and `publish()` branch on kind. The totals rebuild
  trigger in `readTotals` and `open()` changes from `units === undefined` to
  `faceCrops === undefined`, giving a one-time cursor recount with no IDB version bump (the
  map-tile precedent). `resize()` already applies the per-entry cap to non-tile entries.
- `cache/usageFormat.ts`: `CacheUsage.faceCrops`, with the secondary line from §4.
- `cache/loadMediaAsset.ts`: accept `ref: AssetRef | null`. The logic is unchanged: memory tier,
  then IDB, then `scheduler.load(url, …, {key, unit, rep:'thumbnail'})`. A targeted load already
  uses `cache:'no-store'`, so the browser HTTP cache keeps no second copy.
- `hooks/useScheduledAsset.ts`: take `ref: AssetRef | null` instead of `(mediaId,
  assetVersion)`. Update every caller (`MediaTile`, `ThumbnailStrip`, `Lightbox`,
  `ClusterMarker`, `useProgressiveImage`, `Places`).
- New `hooks/useInViewport.ts`, extracted from `PlaceCard`'s inline IntersectionObserver
  (`rootMargin: '400px'`). `PlaceCard` and the new face cards share it.
- `pages/Places.tsx` `PlaceCard`: once in view, set `path` to
  `/api/v1/media/{coverMediaId}/thumbnail` with ref `{mediaId: coverMediaId, assetVersion:
  coverAssetVersion}`. Use the legacy `placesApi.getCover` path only under §3.4. Remove the async
  `getCover` hop for the versioned case.
- `pages/faces/FaceGroupList.tsx` (cards and merge picker) and `FaceGroupDetail.tsx`: replace the
  raw `<img>` with one shared `components/faces/FaceCropImage.tsx`, built on `useInViewport` and
  `useScheduledAsset` with a `FaceCropRef`. The `?revision=` query busting goes away for the
  versioned case, because the list refetch after merge or reject delivers new
  `representativeFaceId`/`representativeCropVersion`. The `retry` state re-keys the effect only.
- `api/faces/index.ts`, `api/places/index.ts`: types gain the optional fields from §3.

### 5.2 Android

- `core/cache/MediaUnitKey.kt`: add `enum class CacheSubject { media, faceCrop }`. `MediaAssetRef`
  gains `subject` and a factory `MediaAssetRef.faceCrop(url, faceId, cropVersion)` (rep
  `thumbnail`). `unitKey()` hashes `"$ns\nface\n$id\n$version"` for face crops. `unitHeader`
  becomes `face:$id;$version` for face crops. Explicit callers are updated, and nothing gets a
  default-argument shim.
- `core/cache/MediaCacheInterceptor.kt`: add `FACE_CROP_PATH =
  /api/v1/faces/detections/([0-9]+)/thumbnail`. When the `face:` header matches, it is routed to
  `unitResponse` with `subject = faceCrop`. Delete `AUX_IMAGE_PATH`, `AUX_FRESH_MILLIS`,
  `faceGeneration`, the `faces-` prefix and `removePrefix` on mutation, and the image-specific
  conditional-request branch. Paths without a header (legacy) pass straight through.
- `core/cache/DiskMediaCache.kt`: `UnitRecord.subject`, persisted as `subject=faceCrop` in
  `unit.meta` (a missing property means `media`, which keeps every existing unit valid).
  `prepare(key, id, version, subject)`. Add a `faceCount` counter. `CacheUsage` gains
  `faceCrops`. A one-time marker `aux-images-v1` (the `map-tiles-v1` pattern) calls
  `aux.clear()` on first open. Place aux keys are unprefixed digests and cannot be selected, and
  clearing loses only refillable offline snapshots.
- `core/cache/CacheUsage.kt`, `CacheUsageFormat.kt`: add the face count to the line.
- `core/ui/MomentoAsyncImage.kt`: generalize `ScheduledThumbnail(ref: MediaAssetRef, …)` and
  update its callers. Place cards pass `MediaAssetRef(thumbnailUrl(coverMediaId), coverMediaId,
  coverAssetVersion, thumbnail)`. Face cards and crops pass `MediaAssetRef.faceCrop(...)`.
  `MediaPrefetcher.load` is unchanged: the decoded LRU, then the `readUnit` local check before
  the queue, then the queue.
- `feature/places/PlacesScreen.kt`, `feature/faces/FacesScreen.kt`: replace the `produceState`
  and `LaunchedEffect` byte fetches with `ScheduledThumbnail`. Legacy rows build a ref with a
  null version and the old endpoint URL. Delete `repository.placeCover`, `faceCrop`, and
  `faceThumbnail` and the matching `LibraryApi` methods once nothing calls them.
- `core/model/CollectionModels.kt`: add the nullable fields (`kotlinx.serialization` defaults
  `= null`). Update `docs/architecture/android-media-cache.md` (§9).
- Do not bump `src/android/version.txt` in this work.

### 5.3 iOS

- `Core/Storage/MediaAssetRef.swift`: add `enum Subject { case media, faceCrop }` and
  `init(faceCrop id: Int64, version: String?)` with path `faces/detections/{id}/thumbnail` and
  key `SHA256Key.value("\(ns)\nface\n\(id)\n\(v)")`. Add `init(legacyPath:)` with a nil version
  for the §3.4 memo fallback.
- `Core/Storage/MediaCache.swift`: `UnitRecord.subject` uses `decodeIfPresent`, defaulting to
  `.media`. `usage` counts face crops. Remove `AuxEntry`, `auxiliary(path:)`,
  `refreshAuxiliary`, `auxIndex`, and `auxBytes`. On open, delete the legacy `aux/` directory.
  `data(ref:)` is unchanged: a `cached()` hit, otherwise `api.loads.load`.
- `Core/Model/CollectionModels.swift`: add the optional fields.
- `Feature/Library/MediaGrid.swift` `RemoteImage`: `ref` becomes required, and the
  `auxiliary` branch goes away.
- `Feature/Library/CollectionsView.swift`: places use `CollectionCover(refs: [MediaAssetRef(coverMediaId,
  coverAssetVersion, .thumbnail)])`, and face groups use `refs: [MediaAssetRef(faceCrop:
  representativeFaceId, version: …)]`. `CollectionDetail.swift` detections use
  `RemoteImage(ref: .init(faceCrop: face.id, version: face.cropVersion))`.
- `Feature/Settings` and `CacheUsageFormat`: add the face count.

## 6. Load session and cancellation

All three clients treat these images exactly like media thumbnails:

- **Hit**, in memory or the persistent entry: returned before the scheduler or queue. No load
  header, no `media-load/*` call, no request. On the web it is the `tier.acquire` → `mediaCache.read`
  path in `loadMediaAsset`. On Android it is the `MediaPrefetcher.load` decoded/`readUnit` local
  path. On iOS it is `MediaCache.data` → `cached()`.
- **Miss**: priority 2 (visible thumbnail) through the existing scheduler. On the web,
  `scheduler.load` attaches `session.headers()`. On Android it is `MediaLoadQueue` plus
  `MediaLoadHeadersInterceptor`. On iOS it is `api.loads.load`. The first miss opens the session,
  as for media. This is a change on the web, where face `<img>` tags bypassed the scheduler, and
  on Android, where Retrofit calls bypassed the queue.
- **Cancellation**: Web: when a card leaves the viewport, `useInViewport` sets `path` to null,
  `useScheduledAsset` aborts, and the job is cancelled if no other listener needs it. Unmount
  and route generation changes (`scheduler.beginGeneration`) cancel too. Android: leaving the
  composition cancels the `LaunchedEffect`, and `MediaPrefetcher.cancelExcept` applies on
  navigation. iOS: `.task` cancellation and `Task.checkCancellation` in `fetch`. A cancelled
  miss aborts its writer, so no partial entry is published.

## 7. File-level plan

Backend (`src/backend/`):

- `database/queries/places/mod.rs`: `COVER_ORDER` const; `candidates` adds `content_hash` and
  `artifact_version`; a ranked cover in `SELECT_PAGE` and `SELECT_SUMMARY`.
- `database/queries/faces/mod.rs`: a representative subquery in `LIST_GROUPS` and
  `SELECT_GROUP`; crop/hash columns in `queries/face_rejections::VISIBLE_FACES` (+ `rejections.rs::visible_faces` mapping).
- `database/operations/mod.rs`: `PlaceRecord` cover fields; the representative fallback in
  `load_face_groups_page` and `load_face_group`; `FaceGroupsPageQuery` and `FaceGroupQuery`
  `config`.
- `processor/face_detection/mod.rs`: `visible_representative_crop` returns
  `(id, crop_path, content_hash)`; merge returns representative fields.
- `models/places/mod.rs`, `models/ai/mod.rs`: the new fields and `face_crop_version`.
- `executor/cpu.rs` (`build_place_summaries`), `executor/sqlite.rs` (outputs), `routes/faces/mod.rs`
  (thumbnail uses `.crop_path`; list/get pass `config`; merge maps the fields), `routes/places/mod.rs`
  (unchanged handlers).

Web (`src/frontend/`): files in §5.1.
Android (`src/android/app/src/main/java/io/github/yzard/momento/`): files in §5.2.
iOS (`src/ios/`): files in §5.3.
Docs: §9.

## 8. Test plan

Mandatory on every client: **(a)** a revisit after a hit makes zero requests, and **(b)** a
version change refetches once, and the old key is not read again.

Backend (`tests/backend/routes/faces/…`, `tests/backend/routes/places/mod.rs`; Rust fixtures through
`src/test_support/temporary.rs`):

- `places/list` and `places/get` return `coverMediaId` and `coverAssetVersion`. The version
  equals that media's `assetVersion` from `media/get-batch`. The bytes of `/media/{coverMediaId}/thumbnail`
  equal the bytes of `/places/{id}/thumbnail`.
- The cover changes, with a new id and version, when a higher-scoring media item or an
  aesthetics row is added, or when the cover media leaves `media_access`. It stays the same when
  an unrelated place or album changes. A null-`state` place works.
- `faces/groups/list`, `get`, and `merge` return `representativeFaceId` and
  `representativeCropVersion`. The version equals the detail `faces[].cropVersion` for that face.
  The detection crop bytes for `representativeFaceId` equal the group thumbnail bytes, both for
  the stored representative and for the per-user fallback (stored representative not visible).
- `cropVersion` is stable across unrelated writes. It changes after merge (when the
  representative changes), after rejecting the representative, and after re-detection (new ids).
- `validate_database_schema` passes on a fresh database. No schema diff.

Web (`tests/frontend/…`, Vitest with fake-indexeddb):

- `lib/mediaLoading/cache/mediaCache.test.ts`: face entry commit and read; the `faceCrops`
  total; `remove`, `clear`, and namespace clear decrement it; a saved totals record without
  `faceCrops` triggers a recount.
- `lib/mediaLoading/cache/loadMediaAsset.test.ts`: **(a)** a face ref is loaded, released, and
  `scheduler.clearMemory()` runs; then a second load makes no fetch (spy). **(b)** Loading
  `cropVersion` B after A fetches once, and `mediaCache.read` is never called with A's key
  afterwards.
- `pages/Places.test.tsx`: the card requests `/api/v1/media/{coverMediaId}/thumbnail`, never
  `/places/*/thumbnail`. Scrolling out and back in gives one total fetch. The place cover and a
  timeline tile for the same media share one unit (`mediaItems === 1`). A legacy payload falls
  back to the place endpoint with nothing persisted.
- `pages/Faces.test.tsx`: the group card fetches the detection crop of the representative.
  Revisit makes no fetch. After merge, the list refetch with a new representative fetches
  exactly one new crop. A detail crop of the representative face is a hit.
- The usage formatter and Settings tests show the face count.

Android JVM (`tests/android/io/github/yzard/momento/core/cache/MediaCacheTest.kt` and others;
MockWebServer):

- Replace the `AUX_FRESH_MILLIS` tests. **(a)** A face-crop unit served once, then the clock
  advanced by 30 days while online: `requestCount` does not change. **(b)** A new `cropVersion`
  makes exactly one request, and `readUnit` for the old key is not called by the new ref.
- The place cover ref and the timeline thumbnail ref give the same unit key, and one unit is
  counted.
- A successful mutation no longer removes face entries.
- `subject=faceCrop` survives `initialize()`. Old manifests load as media.
- The `aux-images-v1` marker clears aux once and never again.
- A face path without a header is not persisted.
- `CacheUsageTest`, `CacheUsageFormatTest`: face counts.
- `FacesScreenTest`, `PlacesScreenTest`: ref construction for the versioned and legacy cases.
- Run through `./build_android_client.sh verify`. Never use host Gradle.

iOS (`tests/ios/Core/Storage/MediaCacheTests.swift`, `CacheUsageFormatTests.swift`):

- **(a)** A face-crop ref through `data(ref:)`, then a second call: the stub protocol shows one
  request.
- **(b)** A version change makes one new request, and the old key is untouched.
- The place cover ref key equals the media thumbnail key.
- The legacy `aux/` directory is deleted on open, and usage excludes it.
- The usage line has the face count.
- Replace the `auxiliary` test (line ~175).
- **These cannot build or run on Linux.** Tests are written but not run until a macOS/Xcode
  run (record it in `docs/ios-client.md`).

## 9. Doc addenda (apply with the implementation)

- `docs/client_media_cache_design.md` §4.5: replace the "face crops and place covers stay in aux"
  exception with: "Superseded by [faces/places cache](faces_places_cache_design.md). Place covers
  are media units. Face crops are versioned face-crop entries in the same LRU. Neither uses aux."
  In §4.4, aux holds offline snapshots only, and there is no iOS aux. In §4.6, the Settings line
  includes faces.
- `docs/architecture/android-media-cache.md` "Auxiliary entries": drop the face/place and
  five-minute sentences. Add a "Face crops" paragraph (key, subject property, zero-network hit,
  one-time aux clear).
- `docs/ios-client.md` "Media cache": replace "Face and place thumbnails share a separate
  one-eighth pool with five-minute validation" with the face-crop entry and media-unit reuse
  text, and update the usage-line sentence.
- `docs/architecture/faces.md` and `places.md`: one line each on `representativeFaceId` /
  `cropVersion` and on `coverMediaId` / `coverAssetVersion` (the source of truth for the version).

## 10. Risks and rollout

- **Old server, new client:** the memory-only fallback (§3.4) gives correct images, no
  persistence, and no 5-minute chatter. **New server, old client:** ignores the extra fields and
  keeps today's behavior.
- **Listing cost:** the place window function reuses the `candidates` scan the `GROUP BY` already
  does. The face representative subquery is indexed per group. The Rust fallback runs only for
  invisible stored representatives, at most once per row on a page of ≤200. Benchmark the
  playground copy, never the live `playground/` data in place.
- **One-time purge:** Android clears aux once, losing offline JSON snapshots until the next online
  browse. iOS deletes `aux/`. Web had nothing to purge. The first visit after an upgrade
  re-fetches each face crop and cover once. Place covers may already be hits through existing
  media units.
- **Stale representative race:** this cannot poison the cache, because fetches use the
  immutable detection crop of the listed `faceId`. A deleted face returns 404, which evicts the
  entry and shows the placeholder until the list refetches.
- **iOS is not verified on Linux.** The Rust, web, and Android JVM checks are the gate, and iOS
  waits for an Xcode run.

## 11. Viewer placeholder leftover (t43u, same 1.0.19 release)

User: "在media player里我load出大图后上下有不清晰的图，似乎是没有load出大图之前的缩略不清晰的图"

Screenshot evidence (`/home/zyin/momento_refactor/viewer_blur_bug.jpg`): a portrait phone viewer with a sharp landscape full image letterboxed in the middle, and blurry, slightly offset/larger thumbnail strips visible above and below it. The system gesture bar is Android. Check web and iOS too, and fix any equivalent leftover or aspect jump.

### 11.1 Confirmed Android cause

`ProgressiveMomentoImage` (`core/ui/MomentoAsyncImage.kt`) stacks both layers in a `Box`:

- thumbnail: `SubcomposeAsyncImage(..., contentScale, Modifier.fillMaxSize())`
- preview: `AsyncImage(..., contentScale, Modifier.fillMaxSize())`

The viewer (`ViewerMedia` in `ViewerScreen.kt`) passes `ContentScale.Fit`. Both views fill the viewport, so Fit sizes each bitmap from its own intrinsic aspect. If the thumbnail’s aspect differs from the full image (cropped thumb, different generation size, orientation), the placeholder is taller or wider and peeks around the sharp preview. The thumbnail layer is never removed after the preview paints.

Zoom/pan already wraps the whole composable with `graphicsLayer(scale, translation)`, so both layers share the transform today. Keep a single shared parent transform while the placeholder is visible.

`Media` already has `width: Int?` and `height: Int?`. Grid tiles use `ContentScale.Crop` via `MediaThumbnail` and are not the reported bug; do not regress them.

### 11.2 Web and iOS today

- Web `LightboxStage` uses a single `<img src={previewUrl ?? thumbnailUrl} className="max-h-full max-w-full object-contain">`. There is no stacked leftover today. Do not introduce a mismatch if a progressive placeholder layer is added. If one is added, it must follow §11.3.
- iOS `MediaPage` uses a single `Image` (`image ?? thumbnail`) with `.resizable().scaledToFit()` in the viewport frame. No stacked leftover, but a thumbnail with a different aspect can jump when the preview arrives. Apply the same metadata aspect-fit box and a short crossfade/hide once the preview has painted.

### 11.3 Required fix

1. The placeholder must use exactly the same aspect-fit geometry as the full image. Size a shared container from the media’s real `width`/`height` metadata, centered in the viewport. Draw both the placeholder and the full image inside that container. Do not size from the thumbnail bitmap’s (possibly cropped) aspect. If metadata is missing, fall back to the preview’s intrinsic size once known, not the thumbnail’s.
2. Remove or fully hide the placeholder once the full image has painted, after a short crossfade. Respect reduce-motion: hide immediately, no fade.
3. While the placeholder is visible, zoom/pan must apply identically to both layers (one shared transform on a common parent is sufficient).

### 11.4 Tests and files

Add a feasible Compose and/or web test that the placeholder is gone after the full image loads (no thumbnail node, or alpha 0 / not composed, once the preview is set). Prefer an Android JVM test of `ProgressiveMomentoImage` with two fake bitmaps of mismatched aspect: after the preview is present and the crossfade completes, the thumbnail must not be visible outside the metadata aspect box and must then be removed. Web only if the lightbox gains a placeholder layer. iOS XCTest source if the hide path is testable.

Likely files: `MomentoAsyncImage.kt` / `ViewerScreen.kt` (Android), corresponding tests under `tests/android`; `Lightbox.tsx` or the iOS `MediaPage` only if they need the same geometry/hide treatment; short mention in client architecture docs if a viewer behavior paragraph already exists.

Implement this in the same change set as the faces/places cache work. Do not bump the Android version in the implementation pass (the caller will set 1.0.19).
