Design a pragmatic progressive media-loading, map-location, and per-user parallel cache-generation plan for Momento. Write it to /home/zyin/dev/momento/docs/progressive_loading_design.md. Do not implement code, do not commit, do not bump versions, and do not print secrets.

Repository: /home/zyin/dev/momento, branch main, HEAD e215ae1.

## Product requirements (user)

1. Cache loading on every page of the Android, web, and other mobile clients: load the thumbnail first, then the large/full preview image. Both should be loaded (thumb first, then large). This applies to every page that shows media, not only the viewer.

2. When the user opens the media player/viewer on a specific item, first load the focused item, then its neighbors. Loading is async on the client. The backend also needs to serve/generate this work asynchronously.

3. If a mobile client navigates away before loading finishes and issues a new cache-loading request, the backend must cancel the previous in-flight work for that client/session and immediately run the new request. Cancellation must free that user's concurrency slots immediately.

4. When map view opens, annotate and focus the client's current location. Request location permission. If denied or unavailable, fail gracefully. Web uses navigator.geolocation. This must work on all mobile and web clients.

5. Thumbnail and full-size cache generation (and serving of generation work) on the backend must use real parallelism — a thread pool or process pool, not just a single asyncio/event-loop worker. Image decode/resize is CPU-bound. Note GIL implications and use processes or GIL-releasing libraries as appropriate. There must be a per-user concurrency limit: a global default from server config/env, plus a per-user override that admins can edit via the existing admin user settings (API + web admin UI). Add a DB column/migration only if needed, and keep it backward compatible. Add tests for the per-user limit and for cancellation.

## Important existing context — reuse it, do not invent a parallel pipeline or a new thread pool

- Momento API is Rust (Axum), not Python. llm-service is Python and is out of scope unless you discover it actually generates library thumbnails (it does not). There is no Python GIL in the API process. Do not propose a Python process pool for the API. State this clearly.
- Execution architecture (docs/architecture/execution.md) is strict: one scheduler thread, a network runtime, and three closed executor domains (`cpu_workers`, `storage_io_workers`, `sqlite_workers`). Business modules must not create their own OS threads, Tokio tasks, blocking pools, Rayon pools, or ad-hoc semaphore-based concurrency windows. CPU workers already own parsing, encoding, hashing, image work, and supervised child processes. ImageMagick is already used as a supervised child for decode/resize, with an async FIFO memory quota (docs/magick-memory-quota.md). Default `[thread_pool].cpu_workers` is 8. Real parallelism for generation should be expressed by submitting independent generation jobs through this existing CPU domain (and ImageMagick children), plus a *per-user* admission cap — not a new global pool.
- The per-user limit is an admission/fairness cap on how many cache-generation (and, if you include them, related CPU image) jobs one user may have in flight at once, so one user cannot fill all CPU workers. Global default from config/env (name it). Per-user override via admin: today `UpdateUser` only has role and is_active (`src/backend/database/operations/mod.rs`, `src/backend/routes/users.rs`, `src/frontend/components/admin/UserManagement.tsx`). A nullable integer column on `users` (NULL = use the global default) is an acceptable backward-compatible migration if you decide a column is needed. Existing rows and backups must keep working. Admin UI should allow clearing the override back to the default. Validate bounds (e.g. minimum 1, maximum not above configured cpu_workers, or another justified cap).
- Image variants already exist:
  - GET /api/v1/media/:id/thumbnail
  - GET /api/v1/media/:id/thumbnail/tiny
  - GET /api/v1/media/:id/preview  (published preview or original)
  - originals are a separate ticketed path and should stay that way
- If a thumbnail/preview is missing, the API can already return ThumbnailNotReady / missing-file and may queue a repair generation. See docs/architecture/media-pipeline.md and src/backend/routes/media/mod.rs, src/backend/processor/thumbnails.rs.
- Serving *already published* artifacts is File I/O work on the existing storage executor and can stay that way (already parallel across file workers). Concentrate new parallelism policy on generation/repair of missing thumbnails and previews.
- Web today: src/frontend/utils/assetUrlLoader.ts, hooks/useLazyImage.ts (intersection-observer, thumbnails only, no AbortController, no preview follow-up), viewer uses preview via useMediaStreamURL.ts.
- Android today: Coil + AuthenticatedMediaRepository + MediaCacheInterceptor (docs/architecture/android-media-cache.md). MomentoAsyncImage loads a single model, no explicit thumb-then-preview handshake. Coil's own disk cache is disabled in favor of the authenticated interceptor cache.
- iOS is a native SwiftUI client (src/ios), NOT React Native or Expo. Linux cannot build iOS; still include iOS in the design (URLSession cancellation, thumbnail then preview, map CLLocationManager) so an implementer can change the Swift sources. Tests can be written; they will not be executed on this host.
- Map clustering is already specified in docs/architecture/map.md. Current map views only mark media clusters, not the device location: src/frontend/components/map/MapView.tsx, src/android/.../NativeMapScreen.kt, src/ios/Feature/Map/LibraryMapView.swift. Web must use navigator.geolocation.
- Do not create a new deployable service. Do not edit Caddy.
- Keep the design practical. Avoid a grand unified job OS. A request/session generation id, client abort of HTTP fetches (AbortController / OkHttp+Coil cancel / URLSession cancel), and server-side cancellation of *queued or admitted but not yet finished generation/repair work for that client/session* is the intended shape. Be precise about what can actually be cancelled (queued generation vs. an already-running ImageMagick child vs. an already-streaming file read) and what happens to work already on disk. Cancellation must immediately free that user's concurrency slot and any magick-quota reservation still waiting; say what happens if the child has already been dispatched (see magick-memory-quota.md: once dispatched, the executor owns the reservation until the child exits — design around that honestly).
- Viewer neighbor prefetch should be bounded (e.g. ±1 or ±2), with a clear priority order: focused preview, focused thumbnail if needed, then neighbor thumbnails, then neighbor previews.
- Grid/timeline/album/faces/places/trash/map marker pages: visible thumbnails first (existing lazy/intersection behavior is fine), then upgrade visible tiles to preview/large when bandwidth/budget allows, without blowing the Android disk cache quota.
- Location: ask permission on map open, show a distinct current-location marker (not a media cluster), center/focus once on the fix (user can still pan), watch or one-shot is your choice but justify it, and degrade to the existing cluster viewport when permission is denied, unavailable, or times out. Never block the map on location. Do not send continuous location to the Momento API unless already required (it is not).
- Tests: backend unit/integration for cancellation, generation-id/session semantics, per-user concurrency limit (including that a cancelled job frees a slot for the next request, and that a user cannot exceed their cap while others can still proceed); web unit tests for thumb-then-preview, abort on unmount/navigation, viewer priority, and geolocation success/denied; Android JVM (and instrumented if appropriate) tests for the same; iOS test sketches/sources if they already have a test target; admin API/UI tests for the override. Mention what cannot be run on Linux.

## Deliverable

Write a concise design in English at docs/progressive_loading_design.md covering:

- Goals and non-goals
- Current behavior (short)
- Client loading model (web, Android, iOS), queues and priorities
- Viewer focus + neighbor policy
- Backend async serving/generation, including real parallelism on the existing CPU/ImageMagick workers and the per-user concurrency limit (config + admin override + migration if any)
- Cancellation protocol (client and server), including header/query names, failure/idempotency behavior, and immediate slot release
- Map current-location behavior
- File-level implementation plan
- Test plan
- Risks / rollout notes (including iOS unverified on Linux)

Then stop. Do not start coding.
