# AL-16 / t59u — momento-api CPU on NAS: investigation report

Investigation was read-only. No container, config, database, cache or compose file was changed. The only
writes on the NAS were a temporary read-only `.backup` copy of the DB in tmpfs, `/tmp/al16_dbcopy/`, used
for rollback-only timing experiments, and a log dump in `/tmp/al16_momento_logs.txt`. Both were deleted
afterwards. Raw samples and the SQL used are in `/home/zyin/momento_refactor/al16_samples/`.

Image `zhuoyin/momento:latest` (20261201-adef50c), container started 2026-12-01T10:49:03Z, RestartCount 0.
Repo HEAD `adef50c`.

## TL;DR

The service is **not continuously pegged**. All of the CPU comes from one OS thread,
**`momento-sqlite-writer`** (SQLite writer lane, worker index 0, `src/backend/executor/sqlite.rs:5541-5551`).
That thread uses 98 % of the process's total CPU. It runs at 100 % of one core in three recurring bursts.
Each burst comes from slow SQL that grows with accumulated data:

| # | Burst | When (UTC / New York) | Length | Writer CPU/day | Cause |
|---|-------|------------------------|--------|----------------|-------|
| A | Scheduled **deduplicate finalization** | daily 08:00:00 → 08:42:30 / 03:00 → 03:42 | ~42 min | ~2 500 s | O(N²) candidate queries: each page scans every lower `media_similarity_index` row (`SELECT_BAND_CANDIDATE_PAGE`, `SELECT_TIME_CANDIDATE_PAGE`) |
| B | **Journal maintenance** (`maintain_file_operation_journal`) | hourly, drifting +30 s/h (now ~xx:13:37) | 30 s, then **interrupted** | ~720 s | `DELETE_EXPIRED_LLM_RESULT_RECEIPT` rebuilds a 312 k-entry `IN (SELECT …)` list on every row delete. The transaction always hits the 30 s deadline and rolls back, so the backlog never drains |
| C | **Expired-trash cleanup** (`delete_expired_trash_page`) | hourly, drifting +30 s/h (now ~xx:12:13) | 30 s, then **interrupted** | ~720 s | Each `DELETE FROM media` cascades into a full scan of `llm_result_receipts` (166 k rows, no `media_id` index), about 0.48 s each on ZFS. 43 media don't fit in 30 s, the transaction rolls back, and it retries next hour |
| D | Face-grouping run (lower priority) | daily 09:00:00 → 09:05:32 | ~5.5 min | ~212 s | Daily full regroup. Not analysed in depth |

The "99 %" report most likely came from someone seeing burst A (03:00–03:42 New York). The
orchestrator's 51 % sample at 03:42 New York (08:42 UTC) caught its final seconds: run 90 completed at
08:42:30 UTC. In docker stats terms, 100 % means one of 8 cores.

B and C are **self-perpetuating failures**. Neither has committed any work since at least 2026-09-14
(`max(updated_at)` of compacted journal groups is `2026-09-14 21:05:30`). They will burn about 60 s of
CPU every hour forever, and their backlog keeps growing. A gets slower as the library grows (O(N²)).

## 1. Observed CPU evidence

### Cumulative, since start (sampled 2026-12-03 08:43:31 UTC / 03:43:31 New York)

- Process `momento-api` (host PID 184644, child of tini 184604): `ps TIME 02:10:54`. utime 248 598 +
  stime 536 852 ticks = **7 854 s** (CLK_TCK 100) over 165 268 s of uptime. That is **4.7 % of one core
  on average**, and `ps %CPU` reported 4.7.
- Per thread (`/proc/184644/task/*/stat`, utime + stime in s):
  - `momento-sqlite-` (tid 184894 = **`momento-sqlite-writer`**, the first SQLite thread spawned):
    **2 431 user + 5 276 sys = 7 707 s (98.1 % of process CPU, 68 % kernel)**
  - `momento-schedul` 24.6 s; `momento-io-netw` ×2 ≈ 18.8 s each; `momento-r2d2-ma` 4.7 s
  - each `momento-cpu-0..7` ≈ 4 s; `momento-sqlite-` readers 1.4–4 s; `momento-io-file-*` ≈ 6 s each
- The CPU workers, HTTP threads and readers are essentially idle. Nothing is spinning in tokio. The
  container has no child processes (no ImageMagick or ffmpeg). The load average was 0.73.
- Writer thread: `voluntary_ctxt_switches 533 613`, `nonvoluntary 127 243`. State `S` while idle.
- The high **system** share comes from SQLite `pread()` page reads through **ZFS** (`/data` is zfs). The
  app uses `mmap_size=0` and an 8 MiB `cache_size` (`src/backend/database/pool/mod.rs:145,546-548`). The
  same full scan of `llm_result_receipts` took **0.48 s (0.45 s sys) on the live ZFS file** and **0.036 s
  on a tmpfs copy**.

### Idle window: 2026-12-03 08:43:42–08:50:37 UTC (03:43:42–03:50:37 New York), 83 samples every ~5 s

Writer ticks did not change (243106/527633). `docker stats` showed 0.00 % in 77 samples and at most
0.63 %.

### Gap window: 08:50:37 → 09:11:30 UTC

The writer grew by **212.3 s**, with no HTTP requests in the logs. The only log line was
`09:00:00 Scheduled AI task queued task="face_detection" queued=0`. The DB shows face-grouping run 79
running `2026-12-03 09:00:00 → 09:05:32` (burst D). Runs 76–78 took the same ~3.5–5.5 min daily at 09:00.

### Maintenance window: 09:11:30–09:18:18 UTC, writer sampled every 2 s (`al16_samples/window.txt`)

| Burst (UTC) | New York | Writer CPU | user / sys | Matching log line |
|---|---|---|---|---|
| 09:12:13 → 09:12:45 | 04:12:13 → 04:12:45 | 27.6 s (≈199 ticks per 2 s = 100 % of a core) | 1.6 / 26.0 | `09:12:43.936 WARN Periodic expired trash cleanup deferred error=Database operation timed out: delete_expired_trash_page DatabaseTimeout: interrupted` |
| 09:13:35 → 09:14:08 | 04:13:35 → 04:14:08 | 29.3 s (100 % of a core) | 17.3 / 12.1 | `09:14:07.852 WARN File-operation journal maintenance failed: maintain_file_operation_journal DatabaseTimeout: interrupted` |

The writer was 0 between and after the bursts. The WAL stayed at 5 871 032 bytes, because every interrupted
transaction rolls back.

### Quiet window: 09:19:53–10:04:04 UTC (04:19:53–05:04:04 New York), writer checked every 2 s

The writer grew by only **0.04 s** (797 656 → 797 660 ticks), all of it at the 10:00:00
`Scheduled AI task queued task="image_aesthetics" queued=0` tick. So the hourly AI schedule ticks are
cheap. Only the dedup and face-grouping schedules (08:00 and 09:00) plus the two hourly maintenance jobs
burn CPU.

### Logs (whole container lifetime, 939 lines)

- `delete_expired_trash_page DatabaseTimeout` appears **46×** and `maintain_file_operation_journal
  DatabaseTimeout` appears **46×**, once per hour each. The first was at startup
  (`10:49:43 Expired trash cleanup deferred`). The period is 3 600 s plus the 30 s timeout, which
  explains the +30 s/h drift (07:11:43 → 08:12:13 → 09:12:43).
- No panics, no retry storms, no client polling storm. HTTP volume is tiny (for example 126 lines in
  08:00–09:00). There are a few 401s from expired tokens and one burst of 512 rejected unknown public
  paths at 2026-12-01 20:38. None of that touches the writer.
- `Starting scheduled deduplicate scan … 08:00:00` daily. Then `Scheduled AI task queued
  task="deduplicate" queued=0`: no new LLM work, but finalization still recomputes everything.

### Writer CPU budget reconciliation

Estimated contributions per day:

- A: ≈ 2 500 s (42.5 min at ~100 %, consistent with the timing in §2.3)
- B + C: 48 × ~29 s ≈ 1 400 s
- D: ≈ 212 s

That totals ≈ 4 100 s/day. Measured: 7 707 s / 1.913 days = **4 030 s/day**. These three bursts plus face
grouping account for essentially all of it.

## 2. Root causes

### 2.1 (B) Journal maintenance can never finish, so the backlog grows forever

Code path:

- Hourly loop: `src/backend/main.rs:72-105` calls
  `refresh_token_sqlite.maintain_file_operation_journal_durable()`. That reaches
  `src/backend/executor/sqlite.rs:4353` and then `crate::io::journal::maintain_file_operation_journal`
  (`src/backend/io/journal.rs:1740-1860`).
- All phases run in **one** `BEGIN IMMEDIATE` transaction:
  1. expired retry receipts (≤256)
  2. expired LLM result receipts (≤64)
  3. compaction of ≤32 `full` groups
  4. prune of ≤32 compacted groups
- The 30 s budget comes from `SQLITE_OPERATION_TIMEOUT` (`src/backend/executor/sqlite.rs:64`). It is
  enforced by the progress handler installed at `sqlite.rs:5782-5788`. When the handler fires, SQLite
  returns `SQLITE_INTERRUPT`, the whole transaction rolls back, and the loop logs at `main.rs:92` and waits
  an hour.

The slow statement is `src/backend/database/queries/file_operations.rs:298`:

```sql
DELETE FROM llm_result_receipts WHERE job_id = ? AND state IN (...) AND updated_at <= datetime('now','-604800 seconds')
  AND journal_group_id IN (SELECT id FROM file_operation_groups WHERE state IN ('cleaned','rolled_back'))
```

The plan is `LIST SUBQUERY 1 … SEARCH file_operation_groups USING COVERING INDEX
idx_file_operation_groups_state … CREATE BLOOM FILTER`. Every execution materializes all ~312 k
cleaned/rolled_back group ids. This query was introduced in `28624dd` (2026-09-13). Measurements:

- On the live DB, the predicate for one real expired job id took 1.40–1.51 s (sys-heavy). The `EXISTS`
  form took **0.35 ms**.
- On the tmpfs copy, with FKs on, 8 MiB cache and `mmap_size=0`, inside `BEGIN IMMEDIATE … ROLLBACK`:
  **64 × current DELETE = 27.19 s** vs **64 × EXISTS rewrite = 0.027 s**, both deleting 64 rows. On ZFS
  the current form is much slower again, so it can never fit in 30 s.
- `SELECT_EXPIRED_LLM_RESULT_RECEIPTS` (`file_operations.rs:297`) costs another 1.6–1.8 s on ZFS (temp
  B-tree sort over 165 786 eligible rows).

DB state (read-only queries on the live DB):

| Item | Value |
|---|---|
| `llm_result_receipts` | 165 793 rows (165 790 `cleaned`, 3 `discarded`). **165 786 are already expired** (>7 days and group terminal) |
| `file_operation_groups` | 316 813 total: `cleaned/full` 271 950, `rolled_back/full` 40 223, so **312 173 compaction candidates**. `cleaned/compacted` 4 629, `rolled_back/compacted` 11, so 4 640 prune candidates |
| `file_operation_entries` | 444 638 |
| Last compaction ever committed | `2026-09-14 21:05:30` |

Even after the fix, draining at 64 receipts and 32 groups per hour would take ~108 days for the receipts
and ~1.1 years for compaction. The fix therefore also has to drain in a bounded loop.

### 2.2 (C) Expired-trash deletion times out on an unindexed FK cascade

Code path:

- `src/backend/cronjob.rs:149-196`: an hourly `cleanup_expired_trash`, plus one run at startup from
  `main.rs:123`.
- That calls `src/backend/routes/trash/mod.rs:180-203`. The page size is `TRASH_DELETE_PAGE_SIZE = 128`
  (`trash/mod.rs:20`).
- Then `delete_expired_trash_page` → `delete_trash_rows` (`src/backend/database/operations/mod.rs:2689-2786`).
  For each row it runs a savepoint, `DELETE_ACCESS`, `prepare_committed_cleanup`, and
  `DELETE FROM media WHERE id = ?` (`queries/mod.rs:1810`).

`llm_result_receipts.media_id REFERENCES media(id) ON DELETE CASCADE` has **no index**. The plan for
`SELECT 1 FROM llm_result_receipts WHERE media_id = ?` is `SCAN llm_result_receipts`. On live ZFS that
takes 0.40–0.49 s, ~95 % sys, once per deleted media. There are 43 expired candidates (52 trashed rows in
total; oldest `deleted_at` 2026-10-20T13:09:03Z). With 339 cascaded `llm_jobs` and receipts plus journal
inserts on top, the page exceeds 30 s. The measured burst was 27.6 s of CPU, **94 % sys**, before the
interrupt.

On the tmpfs copy the full 43-media cascade (2 417 row changes) took 3.80 s. With a temporary
`llm_result_receipts(media_id)` index, including building it, it took 0.46 s. The production slowdown is
the ZFS page-read cost of those 43 full scans, about 0.48 s × 43 ≈ 21 s before any other work.

The other unindexed media FKs scan small or empty tables: `share_links` 0 rows, `backup_assets` 9 754,
`albums`, `media_similarity_*` currently empty. They are negligible today.

Note: once 2.1 is fixed and expired receipts are pruned, `llm_result_receipts` shrinks to ~7 days of
receipts and this scan becomes cheap. Fixing B therefore mostly fixes C as well. C still needs its own
bound (see 3.2).

### 2.3 (A) Daily deduplicate finalization is O(N²) on the writer

Code path:

- `main.rs:164-193` → `processor::deduplicator::finalize_ready_runs` (`src/backend/processor/deduplicator.rs:261-286`).
- That loops `load_deduplicate_finalization_work`, a **write-lane** operation, and
  `load_finalization_work` (`deduplicator.rs:288-334`).
- Comparison pages come from `load_comparison_work` (`deduplicator.rs:610-682`).
  `FINALIZATION_PAGE_SIZE = 64`.

The run recompares **every** indexed media (18 936) every day even when nothing changed (`queued=0`).
Runs 88, 89 and 90 all report the same totals (18 936 / 118 357 / 4 069) and each took ~40–42 min:

| Run | Start (UTC) | End (UTC) |
|-----|-------------|-----------|
| 88 | 2026-12-01 08:00:00 | 08:40:09 |
| 89 | 2026-12-02 08:00:13 | 08:40:42 |
| 90 | 2026-12-03 08:00:00 | 08:42:30 |

Per-source candidate queries scan every lower `media_id`:

- **`SELECT_BAND_CANDIDATE_PAGE`** (`src/backend/database/queries/mod.rs:2127-2147`). Plan:
  `SEARCH candidate USING INTEGER PRIMARY KEY (rowid>? AND rowid<?)` plus a `CORRELATED SCALAR SUBQUERY`
  per candidate. It walks all lower ids and probes their bands, so total work is O(N²/2). Live: source
  15000 → 0.100–0.158 s; source 3000 → 0.020 s.
  A **band-driven rewrite** takes 0.16 ms with plan `LIST SUBQUERY … idx_media_similarity_bands_lookup
  (band_index=? AND band_value=? AND media_id>? AND media_id<?)` then `rowid=?`. Equivalence check over
  200 sampled sources: **1203 vs 1203 candidates**.
- **`SELECT_TIME_CANDIDATE_PAGE`** (`queries/mod.rs:2149-2161`). The planner picks the rowid range, not
  `idx_media_similarity_capture_time`, and reads embedding BLOB rows for every lower id. Live: 62 ms vs
  **0.14 ms** through the capture-time index.
- Every step also re-runs `REQUEUE_MISSING_INPUT_JOBS` (`queries/mod.rs:1919`, 46 ms on live: it walks all
  10 113 `failed` `llm_jobs` through `idx_llm_jobs_claim`), `SNAPSHOT_QUEUED_INPUTS` and
  `COUNT_PENDING_JOBS`. That happens about 40 000 times per run, even though run 90 has 0 jobs.

Estimate: 18 936 × (~0.08 s near-dup + ~0.06 s burst + ~0.05 s per-step overhead) ≈ 3 600 s worst case,
≈ 2 500 s observed. This matches the 42-minute daily burst and grows quadratically with the library.

### 2.4 (D) Face grouping

The run starts at 09:00 daily and takes ~3.5–5.5 min, with 212 s writer CPU measured today. It is not
pathological at the current size (5 881 faces), but it is also a full daily recompute. Profile it after A–C
are fixed if it still matters.

### Ruled out

- Busy loops or tokio spin: CPU workers ≈ 4 s each over 46 h, HTTP threads ≈ 19 s.
- ImageMagick/ffmpeg children: none.
- Client polling storm: requests are sparse.
- WAL checkpoint storm: WAL constant at 5.6 MiB.
- LLM retry loop: only 2 receipts were created since start, and the queue is empty.
- Recent 1.0.19–1.0.23 client features: map, preview and face caches run on the read lane or HTTP paths
  and were idle during the bursts.

The problems predate these releases: compaction last succeeded 2026-09-14, and the slow receipt DELETE
was introduced 2026-09-13.

## 3. Proposed fix (for Codex). Backend only, no schema change

The DB schema is validated for exact equality at startup (`src/backend/database/schema.rs:20-33`). Under
AGENTS.md, adding an index is a breaking schema change that needs a fresh DB, so every item below avoids
one. An optional schema item is listed separately at the end.

### 3.1 Journal maintenance (B): highest priority

1. In `src/backend/database/queries/file_operations.rs:298`, rewrite `DELETE_EXPIRED_LLM_RESULT_RECEIPT`
   to use a correlated primary-key probe:
   ```sql
   DELETE FROM llm_result_receipts AS r
    WHERE r.job_id = ? AND r.state IN ('cleaned','discarded','failed')
      AND r.updated_at <= datetime('now','-604800 seconds')
      AND EXISTS (SELECT 1 FROM file_operation_groups AS g
                   WHERE g.id = r.journal_group_id AND g.state IN ('cleaned','rolled_back'))
   ```
   Measured cost: 64 deletes in 0.027 s instead of 27 s. Check the rest of `queries/` for the same
   `col IN (SELECT id FROM file_operation_groups WHERE state IN …)` pattern and fix it the same way. One
   example to check is `PRUNE_GROUP`.
2. In `io/journal.rs:1740`, split `maintain_file_operation_journal` so that each phase is its own bounded
   transaction and makes progress independently:
   - expired retry receipts
   - expired LLM receipts
   - compaction
   - prune

   Use one `SqliteOperation` per phase, or one operation that commits per phase. Return the outcome per
   phase so that one slow phase can't roll back the others.
3. In `main.rs:72-105`, drain in a loop: repeat the maintenance operation while it reports a full page in
   any phase. Re-acquire `DurableSourceId::Maintenance` admission for each page so foreground work can
   interleave, the same way `cleanup_expired_trash` loops on `has_more`.
   - Keep the existing page sizes. They are the bounded-work contract.
   - Don't add threads or tasks (docs/architecture/execution.md).
   - Optionally yield briefly between pages, using the existing scheduler wait and not a private sleep
     loop, so draining ~312 k groups doesn't monopolize the single writer. At ~50 ms per page that is
     about 10 k pages, a few minutes of total writer time spread across passes.
4. Speed up `SELECT_EXPIRED_LLM_RESULT_RECEIPTS` (`file_operations.rs:297`), currently 1.6 s on ZFS. One
   option is to iterate `idx_llm_result_receipts_state` per state value, with `ORDER BY updated_at, job_id`
   served by the index. Another is to `UNION ALL` the three states with `LIMIT`. After the backlog drains
   this matters less, but it runs every hour.
5. Must not regress:
   - Receipts must stay until both the receipt is terminal and older than 7 days **and** its journal group
     is `cleaned`/`rolled_back`. This preserves the idempotent-receipt and restart-recovery contracts in
     docs/architecture/llm-results.md.
   - The `RESTRICT` FK from `llm_result_receipts.journal_group_id` must still block pruning groups that
     still have receipts.
   - Compaction must keep the per-group version check (`COMPACT_GROUP` `version = ?`).
   - `JournalMaintenanceOutcome` counts must stay correct. `tests/backend/routes/admin/file_operations.rs:306-310`
     already asserts `expired_result_receipts == 1`.

### 3.2 Expired trash (C)

1. Bound the expired-trash page by work, not only by row count. Give expired cleanup its own small page
   size, for example `EXPIRED_TRASH_DELETE_PAGE_SIZE = 8` in `routes/trash/mod.rs`. Keep 128 for
   user-initiated empty-trash if that is desired, but the same ZFS cost applies there, so consider 16 for
   both. `cleanup_expired_trash` already loops on `has_more` (`trash/mod.rs:186-198`).
   - Re-acquire the `FileCleanup` admission between pages, or at least let the writer FIFO interleave, so
     an 8-row page of ~4 s doesn't block the writer for long.
2. Before `DELETE_PERMANENTLY`, delete the media's receipts explicitly through the indexed path:
   ```sql
   DELETE FROM llm_result_receipts WHERE job_id IN (SELECT id FROM llm_jobs WHERE media_id = ?)
   ```
   `llm_jobs.media_id` is indexed and `llm_result_receipts.job_id` is the primary key. This does **not**
   remove the FK-action scan by itself, because SQLite still scans the child to enforce
   `ON DELETE CASCADE`. So the real fixes are (1) together with 3.1, which shrinks `llm_result_receipts`
   to ~7 days of rows. Only do this step if profiling shows it helps.
3. Must not regress:
   - Per-row savepoint semantics and `PathConflict` handling (`operations/mod.rs:2760-2780`).
   - Committed-cleanup journal creation for each media.
   - `DELETE_EMPTY_FACE_GROUPS` once per page.
   - Access-count logic for shared media.

### 3.3 Deduplicate finalization (A)

1. Rewrite `SELECT_BAND_CANDIDATE_PAGE` (`queries/mod.rs:2127`) to drive from the source's bands:
   ```sql
   SELECT candidate.media_id, candidate.embedding, candidate.perceptual_hash, candidate.capture_time_seconds
     FROM media_similarity_index AS candidate
    WHERE candidate.media_id IN (
            SELECT candidate_band.media_id
              FROM media_similarity_hash_bands AS source_band
              JOIN media_similarity_hash_bands AS candidate_band
                ON candidate_band.band_index = source_band.band_index
               AND candidate_band.band_value = source_band.band_value
             WHERE source_band.media_id = ?1          -- source
               AND candidate_band.media_id < ?1
               AND candidate_band.media_id > ?2)      -- cursor
      AND candidate.processing_status = 1
    ORDER BY candidate.media_id
    LIMIT ?3
   ```
   Measured 0.16 ms vs 100 ms; same candidate sets on a 200-source sample. Update the parameter binding at
   `deduplicator.rs:634-642` to match.
2. Make `SELECT_TIME_CANDIDATE_PAGE` (`queries/mod.rs:2149`) use `idx_media_similarity_capture_time`.
   Write `+media_id < ? AND +media_id > ?` so the rowid range can't win; prefer that over `INDEXED BY`.
   Measured 0.14 ms vs 62 ms.
3. In `load_finalization_work` (`deduplicator.rs:303-313`), run `REQUEUE_MISSING_INPUT_JOBS`,
   `SNAPSHOT_QUEUED_INPUTS` and `COUNT_PENDING_JOBS` only while the run has no finalization state, i.e.
   before `initialize_finalization`. Don't run them on every page step.
   - Alternatively, short-circuit when `COUNT_PENDING_JOBS` and the run's job count are both 0.
   - First confirm with the media-pipeline and dedup owners that jobs can't be added to a run once its
     finalization state exists.
4. Follow-up, not required for the incident: only re-compare sources that are dirty, or that are
   candidates of dirty sources, when the previous generation is complete and the model and preprocessing
   versions are unchanged. The `dirty_snapshot` phase already exists. This removes the daily full
   recompute, but it is a behavior change and needs its own design review.
5. Must not regress:
   - Identical edges, clusters and representatives for the same inputs. Compare generation output before
     and after on a copy.
   - Keyset pagination correctness (strictly increasing `media_id` cursor, `LIMIT` = page size,
     `exhausted` when fewer rows than the page size).
   - Cancellation (`cancelling` status) and restart recovery of finalization phases.

### Optional (schema change, needs user approval)

Add `CREATE INDEX idx_llm_result_receipts_media ON llm_result_receipts(media_id)`. Consider the same for
`llm_jobs(deduplicate_run_id)`, `share_links(media_id)` and `backup_assets(media_id)`. Because of the
exact schema validation and the no-migration rule, this needs a schema-version bump and a fresh
database. **Not recommended for this incident.**

## 4. Data/state cleanup

**None needs to be done by hand.** The backlog (165 786 expired receipts, 312 173 uncompacted groups,
4 640 prunable groups, 43 expired trash items) is exactly what the fixed maintenance code is meant to
delete. After deploying, the drain loop clears it automatically.

That drain is still a **destructive data change**, but it is the designed retention behavior:

- receipts older than 7 days
- journal detail compaction and pruning
- trash items older than 30 days, including their original files through committed-cleanup journals

The trash item is the one the user should knowingly accept. 43 media trashed between 2026-10-20 and
about 2026-11-03 have been due for permanent deletion for weeks. They will be permanently deleted on the
first successful pass. If the user wants to review or restore any of them first, they must do so
**before** deploying the fix.

Also on disk: two old DB snapshots, `database.before-faces-*.sqlite` (2 × 1.07 GB, 2026-09-10). They are
unrelated to the CPU problem. Deleting them is optional, the user's call.

## 5. Verification plan after the fix

1. Deploy the new API image only (`docker compose … up -d momento-api`, by the user or an authorized
   deploy step).
2. Watch the first maintenance pass after startup. The logs should show no `DatabaseTimeout: interrupted`
   for `maintain_file_operation_journal` or `delete_expired_trash_page`. Add an `info!` per drain loop
   with phase counts.
3. Read-only DB checks over the following hours:
   - `SELECT count(*) FROM llm_result_receipts` falls to roughly 7 days of receipts.
   - The `file_operation_groups` `detail_level='full' AND state IN ('cleaned','rolled_back')` count falls
     to near 0.
   - `max(updated_at) WHERE detail_level='compacted'` is current.
   - The expired trash candidate count is 0.
4. Per-thread CPU: sample `/proc/<pid>/task/<writer tid>/stat` every 2 s across an hourly window, using
   the same script as `al16_samples/window.sh`.
   - Expected after the drain: maintenance bursts under 1 s.
   - Across 08:00–08:45 UTC: dedup finalization done in seconds to a few minutes, not 42 min.
     `media_similarity_runs.completed_at - started_at` for the next run is the direct measure.
   - Average writer CPU should drop from ~4 000 s/day to a few hundred.
5. Health:
   - `/api/v1/user/authenticate` and the timeline work.
   - The duplicates view shows the same cluster count (4 069) after the next run.
   - Trash listing works; admin file-operations listing and detail work for compacted groups.
   - No new `WARN`/`ERROR` lines.

## 6. Tests to add (mirror source paths under `tests/backend/`)

- `tests/backend/io/journal.rs`
  - Maintenance with many expired receipts plus a large number of terminal groups (thousands of rows)
    completes in one pass and drains fully across repeated passes.
  - A slow or failed later phase does not roll back earlier phases (per-phase commits).
  - Receipts whose group is not terminal, or that are younger than 7 days, are kept.
  - Use a statement-count or plan assertion (`EXPLAIN QUERY PLAN` must not contain `LIST SUBQUERY` for
    the receipt delete), not wall-clock thresholds.
- `tests/backend/routes/admin/file_operations.rs`
  - Keep and extend the existing `expired_result_receipts` assertion.
  - Add the drain-loop case where the outcome reports a full page and then the next call reports
    progress.
- `tests/backend/routes/trash/…`
  - Expired cleanup with more candidates than the new page size deletes all of them across pages
    (`has_more` loop).
  - Shared-media access is preserved.
  - A `PathConflict` page is handled.
- `tests/backend/processor/deduplicator.rs` (create if absent, mirroring `src/backend/processor/deduplicator.rs`)
  - The band-driven and time-indexed candidate queries return the same candidate sets as a brute-force
    reference on a seeded fixture, including cursor pagination across a page boundary.
  - Finalization does not run `REQUEUE_MISSING_INPUT_JOBS` once finalization state exists (assert on
    behavior or outcome, not on implementation text).
  - Same final clusters before and after the rewrite.

Use `src/test_support/temporary.rs` fixtures under `build/tmp/`.

## 7. Release impact

- **Backend only, API image (`zhuoyin/momento`).** Changes are limited to `src/backend` SQL constants,
  maintenance/trash/dedup orchestration, and tests. There are no API contract changes, no frontend
  changes and no schema change.
- **Android:** no change and **no version bump**. The web frontend is untouched.
- llm-service: unaffected.

## Appendix: raw evidence files

`/home/zyin/momento_refactor/al16_samples/`:

- `samples.txt`: idle window, 5 s samples plus docker stats
- `window.txt`: 2 s writer samples across the 09:12 and 09:13 bursts
- `watch2.txt`: 09:19–10:05 UTC watch
- `fks.txt`: all FKs
- `q*.sql`: exact read-only queries
- `repro_*.sh`: rollback-only timing scripts that were run against the deleted tmpfs copy
