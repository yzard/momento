# Momento map cache implementation

The backend, web, Android, and iOS source changes implement the approved map cache design on `main` at `30ca3d8`.

## Backend

`POST /api/v1/map/version` returns the signed-in user's `mapVersion`. The clusters response includes the same field.

Both operations use the existing SQLite reader lane. The version scan and cluster query share the geotag visibility filter. The scan hashes the ordered rows with SHA-256, including the algorithm identifier. The version starts with `m1-` and contains the first 16 digest bytes as hexadecimal. Each indexed connection caches the result until its existing revision changes.

## Map behavior

All three clients use tiles of eight by eight cluster cells. Zoom levels zero through five share a grid. A camera change starts a 250 ms debounce. Clients request missing tiles in rectangles of up to 16 tiles and store empty results. They filter and deduplicate server clusters for the exact viewport. Marker images use the existing media representations.

On open, each client can show tiles for the stored version before the background version request finishes. A matching version keeps the tiles. A new version invalidates old tiles for the account and refreshes the visible gaps. Older servers use a ten-minute tile lifetime. Cached tiles remain available offline.

Android removes the two custom zoom buttons and keeps pinch zoom and Locate me. Web hides the Leaflet zoom buttons below the existing desktop breakpoint. iOS keeps the existing map controls.

## Storage and Settings

Media units and map tiles share a least-recently-used eviction order and a byte budget. Map tiles also have a cap of one quarter of that budget. Tiles store cluster data. The existing media cache stores the thumbnail bytes.

Web stores tiles in the existing IndexedDB `units` store. A memory hit checks that the key still exists in storage. This prevents a second tab from serving a deleted tile before its broadcast arrives.

Android moves clusters out of the auxiliary cache and deletes old auxiliary map entries on first use. The interceptor sends cluster requests directly to the server. Android and iOS include auxiliary bytes in the usage total.

Settings shows the enforced byte total, budget, media count, and tile count. Web uses subscriptions and BroadcastChannel. Android uses StateFlow. iOS uses AsyncStream. Clearing the cache publishes zero usage.

## Verification

| Component | Command or coverage | Result |
|---|---|---|
| Backend formatting | `cargo fmt --check` | Passed |
| Backend lint | `cargo clippy --release --all-targets` | Passed with warnings |
| Backend tests | `cargo test --release --all-targets` | 69 library and 640 integration tests passed, including schema validation |
| Web lint | `pnpm lint` | Passed with one Fast Refresh warning in the unchanged `GlassSurface.tsx` |
| Web types | `pnpm exec tsc -b --pretty false` | Passed |
| Web tests | `pnpm test` | 338 tests passed across 88 files |
| Android | JVM and instrumented test sources | No Android build or test run, as requested |
| iOS | XCTest sources and UI fixture | Compilation, MapKit behavior, and tests await macOS with Xcode |

Regression coverage includes cluster request counts on cache hits, eviction in both directions between tiles and media, and live usage before and after clear. Backend tests cover access changes, changes to geotagged media, unrelated writes, and agreement between the two endpoints. Web tests also cover cross-tab invalidation and older IndexedDB entries.

## Implementation choices

The Android repository tests count injected calls at the map API boundary. The application connects those calls to the real repository. The iOS tests count HTTP requests with URLProtocol.

The implementation keeps the database schema, IndexedDB version, backend executors, and Android version (`1.0.17`). The work remained in the working tree.

## Files

Paths below are relative to `/home/zyin/dev/momento`. The supplied design is included in the inventory.

### Documentation

- `docs/architecture/android-media-cache.md`
- `docs/architecture/map.md`
- `docs/client_media_cache_design.md`
- `docs/ios-client.md`
- `docs/map_cache_design.md`

### Backend

- `src/backend/database/map/mod.rs`
- `src/backend/database/operations/mod.rs`
- `src/backend/database/queries/map/mod.rs`
- `src/backend/executor/control_json/mod.rs`
- `src/backend/executor/sqlite.rs`
- `src/backend/models/map.rs`
- `src/backend/routes/map/mod.rs`
- `tests/backend/database/map/mod.rs`
- `tests/backend/routes/map/mod.rs`

### Web

- `src/frontend/api/map.ts`
- `src/frontend/components/admin/ImportPanel.tsx`
- `src/frontend/components/albums/AddToAlbumModal.tsx`
- `src/frontend/components/map/MapView.tsx`
- `src/frontend/hooks/useAlbums.ts`
- `src/frontend/hooks/useMapClusters.ts`
- `src/frontend/hooks/useMediaCacheUsage.ts`
- `src/frontend/hooks/useMobileLayout.ts`
- `src/frontend/lib/map/mapTileCache.ts`
- `src/frontend/lib/map/mapVersion.ts`
- `src/frontend/lib/map/tileGrid.ts`
- `src/frontend/lib/mediaLoading/cache/idbUnitStore.ts`
- `src/frontend/lib/mediaLoading/cache/unitKey.ts`
- `src/frontend/lib/mediaLoading/cache/usageFormat.ts`
- `src/frontend/lib/queryKeys.ts`
- `src/frontend/pages/Settings.tsx`
- `tests/frontend/api/map.test.ts`
- `tests/frontend/components/map/MapView.test.tsx`
- `tests/frontend/hooks/useMapClusters.test.tsx`
- `tests/frontend/lib/map/mapTileCache.test.ts`
- `tests/frontend/lib/map/tileGrid.test.ts`
- `tests/frontend/lib/mediaLoading/cache/loadMediaAsset.test.ts`
- `tests/frontend/lib/mediaLoading/cache/mediaCache.test.ts`
- `tests/frontend/lib/mediaLoading/cache/usageFormat.test.ts`
- `tests/frontend/lib/queryKeys.test.ts`
- `tests/frontend/pages/Settings.test.tsx`

### Android

- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/CacheUsage.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/CacheUsageFormat.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/DiskMediaCache.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaCacheInterceptor.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaCacheStore.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaUnitKey.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/data/MomentoRepository.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/model/CollectionModels.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/network/LibraryApi.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/network/NetworkClient.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/map/MapTileGrid.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/map/MapTileRepository.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/map/NativeMapScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/MediaCacheSettingsSection.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/SettingsControlRow.kt`
- `tests/android/instrumented/io/github/yzard/momento/feature/map/MapLocationInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/feature/settings/MediaCacheSettingsInstrumentedTest.kt`
- `tests/android/io/github/yzard/momento/core/cache/CacheUsageFormatTest.kt`
- `tests/android/io/github/yzard/momento/core/cache/CacheUsageTest.kt`
- `tests/android/io/github/yzard/momento/core/cache/MediaCacheTest.kt`
- `tests/android/io/github/yzard/momento/feature/map/MapTileGridTest.kt`
- `tests/android/io/github/yzard/momento/feature/map/MapTileRepositoryTest.kt`

### iOS

- `src/ios/App/AppModel.swift`
- `src/ios/Core/Model/CollectionModels.swift`
- `src/ios/Core/Network/APIClient.swift`
- `src/ios/Core/Storage/CacheUsageFormat.swift`
- `src/ios/Core/Storage/MediaCache.swift`
- `src/ios/Feature/Admin/AdminView.swift`
- `src/ios/Feature/Map/LibraryMapView.swift`
- `src/ios/Feature/Map/MapTileGrid.swift`
- `src/ios/Feature/Map/MapTileStore.swift`
- `src/ios/Feature/Settings/SettingsView.swift`
- `src/ios/Feature/Viewer/ViewerPrefetcher.swift`
- `tests/ios/Core/Storage/CacheUsageFormatTests.swift`
- `tests/ios/Core/Storage/MediaCacheTests.swift`
- `tests/ios/Feature/Map/MapTileGridTests.swift`
- `tests/ios/Feature/Map/MapTileStoreTests.swift`
- `tests/ios/UI/App/LaunchTests.swift`
- `tests/ios/UI/fixture_server.py`
