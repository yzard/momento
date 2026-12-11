You are implementing B-M7 (WebDAV authentication cache) in /home/zyin/dev/momento, branch main, HEAD 5ad39f5.

Implement the design EXACTLY as written in:

  /home/zyin/dev/momento/docs/webdav_auth_cache_design.md

That document is the contract. Follow its amendments, storage, digest format, request flow, invalidation table, file list, and test plan. Do not invent a peek/failure-only lockout path. Do not change login-API attempt counting. Do not change B-L2 4xx details. Do not bump auth_version on deactivation. Do not drop or apply stash@{0}.

## Constraints

- No schema or data migration.
- No production deploy, no git commit, no push.
- No new production config keys. TTL constant is `WEBDAV_AUTHENTICATION_CACHE_TTL` (15s). Tests inject a shorter TTL through `AppDependencies`.
- Never store or log plaintext passwords, Authorization headers, the HMAC key, or digests.
- Add `hmac = "0.12"` and make `subtle` a direct dependency in `src/backend/Cargo.toml`. Use `cargo add` in `src/backend` so the lockfile stays consistent. `sha2` and `rand` are already direct deps.
- Follow existing typed `CpuOperation` / `AuthAttemptDigests` patterns in `src/backend/executor/cpu.rs`. HMAC work belongs on the CPU executor, not the network thread.
- Mutexes must not be held across `.await`.
- Follow AGENTS.md: tests live in canonical mirrored paths (`tests/backend/webdav/auth.rs` and `auth_cache.rs`). Move the two existing auth tests from `tests/backend/webdav/integration.rs` into `auth.rs` without changing their behavior.
- Wire the cache through `AppDependencies` like `webdav_request_gate`. Update `create_app`, `main.rs`, and every `AppDependencies` construction site (`tests/backend/test_utils/mod.rs`, `tests/backend/app.rs`, and any other).
- Call `invalidate_user` after successful writes in the four paths listed in the design (change-password, logout-all, admin user update, admin user delete).
- Add a short paragraph to `docs/architecture/configuration.md` or `execution.md` covering TTL, process-local cache, and the per-user single-flight lock.
- Keep working tree otherwise clean. Do not reformat unrelated files.

## When done

1. Run the new and moved WebDAV auth tests, then a focused backend check:
   - Ensure `TMPDIR`/`TEMP`/`TMP` are set to `/home/zyin/dev/momento/build/tmp` (mkdir -p first).
   - From `src/backend`: `cargo fmt` on files you changed (do not fight existing style).
   - `cargo test --release --all-targets` is long; at minimum run:
     `cargo test --release --test integration -- webdav::auth webdav::auth_cache`
     and any other tests you reasonably touched (auth change-password / users update if needed).
   - If those pass, also run `cargo fmt --check` and `cargo clippy --release --all-targets` (do not use `-D warnings`; pre-existing fetch_update/map_or warnings exist).
   - Do NOT run Android or frontend tests.
2. Write `/home/zyin/momento_refactor/IMPLEMENTATION_WEBDAV_CACHE.md` with: what you implemented, test commands and results, any deviations from the design (should be none; if unavoidable, explain), and files changed.
3. Leave no leftover servers or rustc processes you started for exploration.

Implement now.
