# B-M7 WebDAV Authentication Cache Implementation Report

- **Date:** 2026-11-30
- **Repository:** `/home/zyin/dev/momento`
- **Branch / Base HEAD:** `main` @ `5ad39f5fbdaac23a0eb58bc46aa64e44ae23734b`
- **Design Contract:** `/home/zyin/dev/momento/docs/webdav_auth_cache_design.md`

## What Was Implemented

1. **Dependencies (`src/backend/Cargo.toml`, `src/backend/Cargo.lock`)**
   - Added `hmac = "0.12"` (locked to `0.12.1`) and made `subtle = "2"` (locked to existing `2.6.1`) a direct dependency using `cargo add` in `src/backend`.

2. **CPU Executor Typed Credential Digest (`src/backend/executor/cpu.rs`)**
   - Added `CpuOperation::WebDavCredentialDigest { key, user_id, auth_version, password_hash, password }`, `CpuOutput::WebDavCredentialDigest([u8; 32])`, and `CpuExecutorHandle::webdav_credential_digest_request(...)` (`SubmissionMode::Request`).
   - Computes `HMAC-SHA256(key, "momento-webdav-v1\0" || be64(user_id) || be64(auth_version) || be32(hash_len) || password_hash || be32(password_len) || password)` on the CPU executor workers.
   - Enforces a 4 KiB (`MAX_WEBDAV_CREDENTIAL_DIGEST_BYTES = 4 * 1024`) bound on `password_hash.len() + password.len()`, returning `ExecutorErrorKind::InvalidInput` when exceeded so callers skip the cache and proceed with the miss path.

3. **Process-Local Cache and Per-User Single-Flight Lock (`src/backend/webdav/auth_cache.rs`, `src/backend/webdav/mod.rs`)**
   - Added `WebDavAuthenticationCache` (`Clone` over `Arc`) and `pub const WEBDAV_AUTHENTICATION_CACHE_TTL: Duration = Duration::from_secs(15)`.
   - Generates a random 32-byte key via `rand::rngs::OsRng` at construction; the key, credentials, Authorization headers, and digests are never logged, serialized, or exposed.
   - Stores one `{ digest: [u8; 32], expires_at: Instant }` entry per `user_id` under a `std::sync::Mutex` (never held across `.await`).
   - `lookup` checks absolute expiry without extending `expires_at`, compares digests in constant time via `subtle::ConstantTimeEq`, and keeps the existing entry on digest mismatch so wrong-password requests cannot evict legitimate entries.
   - `insert` prunes expired entries before inserting.
   - `invalidate_user` removes only the specified `user_id`'s entry.
   - `acquire_flight` serializes concurrent misses for the same known `user_id` via a `Weak<tokio::sync::Mutex<()>>` map pruned on access and drop (via RAII `WebDavFlightGuard`), holding no sync lock across `.await` and dropping the flight lock before invoking `next.run(request)`.

4. **WebDAV Basic Auth Request Flow (`src/backend/webdav/auth.rs`)**
   - Preserves existing header parsing and 401 responses.
   - Loads the user by username on the SQLite reader lane (`load_user_for_authentication_request`).
   - On a known user, computes the HMAC digest on the CPU executor and checks `cache.lookup`.
   - On a cache hit, re-checks `user.is_active`, `!user.must_change_password`, and `!state.admin_password_reset.requires_password_change(user.id)` on the freshly loaded row; rejects with 401 and calls `cache.invalidate_user(user.id)` if any check fails, otherwise inserts `WebDAVUser` and runs `next` without Argon2, `begin_password_attempt`, or `record_password_success` (serving hits even if the lockout bucket is full).
   - On a known-user miss, acquires the per-user flight lock, reloads the user row and re-checks the cache (handling hits after releasing the flight lock), and otherwise runs the existing full verify sequence (`begin_password_attempt` -> reload user -> Argon2 verify -> active/verified/must_change_password/admin-reset checks -> `record_password_success`), recomputes the digest from the reloaded row, inserts into the cache (skipping cache lookup/insert if `InvalidInput` from oversized input), releases the flight lock, and runs `next`.
   - Unknown users skip cache lookup and flight locking and proceed directly to `begin_password_attempt` + dummy Argon2 verification.

5. **Application Wiring & Explicit Invalidation**
   - Added `webdav_authentication_cache: WebDavAuthenticationCache` to `AppState` (`src/backend/auth/extractors.rs`) and `AppDependencies` (`src/backend/app.rs`), wired in `create_app`, `src/backend/main.rs` (using `WEBDAV_AUTHENTICATION_CACHE_TTL`), `tests/backend/test_utils/mod.rs`, and `tests/backend/app.rs`.
   - Added `state.webdav_authentication_cache.invalidate_user(...)` after successful writes in:
     - `src/backend/routes/auth.rs` `change_password` (after `replace_password_request` returns `true`)
     - `src/backend/routes/auth.rs` `logout_all` (after `revoke_user_sessions_request` returns `true`)
     - `src/backend/routes/users.rs` `update_user` (`UpdateUserOutcome::Updated`)
     - `src/backend/routes/users.rs` `delete_user` (`DeleteUserOutcome::Deleted`)

6. **Documentation (`docs/architecture/execution.md`)**
   - Added a concise paragraph documenting the process-local WebDAV authentication cache, its fixed 15-second absolute TTL (`WEBDAV_AUTHENTICATION_CACHE_TTL`, no config key), CPU-executor HMAC digest computation, and the per-user single-flight async mutex for correctness.

7. **Tests (`tests/backend/webdav/auth.rs`, `tests/backend/webdav/auth_cache.rs`, `tests/backend/webdav/integration.rs`, `tests/backend/webdav/mod.rs`)**
   - Moved `webdav_password_authentication_is_rate_limited` and `webdav_rejects_users_with_pending_password_change_or_admin_reset` unchanged from `tests/backend/webdav/integration.rs` to `tests/backend/webdav/auth.rs`.
   - Added all 8 new middleware tests covering sequential successes, concurrent cold burst (8 concurrent requests with identity limit 1), wrong password after cache fill, password change invalidation, `auth_version` bump via `logout-all` and direct SQL, deactivation via `/api/v1/user/update` and direct SQL, `must_change_password` direct SQL rejection, and short-TTL (300 ms) expiry (both direct SQL hash change without `auth_version` bump and rate-limit enforcement after expiry).
   - Added 6 unit tests in `tests/backend/webdav/auth_cache.rs` covering insert/lookup hit, mismatched digest miss preserving entry, TTL expiry miss, per-user invalidation isolation, independent random per-cache keys producing different digests, and oversized input rejection (`InvalidInput`).

## Deviations From Design

None. `src/backend/auth/protection.rs`, `src/backend/database/operations/mod.rs`, schema/data migrations, login API attempt counting, B-L2 4xx details, deactivation `auth_version` behavior, and `stash@{0}` were all left untouched as required.

## Verification Commands and Results

All commands were executed with `TMPDIR`, `TEMP`, and `TMP` set to `/home/zyin/dev/momento/build/tmp` from `/home/zyin/dev/momento/src/backend`:

1. **New and moved WebDAV auth + cache tests:**
   ```bash
   cargo test --release --test integration -- webdav::auth webdav::auth_cache
   ```
   **Result:** `test result: ok. 16 passed; 0 failed; 0 ignored; 0 measured; 616 filtered out; finished in 7.11s`

2. **Formatting check:**
   ```bash
   cargo fmt --check
   ```
   **Result:** Exited with code 0 (clean).

3. **Focused backend test suite (WebDAV, auth routes, user routes, app wiring):**
   ```bash
   cargo test --release --test integration -- webdav:: routes::auth routes::users app::
   ```
   **Result:** `test result: ok. 42 passed; 0 failed; 0 ignored; 0 measured; 590 filtered out; finished in 14.05s`

4. **Clippy across all targets:**
   ```bash
   cargo clippy --release --all-targets
   ```
   **Result:** Exited with code 0. Zero warnings in new or modified files (only pre-existing `fetch_update` deprecation, `face_detection` `map_or`, and test `unused_imports` warnings).

5. **Release binary build:**
   ```bash
   cargo build --release
   ```
   **Result:** Exited with code 0 (`Finished release profile [optimized] target(s)`).

## Files Changed

### Created
- `src/backend/webdav/auth_cache.rs`
- `tests/backend/webdav/auth.rs`
- `tests/backend/webdav/auth_cache.rs`

### Modified
- `docs/architecture/execution.md`
- `src/backend/Cargo.toml`
- `src/backend/Cargo.lock`
- `src/backend/app.rs`
- `src/backend/auth/extractors.rs`
- `src/backend/executor/cpu.rs`
- `src/backend/main.rs`
- `src/backend/routes/auth.rs`
- `src/backend/routes/users.rs`
- `src/backend/webdav/auth.rs`
- `src/backend/webdav/mod.rs`
- `tests/backend/app.rs`
- `tests/backend/test_utils/mod.rs`
- `tests/backend/webdav/integration.rs`
- `tests/backend/webdav/mod.rs`
