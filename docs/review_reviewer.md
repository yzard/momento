# Momento code review

- Date: 2026-11-30
- Revision: `470df69` (main)
- Scope: `src/backend`, `src/common`, `src/backend_llm` (where it affects the running service), `src/frontend`; a brief pass over `src/android` and `src/ios`.
- Method: read-only review of the code. Each finding below was traced through its code path. The highest-impact items were re-checked directly (B-H1, B-H3, B-H4, B-M1, B-M4, W-M3). No tests were run. Line numbers are approximate in the large files.

## Executive summary

The codebase is careful in most of the areas that are usually weak. Token storage on all three clients, refresh-token rotation, cookie flags, admin gating for AI and user management, the SQLite reader/writer lane split, and static/storage path normalization all look correct. The real problems are concentrated in four places:

1. **Authorization gaps outside the main media queries.** Public share links and album detail/list queries do not filter through `media_access` or check that the sharer is still active. Trashed or inaccessible media can leak through them. View-only (level 1) recipients can edit global metadata.
2. **Ways to lose work in durable pipelines:**
   - A race in LLM result receipt acknowledges a valid result and then discards it.
   - Backup processing treats every error as terminal and deletes the staged upload.
   - A dropped chunk upload leaves its session stuck in `writing` until restart.
3. **Transport robustness between Momento and llm-service.** A transient error, a late message, or a peer that stops reading tears down the WebSocket or hangs it. llm-service never detects half-open sockets, so it rejects reconnects with 409.
4. **Persistent panics from user input** (timeline `date_taken` slicing, share-expiry overflow), and expired trash that is only purged at startup.

The web frontend has no security issues. Its problems are UX correctness: multi-tab refresh logout, the search box eating spaces, drag-reorder getting stuck, lost scroll position after trashing, and the AI panel hiding failures. On Android, sign-out crashes when offline, and backup workers can run concurrently on the same assets.

For complexity, most cost comes from triplicated helpers (scheduler lanes, artifact publish, trash loaders) and from very large single files (`executor/sqlite.rs` 7.3k lines, `database/operations/mod.rs` 6k lines). On the frontend it comes from six copies of the media tile, which will block the redesign. None of the first-pass fixes needs a schema or data migration.

---

## Bugs

ID prefixes: B = backend, L = llm-service, W = web, A = Android, I = iOS. Paths are relative to the repo root.

### High

**B-H1 — Public share links ignore trash state, sharer deactivation and `media_access`** (backend)
- Symptom: after the owner trashes a shared photo or is deactivated, the public link keeps serving its metadata and original file until permanent deletion. Album shares also expose co-editor and trashed items.
- Evidence: `src/backend/database/queries/mod.rs` `share::SELECT_BY_TOKEN` (no join to `users`) and `public::SELECT_ALBUM_MEDIA` (no `media_access`, no `deleted_at`). Callers: `load_active_share`, `load_public_share_content`, `load_public_shared_file` and `media_belongs_to_share` in `src/backend/database/operations/mod.rs` (~2027–2101).
- Fix:
  - Join `users.is_active` for `share_links.user_id`.
  - Join `media_access` on `user_id = share.user_id AND deleted_at IS NULL` in all three paths.
  - For album shares, re-check the sharer's album access.
  - Add tests in `tests/backend/routes/public.rs` for trashed media, a deactivated sharer, and a mixed-owner album.
- Risk if deferred: data the owner believes is deleted or hidden stays publicly visible.

**B-H2 — `album/get` and `album/list` bypass `media_access`** (backend)
- Symptom: album detail returns full metadata (filename, GPS, dates) for every `album_media` row. That includes the caller's trashed items and co-editor media the caller cannot access. `album/list` thumbnails and `media_count` are unfiltered as well.
- Evidence: `load_album_detail_record` → `albums::SELECT_MEDIA`, and `SELECT_WITH_THUMBNAILS` / `ranked_thumbnails` in `src/backend/database/queries/mod.rs` (~2262).
- Fix: pass the viewer `user_id` and add `JOIN media_access ma ON ma.media_id = m.id AND ma.user_id = ? AND ma.deleted_at IS NULL` to both queries. Add multi-user tests in `tests/backend/routes/albums.rs`.
- Risk if deferred: violates the AGENTS.md `media_access` contract and is a cross-user metadata leak.

**B-H3 — LLM result acknowledged then discarded when the submission ack and the result cross** (backend)
- Symptom: `prepare_llm_result_receipt` records `state_version = v` while the job is `submitting`. `MARK_SUBMITTED` then bumps the version to v+1. `commit_llm_result_receipt` treats the version mismatch like a terminal job and returns `Ignored`. The transport replies `ResultReceived`, and llm-service deletes the result. The job is stuck in `submitted` until reconciliation requeues it, and inference runs again.
- Evidence:
  - `src/backend/database/operations/mod.rs` ~4750: `status in (completed|failed|cancelled) || job_version != expected` → `Ignored`.
  - `src/backend/database/queries/ai/jobs.rs` `MARK_SUBMITTED` (`state_version + 1`).
  - `src/backend/processor/ai/transport.rs` `finish_result_receipt`.
- Fix: return `Ignored` only for a missing or terminal job. A version mismatch on a live job should return the `Changed`/deferred outcome, so llm-service keeps the result and retries. Add a regression test that runs `MARK_SUBMITTED` between prepare and commit.
- Risk if deferred: wasted GPU work and longer latency. This breaks the "durable receipt before queue deletion" contract.

**B-H4 — Every backup processing error is terminal and deletes the staged upload** (backend)
- Symptom: shutdown ("scheduler is shutting down"), SQLite busy, I/O glitches and "matching media is still importing" all mark the asset failed and queue `backup_failure_cleanup` of the staged file. The phone must upload it again, and may no longer have it.
- Evidence: `process_claimed_asset` in `src/backend/processor/backup.rs` (~306) maps every `Err` to `BackupProcessingTransition::Fail`. `transition_backup_processing` in `src/backend/database/operations/mod.rs` (~3010–3063) queues the cleanup.
- Fix: classify the error. Only hash mismatch and validation/bad-request errors are terminal. Everything else (`Unavailable`, busy, I/O, import conflict) should use `Requeue`. Add a classification test.
- Risk if deferred: silent loss of uploaded backups on every restart that lands mid-processing.

**B-H5 — An interrupted chunk upload leaves the session stuck in `writing` until restart** (backend)
- Symptom: if the connection drops or hits the body idle timeout, the handler future is dropped while the session is `writing`. `abandon_backup_chunk_request` only runs on an `Err` return. New chunks and cancellation are then rejected, and `EXPIRE_SESSIONS` only matches `uploading`. Staging bytes stay on disk until restart.
- Evidence: `upload_chunk` in `src/backend/routes/backup/mod.rs` (~304–356), `serve_connection` idle drop in `src/backend/runtime/http_server.rs` (~155), `RECOVER_WRITING_SESSIONS` in `src/backend/database/queries/backup/mod.rs` (~220).
- Fix: add a drop guard that releases the claim, modelled on `ImportContentHashClaimGuard`. Also have `maintain_backup_sessions` reset stale `writing` rows by `updated_at`.
- Risk if deferred: mobile backups on flaky networks stall until the server restarts.

**A-H1 — Android sign-out crashes when offline or after the session is revoked** (android)
- Evidence: `MomentoRepository.logout()` (`src/android/app/src/main/java/io/github/yzard/momento/core/data/MomentoRepository.kt:52-58`) uses `try { api().logout() } finally { tokenStore.clear() }`, so the network error is rethrown. Both callers launch it on `rememberCoroutineScope` with no handler (`app/MomentoApplication.kt:576-580, :604`).
- Fix: catch the error and treat remote logout as best effort, as iOS already does.
- Risk if deferred: the app crashes in the exact situation where users try to sign out.

**A-H2 — Android backup workers can run concurrently on the same assets** (android)
- Evidence: `momento_backup_now`, `momento_backup_periodic` and `BackupCancellationWorker` use separate unique work names (`feature/backup/BackupScheduling.kt:15-38, 108-125`). No mutex or lock exists. Both workers write the same `$operationId.pending/.original` snapshots (`BackupSnapshot.kt:70, 135-162`).
- Fix: run all three through one unique work chain (`APPEND_OR_REPLACE`), or guard `doWork` with a process-wide `Mutex`.
- Risk if deferred: 409 retries, spurious cancellations, and one worker deleting the snapshot the other is uploading.

### Medium

**B-M1 — Persistent panics from user-controlled input** (backend)
- `timeline_group_key` (`src/backend/routes/media/mod.rs:340-341`) slices `&date_taken[..10]` after a byte-length check. A non-ASCII `date_taken` set through `media/update`, such as `"2024-01-0é…"`, panics every timeline load for every user who can see that item.
- `create_share_link` (`src/backend/routes/share.rs:77`) computes `Utc::now() + Duration::days(days)` with no bound, so a huge value panics.
- Fix:
  - Validate `date_taken` with chrono in `media/update` and use `date_taken.get(..10)`.
  - Cap `expires_in_days` (for example 1..=3650) and use `checked_add_signed`.
  - Add a regression test for non-ASCII dates.

**B-M2 — View-only (level 1) recipients can edit global metadata** (backend)
- Evidence: `prepare_media_update` / `finalize_media_update` (`src/backend/database/operations/mod.rs` ~5234–5252) use `media::SELECT_BY_ID_AND_USER` / `CHECK_EXISTS` without checking `access_level`.
- Fix: require `ma.access_level = 2` and return 403 or 404. Add a test.

**B-M3 — Level-1 shared albums appear in the list but `album/get` returns 404** (backend)
- Evidence: `load_album` → `owns_album` → `albums::CHECK_OWNERSHIP` requires level 2 (`operations/mod.rs` ~1605, 1734). `list_albums` accepts any level.
- Fix: use an any-level read check for `load_album` and keep level 2 for mutations. Fix together with B-H2.

**B-M4 — Expired trash is purged only once, at startup** (backend)
- Evidence: the only caller of `cleanup_expired_trash` is `src/backend/main.rs:120`, before `run_cronjobs`. `src/backend/cronjob.rs` has no trash job.
- Fix: run it periodically from `run_cronjobs`, holding the same durable `FileCleanup` admission.

**B-M5 — One conflicting item fails a whole trash page, and trash over 4096 items cannot be listed** (backend)
- Evidence: `delete_trash_rows` rolls back the whole page on a path conflict (`operations/mod.rs` ~2684). `load_trash` errors past `MAX_API_QUERY_ROWS` or 1 MiB (~2498–2547), and `/trash/list` has no cursor.
- Fix: use a savepoint per row (skip, count, continue) and keyset paging on `(deleted_at, id)`. These are API-additive changes and need no migration.

**B-M6 — WebDAV accepts the default admin credentials before the forced password change** (backend)
- Evidence: `basic_auth_middleware` (`src/backend/webdav/auth.rs`) checks `is_active` and the password, but not `must_change_password` or `admin_password_reset.requires_password_change`.
- Fix: reject authentication while either flag is set. Add a test.

**B-M7 — WebDAV runs a full Argon2 verification and an auth-attempt write on every request** (backend)
- Symptom: a WebDAV client with more than 5 requests in flight hits the 5/60s identity bucket. It gets 429s and a 900 s lockout. Each request costs about 19 MiB of Argon2 work plus two writer-lane transactions.
- Evidence: `basic_auth_middleware`, and `update_bucket` (`operations/mod.rs` ~5937).
- Fix: pre-check the lockout only and count only failures. Cache successful verifications briefly in memory, keyed by user id, `auth_version` and a credential digest.

**B-M8 — Transient errors and late messages tear down the AI WebSocket** (backend)
- Evidence: in `src/backend/processor/ai/transport.rs`, `?` on `reserve_journal_mutation`, `begin_file_operation_publication_durable`, `record_file_entry_published_durable`, and `read_/close_storage_session_durable` propagates to the loop (~387–395) and closes the socket. Messages for jobs removed by `expire_submission_waits` (~1808) return "inactive job" as `Err`.
- Fix:
  - Map executor busy/overload errors to `ResultReceiptDeferred` or a retryable rejection, plus a journal rollback handoff.
  - Log and ignore stale correlations for recently expired job IDs.
  - Keep only protocol violations fatal.

**B-M9 — Momento transport can hang forever on a peer that stops reading** (backend)
- Evidence: `run_transport` (`transport.rs` ~441–470) awaits `sink.send` inside a `select!` arm, so the heartbeat arm never runs while the send is blocked.
- Fix: wrap the send in `tokio::time::timeout(HEARTBEAT_EXPIRY, …)` and treat a timeout as a transport failure.

**L-M1 — llm-service never detects half-open sockets, so it rejects Momento's reconnects with 409** (llm-service)
- Evidence: `ConnectionRegistry::register` (`src/backend_llm/transport.rs:112-117`) rejects a second connection for the same client ID. `run_connection` (`src/backend_llm/routes.rs:130-158`) has no read-idle timeout.
- Fix: add a read-idle timeout of about 90 s (Momento pings every 30 s), or let a newer authenticated generation replace the old connection.

**B-M10 — A duplicate import busy-loops on the SQLite writer while waiting for its twin** (backend)
- Evidence: `import_staged_file_to_completion` (`src/backend/processor/import/mod.rs` ~841–851) only calls `yield_now()` on `Busy` from `acquire_content_hash_claim_on_connection` (~2205).
- Fix: sleep `IMPORT_DATABASE_RETRY_DELAY` as the other retry branches do. Log or flag waits that last unusually long.

**W-M1 — Concurrent refresh in two tabs logs the losing tab out** (web)
- Evidence: refresh tokens rotate (`src/backend/routes/auth.rs` ~182–198). `isRefreshing` in `src/frontend/api/client.ts:19-74` is per tab, and a failed refresh calls `authenticationFailureHandler` straight away. Queued retries never set `_retry`, so extra refreshes widen the window.
- Fix: serialize the refresh with `navigator.locks.request('momento-refresh', …)`. After a refresh failure, retry the original request (or `/user/get`) once before logging out. Set `_retry = true` in `retryAfterCurrentRefresh`.

**W-M2 — Thumbnails and lightbox images break after the access cookie expires** (web)
- Evidence: plain `<img>` GETs bypass the axios refresh interceptor, and `MediaThumbnail` (`components/timeline/PhotoGrid.tsx:285`) and `Lightbox.tsx:263` have no `onError` recovery.
- Fix: on image error, trigger one shared refresh and then retry the image once with a cache-busting parameter.

**W-M3 — The timeline search box eats trailing spaces while you type** (web)
- Evidence: in `useTimelineSearch` (`src/frontend/pages/Timeline.tsx:41-61`), the debounce writes `trim()` to the URL. The URL effect then writes the trimmed value back into `searchInput`, so "new " becomes "new".
- Fix: keep the raw input, trim only when writing the URL and query, and skip URL→input sync when the change came from this component.

**W-M4 — Trashing from the timeline resets it to the top and loses scroll position** (web)
- Evidence: `TimelineView.tsx:112` keys the window on `markerQuery.dataUpdatedAt`. `useTimelineWindow` (`hooks/useTimeline.ts:373-408`) then runs `beginGeneration()`, and `TimelineView.tsx:146-150` resets to `markers[0]`.
- Fix: remove the deleted IDs locally from the loaded entries, or refetch while keeping the current anchor marker.

**W-M5 — Album drag-reorder gets stuck when you drop outside a tile or press Esc** (web)
- Evidence: `useAlbumOrdering` (`components/albums/AlbumView.tsx:110-152`) has no `onDragEnd`, so `draggedId` is never cleared. The tile stays faded, and server sync is blocked.
- Fix: add `onDragEnd` that restores the confirmed order and clears `draggedId`.

**W-M6 — The AI admin panel hides failures** (web)
- Evidence: `useAiActionMutation` (`components/admin/AiPanel.tsx:316-325`) ignores per-feature `results[].outcome/error` from `src/backend/routes/ai/mod.rs:27-55`. `statusQuery.isError` and `cleanMutation` errors are never shown.
- Fix: show non-success outcomes, the status error and the clean error.

**A-M1 — Android backup screen leaks a Room instance and shows stale counts** (android)
- Evidence: `remember { BackupDatabase.create(...) }` in `feature/settings/BackupSettingsSection.kt:166` is never closed. Workers open their own instances, and multi-instance invalidation is not enabled (`core/database/BackupDatabase.kt:145`).
- Fix: use one process-wide database or repository singleton.

**A-M2 — Android backup history is not scoped to the account** (android)
- Evidence: `BackupAssetEntity` has no user or origin column, and logout only clears tokens. After switching accounts, assets completed for user A are skipped for user B. iOS keys its store by `sha256(origin:userId)` (`src/ios/App/AppModel.swift:46`).
- Fix: stop backup work and clear `backup_assets` on logout, or key the database per account. Clearing on logout needs no schema change.

**I-M1 — iOS: one corrupt backup record stops all backups** (ios)
- Evidence: `BackupStore.records()` (`src/ios/Feature/Backup/BackupRecord.swift:87-91`) decodes every JSON file with a throwing `map`.
- Fix: skip or quarantine records that fail to decode, and log them.

### Low

- **B-L1** Admin password reset (`prepare_admin_password_reset`, `operations/mod.rs` ~5541) deletes refresh tokens but does not bump `auth_version`, so live JWTs keep working until they expire. Fix: increment `auth_version` in the same statement.
- **B-L2** `pending_error_response` (`src/backend/error.rs`) replaces every 4xx `detail` with the canonical reason phrase. Users see "Bad Request" instead of messages like "Password must be at least 8 characters", which falls short of the `{"detail": ...}` contract. A new password over 1024 bytes returns 500. Fix: pass fixed 4xx messages through, keep 5xx details hidden, and validate password length in the route. *Check whether the redaction was intentional before changing it.*
- **B-L3** Range/conditional handling (`src/backend/routes/file_stream.rs`):
  - The ETag is always weak, so any `If-Range` gets a full 200 (resumed downloads restart) and `If-Match` fails with 412.
  - Malformed or multi-range headers return 416; RFC 9110 says to ignore them.
  - Fix: emit a strong ETag and treat an unparseable `Range` header as absent.
- **B-L4** Usernames are not validated but become WebDAV path components (`user_storage_path`, `src/backend/webdav/handler.rs:2089`). Fix: restrict them to `[A-Za-z0-9._-]` with no leading dot. Existing usernames are unaffected; validation applies only on create.
- **B-L5** `update_album` stores `cover_media_id` without an access check, and the foreign-key error reveals whether a media id exists.
- **B-L6** A temporary-admin login returns a refresh token that is never stored, so refreshing with it always fails.
- **B-L7** The WebDAV ready record is deleted without a version check (`run_webdav_import_cycle` / `delete_ready_paths`, `processor/import/mod.rs` ~2653–2841). A file re-uploaded during an import is never imported.
- **B-L8** The missing-video-frame repair replaces `media_ai_inputs` but not the job's `llm_job_inputs` snapshot (`operations/mod.rs` ~4215–4348). If ffmpeg output differs byte for byte, the job fails permanently with `Changed`. Fix: delete the snapshot rows in the repair transaction.
- **L-L1** Cancelling during a multi-input upload deletes `.tmp/<job>` under a live `QueueStaging`. The next chunk then gets ENOENT and the socket closes (`src/backend_llm/scheduler.rs:415-424`, `routes.rs:453-476`).
- **L-L2** llm-service does blocking `std::fs` work and fsyncs, and takes a `std::sync::Mutex<ContentStore>`, on Tokio threads (`src/backend_llm/scheduler.rs:127-460`). Fix: use `spawn_blocking`.
- **L-L3** `/health` and `/ready` block during model activation because `process_cycle` holds `manager.lock()` across the load (`scheduler.rs:711, 803`). Fix: publish the active model name through a `watch` channel.
- **L-L4** `validate_api_key` (`src/backend_llm/routes.rs:643-652`) compares with `==`. Fix: use a constant-time compare.
- **W-L1** The Deduplicate selection bar is hidden during `isFetching`, which includes `fetchNextPage` (`pages/Deduplicate.tsx:310`). Fix: use `isLoading`.
- **W-L2** Errors are swallowed in two places. In face rejection, `pages/Faces.tsx:517` makes an extra raw `getGroup` call and closes the view if it fails. A failed map cluster click only logs to the console, and a slower earlier response can open the wrong cluster (`pages/Map.tsx:26`).
- **W-L3** Each scroll event runs `querySelectorAll` and `getBoundingClientRect` over up to 600 tiles (`hooks/useTimelineNavigation.ts:79-178`), and `mergeTimelinePages` re-sorts on every render. Fix: throttle with rAF and memoize.
- **W-L4** `useCollectionScrollAnchor` in `pages/Places.tsx:63` does nothing, because `PlaceCard` has no `data-collection-key`.

---

## Architecture / complexity

| ID | What is overly complex | Simpler alternative | Effort | First pass? |
|----|------------------------|---------------------|--------|-------------|
| C1 | `submit_cpu/file/sqlite`, `flush_*` and `reject_all_waiters` are three copies differing only by type (`src/backend/runtime/scheduler.rs:859-1020`) | One generic `Lane<C>` plus a small `ExecutorCommand::reject` trait | S | Yes |
| C2 | Three near-identical publish loops, `prepare_*` and `cancel` bodies in `src/backend/processor/artifact.rs` (~52–471) | One shared publish helper parameterised by artifact kind | S | Yes |
| C3 | Three near-identical trash row loaders (`operations/mod.rs` ~2570–2655) | One loader taking the query and parameters; makes B-M5 easier | S | Yes (with B-M5) |
| C4 | Queue-state directory names repeated as about six differing string arrays in `src/backend_llm/scheduler.rs`. `cancel_jobs` re-reads every manifest for each job | `QueueState` enum with named state sets plus one `find_job()` | S | Yes |
| C5 | Compatibility shim in `recover_queue` that resurrects "older version" failed results by error-string prefix (`backend_llm/scheduler.rs:1687-1716`), contrary to AGENTS.md | Delete it | S | Yes |
| C6 | `ResultReceiptDeferred{retry_after_ms:1_000}` built 13 times and repeated `finish_invalid_result` blocks in `processor/ai/transport.rs` | `defer()` / `invalid()` helpers (about −300 lines). Makes the fatal-vs-deferred choice in B-M8 auditable | S | Yes (do before B-M8) |
| C7 | Small auth leftovers: `is_password_change_route` lists paths both with and without `/api/v1`, and the prefixed ones never match (`auth/extractors.rs`); the custom `FromRef` trait duplicates Axum's; a hand-rolled `mod hex`, three SHA-256 wrappers and an unused `_user_id` in `jwt.rs`; duplicate cookie parsing in `routes/public.rs`; an empty `routes/internal/` | Use `axum::extract::FromRef`, the `hex` crate, one `sha256_hex` and the `auth/cookies.rs` helpers; delete the dead entries | S | Yes |
| C8 | Two import retry loops with different delay policies (`import_staged_file_to_completion`, `run_import_recovery_queue`). The split caused B-M10 | One retry policy function used by both | M | Optional |
| C9 | About 70 `*_durable` / 78 `*_request` thin wrappers in `executor/sqlite.rs` (and similar in `io.rs` and `cpu.rs`). Each new operation needs about 5 edits in a 7.3k-line file | Pass `SubmissionMode` explicitly and drop the paired wrappers | M | No (later) |
| C10 | Two parallel capacity layers: `SchedulerIngress` pending counter plus per-source admission. A durable holder can still fail fast on ingress, which triggers B-M8 | Let a durable admission carry its ingress credit | M | No (design review) |
| C11 | `database/operations/mod.rs` (6k lines) and `executor/sqlite.rs` (7.3k) are not grouped by resource, which AGENTS.md asks for | Split by resource (trash, backup, import, metadata, llm, auth) | L | No |
| C12 | Web: six media-tile implementations (`PhotoGrid` `MediaItem`, `AlbumMediaItem`, `DuplicateMediaCard`, Trash tile, `FaceGroupCard`, `PlaceCard`); no `components/ui` primitives; Tailwind strings copied many times; `Faces.tsx` 690 lines | Extract `MediaTile`, `CollectionCard`, `Button`, `PageState` and `SelectionBar`; split `Faces.tsx` into list and detail | M | No; do it as the first step of the redesign |
| C13 | Web lazy-image layers: `utils/assetUrlLoader.ts` wraps synchronous URL builders in an async class, `hooks/useLazyImage.ts` adds an IntersectionObserver per tile, and `placesApi.getCover` is async for no reason | Native `<img loading="lazy">` | S | Optional (fold into C12) |
| C14 | Web: `usePollingStatus`, `useManagedUsers` and `AddToAlbumModal` manage fetch state by hand beside React Query | Use React Query `refetchInterval` and the existing `useAlbums` / `useCreateAlbum` | S | Yes |
| C15 | Web: hand-rolled two-way timeline paging with its own LRU cache and generation refs (`hooks/useTimeline.ts`, `useTimelineNavigation.ts`, ~640 lines) | `useInfiniteQuery` with `getPreviousPageParam` and `maxPages` | L | No |
| C16 | Web: the `useAuthenticationActions` options object is rebuilt on every render, so all its `useCallback`s and the context value churn (`context/AuthContext.tsx:36-130`) | A stable ref or explicit dependencies | S | Yes |
| C17 | Android has no app-level data layer: composables and workers each build their own database, repository and token store; `MomentoApplication.kt` is 936 lines | One application-scoped container with ViewModels (also fixes A-H2 and A-M1) | M | Only the minimal singleton needed for A-H2/A-M1 |

---

## Recommended first implementation pass

Ordered by risk reduction per unit of effort. None of these needs a schema change, a data migration or a rewrite. Each item should come with the regression test noted in its bug entry.

1. **B-H1** Public share queries: add the `users.is_active` and `media_access` joins (`share::SELECT_BY_TOKEN`, `public::SELECT_ALBUM_MEDIA`, `media_belongs_to_share`), with tests.
2. **B-H2 + B-M3** Album queries: filter by viewer through `media_access`; make `load_album` accept any access level for reads.
3. **B-M2** Require `access_level = 2` for `media/update`.
4. **B-M1** Validate `date_taken` on update and use `get(..10)` in `timeline_group_key`; cap and checked-add `expires_in_days`.
5. **B-M6** Reject WebDAV authentication while `must_change_password` or a reset is pending.
6. **B-H4** Classify backup processing errors so only terminal errors `Fail`, and the rest `Requeue`.
7. **B-H5** Add a drop guard for the backup chunk claim, plus stale-`writing` recovery in `maintain_backup_sessions`.
8. **C6, then B-H3** Add the transport reply helpers, then return a deferred outcome (not `Ignored`) on a version mismatch for a live LLM job. Add the prepare/ack/commit race test.
9. **B-M8 + B-M9** Make executor busy/overload and stale-correlation messages non-fatal; add a send timeout in `run_transport`.
10. **L-M1** Add a read-idle timeout in llm-service `run_connection`, and also **L-L4** (constant-time key compare) and **L-L3** (lock-free health).
11. **B-M4** Run `cleanup_expired_trash` periodically from `run_cronjobs`.
12. **B-M10** Add the retry delay in `import_staged_file_to_completion`.
13. **B-L1** Bump `auth_version` on admin password reset.
14. **W-M1** Serialize refresh across tabs (`navigator.locks`), retry once before logout, and set `_retry` on queued requests.
15. **W-M3, W-M5, W-M6, W-L1, W-L4** Small, self-contained frontend fixes (search trim, `onDragEnd`, AI panel errors, Dedup bar, Places anchor).
16. **A-H1** Make Android logout best effort; **A-H2 + A-M1** add a single process-wide `BackupDatabase` and serialize backup work with one unique chain or a mutex; **A-M2** clear backup state and cancel work on logout. Build and verify only through `./build_android_client.sh verify`.
17. **I-M1** Skip or quarantine iOS backup records that fail to decode.
18. Cleanup in the same pass, because it is low risk and touches already-edited files: **C1, C2, C3 (with B-M5's savepoint per row), C4, C5, C7, C14, C16**.

Left out of the first pass on purpose: B-M5 keyset paging (an API addition needing client updates, so a good second item), B-M7 WebDAV auth caching (needs a security design decision), W-M2 and W-M4 (they interact with the timeline paging redesign C15), and C8–C13, C15 and C17 beyond the minimum.

---

## Out of scope / needs user decision

- **B-L2 error detail redaction:** confirm whether replacing 4xx `detail` with reason phrases was deliberate (anti-enumeration) before exposing messages again.
- **B-M7 WebDAV credential caching:** caching successful Basic-auth verifications trades a small revocation delay for throughput. Choose the TTL, and decide whether to tie it to `auth_version`.
- **Android Room upgrade crash:** `BackupDatabase` `version = 5` has no migrations or fallback (`core/database/BackupDatabase.kt:140-148`), so devices with older schemas crash on open. AGENTS.md forbids migrations; it needs a decision on an explicit "reset backup state" flow versus `fallbackToDestructiveMigration` for this local cache-like store. Destructive reset of on-device state **requires user approval**.
- **B-L4 username validation:** validating new usernames is safe. Renaming existing users whose names contain `/` would move WebDAV trees and **requires user approval**; check first whether any exist.
- **Large refactors (C9, C10, C11, C15, C17):** worth doing, but each is its own pass. C10 changes scheduler semantics and should get a design review against `docs/architecture/execution.md`.
- **Shared API schema** (OpenAPI or similar) so the Kotlin, Swift and TypeScript models cannot drift from Axum. Good groundwork for the redesign, but a separate decision.
- **iOS background uploads:** they use an ephemeral `URLSession` in a `BGProcessingTask`, so uploads stop when the app is suspended. Moving to a background `URLSession` is a product and architecture choice for the redesign.
- **The Apple glass UI redesign** is a separate later task. C12 (shared tile and UI primitives) is the recommended first step for it.
