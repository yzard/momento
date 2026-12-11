# AL-16 release and deployment

The release stopped at Dependency security. Production still runs the December 1 API image. The first maintenance pass for AL-16 did not start.

## Source and CI

Commit `e2c81395832e0a4c91b5a7bbafa428789d236647` reached `origin/main`.

> AL-16: Reduce high CPU on the Momento SQLite writer
>
> Drain journal maintenance in bounded transactions. Process expired trash in eight-row pages. Use indexed candidate queries during dedupe finalization to reduce CPU on momento-sqlite-writer.

From `src/backend`, `cargo fmt --check` passed. All 715 tests passed with `cargo test --release --all-targets` (69 library and 646 integration tests).

The frontend audit passed. The Rust audit failed. The same audit command failed locally for each of the three Cargo lockfiles. It reported a denied warning because crates.io withdrew `pin-project-lite` 0.2.17. [Dependency security run](https://github.com/yzard/momento/actions/runs/47086479606)

Local updates to 0.2.19 cleared the backend and shared library audits. Formatting and all 715 backend tests passed again with the updated dependency. Those lockfile edits remain uncommitted. The LLM lockfile still selects 0.2.17. Changing it requires an exception to the backend-only scope.

## Images and APK

The planned tag for the pushed commit was `20261203-e2c8139`. No release build, rollback tag, registry push, or NAS container recreation took place. There is no new image ID, Hub digest, or deploy time.

| Host | Repository | Tags | Image ID |
|---|---|---|---|
| NAS | zhuoyin/momento | latest | sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 |
| Arch | zhuoyin/momento | latest, 20261201-adef50c | sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 |

The running NAS API reported status `running`, exit code 0, and start time `2026-12-01T10:49:03.606228174Z`. The served APK download succeeded. Its 17,012,180 bytes matched the local 1.0.23 APK. SHA-256 was `e2095034f044f780062879332bb1fd013e81e0007c8df83e75eeb896e9535920`. The saved download is `al16-before-TJWZ82.apk`. The Android cache matched the release inputs and the APK and AAB hashes.

## Production baseline

The read-only SQLite transaction started at 05:26:27 EST on December 3. The 43 expired access rows referred to 43 distinct media.

| Measure | Before deploy |
|---|---:|
| LLM result receipts | 165,793 |
| Full journal groups in cleaned or rolled_back state | 312,173 |
| Latest compacted group update, UTC | 2026-09-14 21:05:30 |
| Expired trash candidates | 43 |
| Media rows | 18,936 |

The CI failure blocked deployment, post-deploy HTTP tests, maintenance logs, drain totals, after counts, writer CPU sampling, and image cleanup. The daily dedupe run on the new image remains unmeasured.


## Second run on December 3, 2026

The NAS ran the AL-16 candidate from 05:44:53 to 06:25:56 EST. The API served requests, and the application permanently deleted all 43 approved media. The journal committed pages throughout the observation window. After 40 minutes, the first pass was still running and using most of one CPU core. I treated the unfinished pass and sustained writer CPU as a failed release check and restored the December 1 API. Docker Hub still serves the December 1 image.

### Source, CI, and build

Commit `8114e9f4d4c7725bfb7f0bf0df5a3ac4213314a9` reached `origin/main` with the message `Update withdrawn pin-project-lite to 0.2.19`. It follows the AL-16 source commit recorded above. All three Cargo lockfiles changed only the version and checksum of that package. The working tree is clean.

Both `frontend-audit` and `rust-audit` passed for the exact commit. GitHub's Actions page confirmed success before the build while the API rate-limited the CLI. A later `gh run view` also confirmed both jobs and the full commit SHA. [Dependency security run 47087899057](https://github.com/yzard/momento/actions/runs/47087899057)

The first run completed `cargo fmt --check` and all 715 backend tests after updating the backend and common lockfiles. Its saved test log records 69 library tests and 646 integration tests passing. This run reused those results because its only additional source-tree edit was the LLM lockfile.

Both hosts held `rollback-20261201-adef50c` on image `d2253864c033` before the build. The API-only wrapper reused the frontend, API runtime, and signed 1.0.23 release. The LLM image and service had no build or deployment. The API image tag was `zhuoyin/momento:20261203-8114e9f`.

### Deployment and public health

The NAS started the candidate at 05:44:53.589682 EST. Its log recorded `Starting Momento API on 0.0.0.0:8000` at 05:45:09.777427 EST. Docker reported running, true, and exit code 0. All 23 other NAS container IDs matched before deployment, after deployment, and after rollback.

| Public request | Candidate result |
|---|---|
| GET / | 200, HTML application root present |
| GET /login | 200, HTML application root present with browser Accept header |
| GET /momento-android.apk | 200, 17,012,180 bytes |
| POST /api/v1/user/authenticate | 401 with JSON error detail without credentials |
| POST /api/v1/timeline/list | 401 without credentials. Two independent authenticated requests returned 200 in the API logs. |
| POST /api/v1/trash/list | 401 with JSON error detail without credentials |
| POST /api/v1/admin/file-operations/list | 401 with JSON error detail without credentials |

The signed APK had SHA-256 `e2095034f044f780062879332bb1fd013e81e0007c8df83e75eeb896e9535920`. The fresh pre-deploy download, sole APK in `dist/android`, embedded image file, public candidate download, and public rollback download all matched. The pre-deploy download is `al16-pre-8114e9f-HaoVGM.apk`.

There was no supplied access token. Normal login persists a refresh token, so the release checks used the unauthenticated routes. Authenticated login, trash contents, and admin file-operation contents remain unverified.

### Maintenance and database counts

Each column comes from one read-only transaction on the NAS. Times in column headings are EST. The last compaction timestamps in the table are UTC.

| Measure | Original 05:26:27 | Just before deploy 05:44:32 | Candidate 06:25:39 | After rollback 06:26:25 |
|---|---:|---:|---:|---:|
| LLM result receipts | 165,793 | 165,793 | 72,123 | 71,483 |
| Full journal groups in cleaned or rolled_back state | 312,173 | 312,254 | 265,750 | 265,398 |
| Latest compacted group update | 2026-09-14 21:05:30 | 2026-09-14 21:05:30 | 2026-12-03 11:25:38 | 2026-12-03 11:25:55 |
| Expired trash candidates | 43 | 43 | 0 | 0 |
| Media rows | 18,936 | 18,963 | 18,938 | 18,938 |

The pre-deploy expired media IDs matched all 43 IDs from the original baseline. At 05:46 EST, a read-only lookup found zero of those IDs in the media table. The same lookup returned zero after rollback. Other media arrived during observation, so the total media row difference understates the deletions.

At the final candidate query, receipts showed a net decrease of 93,670 and full terminal groups showed a net decrease of 46,504. The log contained zero `DatabaseTimeout: interrupted` entries and zero maintenance deferrals. The candidate did not reach `Journal maintenance pass finished`. Exact per-phase totals for retry receipts, result receipts, compaction, and pruning are unavailable.

The candidate logged five warnings and zero errors during observation. Each warning occurred once during the release probes.

| Warning | Observed response |
|---|---|
| GET /login without an Accept header | 404. Repeating with text/html returned 200. |
| POST /api/v1/user/authenticate without credentials | 401 |
| POST /api/v1/timeline/list without credentials | 401 |
| POST /api/v1/trash/list without credentials | 401 |
| POST /api/v1/admin/file-operations/list without credentials | 401 |

Compose also warned about other containers sharing its project on both recreations. The command targeted only `momento-api` with `--no-deps`.

### Writer CPU

The sampler recorded 1,219 observations at two-second intervals from 05:45:07 to 06:25:43 EST. The API PID was 1130513. Writer TID 1130789 was the first SQLite worker, which the API creates before readers. Linux shortened its name to `momento-sqlite-`. The first observation recorded zero CPU ticks.

| Measure | Result |
|---|---:|
| Observation time | 2,436.00 s |
| Writer user CPU | 381.26 s |
| Writer system CPU | 1,827.35 s |
| Total writer CPU | 2,208.61 s, 90.7% of one core on average |
| Peak two-second interval | 99.5% of one core |
| Longest consecutive burst at or above 90% | 60 s, 06:18:01 to 06:19:01 EST |
| Longest consecutive burst at or above 50% | 1,132 s, 06:04:05 to 06:22:57 EST |

Immediately before rollback, `docker stats --no-stream` reported 89.89% CPU, 41.04 MiB of 29.3 GiB, and 24 tasks. The drain continued until rollback, so a settled candidate measurement was unavailable. The December 4 03:00 EST deduplication run was outside the observation window. Production deduplication performance on AL-16 remains unmeasured.

### Rollback and final images

The NAS started the restored image at 06:25:56.804120 EST and logged API startup at 06:26:10.689134 EST. Docker reported running, true, and exit code 0. The public home page, login page, and APK returned 200. The four unauthenticated POST requests returned 401. Committed cleanup survived the image rollback. All direct database checks used read-only connections. The release created no database backup and left the two old NAS snapshots in place.

The candidate image ID is `sha256:2a0c550140ec140250b9220b2b81e1345dc9e42ee8c6ee74ae2cae102f67d7fa`. The restored image ID is `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13`.

| Host | Final zhuoyin/momento tags | Image ID |
|---|---|---|
| NAS | latest, rollback-20261201-adef50c | d2253864c033 |
| NAS | 20261203-8114e9f | 2a0c550140ec |
| Arch | latest, 20261203-8114e9f | 2a0c550140ec |
| Arch | 20261201-adef50c, rollback-20261201-adef50c | d2253864c033 |

The rollback branch of the release procedure retained both images on both hosts. The candidate was never pushed and has no Hub digest. Docker Hub listed the same 18 tags before and after the deployment. Registry inspection returned these digests.

| Hub tag | Manifest digest |
|---|---|
| latest | sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116 |
| 20261201-adef50c | sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116 |
| 1.0.0 | sha256:9cfbb9f8acde58e4f2e28f62f0927ef755d4df4a9570f91beddf8b0d7dec1900 |

The release sampler and polling commands exited. Raw two-second samples are in `al16-writer-8114e9f.txt`. Intermediate database counts are in `al16-progress-8114e9f.jsonl`.

On the restored December 1 image, the first journal pass again logged `maintain_file_operation_journal DatabaseTimeout: interrupted`. The restored container remained running. Its log review found that warning and the four 401 probe warnings, with zero errors.

## Redeploy (third run)

The NAS started the AL-16 API on December 3, 2026, at 09:14:45.023656973 EST (America/New_York). It remained healthy throughout the 15-minute observation. The first journal pass was still draining at handoff. The approved decision was “重新部署这次修复，清积压期间CPU高没关系，等清完再验证”.

The NAS already held `zhuoyin/momento:20261203-8114e9f` with image ID `sha256:2a0c550140ec140250b9220b2b81e1345dc9e42ee8c6ee74ae2cae102f67d7fa`. The rollback tag `zhuoyin/momento:rollback-20261201-adef50c` matched the running December 1 image, `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13`. The deployment tagged the candidate as NAS `latest` and recreated only `momento-api`.

### Health

Docker reported the candidate image ID, status `running`, running flag `true`, and exit code `0` immediately after deployment and at handoff. The API logged `Starting Momento API on 0.0.0.0:8000` at 09:14:53.677144960 EST. All 23 other NAS container IDs matched before deployment, after recreation, and at handoff.

| Request to https://photos.zhuoyin.info | Observed result |
|---|---|
| GET `/` and `/login` with `Accept: text/html` | Both returned 200 with the HTML application root. Both continued to return 200 through handoff. |
| GET `/momento-android.apk` | 200, 17,012,180 bytes. SHA-256 matched `e2095034f044f780062879332bb1fd013e81e0007c8df83e75eeb896e9535920`. |
| Unauthenticated POST to `/api/v1/user/authenticate`, `/api/v1/timeline/list`, `/api/v1/trash/list`, and `/api/v1/admin/file-operations/list` | All four returned 401 with an application/json body and a string `detail` field. |

### Read-only drain measurements

Each column comes from one read-only SQLite transaction with the same queries as the second run. Column headings use EST. Compaction timestamps use UTC.

| Measure | Baseline 09:14:30 | 09:18:59 | 09:24:58 | Handoff 09:29:46 |
|---|---:|---:|---:|---:|
| LLM result receipts | 71,528 | 60,392 | 43,432 | 30,056 |
| Full journal groups in cleaned or rolled_back state | 265,443 | 259,875 | 251,395 | 244,739 |
| Latest compacted group update | 2026-12-03 11:25:55 | 2026-12-03 14:18:59 | 2026-12-03 14:24:58 | 2026-12-03 14:29:45 |
| Expired trash candidates | 0 | 0 | 0 | 0 |
| Media rows | 18,938 | 18,938 | 18,938 | 18,938 |

Receipts fell by 41,472 and full terminal groups fell by 20,704. Docker stats showed 0.00% API CPU and 55.92 MiB before deployment. At handoff it showed 96.54% API CPU and 38.16 MiB. Both samples showed 24 tasks and a 29.3 GiB memory limit.

The NAS host API PID was `1225756`. The SQLite writer TID was `1225883`. Linux showed `momento-sqlite-` for all four SQLite threads. The executor starts the writer first. Its CPU time reached 13:50 at handoff. All three readers showed 00:00.

### Journal schedule and completion marker

In commit `8114e9f`, `src/backend/main.rs:68–122` starts the maintenance loop without an initial sleep. After refresh-token cleanup, the API acquires maintenance capacity for each round. It repeats while any active phase returns a full page. After the pass and thumbnail reconciliation, it sleeps for `security.refresh_token_cleanup_interval_seconds`. The deployed setting is 3,600 seconds.

The exact INFO message at `src/backend/main.rs:118` is `Journal maintenance pass finished`. It reports `retry_receipts`, `result_receipts`, `compacted`, and `pruned`. Use this command on the NAS to find completed passes for this deployment.

```sh
docker logs --since 2026-12-03T14:14:45Z momento-api 2>&1 | grep -F 'Journal maintenance pass finished'
```

There is no per-page success log. In `src/backend/io/journal.rs:1776–1802`, each phase commits one page and returns its count. Page limits are 256 retry receipts, 64 result receipts, 32 groups for compaction, and 32 groups for pruning. Read-only counts and the latest compaction timestamp show progress between completion messages.

The exact failure warning is `Journal maintenance phase deferred`, with the phase and error. The loop skips that phase for the rest of the pass. A completion message can therefore follow a deferral.

### Warnings and handoff

Through 09:29:46 EST the candidate logged zero `ERROR` entries, zero `DatabaseTimeout: interrupted` entries, zero phase deferrals, and no completion marker. Its four warnings matched the four expected 401 probes. Compose warned about other containers sharing the project. The candidate remains deployed. Post-drain CPU remains unmeasured, and the monitoring commands exited.

## Drain completion and publish

The third deployment finished the journal backlog on December 3, 2026. Docker Hub now serves AL-16. The NAS kept the same running `momento-api` container through cleanup. Docker reported image `sha256:2a0c550140ec140250b9220b2b81e1345dc9e42ee8c6ee74ae2cae102f67d7fa`, start time 09:14:45.023656973 EST, exit code 0, and zero restarts.

### Journal and database

The NAS API log contained one completion line. The timestamp below uses America/New_York. The saved drain watch recorded the same pass.

```text
2026-12-03T10:33:24.065334-05:00 INFO Journal maintenance pass finished retry_receipts=0 result_receipts=71431 compacted=265443 pruned=269798
```

One NAS `sqlite3 -readonly` transaction ran the same queries as the third-run baseline.

| Measure | Redeploy baseline, 09:14:30 EST | After drain, 10:37:16 EST | Change |
|---|---:|---:|---:|
| LLM result receipts | 71,528 | 97 | −71,431 |
| Full journal groups in cleaned or rolled_back state | 265,443 | 0 | −265,443 |
| Latest compacted group update, UTC | 2026-12-03 11:25:55 | 2026-12-03 15:33:20 | +4 h 7 min 25 s |
| Expired trash candidates | 0 | 0 | 0 |
| Media rows | 18,938 | 18,938 | 0 |

### Writer and container CPU

The sampler read `/proc/1225756/task/1225883/stat` every two seconds from 10:37:30.944 to 10:42:30.944 EST. The 151 observations spanned 300.000 seconds at 100 clock ticks per second. The SQLite writer stayed at 95,575 user ticks and 340,105 system ticks. It consumed 0.00 CPU seconds. Both average and peak interval usage were 0.00% of one core.

| NAS Docker stats sample start, EST | API CPU | Memory use / limit | Tasks |
|---|---:|---:|---:|
| 10:37:30 | 0.00% | 59.19 MiB / 29.3 GiB | 24 |
| 10:39:19 | 0.00% | 59.19 MiB / 29.3 GiB | 24 |
| 10:42:35 | 0.00% | 59.19 MiB / 29.3 GiB | 24 |

### Docker Hub and local retention

Arch pushed `zhuoyin/momento:20261203-8114e9f` and `zhuoyin/momento:latest`. Both pushes returned the same manifest digest. Separate `docker buildx imagetools inspect` calls returned the following digests. The published manifest references the running NAS image ID as its configuration digest.

| Docker Hub tag | Manifest digest |
|---|---|
| `20261203-8114e9f` | `sha256:bfbc690401842244d9f7be1324b638fc94bf837212e4149e62fa1126e3acad6f` |
| `latest` | `sha256:bfbc690401842244d9f7be1324b638fc94bf837212e4149e62fa1126e3acad6f` |
| `20261201-adef50c` | `sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116` |
| `1.0.0` | `sha256:9cfbb9f8acde58e4f2e28f62f0927ef755d4df4a9570f91beddf8b0d7dec1900` |

Neither host had a running or stopped container using `d2253864c033`. On the NAS, cleanup removed local tags `rollback-20261201-adef50c` and `20261203-8114e9f`. On Arch, cleanup removed local tags `20261201-adef50c` and `rollback-20261201-adef50c`. Docker deleted the old image on each host when its last local tag disappeared.

Each host reported the following final `docker images zhuoyin/momento` output.

```text
NAS
IMAGE                    ID             DISK USAGE   CONTENT SIZE   EXTRA
zhuoyin/momento:latest   2a0c550140ec        302MB             0B   U

Arch
IMAGE                              ID             DISK USAGE   CONTENT SIZE   EXTRA
zhuoyin/momento:20261203-8114e9f   2a0c550140ec        302MB             0B
zhuoyin/momento:latest             2a0c550140ec        302MB             0B
```

### Public health and log review

After cleanup, Arch probed `https://photos.zhuoyin.info` at 10:43:05 EST. Both `GET /` and `GET /login` returned 200 and the HTML application root with `Accept: text/html`. The public APK returned 200 and 17,012,180 bytes. Its SHA-256 matched `e2095034f044f780062879332bb1fd013e81e0007c8df83e75eeb896e9535920`.

Each unauthenticated POST below returned 401, `application/json`, and a nonempty string in `detail` after cleanup. The NAS logged eight warnings since deployment, one for each route in each probe round. All eight reported `request body was not fully consumed`.

| POST route | Redeploy WARN, NAS time (EST) | Post-cleanup WARN, NAS time (EST) |
|---|---|---|
| `/api/v1/user/authenticate` | 09:15:25.563868 | 10:43:14.815567 |
| `/api/v1/timeline/list` | 09:15:25.572618 | 10:43:14.824394 |
| `/api/v1/trash/list` | 09:15:25.581026 | 10:43:14.832126 |
| `/api/v1/admin/file-operations/list` | 09:15:25.589266 | 10:43:14.839960 |

Through the post-cleanup probes, the API log contained zero ERROR entries, zero `DatabaseTimeout: interrupted` entries, and zero `Journal maintenance phase deferred` entries. The sampler and release commands exited.

### Follow-up

Review the next daily deduplication run at 03:00 America/New_York (EST) on December 4, 2026. Its production CPU use remains unmeasured.
