Implement the approved design in /home/zyin/dev/momento/docs/map_cache_design.md exactly and completely.

Repository: /home/zyin/dev/momento, branch main, HEAD 30ca3d8 (working tree may already contain the new design doc only).

## Follow the design

Read the design first, then implement every section marked as implementation work: backend `mapVersion` and `POST /api/v1/map/version`, client tile grid + gap-only cluster fetch, unified LRU for map tiles and media units, thumbnail reuse of existing media units, removal of mobile zoom +/- buttons, live Settings usage display, docs listed in §8, and the tests in §9.

Critical constraints (do not "simplify" these away):

- `mapVersion` is content-derived as in §3.1 (`m1-` + hex of first 16 SHA-256 bytes, domain prefix `momento-map\n{MAP_CLUSTER_ALGORITHM}\n`). Share the geotag WHERE fragment with `build_clusters_query`. Cache versions on `IndexedConnection` with the existing revision check. Reader lane only. No schema change, no new executors, no new thread pool. `validate_database_schema` stays green.
- Additive API: `MapClustersResponse.mapVersion`, `POST /api/v1/map/version` returns `{ mapVersion }`. Older clients ignore the field.
- Tiles are 8×8 cluster cells at the cluster precision (not raw zoom). Zoom 0–5 share tiles. Debounce 250 ms. Request only missing tiles, grouped into boxes of at most 16, using the existing clusters API. Empty tiles are cached. Clients filter by exact viewport and never re-cluster.
- Map data is a first-class LRU entry type alongside media units, same recency list and unified budget. Tiles store no thumbnail bytes; markers reuse media-unit `tiny`/`thumbnail`. Android moves cluster data out of the aux pool and removes `MAP_FRESH_MILLIS` revalidation of `map/clusters`. Map-data guard cap is budget/4. Web map tiles live in the existing IDB `units` store (no IDB version bump).
- Version policy as in §3.2: render from cached tiles of `currentMapVersion` immediately (zero cluster requests on open if tiles exist); background `map/version`; adopt/purge on change; 10-minute fallback if the server omits `mapVersion`.
- Android: remove the custom Zoom in / Zoom out buttons. Keep pinch and "Locate me". Osmdroid built-in zoom buttons stay NEVER. iOS: no zoom buttons added. Web: hide Leaflet zoomControl in the mobile layout via `useMobileLayout` at the existing `md` breakpoint (max-width 767.98px); desktop may keep it. Keep "Locate me".
- Settings usage: `213 MiB / 512 MiB` (MiB/GiB to match existing limit labels) plus `N media · M map tiles`. Live updates (web subscribe + BroadcastChannel, Android StateFlow, iOS AsyncStream). Clear shows zero immediately. The byte total is the same figure the LRU enforces (including aux on Android/iOS).
- Keep `docs/map_cache_design.md` in the tree and apply the doc updates in §8 and the addendum in §11.
- Do not bump `src/android/version.txt` (leave 1.0.17). Do not commit, push, or deploy. Do not print secrets, touch signing keys, edit Caddy, or create a new service.
- Do not invent a new OS thread pool or violate docs/architecture/execution.md.
- Do not run `./build_android_client.sh` (the caller will run Android verify later; concurrent Docker Android jobs conflict). Write instrumented UI tests as sources if the design asks for them, but do not run the instrumented suite.

## Tests you should run

- Backend: from `src/backend`, with TMPDIR/TEMP/TMP under `/home/zyin/dev/momento/build/tmp`, run `cargo fmt --check && cargo clippy --release --all-targets && cargo test --release --all-targets` (no `-D warnings`). Fix failures you cause.
- Frontend: in `src/frontend`, `pnpm lint`, `pnpm exec tsc -b --pretty false`, and `pnpm test`. Fix failures you cause. You may run `pnpm build` if time allows.
- Mandatory tests: (a) map cache hits avoid cluster requests, (b) unified budget eviction of map tiles vs media units, (c) usage display after clear and when usage changes — on each client (iOS tests as sources only here).

## When finished

Write /home/zyin/momento_refactor/IMPLEMENTATION_MAP_CACHE.md describing what was implemented, files changed, any deliberate deviations from the design (there should be almost none), and which tests passed. Then exit.
