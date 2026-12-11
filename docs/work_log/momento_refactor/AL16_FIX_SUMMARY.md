# AL-16 backend CPU fix

The working tree on `main` contains the fix against `adef50c`. All 715 backend tests passed. Verification used local disposable databases. Production CPU usage and end-to-end NAS timings remain unmeasured.

## 3.1 Journal maintenance

- Receipt deletion now checks one journal group by primary key. The receipt must be cleaned, discarded, or failed, and its last update must be at least seven days old. Its group must be cleaned or rolled back.
- Receipt selection merges three ordered reads from the existing `idx_llm_result_receipts_state` index. The oldest eligible receipts come first, with job ID as the tie-breaker.
- Metadata destination-claim retirement also uses a correlated existence check. `PRUNE_GROUP` already targets one primary key. Its selector now skips both kinds of protected groups, so a retained receipt or metadata cleanup operation cannot block an unrelated prune page.
- Each of the four phases gets its own bounded SQLite writer operation, deadline, and immediate transaction. The page limits remain 256 retry receipts, 64 result receipts, 32 compactions, and 32 prunes.
- Each page reports committed counts and any phase errors. The hourly worker releases and reacquires Maintenance admission while any phase returns a full page. A failed phase waits for the next scheduled pass. The other phases can finish draining. The worker logs the totals once per pass.
- The compaction update still checks the selected group version. A stale version rolls back the entire compaction page, including entry deletion.

## 3.2 Expired trash

Expired cleanup processes eight access rows per page. Startup reacquires FileCleanup admission with `RecoveryHandoff`. Periodic cleanup reacquires it with `NewClaim`. A cleanup pass keeps one expiration cutoff across its pages.

User-initiated empty-trash keeps its 128-row limit. Both paths use the existing per-row savepoints, access counts, and committed cleanup journal. Empty face-group cleanup still runs once on a page that permanently deletes media.

The optional explicit receipt delete was omitted. SQLite still enforces the media cascade, and the investigation supplied no measured benefit for the additional write.

## 3.3 Deduplicate finalization

The band query starts from the source bands, finds candidate IDs through the existing band index, and fetches the corresponding vectors by primary key. Its three bindings are source ID, cursor, and limit. The time query uses unary `+` on the media ID bounds to select the capture-time index. Both queries retain ascending ID order, strict cursor bounds, and the 64-row limit.

The API and cron start path creates the run and its clustering jobs in the same transaction. A separate callable queue helper previously checked only run status. It now checks for finalization state inside its transaction before changing indexes or inserting jobs.

Job repair, input snapshots, and the pending-job count run before finalization initializes. Later pages use the persisted finalization state. Cancellation still takes precedence. The daily run still compares all indexed sources. Item 3.3.4 was explicitly excluded.

## Files changed

Paths are relative to `/home/zyin/dev/momento`.

| Files | Change |
|---|---|
| `src/backend/io/journal.rs`, `src/backend/executor/sqlite.rs` | Bounded maintenance phases, writer dispatch, committed counts, and failures |
| `src/backend/main.rs`, `src/backend/cronjob.rs`, `src/backend/routes/trash/mod.rs` | Maintenance draining and per-page trash admission |
| `src/backend/database/queries/file_operations.rs` → `src/backend/database/queries/file_operations/mod.rs` | Receipt, compaction, and prune page SQL |
| `src/backend/database/queries/mod.rs` → resource modules `src/backend/database/queries/metadata/mod.rs` and `src/backend/database/queries/deduplicate/mod.rs` | Extracted both affected SQL resources and updated their queries. The parent module still registers them. |
| `src/backend/processor/deduplicator.rs` | Job admission, finalization gate, and candidate bindings |
| `tests/backend/database/queries/file_operations.rs` → `tests/backend/database/queries/file_operations/mod.rs` | Mirrored the query module move |
| `tests/backend/database/queries/mod.rs`, `tests/backend/database/queries/deduplicate/mod.rs` | Moved the existing visible-cluster query test to its mirrored module |
| `tests/backend/io/journal.rs`, `tests/backend/routes/admin/file_operations.rs`, `tests/backend/routes/trash/mod.rs`, `tests/backend/processor/deduplicator.rs` | Regression coverage described below |

## Regression tests

- Journal backlog coverage uses 2,048 groups and 133 result receipts. Across pages, maintenance expired 130 receipts, compacted 2,047 groups, and pruned 2,045 groups. Three receipts remained protected by age, receipt state, or group state. Direct delete attempts exercised each retention guard and the SQLite RESTRICT foreign key.
- The receipt plan test checks for a group lookup without a list subquery. It also checks for indexed receipt selection without a temporary sort.
- An injected version change makes compaction fail after it deletes an entry. The test checks that the detail and original version survive. Earlier receipt expiration and later pruning both commit. Compaction succeeds on retry.
- The admin test checks a full 256-row retry page followed by one remaining row. It also checks the original expired-result count, compaction detail, prune count, and drain stop condition.
- An injected failure on the ninth expired trash item proves the first eight permanent deletions commit. A subsequent pass drains the remainder across pages and preserves shared access and recent trash. The conflict test also exercises expired cleanup and checks that its savepoint preserves access.
- The deduplicate test runs finalization on two copies of a deterministic 78-media fixture. One uses indexed SQL. The reference enumerates eligible pairs in Rust. The test compares every page and exhaustion flag, the complete candidate sets, edge endpoints and metrics, published membership, representatives, and member metrics. Both candidate families cross the 64-row boundary.
- A late-input test checks that an existing finalization neither admits a new job nor requeues an earlier failure. Existing tests also cover repair before initialization, cancellation, and resumption from durable state.

## Commands and results

Host setup from the repository root:

```bash
mkdir -p build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp TEMP=/home/zyin/dev/momento/build/tmp TMP=/home/zyin/dev/momento/build/tmp
cd src/backend
```

| Command | Result |
|---|---|
| `cargo test --release --test integration --no-run` | Baseline integration target compiled |
| `cargo fmt` and `cargo fmt --check` | Passed |
| `cargo clippy --release --all-targets` | Passed with warnings, zero errors |
| `cargo test --release --test integration io::journal::` | 11 passed, 0 failed |
| `cargo test --release --test integration processor::deduplicator::` | 15 passed, 0 failed |
| `cargo test --release --test integration routes::trash::` | 4 passed, 0 failed |
| `cargo test --release --test integration routes::admin::file_operations::` | 6 passed, 0 failed |
| `cargo test --release --test integration database::queries::` | 15 passed, 0 failed |
| `cargo test --release --test integration database::schema::` | 17 passed, 0 failed |
| `cargo test --release --test integration cronjob::` | 8 passed, 0 failed |
| `cargo test --release --all-targets` | 69 library tests and 646 integration tests passed. Binary target had 0 tests. Total 715 passed, 0 failed, 0 ignored. |

The focused runs overlap the full suite. From the repository root, `git diff --check` passed. The schema and component manifests have no changes.

## Synthetic query timings

Python SQLite 3.54.1 used an in-memory database with the repository schema and foreign keys enabled. The fixture contained 20,000 indexed media, 40,000 bands, 20,000 terminal groups, and 8,000 expired receipts. Values are medians of seven warm runs after one warm-up. Baselines used SQL from `adef50c`.

| Operation | Baseline | Working tree | Rows |
|---|---:|---:|---:|
| Delete 64 expired receipts in one transaction, then roll back | 125.806 ms | 0.402 ms | 64 |
| Select one expired receipt page | 3.148 ms | 0.036 ms | 64 |
| Select band candidates for source 19,000 | 8.313 ms | 0.006 ms | 9 |
| Select time candidates for source 19,000 | 0.538 ms | 0.003 ms | 2 |

The old and new reads returned identical IDs. Both delete forms affected all 64 rows. Query plans showed the existing band and capture-time indexes and an ordered merge for receipt selection.

All changes remain uncommitted and local. No deployment, production cleanup, schema change, or version bump was performed.
