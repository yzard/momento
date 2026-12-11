# Progressive media loading implementation

The implementation is in the Momento working tree on branch `main` at `e215ae1`. The design document remains in `docs/`.

## Backend

The scheduler now admits generation requests from viewing sessions. A lease gives one metadata worker permission to process one requested item for a user. Each lane tries up to eight requests before it claims background work. Users take turns. Each user can hold four sessions, each with 64 pending items. Idle sessions expire after 120 seconds on registry access or maintenance.

The existing metadata worker claims jobs through the SQLite writer and creates artifacts through the existing CPU and file executors. Missing recorded image and video artifacts use the same repair operation. The repair query checks access, recorded paths, cleanup state and job status. A deleted item can serve its recorded preview through the trash endpoint.

Authenticated clients can begin and end sessions. A valid newer generation on an artifact GET also supersedes the previous generation. The server ignores malformed hints. An unavailable thumbnail returns HTTP 409 with a two-second retry interval. The capabilities response advertises `mediaLoadSessions` and the configured thumbnail size.

Cancellation frees the user slot immediately. A queued child releases its memory reservation. A dispatched child keeps its reservation until it exits. The worker then stops at the child boundary and rolls back unfinished file operations. The demand-release query restores the claim attempt and returns the job to the queue. A stale token cannot change the job. An administrator's cancellation takes precedence.

The global limit lives in `[media_process].user_generation_concurrency`. It defaults to two and must fall between one and the configured CPU worker count. The administrator can set or clear a user's override through `POST /api/v1/user/update-generation-concurrency`. The writer preserves the surrounding TOML and publishes the new configuration after atomic replacement. The next lease uses that snapshot. User deletion prunes the override. Startup logs stale keys.

## Clients

All three clients implement bounded priority queues, navigation cancellation, thumbnail retries, and thumbnail-first display for media grids. The viewer requests the focused image and its thumbnail together. It prefetches neighbor thumbnails in forward-first order and limits neighbor previews to images. Distance-two previews require an idle viewer and an unmetered connection.

Grid upgrades wait for visible thumbnails and a stationary tile. The client checks display size, network cost, and the eight-MiB response limit. Map markers use tiny thumbnails and request the normal thumbnail on selection. Face crops and place covers use one variant. The clients send session messages only when the server advertises support.

- Web fetches image bytes with abort signals and retains object URLs within separate thumbnail and preview budgets. It decodes a preview before the tile displays it.
- Android uses the session coroutine queue, Coil and the existing disk cache. It keeps up to 24 decoded neighbor thumbnails and limits grid preview downloads to one quarter of the disk budget.
- iOS uses a session actor, the existing media cache and cancellable URLSession requests. A separate viewer object owns prefetch tasks for the current selection.
- The three user administration screens expose the override and the option to restore the default.
- Each map requests one local fix on open. The map can show the device marker and accuracy even when a prior gesture prevents automatic centering. The locate control requests another fix. The normal map API continues to receive viewport queries. The clients do not add the device fix or its accuracy to a Momento API payload.

## Implementation choices

The registry derives the active count from its leases. Ordered session deques track recent use. The worker passes an optional target to the existing typed claim operation. The database selects a named query for either a requested item or background work.

Queued CPU messages hold a weak reference to their payload. Cancellation removes the work and returns its reservations immediately. The existing FIFO still carries an empty message until dequeue. It cannot start a child. This differs from physically removing the message from the channel.

The configuration types live in the existing `config/mod.rs`. User routes and metadata queries use resource directories with mirrored tests. The browser sends end messages with a keepalive fetch so page exit can deliver them. Its permissions policy permits same-origin geolocation.

The changes use the existing scheduler, metadata pipeline, worker pools and database schema. Android remains at version `1.0.15`. The changes are uncommitted. The work involved no push or deployment.

## Validation

| Check | Result |
|---|---|
| Backend `cargo fmt --check` | Passed |
| Backend `cargo clippy --release --all-targets` | Passed with warnings |
| Backend `cargo test --release --all-targets` | 67 library tests and 638 integration tests passed |
| Web `pnpm lint` | Passed with one fast-refresh warning in `GlassSurface.tsx` |
| Web `pnpm exec tsc -b --pretty false` | Passed |
| Web `pnpm test` | 310 tests passed across 82 files |
| Web production bundle | Vite built the bundle in a disposable directory under `build/tmp/` |
| `git diff --check` | Passed |
| Android and iOS source inspection | Kotlin and Swift syntax parsing found no new diagnostics against HEAD. XML and plist parsing passed. |

The worker tests use a disposable SQLite database and the existing executor. They exercise concurrent claims across two users, priority over lower identifiers, quota waits, rollback and restoration of attempt counts. A test drops a real CPU submission before dispatch. Another uses a controlled input pipe to keep ImageMagick running until the test releases it.

Android JVM and instrumented tests were added. The caller reserved Android verification. iOS unit test sources are present in the existing test target. This Linux host did not compile or run either native client. Native type checking, device permissions, and on-device rendering remain unverified.

## File inventory

Paths are relative to the repository root. A means added, M means modified and D means removed. Moves list both paths.

### Documentation

- M  `docs/architecture/android-media-cache.md`
- M  `docs/architecture/configuration.md`
- M  `docs/architecture/execution.md`
- M  `docs/architecture/map.md`
- M  `docs/architecture/media-pipeline.md`
- Design supplied  `docs/progressive_loading_design.md`

### Backend

- M  `src/backend/app.rs`
- M  `src/backend/config/default.toml`
- M  `src/backend/config/defaults.rs`
- M  `src/backend/config/mod.rs`
- M  `src/backend/database/operations/mod.rs`
- A  `src/backend/database/queries/metadata_jobs/mod.rs`
- M  `src/backend/database/queries/mod.rs`
- M  `src/backend/error.rs`
- M  `src/backend/executor/control_json/mod.rs`
- M  `src/backend/executor/cpu.rs`
- M  `src/backend/executor/process.rs`
- M  `src/backend/executor/sqlite.rs`
- M  `src/backend/lib.rs`
- M  `src/backend/main.rs`
- A  `src/backend/models/media_load/mod.rs`
- M  `src/backend/models/mod.rs`
- M  `src/backend/models/user.rs`
- M  `src/backend/processor/face_detection/mod.rs`
- M  `src/backend/processor/media_processor.rs`
- M  `src/backend/processor/metadata/generation.rs`
- M  `src/backend/processor/metadata/mod.rs`
- M  `src/backend/processor/metadata/video_preview.rs`
- M  `src/backend/processor/metadata_worker.rs`
- M  `src/backend/processor/thumbnails.rs`
- M  `src/backend/routes/client/mod.rs`
- M  `src/backend/routes/control_json.rs`
- M  `src/backend/routes/media/mod.rs`
- A  `src/backend/routes/media_load/hint.rs`
- A  `src/backend/routes/media_load/mod.rs`
- M  `src/backend/routes/mod.rs`
- M  `src/backend/routes/trash/mod.rs`
- D  `src/backend/routes/users.rs`
- A  `src/backend/routes/users/mod.rs`
- A  `src/backend/runtime/control/media_demand.rs`
- M  `src/backend/runtime/control/mod.rs`
- M  `src/backend/runtime/mod.rs`

### Web

- M  `src/frontend/App.tsx`
- M  `src/frontend/api/admin.ts`
- M  `src/frontend/api/auth.ts`
- M  `src/frontend/api/media/index.ts`
- M  `src/frontend/api/trash/index.ts`
- M  `src/frontend/components/admin/UserManagement.tsx`
- M  `src/frontend/components/map/ClusterMarker.tsx`
- M  `src/frontend/components/map/MapClusterMarkers.tsx`
- M  `src/frontend/components/map/MapView.tsx`
- M  `src/frontend/components/ui/CollectionCard.tsx`
- M  `src/frontend/components/ui/MediaTile.tsx`
- M  `src/frontend/components/viewer/Lightbox.tsx`
- M  `src/frontend/components/viewer/ThumbnailStrip.tsx`
- M  `src/frontend/context/AuthContext.tsx`
- A  `src/frontend/hooks/useCurrentLocation.ts`
- D  `src/frontend/hooks/useLazyImage.ts`
- A  `src/frontend/hooks/useProgressiveImage.ts`
- A  `src/frontend/hooks/useScheduledAsset.ts`
- A  `src/frontend/lib/mediaLoading/loadScheduler.ts`
- A  `src/frontend/lib/mediaLoading/loadSession.ts`
- A  `src/frontend/lib/mediaLoading/objectUrlCache.ts`
- A  `src/frontend/lib/mediaLoading/upgradePolicy.ts`
- A  `src/frontend/lib/mediaLoading/viewerLoadPlan.ts`
- M  `src/frontend/pages/Albums.tsx`
- M  `src/frontend/pages/Places.tsx`
- M  `src/frontend/pages/Timeline.tsx`
- D  `src/frontend/utils/assetUrlLoader.ts`

### Android

- M  `src/android/app/build.gradle.kts`
- M  `src/android/app/src/main/AndroidManifest.xml`
- M  `src/android/app/src/main/java/io/github/yzard/momento/app/MainActivity.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/cache/MediaCacheInterceptor.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/data/AdministrationRepository.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/data/MomentoRepository.kt`
- A  `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaLoadHeadersInterceptor.kt`
- A  `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaLoadSession.kt`
- A  `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/MediaPrefetcher.kt`
- A  `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/UpgradePolicy.kt`
- A  `src/android/app/src/main/java/io/github/yzard/momento/core/media/loading/ViewerLoadPlan.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/model/CapabilityBackupModels.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/model/Models.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/network/AdministrationApi.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/network/LibraryApi.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/network/NetworkClient.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/core/ui/MomentoAsyncImage.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/feature/admin/AdminUsersSection.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/feature/albums/AlbumsScreen.kt`
- A  `src/android/app/src/main/java/io/github/yzard/momento/feature/map/CurrentLocation.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/feature/map/NativeMapScreen.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/feature/media/MediaComponents.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/feature/timeline/TimelineScreen.kt`
- M  `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt`
- M  `src/android/gradle/libs.versions.toml`

### iOS

- M  `src/ios/App/MainShell.swift`
- M  `src/ios/App/MomentoApp.swift`
- M  `src/ios/Core/Model/AdminModels.swift`
- M  `src/ios/Core/Model/CapabilityBackupModels.swift`
- M  `src/ios/Core/Model/Models.swift`
- M  `src/ios/Core/Network/APIClient.swift`
- A  `src/ios/Core/Network/MediaLoadSession.swift`
- M  `src/ios/Core/Storage/MediaCache.swift`
- M  `src/ios/Feature/Admin/AdminView.swift`
- M  `src/ios/Feature/Library/CollectionCards.swift`
- M  `src/ios/Feature/Library/CollectionDetail.swift`
- M  `src/ios/Feature/Library/CollectionsView.swift`
- M  `src/ios/Feature/Library/MediaGrid.swift`
- M  `src/ios/Feature/Library/TimelineView.swift`
- A  `src/ios/Feature/Map/CurrentLocationProvider.swift`
- M  `src/ios/Feature/Map/LibraryMapView.swift`
- M  `src/ios/Feature/Viewer/MediaViewer.swift`
- A  `src/ios/Feature/Viewer/ViewerLoadPlan.swift`
- A  `src/ios/Feature/Viewer/ViewerPrefetcher.swift`
- M  `src/ios/Resources/Info.plist`

### Backend tests

- M  `tests/backend/app.rs`
- M  `tests/backend/config/mod.rs`
- A  `tests/backend/executor/cpu.rs`
- M  `tests/backend/io/journal.rs`
- M  `tests/backend/io/recovery.rs`
- M  `tests/backend/processor/ai.rs`
- M  `tests/backend/processor/media_processor.rs`
- M  `tests/backend/processor/metadata/mod.rs`
- M  `tests/backend/processor/metadata_worker.rs`
- M  `tests/backend/processor/thumbnails.rs`
- M  `tests/backend/routes/media/mod.rs`
- A  `tests/backend/routes/media_load/mod.rs`
- M  `tests/backend/routes/metadata.rs`
- M  `tests/backend/routes/mod.rs`
- D  `tests/backend/routes/users.rs`
- A  `tests/backend/routes/users/mod.rs`
- M  `tests/backend/runtime/bootstrap.rs`
- A  `tests/backend/runtime/control/media_demand.rs`
- A  `tests/backend/runtime/media_demand_fixture.rs`
- M  `tests/backend/runtime/scheduler.rs`

### Web tests

- M  `tests/frontend/components/admin/UserManagement.test.tsx`
- M  `tests/frontend/components/albums/AlbumList.test.tsx`
- M  `tests/frontend/components/albums/AlbumView.test.tsx`
- M  `tests/frontend/components/map/MapClusterMarkers.test.tsx`
- M  `tests/frontend/components/map/MapView.test.tsx`
- M  `tests/frontend/components/timeline/PhotoGrid.test.tsx`
- M  `tests/frontend/components/ui/CollectionCard.test.tsx`
- M  `tests/frontend/components/ui/MediaTile.test.tsx`
- M  `tests/frontend/components/viewer/Lightbox.test.tsx`
- M  `tests/frontend/components/viewer/ThumbnailStrip.test.tsx`
- A  `tests/frontend/hooks/useCurrentLocation.test.ts`
- D  `tests/frontend/hooks/useLazyImage.test.tsx`
- A  `tests/frontend/hooks/useProgressiveImage.test.tsx`
- A  `tests/frontend/lib/mediaLoading/browserFixture.ts`
- A  `tests/frontend/lib/mediaLoading/loadScheduler.test.ts`
- A  `tests/frontend/lib/mediaLoading/objectUrlCache.test.ts`
- A  `tests/frontend/lib/mediaLoading/viewerLoadPlan.test.ts`
- M  `tests/frontend/pages/Deduplicate.test.tsx`
- M  `tests/frontend/pages/Places.test.tsx`
- M  `tests/frontend/pages/Trash.test.tsx`
- D  `tests/frontend/utils/assetUrlLoader.test.ts`

### Android tests

- M  `tests/android/instrumented/io/github/yzard/momento/core/ui/MomentoAsyncImageInstrumentedTest.kt`
- M  `tests/android/instrumented/io/github/yzard/momento/feature/admin/AdminSectionInstrumentedTest.kt`
- A  `tests/android/instrumented/io/github/yzard/momento/feature/map/MapLocationInstrumentedTest.kt`
- A  `tests/android/io/github/yzard/momento/core/media/loading/MediaLoadHeadersInterceptorTest.kt`
- A  `tests/android/io/github/yzard/momento/core/media/loading/MediaPrefetcherTest.kt`
- A  `tests/android/io/github/yzard/momento/core/media/loading/UpgradePolicyTest.kt`
- A  `tests/android/io/github/yzard/momento/core/media/loading/ViewerLoadPlanTest.kt`
- M  `tests/android/io/github/yzard/momento/feature/map/NativeMapScreenTest.kt`

### iOS tests

- M  `tests/ios/Core/Network/APIClientTests.swift`
- A  `tests/ios/Feature/Map/CurrentLocationProviderTests.swift`
- A  `tests/ios/Feature/Viewer/ViewerLoadPlanTests.swift`
- A  `tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift`
