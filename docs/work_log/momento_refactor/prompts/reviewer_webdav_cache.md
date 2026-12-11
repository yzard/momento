You are briefly confirming a design and a stash analysis for Momento. Do not implement code. Do not commit, push, or deploy.

Repository: /home/zyin/dev/momento
Current commit: 5ad39f5 on main (clean). Today is 2026-11-30.

Write your output to this exact file, overwriting if it exists:
  /home/zyin/dev/momento/docs/webdav_auth_cache_design.md

Also, if you disagree with any stash conclusion, add a short section at the end of that same file titled "Stash analysis notes". If you agree that nothing from the stash should be merged, say so in one short paragraph in that section.

## Part 1 — Stash analysis to confirm

Read `/home/zyin/momento_refactor/stash_analysis/ANALYSIS.md` and, if needed, the diffs under `/home/zyin/momento_refactor/stash_analysis/`. The WIP is `stash@{0}` based on `acbfd99`, plus `~/momento_refactor/wip_untracked/` (identical to the four stash untracked files that still differ from main).

The working conclusion is: every genuine code fix in the stash already landed on 5ad39f5 (origin fast-forward and/or later work). The four still-different untracked files are stale and would regress origin docs or the security audit workflow. Do not recommend applying the stash. Do not recommend dropping the stash (it must be kept until after deploy). Flag anything you believe is still a needed fix, or any risky/ambiguous change that needs a user decision. Do not invent work.

## Part 2 — B-M7 WebDAV auth cache design

User decision (do this): add a WebDAV login/auth cache.
Constraints from the user:
- Invalidate on password change, auth_version bump, deactivation, and must_change_password.
- Use a short TTL.
- Store hashed credentials, never plaintext.
- Add tests.

Review context (docs/review_reviewer.md B-M7): a WebDAV client with more than 5 in-flight requests hits the 5/60s identity bucket, gets 429s and a 900s lockout. Each request currently does Argon2 (~19 MiB) plus two writer-lane transactions (`begin_password_attempt` increments the bucket even for successes, then `record_password_success` clears it). The review suggested: pre-check lockout only, count only failures, and cache successful verifications briefly in memory keyed by user id, auth_version, and a credential digest.

B-M6 is already implemented: WebDAV rejects `must_change_password` and `admin_password_reset.requires_password_change`. Keep that.

B-L2: do not hide 4xx details; make no change.

Read at least:
- src/backend/webdav/auth.rs
- src/backend/auth/protection.rs
- src/backend/database/operations/mod.rs register_auth_attempt / update_bucket / UserForAuthentication
- tests/backend/webdav/integration.rs (especially webdav_password_authentication_is_rate_limited)
- How password change, auth_version, is_active, and must_change_password are updated (queries around UPDATE_ACTIVE — deactivation does NOT bump auth_version today)

### Proposed design — confirm or amend. Be concrete. Keep it short.

1. In-memory, process-local cache on AppState (or AuthenticationProtection). Not persisted. Lost on restart is fine. No schema / migration / new config file keys unless you have a strong reason.

2. TTL: a short constant, 15 seconds. Tests may inject a shorter TTL. Not a production config knob unless you disagree.

3. Never store username, password, or the Authorization header. Derive a cache key from `user_id`, `auth_version`, and HMAC-SHA256 of the password (and user id) with a 32-byte process-local random key generated at startup. Compare digests in constant time. `sha2` is already a backend dependency; adding the matching `hmac` crate is acceptable if needed. Do not use Argon2 for the cache key.

4. Cache only successful authentications. Do not cache failures.

5. On a cache hit: do not run Argon2; do not write auth-attempt buckets (`begin_password_attempt` / `record_password_success`). Do a cheap re-load of the user row and re-check `is_active`, `must_change_password`, `auth_version` match, and `admin_password_reset.requires_password_change`. If anything differs, drop the entry and fall through to a full verify (or reject if flags now forbid access). This is required because deactivation and `must_change_password` do not currently bump `auth_version`.

6. On a cache miss: peek lockout without incrementing (new helper; do not change the login-API `begin_password_attempt` behavior unless unavoidable). If locked, return 429. Then Argon2-verify as today (including dummy hash for unknown users). On failure, record a failure (increment buckets, same lockout rules). On success, after the existing active / must_change_password / admin-reset checks pass, record_password_success (clear buckets) and insert a cache entry.

7. Explicit `invalidate_user(user_id)` as defense in depth, called from the existing write paths that change password, bump auth_version, deactivate, or set must_change_password, and from admin password reset. Re-check on hit remains the source of truth if a path is missed.

8. Scope is WebDAV Basic auth only. Do not change browser/JWT login attempt counting except if a tiny shared peek/record-failure helper is reused carefully.

9. Tests (integration, under tests/backend/webdav/):
   - Several successful WebDAV requests with `password_attempts_per_identity = 1` must not 429 (burst / sequential).
   - Existing failure rate-limit test still passes (two wrong-password requests with identity limit 1 → 401 then 429).
   - After a successful cache fill, a wrong password is 401 (not served from cache) and counts as a failure.
   - After success, password change / auth_version bump / deactivation / must_change_password each cause the next request with the old (or now-forbidden) credentials to be rejected, including when the cache has not yet expired.
   - TTL expiry causes a re-verify (inject short TTL in tests).
   - Keep the existing must_change_password / admin-reset rejection test passing.

10. Do not log credentials or digests. Do not print secrets.

### Deliverable for docs/webdav_auth_cache_design.md

- Title, date 2026-11-30, base revision 5ad39f5
- Short confirmed design (TTL, key, storage, hit/miss flow, invalidation, lockout counting, test plan, files to touch)
- Explicit list of any amendments you made to the proposal above, with one-line reasons
- Stash analysis notes paragraph (or flags)
- No large code dumps. No implementation.

If the proposal is sound, say "Confirmed with amendments:" or "Confirmed as proposed." then write the design tightly enough that gemini-4-neon-high can implement it without further product decisions.
