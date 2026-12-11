You are investigating a production incident only. Do not implement a fix, do not edit the repo, do not commit, do not build, do not deploy, and do not start a second process. Read-only investigation only.

Task AL-16 / t59u (user): 排查并修复 NAS 上 momento-api CPU 占满. The momento-api service on the NAS is reported stuck at 99% CPU continuously.

Environment:
- Repo: /home/zyin/dev/momento (main, HEAD adef50ca9880ab7a743b442d87131b0b2213b4ed). Rust/Axum + SQLite backend in src/backend. Architecture docs in docs/architecture (execution.md describes the threading/task model; do not propose an OS thread pool that violates it).
- NAS reachable with `ssh nas` (user zyin, docker group, no sudo). Compose file /data/docker/6_photo.yaml, service/container `momento-api`, image zhuoyin/momento:latest = d2253864c033 (20261201-adef50c), started 2026-12-01T10:49:03Z and never restarted since. Data under /data/docker/data/momento. Public URL https://photos.zhuoyin.info. LLM service at desktop.home.local:12000.
- NAS has 8 CPUs. In the container, 99% CPU likely means about one core busy.
- Orchestrator read-only observation at 03:42 America/New_York on 2026-12-03: one `docker stats` sample showed 51%, then five samples over 10 s showed 0.00%. So the load may be periodic or bursty (background job, scanner, thumbnail/preview/face/LLM pipeline retry loop, WebDAV/sync poll, cache eviction loop, SQLite busy loop, tokio task spinning, client polling storm, etc.). Find the actual pattern; do not assume.
- Another unrelated task (receipt_master cleanup on NAS) is running. Do not touch receipt_master containers, files, or /home/zyin/receipt_master_cleanup.

Strict safety:
- Do NOT restart, stop, recreate, exec destructive commands in, or change the momento-api container or any container. Do not edit /data/docker files, compose, or Caddy. Do not delete or modify any data, database, or cache. Do not run docker system/image prune.
- `docker exec` is allowed only for read-only inspection (ps, top, /proc reads, sqlite3 read-only queries with `-readonly` if available). Do not write to the DB. Prefer copying nothing; if you must read the DB, use read-only mode or `.backup` to /tmp only if clearly safe, and never on the live file in write mode.
- Do not print secrets, tokens, passwords, or signing keys (redact config/env).

Investigate:
1. Observe CPU over time: sample `docker stats --no-stream` and host `top`/`pidstat` for momento-api for at least 5–10 minutes (e.g. every 5–10 s), and record when it spikes, how long, how high, and whether it is periodic. Check cumulative CPU time of the process(es) inside the container (/proc/<pid>/stat utime/stime, `ps -o time`) to quantify total CPU burned since start (2026-12-01T10:49Z).
2. Per-thread CPU inside the container (top -H / /proc/<pid>/task/*/stat, thread names) to see which runtime/worker/blocking threads burn CPU.
3. Container logs (`docker logs --since ...`): look for repeating errors, retry loops, job schedulers, scans, request floods, long-running tasks. Correlate timestamps with CPU spikes. Check request rate / any client polling storm (access logs if present).
4. Read the backend source for background jobs, schedulers, intervals, loops, file watchers, scanners, thumbnail/preview generation, face/place/LLM pipelines, retries without backoff, busy-wait/spin loops, `loop {}` without await/sleep, SQLite busy retries, cache maintenance, WebDAV sync, and anything introduced or changed in recent releases (1.0.19–1.0.23: map cache, faces/places versioned cache, preview cache, upright aspect, glass chrome, period/locate, filmstrip warm window, tiny thumbnail fallback). Check git log for backend changes in the last few days.
5. Check DB/data state that could drive endless work (e.g. a job queue with items that always fail and are retried immediately; a media item that crashes ImageMagick/ffmpeg repeatedly; a huge directory rescan). Use read-only queries.
6. Check host-level contributors (ImageMagick/ffmpeg child processes spawned by momento-api, I/O wait).

Deliver a report to /home/zyin/momento_refactor/INVESTIGATION_AL16_CPU.md (overwrite) containing:
- Observed CPU timeline/evidence (samples, timestamps in America/New_York and UTC, thread names, cumulative CPU)
- Root cause, with file paths/line numbers and log/DB evidence. If evidence is inconclusive, say so and rank hypotheses with what would confirm each.
- Proposed targeted fix (code and/or configuration), specific enough for Codex to implement: what to change, where, why it stops the CPU burn, and what must not regress.
- Whether data/state cleanup is needed (do not do it; describe it, and say whether it is destructive and needs the user's approval).
- Verification plan after the fix (how to show CPU is no longer pegged and the service is healthy).
- Tests to add.
- Release impact: backend-only (API image) or clients too; whether Android needs a version bump (it should not unless a client change is required).
Be concrete and cite what you actually observed and read.
