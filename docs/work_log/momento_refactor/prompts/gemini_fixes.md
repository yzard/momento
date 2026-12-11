You are implementing the first-pass fixes from the reviewer review of Momento.

Repository: /home/zyin/dev/momento
Branch: main at 470df69 (working tree should only gain your changes plus the already-added docs/review_reviewer.md)
Review: /home/zyin/dev/momento/docs/review_reviewer.md
Agent guide (must follow): /home/zyin/dev/momento/AGENTS.md
Development commands: /home/zyin/dev/momento/docs/development.md

Write a running log to /home/zyin/momento_refactor/FIX_PROGRESS.md as you complete items, so work can resume if interrupted. When finished, also write /home/zyin/momento_refactor/IMPLEMENTATION_FIXES.md describing exactly what you changed, tests added, commands run, and any item you skipped or could not fully verify.

## What to implement

Implement the "Recommended first implementation pass" items 1 through 18 from docs/review_reviewer.md, in that order, including the regression tests named in each bug entry.

Do these, and only these, from that list:

1. B-H1 Public share queries: users.is_active + media_access joins, tests in tests/backend/routes/public.rs
2. B-H2 + B-M3 Album queries: filter by viewer media_access; load_album accepts any access level for reads; tests in tests/backend/routes/albums.rs
3. B-M2 Require access_level = 2 for media/update; test
4. B-M1 Validate date_taken with chrono on update; timeline_group_key uses get(..10); cap expires_in_days (1..=3650) and checked_add_signed; regression test for non-ASCII dates
5. B-M6 Reject WebDAV auth while must_change_password or a reset is pending; test
6. B-H4 Classify backup processing errors: only hash mismatch and validation/bad-request are Fail; Unavailable/busy/I/O/import conflict Requeue; classification test
7. B-H5 Drop guard for backup chunk claim; maintain_backup_sessions resets stale writing rows by updated_at
8. C6 then B-H3: transport reply helpers; version mismatch on a live LLM job returns deferred/Changed, not Ignored; prepare/ack/commit race test
9. B-M8 + B-M9: executor busy/overload and stale-correlation are non-fatal; send timeout in run_transport
10. L-M1 read-idle timeout in llm-service run_connection; also L-L4 constant-time API key compare; L-L3 lock-free health (watch channel or equivalent so /health and /ready do not block on model load)
11. B-M4 Run cleanup_expired_trash periodically from run_cronjobs, same FileCleanup admission
12. B-M10 Sleep IMPORT_DATABASE_RETRY_DELAY instead of only yield_now in import_staged_file_to_completion
13. B-L1 Bump auth_version on admin password reset in the same statement
14. W-M1 Serialize refresh across tabs with navigator.locks; retry original request or /user/get once before logout; set _retry = true in retryAfterCurrentRefresh
15. W-M3, W-M5, W-M6, W-L1, W-L4 small frontend fixes
16. A-H1 Android logout is best-effort (don't crash on network error); A-H2 + A-M1 one process-wide BackupDatabase and serialize backup work (one unique work chain or a mutex); A-M2 clear backup state and cancel work on logout. Android build/test ONLY through ./build_android_client.sh verify
17. I-M1 Skip or quarantine iOS backup records that fail to decode, and log them. This host is Linux; do not try to run build_ios.sh or xcrun.
18. Cleanup that is low risk and touches already-edited files: C1, C2, C3 together with B-M5's per-row savepoint (skip B-M5 keyset paging / API cursor — that is a later pass), C4, C5, C7, C14, C16.

## Do not do

- Do not implement out-of-scope / needs-user-decision items: B-L2, B-M7, Android Room destructive migration, renaming existing usernames (B-L4), C9, C10, C11, C15, C17 beyond the minimum singleton for A-H2/A-M1, OpenAPI, iOS background URLSession, or the Apple glass redesign (including C12 except as already listed).
- Do not add B-M5 keyset paging or change public API pagination.
- Do not commit, push, deploy, or edit production/NAS data, docker compose on the NAS, or Caddy.
- Do not print, log, or copy secrets, passwords, API keys, or signing material.
- Do not perform or propose destructive data migrations.
- Do not leave the tree uncompiling. After each logical group (backend auth/access, backup, AI transport, llm-service, web, android, cleanup), the relevant tests should pass.
- Do not rewrite unrelated files or reformat the entire repo.

## Engineering rules

- Follow AGENTS.md contracts: scheduler lanes, no private thread pools in business modules, tests live under tests/ mirroring src/, frontend uses typed apiClient, Android only via ./build_android_client.sh.
- Before host tooling, create build/tmp and set TMPDIR, TEMP, TMP to its absolute path.
- Add or update regression tests for changed behavior. Do not write tests that only echo comments.
- Prefer the smallest correct change. For cleanups C1–C7, C14, C16, keep behavior identical except for the intended bug fixes.
- If a review line number is stale, trust the described behavior and search for the current code.

## Verification you should run

From the repo, after creating build/tmp and exporting TMPDIR/TEMP/TMP:

- Backend: cd src/backend && cargo fmt && cargo clippy --release --all-targets && cargo test --release --all-targets
  If the full suite is too long, first run the focused tests you added (public, albums, media update, backup, ai transport, cronjob, webdav, auth), then run the full suite.
- LLM service: cd src/backend_llm && cargo fmt && cargo test --release --locked
- Frontend: cd src/frontend && pnpm lint && pnpm test (and format if you change TS/CSS)
- Android: from repo root, ./build_android_client.sh verify
- iOS: do not build on this Linux host; say so in the summary.

If a test fails because of your change, fix it. If a pre-existing failure is clearly unrelated, record it and do not expand scope to rewrite it.

When done, leave the source changes uncommitted, write the two markdown logs, print a short summary of completed vs skipped items, and exit.
