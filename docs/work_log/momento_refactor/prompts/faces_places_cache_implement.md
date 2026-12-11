Implement the approved design in /home/zyin/dev/momento/docs/faces_places_cache_design.md exactly and completely, including §11 (viewer placeholder leftover, t43u).

Repository: /home/zyin/dev/momento, branch main, HEAD c674c05 (working tree may already contain the new design doc only).

## Follow the design

Read the design first. Implement every section marked as implementation work:

1. Faces/places thumbnail cache (t42u, §§1–10): content-derived versions, unified LRU, zero network on a hit, no 5-minute/300s revalidation, Settings counts, navigation cancellation, place covers reuse media units, group avatars reuse the representative face-crop entry.

2. Viewer placeholder leftover (t43u, §11): in the media player, after the full image paints, blurry thumbnail strips must not remain visible above/below it. The placeholder must share the media metadata aspect-fit box, then be removed or fully hidden after a short crossfade (reduce-motion: hide immediately). Zoom/pan applies to both layers identically while the placeholder is visible. Check web and iOS as well as Android.

Critical constraints (do not "simplify" these away):

- No schema change. `validate_database_schema` stays green. Additive API fields only, as specified: `PlaceSummary.coverMediaId` / `coverAssetVersion`; `FaceDetectionResponse.cropVersion`; `FaceGroupResponse.representativeFaceId` / `representativeCropVersion`. Older clients ignore them.
- `cropVersion` and cover `assetVersion` formulas are exactly as in §3. One helper for `face_crop_version`. `COVER_ORDER` is shared so listing covers cannot drift from `/places/{id}/thumbnail`.
- Place covers load `/api/v1/media/{coverMediaId}/thumbnail` as the existing media unit. Group avatars load `/api/v1/faces/detections/{representativeFaceId}/thumbnail` as the face-crop entry. Do not store a second copy of the same bytes.
- Face-crop entries join the same LRU recency list as media units and map tiles, with the same per-entry cap. Settings secondary line: `N media · M map tiles · K faces` (`K faces` omitted when zero). Place covers count as media, never twice.
- Hits = zero network, no conditional revalidation, bypass the load session. Misses use the existing scheduler/session path. Navigation cancellation applies.
- Drop `AUX_FRESH_MILLIS` / the 300s window and the Android/iOS aux image path for these thumbnails. One-time Android `aux-images-v1` purge and iOS `aux/` removal as specified. Missing/old-server versions use session-memory-only fallback (§3.4), not a 5-minute revalidation.
- Viewer (§11): size a shared container from `Media.width`/`Media.height` (fallback: preview intrinsic size, never the thumbnail’s aspect). Hide the placeholder after the full image has painted, with a short crossfade. Do not regress grid `ContentScale.Crop` tiles. Web lightbox is a single `<img>` today; do not introduce a mismatched stacked placeholder. iOS should use the same aspect-fit box and hide/crossfade so a mismatched thumb cannot jump or peek.
- Keep `docs/faces_places_cache_design.md` in the tree and apply the doc updates in §9 (and a short viewer note if a relevant architecture paragraph already exists).
- Do not bump `src/android/version.txt` (leave 1.0.18). Do not commit, push, or deploy. Do not print secrets, touch signing keys, edit Caddy, or create a new service.
- Do not invent a new OS thread pool or violate docs/architecture/execution.md.
- Do not run `./build_android_client.sh`. Write instrumented UI tests as sources if useful, but do not run the instrumented suite.

## Tests you should run

- Backend: from `src/backend`, with TMPDIR/TEMP/TMP under `/home/zyin/dev/momento/build/tmp`, run `cargo fmt --check && cargo clippy --release --all-targets && cargo test --release --all-targets` (no `-D warnings`). Fix failures you cause.
- Frontend: in `src/frontend`, `pnpm lint`, `pnpm exec tsc -b --pretty false`, and `pnpm test`. Fix failures you cause. You may run `pnpm build` if time allows.
- Mandatory tests: (a) face/place cache hits make no requests on revisit, (b) a version change refetches and the old key is unused, (c) if feasible, the viewer placeholder is gone after the full image loads (mismatched thumbnail aspect must not peek). Web vitest, Android JVM sources/tests, iOS XCTest sources only here.

## When finished

Write /home/zyin/momento_refactor/IMPLEMENTATION_FACES_PLACES_CACHE.md describing what was implemented (including the t43u viewer fix), files changed, any deliberate deviations from the design (there should be almost none), and which tests passed. Then exit.
