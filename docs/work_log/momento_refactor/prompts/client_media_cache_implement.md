Implement the approved design in /home/zyin/dev/momento/docs/client_media_cache_design.md exactly and completely.

Repository: /home/zyin/dev/momento, branch main, HEAD 3b1c458 (working tree may already contain the new design doc only).

## Follow the design

Read the design first, then implement every section marked as implementation work: backend `assetVersion` on listings, web IndexedDB unit cache, Android unit LRU (no revalidation on hits), iOS MediaCache rewrite, load-session lazy open / cache-hit bypass, settings, docs, and the tests in §10.

Critical constraints (do not "simplify" these away):

- Cache hit = ZERO network: no If-None-Match / If-Modified-Since, no load-session begin/end, no scheduler enqueue. Hits bypass the progressive-loading queue. If every visible item is cached, the client must not open a load session or send any media-asset HTTP.
- Cache key is opaque `assetVersion` = `"{content_hash}.{artifact_version}"` as specified in §3.1. Keying is by media id + assetVersion (plus login namespace), not by URL. Trash thumbnail/preview fill the same unit.
- `assetVersion == null` items are never persisted to disk/IDB; memory-only for that session (§3.3).
- Store and evict as a unit: thumbnail + tiny + preview together. Partial units are allowed while loading. Eviction removes the whole unit, including in-flight writers and reservations, and bumps incarnation so a late complete cannot republish a lone file.
- LRU is over units. Recency is touched by any rep read/write. Per-unit cap is budget/8. Android/iOS aux pool is hard-capped at budget/8 and is never trimmed to make room for media. Face/place thumbnails stay in the aux pool with existing 5-minute revalidation (justified exception). Tiny map thumbs are a `tiny` rep of the same unit.
- Web uses IndexedDB (not a Service Worker). Add `fake-indexeddb` as a devDependency for tests. Keep the in-memory object-URL tier. Configurable limit in Settings, default 512 MiB, effective budget min(selected, 0.5 × storage estimate).
- Android: stop the 5-minute FRESH_MILLIS conditional revalidation for versioned media units. Keep login-session namespace, do-not-cache originals/APK/uploads/auth/mutations, and Coil disk/memory caches disabled. One-time delete of legacy `media-cache-v1` on first open is accepted.
- iOS: rewrite MediaCache to the unit model; write XCTest sources even though they cannot be run on Linux. One-time clear of legacy SHA256(path) files is accepted.
- Backend: no schema change, no new migration framework. Extend `media_response_columns!`, single `map_media_response`, delete `map_media_response_with_content_hash`. Every list query that uses the macro must LEFT JOIN media_metadata as specified. Add sibling version fields for trash, map cluster representatives, and album covers. Existing `validate_database_schema` must stay green.
- Keep `docs/client_media_cache_design.md` in the tree and update the architecture docs listed in §9.
- Do not bump `src/android/version.txt` (leave 1.0.16). Do not commit, push, or deploy. Do not print secrets, touch signing keys, edit Caddy, or create a new service.
- Do not invent a new OS thread pool or violate docs/architecture/execution.md.
- Do not run `./build_android_client.sh` (the caller will run Android verify later; concurrent Docker Android jobs conflict).

## Tests you should run

- Backend: from `src/backend`, with TMPDIR/TEMP/TMP under `/home/zyin/dev/momento/build/tmp`, run `cargo fmt --check && cargo clippy --release --all-targets && cargo test --release --all-targets` (no `-D warnings`). Fix failures you cause.
- Frontend: in `src/frontend`, `pnpm lint`, `pnpm exec tsc -b --pretty false`, and `pnpm test`. Fix failures you cause. You may run `pnpm build` if time allows.
- Mandatory tests: whole-unit LRU eviction and zero network on a cache hit, plus the other cases in §10, on each client (iOS tests compiled only as sources here).

## When finished

Write /home/zyin/momento_refactor/IMPLEMENTATION_CLIENT_MEDIA_CACHE.md describing what was implemented, files changed, any deliberate deviations from the design (there should be almost none), and which tests passed. Then exit.
