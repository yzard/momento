# Momento First-Pass Fix Progress

Started: 2026-11-30
Base commit: `470df69`

## Checklist

- [x] 1. B-H1: Public share queries (`users.is_active`, `media_access`, sharer album access, tests)
- [x] 2. B-H2 + B-M3: Album queries (`media_access`, `load_album` any access level, tests)
- [x] 3. B-M2: Require `access_level = 2` for `media/update` (and test)
- [x] 4. B-M1: Validate `date_taken` with chrono; `timeline_group_key` `get(..10)`; cap `expires_in_days` 1..=3650 + `checked_add_signed`; non-ASCII date test
- [x] 5. B-M6: Reject WebDAV auth while `must_change_password` or reset pending (and test)
- [x] 6. B-H4: Classify backup processing errors (`Fail` vs `Requeue`) + test
- [x] 7. B-H5: Drop guard for backup chunk claim + `maintain_backup_sessions` stale `writing` recovery
- [x] 8. C6 + B-H3: Transport reply helpers + version mismatch on live LLM job returns deferred/`Changed`, not `Ignored` + race test
- [x] 9. B-M8 + B-M9: Executor busy/overload & stale-correlation non-fatal; send timeout in `run_transport`
- [x] 10. L-M1 + L-L4 + L-L3: llm-service read-idle timeout, constant-time API key compare, lock-free health
- [x] 11. B-M4: Run `cleanup_expired_trash` periodically from `run_cronjobs`
- [x] 12. B-M10: Sleep `IMPORT_DATABASE_RETRY_DELAY` in `import_staged_file_to_completion`
- [x] 13. B-L1: Bump `auth_version` on admin password reset
- [x] 14. W-M1: Serialize refresh across tabs (`navigator.locks`), retry once before logout, `_retry = true`
- [x] 15. W-M3, W-M5, W-M6, W-L1, W-L4: Small frontend fixes
- [x] 16. A-H1, A-H2, A-M1, A-M2: Android logout, singleton DB + serialized backup work, clear on logout
- [x] 17. I-M1: iOS corrupt backup record handling
- [x] 18. Cleanups: C1, C2, C3 + B-M5 savepoint, C4, C5, C7, C14, C16

## Log

- Completed items 1–5 (B-H1, B-H2+B-M3, B-M2, B-M1, B-M6) with regression tests; verified 42 focused backend tests pass.
- Completed items 6–7 (B-H4, B-H5) with classification, stale-writing maintenance, and drop-guard regression tests; verified 24 backup tests pass.
- Completed items 8–9 (C6, B-H3, B-M8, B-M9) with prepare/ack/commit race test; verified all 21 AI transport tests pass.
- Completed item 10 (L-M1, L-L4, L-L3) in `src/backend_llm` with read-idle timeout and lock-free health/ready tests; verified all 140 `llm-service` tests pass (`--locked`).
- Completed items 11–13 (B-M4, B-M10, B-L1) with periodic trash cleanup and admin `auth_version` bump tests; verified 20 cronjob/auth tests pass.
- Completed items 14–15 (W-M1, W-M3, W-M5, W-M6, W-L1, W-L4) with regression tests; verified `pnpm lint` and all 270 Vitest tests pass.
- Completed item 16 (A-H1, A-H2, A-M1, A-M2) in `src/android` with JVM regression tests; verified `./build_android_client.sh verify` passes (compile, JVM tests, lint).
- Completed item 17 (I-M1) in `src/ios/Feature/Backup/BackupRecord.swift` with unit test in `tests/ios/Feature/Backup/BackupRecordTests.swift` (not built on Linux).
- Completed item 18 (C1, C2, C3 + B-M5 per-row savepoint, C4, C5, C7, C14, C16) with regression tests for per-row trash savepoints and `AuthContext` callback stability.
- Final verification:
  - Backend: `cargo fmt --check`, `cargo clippy --release --all-targets` (0 new warnings), `cargo test --release --all-targets` (62 unit + 618 integration = 680 passed, 0 failed).
  - LLM service: `cargo fmt --check`, `cargo test --release --locked` (9 unit + 131 integration = 140 passed, 0 failed).
  - Frontend: Prettier on modified files, `pnpm lint` (0 errors), `pnpm test` (75 files, 271 tests passed).
  - Android: `./build_android_client.sh verify` (compile, JVM tests, lint passed in Docker).
  - iOS: Not built/tested on this Linux host (per instructions).

