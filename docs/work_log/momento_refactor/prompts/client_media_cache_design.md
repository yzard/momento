Design a pragmatic client media cache plan for Momento. Write it to /home/zyin/dev/momento/docs/client_media_cache_design.md. Do not implement code, do not commit, do not bump versions, and do not print secrets.

Repository: /home/zyin/dev/momento, branch main, HEAD 3b1c458 (after progressive loading b263008 and a later dependency-audit fix).

## Product requirements (user, t40u)

"那个缓存缩略图和大图, 如果我们缓存已有的情况下, 应该不再给API提交申请而是直接显示出来, 然后缓存是用LRU, 缓存存放和删除都应该以单个媒体的缩略图和大图/视频为单位"

Apply to ALL clients: web, Android, and iOS.

1. On a client cache hit for a thumbnail or full image/preview (or cached video preview), display it directly from the local cache with ZERO network requests. That means:
   - no conditional revalidation request (no If-None-Match / If-Modified-Since / 304 dance)
   - no load-session / begin / end traffic for already-cached items
   - cache hits must bypass the progressive-loading request queue entirely (the queue and cancellation from b263008 still apply to cache misses)
   If every visible item is already cached, the client must not open a load session or send any media-asset HTTP.

2. Define how staleness is handled. Preferred approach: key the cache by media id + a content hash/version taken from listing/detail metadata, so a changed media item naturally gets a new key and is fetched once, without revalidation of the old key. Old keys become unused and are evicted by LRU. If listing endpoints do not already always include a usable version field, the design must say how to expose one consistently and backward-compatibly (MediaResponse already has optional `contentHash` / `content_hash`, but many list queries still use `map_media_response` without selecting the hash — only some paths use `map_media_response_with_content_hash`). Do not invent a new migration framework. `validate_database_schema` requires the live schema to match schema.sql exactly.

3. The client cache uses LRU eviction.

4. Store and evict at the unit of a single media item: that item's thumbnail + large/preview (or video preview) are accounted for and evicted together as one entry, so a thumbnail never survives without the rest of its unit (and vice versa: a lone preview must not remain after its thumbnail unit is evicted). A partially-filled unit is allowed while loading (e.g. thumbnail is cached, preview still in flight). Eviction must remove the whole unit, including any in-progress pieces and reservations. Tiny map thumbnails, if kept, must be specified as part of the same unit or as a justified exception.

5. Size budget is configurable with sensible defaults. Android already has Settings → Media cache at 256 MiB / 512 MiB (default) / 1 GiB / 2 GiB. iOS already has a cache MB setting used by `MediaCache`. Web currently has only in-memory object-URL budgets (48 MiB thumbs + 160 MiB previews) and no persistent store. Propose web persistence plus a configurable budget and a default; reuse existing settings UI patterns where they exist.

6. Web: IndexedDB / Cache Storage with an LRU index, or a Service Worker; choose pragmatically and justify. Remember authenticated media requires cookies/headers; a Service Worker must not leak tokens and must not break existing auth. The current web path uses blob object URLs from `LoadScheduler` / `objectUrlCache` and must not go back to `<img src={apiUrl}>` (browser HTTP cache would revalidate).

7. Android: replace or wrap the existing `MediaCacheInterceptor` / `DiskMediaCache` / Coil setup. Coil's own disk and memory caches are already disabled. Today's interceptor treats each URL as an independent entry, marks media fresh for only five minutes (`FRESH_MILLIS = 5 * 60 * 1000`), and then sends conditional revalidation. That violates requirement 1 for media thumbnails/previews. Keep the existing authenticated interceptor, login-session namespace, and "do not cache originals / APK / uploads / auth / mutating calls" policy unless you have a strong reason to change it. Offline JSON snapshots (timeline/album/etc.) may stay on the same disk budget but are not part of a media unit; say how eviction of media units interacts with those snapshots so one cannot starve the other unbounded.

8. iOS: the equivalent of the Android/web unit LRU, with cache-hit meaning zero URLSession traffic. Today `MediaCache.swift` already returns on-disk bytes without revalidation, but it keys only by SHA256(path) (no content hash) and evicts individual files, not media units.

9. Integrate with progressive loading already shipped in b263008 (`docs/progressive_loading_design.md`): thumb then preview, viewer focus+neighbors, load-session cancellation. Cache hits skip the scheduler/queue and never attach `Momento-Load-Session` / `Momento-Load-Generation` or call begin/end. Cache misses still go through the existing async load path.

10. Add unit tests for (a) LRU eviction of a whole media unit and (b) no network on a cache hit. These are mandatory. Also test: a changed content hash is a miss; a partial unit can be read for the parts that exist; evicting a partial unit deletes everything for that media; load-session is not started when all requested items hit; logout/session change cannot read another session's units.

## Important existing context

- Repo: Rust/Axum API, React/Vite web, Android Compose, native SwiftUI iOS (not RN/Expo). Linux cannot build or run iOS tests; still design and specify iOS sources + tests.
- Do not create a new deployable service. Do not edit Caddy. Do not invent a new OS thread pool or violate docs/architecture/execution.md.
- Image variants: GET /api/v1/media/:id/thumbnail, /thumbnail/tiny, /preview; originals stay ticketed and should remain uncached as today.
- Progressive client code: web `src/frontend/lib/mediaLoading/*`, `useProgressiveImage.ts`, `useScheduledAsset.ts`; Android `core/media/loading/*`, `core/cache/*`; iOS `MediaCache.swift`, `ViewerPrefetcher.swift`, `MediaLoadSession`.
- Android cache architecture: docs/architecture/android-media-cache.md. Update it (and any iOS/web cache docs) as part of the implementation plan.
- `contentHash` is already on the TypeScript `Media` type and on `MediaResponse`, but is often null because many SQL list mappings omit the column. Fixing that in list/detail APIs is in scope if needed, with tests, without a schema change unless a column is actually missing (it should already exist for backups).
- If `contentHash` is legitimately unknown (null) for an item, specify a safe fallback that still avoids silent stale display if possible, and does not fall back to unconditional revalidation of every tile on every visit.
- Cache identity must remain scoped by server URL + login session, as Android does today. Token refresh keeps the namespace; logout or a different login must not serve the previous user's media.
- Eviction accounting: the unit's size is the sum of stored representations. LRU recency is per unit (any read of thumbnail or preview touches the unit).
- Do not break video playback: uncached video may still stream with range requests; a fully cached video preview should play from the local unit without network. Interrupted/partial downloads must not be published as complete, consistent with the current Android interceptor.
- Keep the design practical. Prefer extending the existing disk caches and the web load scheduler over a brand-new cache OS.

## Deliverable

Write a concise design in English at docs/client_media_cache_design.md covering:

- Goals and non-goals
- Current behavior (short, per client) and why it fails the new rules
- Cache key and staleness model (including listing metadata / contentHash consistency)
- Unit layout, LRU, partial units, size budgets and settings
- Web storage choice and integration with LoadScheduler / object URLs
- Android interceptor / DiskMediaCache changes
- iOS MediaCache changes
- Interaction with load sessions, cancellation, and progressive priorities
- File-level implementation plan (web, Android, iOS, backend if listing hash is added, docs)
- Test plan (mandatory unit tests above; web, Android JVM, iOS sources; note what cannot run on Linux)
- Risks / rollout notes (including iOS unverified on Linux, cache migration from the old per-URL Android entries, and whether a one-time cache clear is acceptable)

Then stop. Do not start coding.
