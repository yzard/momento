# Faces and places thumbnail cache and viewer placeholder

The changes implement t42u and t43u on Momento main at `c674c05`. They are in the working tree. The Android version is `1.0.18`.

## Thumbnail identity and access

Place list and detail responses include `coverMediaId` and `coverAssetVersion`. The list, detail, and thumbnail queries share one cover order over media visible to the caller. The version matches the media thumbnail version, including the artifact counter.

Face group list, detail, and merge responses include `representativeFaceId` and `representativeCropVersion`. Each detection in the detail response includes `cropVersion`. One helper computes the digest from the artifact version, face ID, crop path, and source content hash. A missing hash yields a null version.

The backend selects the representative for the requesting user. If that user cannot see the stored representative, the backend scores the visible candidates. Listing and thumbnail reads use the existing SQLite reader lane. The merge calculates the response inside its SQLite write transaction.

## Client cache

Place cards request the cover media's thumbnail. A place card and a timeline tile share one cache entry. Group avatars and detection cards request the same crop by detection ID. A changed version selects a new entry. The previous version ages out through normal eviction.

Media, face crops, and map tiles share a least-recently-used list. Face crops follow the same per-entry size limit as media. Settings shows `N media · M map tiles · K faces` and omits the face count when zero.

A thumbnail hit returns before the load session and sends zero requests. Misses use the existing visible-thumbnail queue. Leaving a page or scrolling away releases the request. Opening the Android viewer also releases crop requests from the face panel underneath it. A shared request can continue for another visible reader.

Missing versions use the legacy thumbnail endpoint and session memory. The clients use no timed revalidation for these images. Android clears its old auxiliary cache once and keeps offline JSON snapshots there. A successful mutation invalidates face listing snapshots while preserving the crop bytes. iOS removes its former auxiliary directory on open. The web client recounts old IndexedDB totals without a database version change.

## Viewer

Android fits a single box to the media dimensions and clips the thumbnail inside it. Both layers share zoom and pan. After the preview first draws, the thumbnail fades for 150 ms and leaves the composition. Reduced motion removes the thumbnail immediately. Grid tiles retain their crop behavior.

iOS fits and clips the thumbnail and preview in the same box, with a shared zoom and scroll position. The decoded preview replaces the thumbnail with a 150 ms transition. Reduced motion uses an immediate replacement.

The web lightbox keeps one image element. It swaps the source after the preview decodes. When media dimensions are missing, the clients wait for the preview's intrinsic dimensions to establish the image box.

## Verification

| Target | Command or evidence | Result |
| --- | --- | --- |
| Backend formatting | `cargo fmt --check` | Passed |
| Backend lint | `cargo clippy --release --all-targets` | Passed with warnings |
| Backend tests | `cargo test --release --all-targets` | 69 unit and 641 integration tests passed |
| Web lint | `pnpm lint` | Passed with one Fast Refresh warning in `GlassSurface.tsx` |
| Web types | `pnpm exec tsc -b --pretty false` | Passed |
| Web tests | `pnpm test` | 345 tests in 88 files passed |
| Android | JVM and Compose instrumented test sources | No build or test run, as requested |
| iOS | XCTest sources and viewer source review | No Xcode build or test run |

Backend tests compare the listed identities with the thumbnail bytes served to each user. They cover access changes, cover ranking, nullable state, fallback representatives, merge, rejection, and crop versions. The fresh-database tests exercised schema validation. The SQLite schema did not change.

Web tests use fake IndexedDB and count requests across revisits and version changes. They cover sharing between cards and details, old-key avoidance, cancellation, counters, legacy fallback, and the lightbox source swap. The lightbox test checks the rendered DOM. It does not measure screen pixels.

The native cache test sources cover disk reopen, request counts, version changes, old-manifest recency, counters, and legacy cache cleanup. The Android viewer test uses a square red thumbnail and a wide blue preview. It checks the letterbox pixels and the removal of the thumbnail node. Native compilation, rendering, and device behavior remain unverified.

Five listing queries per resource ran against a disposable copy of the playground database, with a page limit of 200. Median SQL time was 2.26 ms for 58 places and 1.16 ms for 125 face groups using stored representatives. These timings exclude HTTP and the Rust fallback for inaccessible representatives.

## Implementation details that differ from the plan

The repository requires resource directories for affected flat files. The face and place queries, place models and routes, frontend API modules, and mirrored tests use those directories. The place version test calls the existing `/api/v1/media/get-batch` endpoint. The approved design remains in `docs/faces_places_cache_design.md`. The changes add API fields and use the existing services and executors.

## Changed files

Paths below are relative to the repository root. Removed paths identify the old locations of moved files.

### Documentation

- `docs/architecture/android-media-cache.md`
- `docs/architecture/faces.md`
- `docs/architecture/places.md`
- `docs/client_media_cache_design.md`
- `docs/faces_places_cache_design.md` (added)
- `docs/ios-client.md`

### Backend

- `src/backend/database/operations/mod.rs`
- `src/backend/database/queries/face_rejections/mod.rs`
- `src/backend/database/queries/faces/mod.rs` (added)
- `src/backend/database/queries/mod.rs`
- `src/backend/database/queries/places/mod.rs` (added)
- `src/backend/executor/cpu.rs`
- `src/backend/executor/sqlite.rs`
- `src/backend/models/ai/mod.rs`
- `src/backend/models/places.rs` (removed)
- `src/backend/models/places/mod.rs` (added)
- `src/backend/processor/face_detection/mod.rs`
- `src/backend/processor/face_detection/rejections.rs`
- `src/backend/routes/faces/mod.rs`
- `src/backend/routes/places.rs` (removed)
- `src/backend/routes/places/mod.rs` (added)

### Web

- `src/frontend/api/faces.ts` (removed)
- `src/frontend/api/faces/index.ts` (added)
- `src/frontend/api/places.ts` (removed)
- `src/frontend/api/places/index.ts` (added)
- `src/frontend/components/faces/FaceCropImage.tsx` (added)
- `src/frontend/components/map/ClusterMarker.tsx`
- `src/frontend/components/ui/CollectionCard.tsx`
- `src/frontend/components/ui/MediaTile.tsx`
- `src/frontend/components/viewer/Lightbox.tsx`
- `src/frontend/components/viewer/ThumbnailStrip.tsx`
- `src/frontend/hooks/useInViewport.ts` (added)
- `src/frontend/hooks/useProgressiveImage.ts`
- `src/frontend/hooks/useScheduledAsset.ts`
- `src/frontend/lib/mediaLoading/cache/idbUnitStore.ts`
- `src/frontend/lib/mediaLoading/cache/loadMediaAsset.ts`
- `src/frontend/lib/mediaLoading/cache/unitKey.ts`
- `src/frontend/lib/mediaLoading/cache/usageFormat.ts`
- `src/frontend/lib/mediaLoading/loadScheduler.ts`
- `src/frontend/pages/Places.tsx`
- `src/frontend/pages/faces/FaceGroupDetail.tsx`
- `src/frontend/pages/faces/FaceGroupList.tsx`

### Android

- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/AuxDiskCache.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/CacheUsage.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/CacheUsageFormat.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/DiskMediaCache.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaCacheInterceptor.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaUnitKey.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/data/MomentoRepository.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaLoadHeadersInterceptor.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/model/CollectionModels.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/network/LibraryApi.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/albums/AlbumsScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/faces/FacesScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/map/NativeMapScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/places/PlacesScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/MediaCacheSettingsSection.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt`

### iOS

- `src/ios/App/AppModel.swift`
- `src/ios/Core/Model/CollectionModels.swift`
- `src/ios/Core/Network/APIClient.swift`
- `src/ios/Core/Storage/CacheUsageFormat.swift`
- `src/ios/Core/Storage/MediaAssetRef.swift`
- `src/ios/Core/Storage/MediaCache.swift`
- `src/ios/Feature/Library/CollectionCards.swift`
- `src/ios/Feature/Library/CollectionDetail.swift`
- `src/ios/Feature/Library/CollectionsView.swift`
- `src/ios/Feature/Library/MediaGrid.swift`
- `src/ios/Feature/Map/LibraryMapView.swift`
- `src/ios/Feature/Viewer/MediaViewer.swift`

### Backend tests

- `tests/backend/processor/face_detection/mod.rs`
- `tests/backend/routes/faces/mod.rs`
- `tests/backend/routes/places.rs` (removed)
- `tests/backend/routes/places/mod.rs` (added)

### Web tests

- `tests/frontend/api/faces.test.ts` (removed)
- `tests/frontend/api/faces/index.test.ts` (added)
- `tests/frontend/api/places.test.ts` (removed)
- `tests/frontend/api/places/index.test.ts` (added)
- `tests/frontend/components/viewer/Lightbox.test.tsx`
- `tests/frontend/lib/mediaLoading/cache/loadMediaAsset.test.ts`
- `tests/frontend/lib/mediaLoading/cache/mediaCache.test.ts`
- `tests/frontend/lib/mediaLoading/cache/usageFormat.test.ts`
- `tests/frontend/pages/Faces.test.tsx`
- `tests/frontend/pages/Places.test.tsx`
- `tests/frontend/pages/Settings.test.tsx`

### Android tests

- `tests/android/instrumented/io/github/yzard/momento/core/ui/MomentoAsyncImageInstrumentedTest.kt`
- `tests/android/io/github/yzard/momento/core/cache/CacheUsageFormatTest.kt`
- `tests/android/io/github/yzard/momento/core/cache/CacheUsageTest.kt`
- `tests/android/io/github/yzard/momento/core/cache/MediaCacheTest.kt`
- `tests/android/io/github/yzard/momento/core/media/loading/MediaLoadHeadersInterceptorTest.kt`
- `tests/android/io/github/yzard/momento/feature/faces/FacesScreenTest.kt`
- `tests/android/io/github/yzard/momento/feature/places/PlacesScreenTest.kt`

### iOS tests

- `tests/ios/Core/Storage/CacheUsageFormatTests.swift`
- `tests/ios/Core/Storage/MediaCacheTests.swift`
