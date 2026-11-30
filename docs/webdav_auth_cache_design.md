# B-M7 WebDAV authentication cache design

- Date: 2026-11-30
- Base revision: `5ad39f5` (main)
- Scope: WebDAV Basic authentication only (`src/backend/webdav/auth.rs`). Browser/JWT login,
  change-password, and refresh behavior are unchanged.
- Status: **Confirmed with amendments.** The amendments are listed in the next section.
  Everything below is the contract to implement. No product decisions remain open.

## Amendments to the proposal

1. **Lockout counting: keep the atomic `begin_password_attempt` + `record_password_success` on
   cache misses. Do not add a separate peek and failure-only recording step.** Today, check and
   increment happen in one writer transaction (`register_auth_attempt`). A peek followed later
   by a failure record is not atomic. N concurrent wrong guesses would all pass the peek before
   any of them is recorded, so an attacker could get far more than `password_attempts_per_identity`
   guesses per lockout. A peek would also need new SQL, and the lockout boundary would move.
   A success still nets to zero because `record_password_success` clears both buckets. The
   burst symptom is fixed by the cache plus amendment 2, not by changing the counting.
2. **Single-flight per user on misses.** Without it, a cold burst of more than
   `identity_limit` concurrent correct requests still increments the identity bucket before any
   success clears it, which reproduces the 429 and the 900 s lockout. It also runs N Argon2
   verifications. Concurrent misses for the same known `user_id` take turns through a per-user
   async mutex. Each one checks the cache again after it gets the lock. This is mutual
   exclusion for correctness. It is not a capacity window: it holds no executor capacity and
   it does not limit throughput across users.
3. **The digest binds `auth_version` and the stored password hash, not just the password and
   user id.** Digest = HMAC(key, user_id ‖ auth_version ‖ stored `hashed_password` ‖ password).
   This catches out-of-band hash changes that do not bump `auth_version`, such as direct SQL
   (the existing tests do this) or startup admin reset. All of these are checked with a single
   constant-time comparison.
4. **A hit reloads the user by username, not by id**, with the same reader-lane
   `load_user_for_authentication_request(Username)` that the miss path uses. Renames and
   deletions then fall out naturally: a different id or no row means a miss or a rejection.
5. **The cache is constructed by the caller and passed in through `AppDependencies`**, as
   `webdav_request_gate` is. This is how tests inject a short TTL. There is no config key.
6. **The HMAC runs on the CPU executor** (new typed `CpuOperation`). This is consistent with
   `AuthAttemptDigests` and the rule against business CPU work on network threads.
7. **Tests go into canonical mirrored files**: `tests/backend/webdav/auth.rs` (middleware) and
   `tests/backend/webdav/auth_cache.rs` (cache unit). The two existing auth tests move from
   `integration.rs` to `auth.rs` (see the AGENTS.md rule for nonconforming directories).
8. **Cache hits are served even while the identity bucket is locked.** The credential was
   Argon2-verified at most TTL ago. The next miss after expiry sees the lockout and returns 429.
   This is stated so that the implementer does not add a bucket read to the hit path.

## Storage

- New type `WebDavAuthenticationCache` in `src/backend/webdav/auth_cache.rs`, `Clone` (an `Arc`
  inner). It is stored on `AppState` as `webdav_authentication_cache`, and `create_app` takes it
  from `AppDependencies`.
- Inner state:
  - `key: [u8; 32]`: random at construction (`rand` OS RNG). It is never logged, serialized,
    or exposed.
  - `ttl: Duration`.
  - `entries: std::sync::Mutex<HashMap<i64 /*user_id*/, Entry>>`. Entry is
    `{ digest: [u8; 32], expires_at: std::time::Instant }`. There is one entry per user. The
    lock is never held across `.await`.
  - `flights: std::sync::Mutex<HashMap<i64, Arc<tokio::sync::Mutex<()>>>>`. Remove the map
    entry when releasing if `Arc::strong_count == 2` (the map plus the releasing holder), or
    use `Weak` and prune on access.
- Never stored anywhere: username, password, Authorization header, or the plaintext hash
  string. The cache is process-local and is not persisted. It is empty after a restart. There
  is no schema change.
- `pub const WEBDAV_AUTHENTICATION_CACHE_TTL: Duration = Duration::from_secs(15);`.
  `main.rs` passes it. Test helpers pass it by default, and individual tests pass a short TTL
  (for example 300 ms).
- `expires_at` is absolute from insert time. A hit never extends it, so a successful
  credential is re-verified with Argon2 at least once per TTL.
- On insert, remove expired entries. The map size is bounded by the number of users.

## Credential digest

- New `CpuOperation::WebDavCredentialDigest { key, user_id, auth_version, password_hash, password }`
  returns `[u8; 32]`.
- Digest = HMAC-SHA256(key, `"momento-webdav-v1\0"` ‖ be64(user_id) ‖ be64(auth_version) ‖
  be32(len) ‖ password_hash ‖ be32(len) ‖ password).
- Add `hmac = "0.12"` to `src/backend/Cargo.toml`. It matches `sha2 = "0.10"`. Compare with
  `subtle::ConstantTimeEq` (`subtle` is already in the lockfile, so add it as a direct
  dependency) or with `hmac::Mac::verify_slice`. Do not use Argon2 here.
- Bound the input (for example ≤ 4 KiB for hash + password) in the typed operation spec. If
  the input is too large (`InvalidInput`), skip the cache for that request: no lookup and no
  insert. Then continue with the miss path.

## Request flow (`basic_auth_middleware`)

Header parsing and its 401 responses are unchanged.

1. `load_user_for_authentication_request(Username(username))` (reader lane). On a DB error,
   return 500 as today.
2. **If the user exists**, compute the digest from the loaded row and the presented password,
   then call `cache.lookup(user.id, &digest)`. Lookup returns true only if an entry exists,
   it has not expired, and the digest matches in constant time. A mismatch does **not** evict
   the entry, so a wrong-password request cannot evict a legitimate client.
3. **Hit:** check `user.is_active`, `!user.must_change_password`, and
   `!state.admin_password_reset.requires_password_change(user.id)` on the freshly loaded row.
   - If any check fails: call `cache.invalidate_user(user.id)`, log the existing generic warn
     line, and return 401.
   - Otherwise: insert `WebDAVUser { id, username }` and continue.
   - A hit runs no Argon2, no `begin_password_attempt`, and no `record_password_success`.
4. **Miss with a known user:** acquire the flight lock for `user.id`, then repeat step 2
   (another request may have filled the cache). On a hit, go to step 3. Otherwise, run step 5
   while holding the flight lock.
5. **Full verify** (this is today's code, in today's order):
   1. `begin_password_attempt`. If it returns 429, return it.
   2. Reload the user by username.
   3. Argon2 verify, using the dummy hash for an unknown user.
   4. Run the unknown/inactive/wrong/`must_change_password`/admin-reset checks, which return
      401.
   5. `record_password_success`.
   6. Recompute the digest from the **reloaded** row and `cache.insert(user.id, digest)`.

   Failures are not cached. Unknown users skip steps 2–4 and do not take a flight lock. Their
   attempts are still counted atomically by `begin_password_attempt`.
6. Logging: keep the existing messages, which include username and client IP. Never log the
   password, digest, key, or header.

## Invalidation

The source of truth is the digest (which covers `auth_version` and the hash) plus the
flag/active re-check on every hit. Explicit `invalidate_user(user_id)` is defense in depth.
Call it after a successful write in each of these places:

| Path | File | Effect |
|------|------|--------|
| change-password (after `replace_password_request` returns true) | `src/backend/routes/auth.rs` `change_password` | hash change and `auth_version` bump |
| logout-all (after `revoke_user_sessions_request` returns true) | `src/backend/routes/auth.rs` `logout_all` | `auth_version` bump |
| admin user update, `UpdateUserOutcome::Updated` (always; covers deactivation, which does not bump `auth_version`) | `src/backend/routes/users.rs` `update_user` | `is_active`/role |
| admin user delete, success | `src/backend/routes/users.rs` `delete_user` | row removed |

- **Admin password reset** (`prepare_admin_password_reset`, `BUMP_ADMIN_AUTH_VERSION`) runs
  at startup, before the cache exists, so no call is needed. `requires_password_change` is
  checked on every hit.
- **`must_change_password = 1`** has no runtime writer today (only `INSERT_ADMIN`). The hit
  re-check covers any future writer or direct SQL.
- **Deactivation** is not changed to bump `auth_version`. That is out of scope.

## Files to touch

- `src/backend/webdav/auth_cache.rs` (new), `src/backend/webdav/mod.rs` (module export),
  `src/backend/webdav/auth.rs` (flow).
- `src/backend/executor/cpu.rs` (new typed operation, spec, and handler).
- `src/backend/auth/extractors.rs` (`AppState` field), `src/backend/app.rs`
  (`AppDependencies` field, wiring), `src/backend/main.rs` (construct with the constant).
- `src/backend/routes/auth.rs` and `src/backend/routes/users.rs` (invalidation calls).
- `src/backend/Cargo.toml` / `Cargo.lock` (`hmac`, `subtle`).
- Test helpers that build `AppDependencies` (`tests/backend/test_utils*`), plus every other
  `AppDependencies` construction site.
- `tests/backend/webdav/auth.rs` (new; move the two existing auth tests here from
  `integration.rs`), `tests/backend/webdav/auth_cache.rs` (new), `tests/backend/webdav/mod.rs`.
- `docs/architecture/configuration.md` or `execution.md`: one short paragraph covering the
  TTL, that the cache is process-local, and the per-user single-flight lock.
- `src/backend/auth/protection.rs` and `operations/mod.rs`: **no changes**.

## Test plan

Middleware tests in `tests/backend/webdav/auth.rs` use real users created with
`create_test_user` and the HTTP transport:

1. **Moved, unchanged:** `webdav_password_authentication_is_rate_limited` (unknown user,
   identity limit 1: 401 then 429).
2. **Moved, unchanged:** `webdav_rejects_users_with_pending_password_change_or_admin_reset`.
3. **Sequential successes:** identity limit 1, valid user, 5 sequential `PROPFIND`/`GET`
   requests. All succeed and none return 429.
4. **Concurrent cold burst:** identity limit 1, 8 concurrent requests with valid credentials
   (`join_all`), cold cache. All succeed.
5. **Wrong password after fill:** identity limit 1. Valid request (fills the cache), then wrong
   password → 401, then wrong password → 429. The second wrong request shows the failure was
   counted and the response did not come from the cache.
6. **Password change:** fill the cache, change the password through
   `/api/v1/user/change-password` (JWT), then use the old credentials within the TTL → 401.
   The new credentials → success.
7. **auth_version bump:** identity limit 1. Obtain a JWT for the user first, then fill the
   WebDAV cache. Send a wrong password → 401 (the bucket now holds 1 attempt). Send valid
   credentials → success, which proves a hit skips the bucket. Call `/api/v1/user/logout-all`,
   then send valid credentials → 429. That proves the bump forced a miss that ran
   `begin_password_attempt`. Repeat with `auth_version` bumped by direct SQL (no invalidate
   call) and expect the same 429.
8. **Deactivation:** fill the cache, deactivate through `/api/v1/user/update` → 401 within
   the TTL. Repeat with deactivation by direct SQL (no invalidate call) → 401. This proves
   the hit re-check works without the invalidate call.
9. **must_change_password:** fill the cache, set the flag with direct SQL → 401 within the TTL.
10. **TTL expiry:** short TTL (300 ms). Fill the cache, sleep past the TTL, then change the
    hash with direct SQL **without** bumping `auth_version`, so that only a re-verify can
    detect it. The old password → 401. A second variant uses identity limit 1: fill the cache,
    send one wrong password, sleep past the TTL, then send valid credentials → 429. That shows
    an expired entry runs `begin_password_attempt`.

Unit tests in `tests/backend/webdav/auth_cache.rs`:

- lookup after insert hits;
- lookup with a different digest misses and keeps the entry;
- an expired entry misses;
- `invalidate_user` removes only that user's entry;
- caches built separately produce different digests for the same input (the key is random
  per process).

Checks: `cargo` build and the backend test suite through the documented release/no-debug
workflow (`docs/development.md`), with `TMPDIR` under `build/tmp/`.

## Unchanged

- B-M6 rejection of `must_change_password` and pending admin reset stays on both the hit path
  and the miss path.
- B-L2: no change to 4xx details.
- Login API counting is unchanged.

## Stash analysis notes

I agree with the analysis. I spot-checked `stash@{0}` against `5ad39f5` with a line diff. The
only removed content in `src/backend/app.rs` is the older line wrapping of the
`APPLE_ASSOCIATION_PATH` allow-list. `docker/Dockerfile`, the tests, `FaceSelectionPanel`,
`DeduplicateScreen`, and `MomentoCollectionDetail` have no differences. The `#007AFF` selected
fill was replaced on purpose by the branding dark fill. The other Android hunks are glass
restyling, and the behaviors they carried are present on main: the selection `stateDescription`
in `MediaComponents.kt` and the drawer-closing logout in `MomentoApplication.kt`. The four
untracked files that still differ are stale. Restoring `security.yml` would bring back the
`cargo audit` ignores and drop the `src/common` audit. The docs would document behavior from
before the fixes. Nothing from the stash or `wip_untracked/` should be merged or applied, and
no item needs a user decision. Keep `stash@{0}` (and `wip_untracked/`) until after deploy, as
planned. `stash@{1}` and `stash@{2}` are older and unrelated, and I did not review them.
