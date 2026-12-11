Implement the approved design in /home/zyin/dev/momento/docs/progressive_loading_design.md exactly and completely. Do not invent a parallel media pipeline, a new OS thread pool, a Rayon/Tokio blocking pool, or a users-table schema change.

Repository: /home/zyin/dev/momento, branch main, HEAD e215ae1 (working tree may already contain the new design doc only).

## Follow the design

Read the design first, then implement every section that is marked as implementation work: backend demand registry and admission, config + admin override (in config.toml, not SQLite), image artifact repair generalization, cancellation protocol, client progressive loading (web, Android, iOS), map current-location, tests, and the architecture doc updates listed in §8.

Critical constraints from the design (do not "simplify" these away):

- Momento API is Rust. Image work already runs on existing `cpu_workers` OS threads supervising ImageMagick/FFmpeg children. There is no Python GIL in the API. Do not add a new process pool or thread pool. Per-user concurrency is `MediaDemandRegistry` admission, owned by the scheduler, as specified in §5.3.
- Global default: `[media_process].user_generation_concurrency` (default 2, `1..=cpu_workers`). No new environment variable. Per-user overrides live in `[media_process.user_generation_concurrency_overrides]` and are edited via `POST /api/v1/user/update-generation-concurrency`, not `/user/update`. Do not add a database column or migration.
- Cancellation: headers `Momento-Load-Session` and `Momento-Load-Generation`; `POST /api/v1/media-load/begin` and `/end`; implicit begin on a newer GET generation. Cancelled work frees the user's admission slot immediately. Do not kill a dispatched ImageMagick child. Demand-released finish path as in §6.3.
- Clients: thumbnail first, then preview/large, with the upgrade policy and viewer priority order in §3–4. Abort prior generation fetches on navigation. Capability flag `mediaLoadSessions`.
- Map: one-shot location on open, distinct marker, center once unless the user already moved the map, graceful fallback. Web uses `navigator.geolocation`. Do not send location to the Momento API.
- Keep `docs/progressive_loading_design.md` in the tree, and also update the architecture docs listed in §8. Do not delete the design doc.
- Do not bump `src/android/version.txt` (leave 1.0.15). Do not commit, push, or deploy. Do not print secrets, touch signing keys, edit Caddy, or create a new service.
- Do not run `./build_android_client.sh` (the caller will run Android verify later; concurrent Docker Android jobs conflict).

## Tests you should run

- Backend: from `src/backend`, with TMPDIR/TEMP/TMP under `/home/zyin/dev/momento/build/tmp`, run `cargo fmt --check && cargo clippy --release --all-targets && cargo test --release --all-targets` (no `-D warnings`). Fix failures you cause.
- Frontend: in `src/frontend`, `pnpm lint`, `pnpm exec tsc -b --pretty false`, and `pnpm test`. Fix failures you cause. You may run `pnpm build` if time allows.

## When finished

Write /home/zyin/momento_refactor/IMPLEMENTATION_PROGRESSIVE_LOADING.md describing what was implemented, files changed, any deliberate deviations from the design (there should be almost none), and which tests passed. Then exit.
