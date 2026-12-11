# Momento First-Pass Implementation Fixes

Base commit: `470df69` (working tree left uncommitted with only these changes plus pre-existing untracked `docs/review_reviewer.md`).
Source review: `/home/zyin/dev/momento/docs/review_reviewer.md` ("Recommended first implementation pass", items 1–18).

---

## Summary of Implemented Items (1–18)

### 1. B-H1 — Public share queries enforce active sharer & `media_access`
- **Changes**:
  - `src/backend/database/queries/mod.rs`: `share::SELECT_BY_TOKEN` joins `users` with `u.is_active = 1` and returns `sl.user_id`. `public::SELECT_ALBUM_BASIC` joins `album_access` for the sharer. `public::SELECT_ALBUM_MEDIA`, `CHECK_ALBUM_MEDIA`, `SELECT_MEDIA_FILE_INFO`, and `SELECT_MEDIA_THUMBNAIL` join `media_access` requiring `ma.user_id = ? AND ma.deleted_at IS NULL` (plus `album_access` on `CHECK_ALBUM_MEDIA`).
  - `src/backend/database/operations/mod.rs`: Added `user_id` to `ActiveShareRecord`; updated `load_active_share`, `load_public_share_content`, `load_public_shared_file`, `load_public_shared_thumbnail`, and `media_belongs_to_share` to bind the sharer's `user_id`.
- **Tests**:
  - Added `public_share_enforces_trash_state_sharer_active_and_album_media_access` in `tests/backend/routes/public.rs`.
  - Updated fixtures in `tests/backend/database/queries/mod.rs`, `tests/backend/routes/share.rs`, and `tests/backend/routes/file_stream.rs` to grant `media_access` to the sharer.

### 2. B-H2 + B-M3 — Album queries filter by viewer `media_access` and allow level-1 reads
- **Changes**:
  - `src/backend/database/queries/mod.rs`: `albums::SELECT_WITH_THUMBNAILS` filters both `ranked_thumbnails` and `media_count` through `media_access` (`ma.user_id = ? AND ma.deleted_at IS NULL`); added `albums::CHECK_ACCESS` (any access level); `albums::SELECT_MEDIA` joins `media_access` for the viewer.
  - `src/backend/database/operations/mod.rs`: Added `has_album_access` for `load_album` (read path), while keeping `owns_album` (`access_level = 2`) for mutations; passed viewer `user_id` into `create_album`, `list_albums`, `load_album`, `update_album`, and `load_album_detail_record`.
- **Tests**:
  - Added `album_list_and_get_filter_by_viewer_media_access_and_allow_level_one_reads` in `tests/backend/routes/albums.rs`.

### 3. B-M2 — Require `access_level = 2` for `media/update`
- **Changes**:
  - `src/backend/database/queries/mod.rs`: Added `media::SELECT_EDITABLE_BY_ID_AND_USER` and `media::CHECK_EDITABLE` requiring `ma.access_level = 2`.
  - `src/backend/database/operations/mod.rs`: Updated `prepare_media_update` and `finalize_media_update` to use the owner-level (`access_level = 2`) queries.
- **Tests**:
  - Added `media_update_requires_owner_access_and_validates_date_taken` and updated `manual_gps_update_recomputes_or_clears_place_fields` to grant level-2 access in `tests/backend/routes/media/mod.rs`.

### 4. B-M1 — Validate `date_taken`, safe timeline key slicing, cap `expires_in_days`
- **Changes**:
  - `src/backend/routes/media/mod.rs`: Added chrono-backed `parse_date_taken` / `validate_date_taken` (enforced in `update_media`); changed `timeline_group_key` to use `date_taken.get(..10)` instead of byte-indexing `&date_taken[..10]`.
  - `src/backend/routes/share.rs`: Capped `expires_in_days` to `1..=3650` and switched expiration calculation to `Utc::now().checked_add_signed(...)`.
- **Tests**:
  - Added `timeline_list_handles_non_ascii_date_taken_without_panicking` and invalid-date assertions in `tests/backend/routes/media/mod.rs`.
  - Added upper-bound (`3651`, `i32::MAX`) assertions in `tests/backend/routes/share.rs`.

### 5. B-M6 — Reject WebDAV authentication while password change / admin reset is pending
- **Changes**:
  - `src/backend/database/queries/mod.rs` & `src/backend/database/operations/mod.rs`: Included `must_change_password` in `auth::SELECT_USER_BY_USERNAME`, `auth::SELECT_USER_BY_ID`, and `UserForAuthentication`.
  - `src/backend/webdav/auth.rs`: Rejected authentication when `user.must_change_password || state.admin_password_reset.requires_password_change(user.id)`.
- **Tests**:
  - Added `webdav_rejects_users_with_pending_password_change_or_admin_reset` in `tests/backend/webdav/integration.rs`.

### 6. B-H4 — Classify backup processing errors (`Fail` vs `Requeue`)
- **Changes**:
  - `src/backend/processor/backup.rs`: Added `BackupProcessingFailureClass` (`Fail` / `Requeue`) and `classify_backup_processing_error(&AppError)`. Only `Validation`, `BadRequest`, `UnprocessableEntity`, and `PayloadTooLarge` are `Fail`; hash mismatch changed to `AppError::Validation`; transient/busy/I/O/conflict errors `Requeue` with 1s backoff retry.
- **Tests**:
  - Added `backup_processing_error_classification_only_fails_terminal_errors` in `tests/backend/processor/backup.rs`.

### 7. B-H5 — Drop guard for backup chunk claim + stale `writing` session recovery
- **Changes**:
  - `src/backend/executor/sqlite.rs`: Added `abandon_backup_chunk_eventually` via `submit_sqlite_detached`.
  - `src/backend/routes/backup/mod.rs` & `src/backend/routes/backup/batch.rs`: Added `BackupChunkClaimGuard` (releasing a `writing` claim on drop if the upload future is cancelled/dropped mid-flight) and wired it into `upload_chunk` and `upload_batch_item`.
  - `src/backend/database/queries/backup/mod.rs` & `src/backend/database/operations/mod.rs`: Added `RECOVER_STALE_WRITING_SESSIONS` (resets `writing` rows whose `updated_at <= datetime('now', '-10 minutes')` back to `uploading`) and `SELECT_NEXT_STALE_WRITING_SECONDS`; updated `maintain_backup_sessions` to run recovery before expiration and compute next wakeup from both deadlines.
- **Tests**:
  - Added `maintain_backup_sessions_resets_only_stale_writing_rows` in `tests/backend/processor/backup.rs` and `dropped_chunk_upload_releases_writing_claim_via_drop_guard` in `tests/backend/routes/backup/mod.rs`.

### 8. C6 + B-H3 — Transport reply helpers & live LLM job version mismatch returns deferred (`Changed`)
- **Changes**:
  - `src/backend/database/operations/mod.rs`: In `commit_llm_result_receipt`, distinguished terminal-job `Ignored` from version-mismatch on a live job, returning `LlmResultReceiptOutcome::Changed`.
  - `src/backend/processor/ai/transport.rs`: Added shared reply/finalization helpers (`RESULT_DEFER_RETRY_AFTER_MS`, `defer_result_receipt`, `queue_result_deferred`, `defer_journal_failure`, `finish_invalid_start`, `finish_invalid_journal`, `finish_invalid_session`); updated `finish_result_receipt` to hand off journal rollback and reply `ResultReceiptDeferred` on `Changed | CorrelationFailed | Err`.
- **Tests**:
  - Added `commit_llm_result_receipt_returns_changed_when_mark_submitted_crosses_prepare_and_commit` in `tests/backend/processor/ai/transport.rs`.

### 9. B-M8 + B-M9 — Non-fatal transient/stale transport handling & send timeout
- **Changes**:
  - `src/backend/processor/ai/transport.rs`:
    - Mapped journal mutation/publication/checkpoint errors in `finish_result_receipt` to rollback handoff + `ResultReceiptDeferred`.
    - Mapped storage open/read/close errors during submission to retryable single-job failure (`fail_retryable_submission`) instead of disconnecting the socket.
    - Added bounded TTL tracking (`expired_submissions`, `expired_checks`, `expired_cancellations`) in `TransportState` so late replies for timed-out/closed correlations are logged and ignored rather than tearing down the socket.
    - Wrapped `sink.send(message)` in `tokio::time::timeout(HEARTBEAT_EXPIRY, ...)`.

### 10. L-M1 + L-L4 + L-L3 — `llm-service` read-idle timeout, constant-time API key compare, lock-free health
- **Changes**:
  - `src/backend_llm/provider.rs`: Added `watch::Sender<&'static str>` (`active_provider_watcher()`) published whenever the active provider activates or shuts down.
  - `src/backend_llm/routes.rs` & `src/backend_llm/main.rs`:
    - Added `DEFAULT_READ_IDLE_TIMEOUT` (90s) and `read_idle_timeout` / `active_provider` on `AppState`; wrapped `socket_reader.next()` and `socket_writer.send()` in `tokio::time::timeout(read_idle_timeout, ...)`.
    - Replaced `==` in `validate_api_key` with `constant_time_api_key_eq` (SHA-256 digest + `std::hint::black_box` XOR comparison, preserving `--locked` dependencies).
    - Made `/health` and `/ready` read `*state.active_provider.borrow()` without locking `ServiceManager`.
- **Tests**:
  - Added `idle_websocket_times_out_and_allows_client_reconnect` and `health_and_ready_do_not_block_while_service_manager_lock_is_held` in `tests/backend_llm/routes.rs`.

### 11. B-M4 — Periodic expired trash cleanup in `run_cronjobs`
- **Changes**:
  - `src/backend/cronjob.rs`: Added `TRASH_CLEANUP_INTERVAL` (1 hour) and `run_cronjobs_with_trash_interval`, running `crate::routes::cleanup_expired_trash(&sqlite, &scheduler)` periodically under `DurableSourceId::FileCleanup` even when `llm.enabled == false`.
- **Tests**:
  - Added `run_cronjobs_purges_expired_trash_periodically_even_when_llm_is_disabled` in `tests/backend/cronjob.rs`.

### 12. B-M10 — Sleep `IMPORT_DATABASE_RETRY_DELAY` in `import_staged_file_to_completion`
- **Changes**:
  - `src/backend/processor/import/mod.rs`: Replaced `tokio::task::yield_now().await` in the `ImportStagedFileOutcome::Deferred` branch with `tokio::time::sleep(IMPORT_DATABASE_RETRY_DELAY).await` and periodic warning logging every `DEFERRED_IMPORT_WARN_INTERVAL` (10) retries.

### 13. B-L1 — Bump `auth_version` on admin password reset
- **Changes**:
  - `src/backend/database/queries/mod.rs` & `src/backend/database/operations/mod.rs`: Added `users::BUMP_ADMIN_AUTH_VERSION` and updated `prepare_admin_password_reset` to increment `auth_version` and delete refresh tokens in an `Immediate` transaction.
- **Tests**:
  - Updated `prepare_admin_password_reset_preserves_account_and_deletes_refresh_tokens` in `tests/backend/auth/admin.rs` to assert `auth_version` increments.

### 14. W-M1 — Cross-tab refresh lock, single retry before logout, `_retry = true`
- **Changes**:
  - `src/frontend/api/client.ts`: Set `request._retry = true` in `retryAfterCurrentRefresh`; wrapped refresh in `withRefreshLock` using `navigator.locks.request('momento-refresh', ...)` when available; retried the original request once after a refresh failure before invoking `authenticationFailureHandler`.
- **Tests**:
  - Added tests in `tests/frontend/api/client.test.ts` covering `navigator.locks` serialization, single retry after another tab rotates the session, and `_retry = true` on queued requests.

### 15. W-M3, W-M5, W-M6, W-L1, W-L4 — Small frontend fixes
- **Changes**:
  - `src/frontend/pages/Timeline.tsx` (W-M3): Tracked `lastSyncedParameterRef` so typing trailing spaces in search input is preserved while the URL parameter and API query remain trimmed.
  - `src/frontend/components/albums/AlbumView.tsx` (W-M5): Added `onDragEnd` + `droppedRef` in `useAlbumOrdering` to clear `draggedId` and restore confirmed order on cancel/outside drop.
  - `src/frontend/components/admin/AiPanel.tsx` (W-M6): Surfaced `statusQuery.isError`, `cleanMutation.isError` (with `onSettled` modal close), and per-feature `results[].error` / non-success outcomes in `useAiActionMutation`.
  - `src/frontend/pages/Deduplicate.tsx` (W-L1): Changed selection bar guard from `!groupsQuery.isFetching` to `!groupsQuery.isLoading`.
  - `src/frontend/pages/Places.tsx` (W-L4): Added `data-collection-key={place.placeId}` to `PlaceCard`.
- **Tests**:
  - Added regression tests in `tests/frontend/pages/Timeline.test.tsx`, `tests/frontend/components/albums/AlbumView.test.tsx`, `tests/frontend/components/admin/AiPanel.test.tsx`, and `tests/frontend/pages/Places.test.tsx`.

### 16. A-H1, A-H2, A-M1, A-M2 — Android best-effort logout, singleton `BackupDatabase`, serialized backup work, clear on logout
- **Changes**:
  - `src/android/app/src/main/java/io/github/yzard/momento/core/data/MomentoRepository.kt`: Made server logout best-effort (`runBestEffortLogout`), ran `clearLocalBackupState` inside `withContext(NonCancellable)` before clearing tokens so UI unmount does not abort cleanup.
  - `src/android/app/src/main/java/io/github/yzard/momento/core/database/BackupDatabase.kt`: Added process-wide singleton `getInstance(context)` (`@Volatile` + `synchronized`) and delegated `create(context)` to it.
  - `src/android/app/src/main/java/io/github/yzard/momento/feature/backup/BackupScheduling.kt`, `BackupTransfer.kt`, `BackupCancellation.kt`, `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/BackupSettingsSection.kt`: Added `BackupWorkLock.mutex` to serialize backup workers and maintenance/clear operations; switched all callers to `BackupDatabase.getInstance(...)` without closing the shared DB; added `clearBackupStateForLogout(...)` to cancel backup work, clear `backup_assets`, and reset settings/status snapshot.
  - `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`: Wired both drawer and settings logout handlers to `repository.logout { clearBackupStateForLogout(context, settingsStore) }`.
- **Tests**:
  - Added `logoutClearsTokensAndLocalStateWhenServerCallFails` in `tests/android/io/github/yzard/momento/core/data/MomentoRepositoryTest.kt` and `backupWorkLockSerializesConcurrentOperations` in `tests/android/io/github/yzard/momento/feature/backup/BackupTest.kt`.

### 17. I-M1 — iOS corrupt backup record quarantine & logging
- **Changes**:
  - `src/ios/Feature/Backup/BackupRecord.swift`: Added `OSLog` logger; updated `BackupStore.records()` and `save(_:)` to catch JSON decode failures, log the filename/error, and quarantine corrupt files to `.json.corrupt` instead of aborting all backups.
- **Tests**:
  - Added `quarantinesCorruptRecordsWithoutBlockingValidBackups` in `tests/ios/Feature/Backup/BackupRecordTests.swift`.

### 18. Low-risk Cleanups (C1, C2, C3 + B-M5 savepoint, C4, C5, C7, C14, C16)
- **C1 (`src/backend/runtime/scheduler.rs`, `tests/backend/runtime/scheduler.rs`)**: Replaced triplicated `submit_*`, `flush_*`, and `reject_all_waiters` with `trait ExecutorCommand` and generic `Lane<C>`.
- **C2 (`src/backend/processor/artifact.rs`)**: Extracted shared `publish_journal_entries`, `cancel_journal_group`, `sibling_path`, and `build_publish_batch_entries` helpers across all four publication/retirement flows.
- **C3 + B-M5 per-row savepoint (`src/backend/database/operations/mod.rs`, `src/backend/io/journal.rs`, `tests/backend/routes/trash/mod.rs`)**:
  - Extracted shared `load_trash_deletion_rows` loader across `delete_trash_media`, `delete_trash_page`, and `delete_expired_trash_page`.
  - Wrapped each row in `delete_trash_rows` in a `transaction.savepoint()`; on `PrepareJournalOutcome::PathConflict`, rolled back only that row's savepoint and continued processing non-conflicting rows (returning `TrashDeletionOutcome::PathConflict` only if all attempted rows conflicted). Keyset paging / API cursor changes were intentionally skipped per scope.
  - Added regression test `trash_empty_skips_conflicting_row_via_savepoint_and_deletes_other_rows` in `tests/backend/routes/trash/mod.rs`.
- **C4 + C5 (`src/backend_llm/scheduler.rs`, `tests/backend_llm/scheduler.rs`)**:
  - Replaced repeated queue-state directory string arrays with `enum QueueState` (`COMMITTED`, `ACTIVE_AND_FAILED`, `ALL`, `REMOVABLE_ON_CANCEL`) and a single `Scheduler::find_job` lookup helper.
  - Deleted the legacy error-string-prefix resurrection compatibility shim in `recover_queue` and updated `recovery_keeps_failed_jobs_terminal_and_reconciles_missing_jobs` in `tests/backend_llm/scheduler.rs`.
- **C7 (`src/backend/auth/extractors.rs`, `jwt.rs`, `cookies.rs`, `routes/public.rs`, `routes/auth.rs`, `tests/backend/routes/auth.rs`)**:
  - Removed dead `/api/v1/...` entries in `is_password_change_route` and replaced custom `FromRef` with `axum::extract::FromRef`.
  - Removed unused `_user_id` parameter from `create_refresh_token`, replaced hand-rolled `mod hex` and three SHA-256 wrappers with a single `sha256_hex` using `format!("{:x}", Sha256::digest(...))`, and updated all callers.
  - Exported `auth::cookie_value` and removed the duplicate parser in `routes/public.rs`.
  - Removed empty directory `src/backend/routes/internal/`.
- **C14 (`src/frontend/lib/queryKeys.ts`, `hooks/usePollingStatus.ts`, `components/admin/MetadataPanel.tsx`, `ImportPanel.tsx`, `UserManagement.tsx`, `components/albums/AddToAlbumModal.tsx` + tests)**:
  - Switched `AddToAlbumModal` to reuse `useAlbums()` and `useCreateAlbum()`.
  - Migrated `usePollingStatus` to React Query `useQuery({ refetchInterval })` with `cancelQueries` + `refetch` on explicit `refresh()`.
  - Migrated `useManagedUsers` in `UserManagement.tsx` to React Query `useQuery` + `invalidateQueries`.
  - Updated affected unit tests (`usePollingStatus.test.tsx`, `ImportPanel.test.tsx`, `MetadataPanel.test.tsx`, `UserManagement.test.tsx`) to wrap with `QueryClientProvider`.
- **C16 (`src/frontend/context/AuthContext.tsx`, `tests/frontend/context/AuthContext.test.tsx`)**:
  - Replaced the per-render options object in `useAuthenticationActions` with explicit stable parameters and memoized the `AuthContext.Provider` value with `useMemo`.
  - Added regression test `keeps authentication action callbacks referentially stable across re-renders`.

---

## Verification Commands & Results

All host commands were executed after creating `$PWD/build/tmp` and exporting `TMPDIR`, `TEMP`, and `TMP` to its absolute path.

| Component | Command | Result |
|---|---|---|
| Backend (`src/backend`) | `cd src/backend && cargo fmt --check && cargo clippy --release --all-targets && cargo test --release --all-targets` | **PASS** — `cargo fmt --check` clean; `cargo clippy` 0 new warnings (only pre-existing `fetch_update` deprecations, 1 pre-existing `map_or` in untouched `face_detection/mod.rs`, and pre-existing unused `Config` imports in tests); **62 unit + 618 integration = 680 passed, 0 failed**. |
| LLM Service (`src/backend_llm`) | `cd src/backend_llm && cargo fmt --check && cargo test --release --locked` | **PASS** — `cargo fmt --check` clean; **9 unit + 131 integration = 140 passed, 0 failed** (`--locked`). |
| Frontend (`src/frontend`) | Prettier on modified TS/TSX files; `cd src/frontend && pnpm lint && pnpm test` | **PASS** — ESLint 0 errors; **75 test files, 271 tests passed, 0 failed**. |
| Android (`src/android`) | `./build_android_client.sh verify` | **PASS** — Dockerized Gradle assemble, JVM unit tests, and Android lint succeeded (`BUILD SUCCESSFUL`). |
| iOS (`src/ios`) | *(not run — Linux host)* | **Not verified on this host** (code and unit test updated for I-M1; requires macOS/Xcode to compile and run `XCTest`). |

---

## Intentionally Skipped / Out of Scope

Per instructions, the following items from `docs/review_reviewer.md` were **not** implemented:
- `B-L2`, `B-M7`, `B-L4`, `B-M5` keyset paging / public API cursor changes, Android Room destructive migration, `C8`–`C13`, `C15`, `C17` (beyond minimal singleton for A-H2/A-M1), OpenAPI schema generation, iOS background `URLSession`, and Apple glass redesign.
- iOS compilation/testing (`build_ios.sh` / `xcrun`) was skipped on this Linux host.
