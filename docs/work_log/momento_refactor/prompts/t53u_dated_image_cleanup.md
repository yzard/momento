You will delete older dated Momento release images on two hosts, keeping only the current release. Do the work yourself. Do not start a second Codex process. Do not print secrets. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Do not commit, do not bump versions, and do not change the momento git tree. Do not use --remove-orphans. Do not run `docker system prune` or `docker image prune -a`. A plain `docker image prune` (dangling only) is acceptable only if you first list exactly what it would remove and it is limited to untagged momento images left behind by this cleanup. Do not prune dangling images from other projects.

The user (Zhuo Yin) explicitly approved this. Verbatim: "把旧的日期版本镜像都删掉，只留当前版本"

This is AL-13 phase 2, a follow-up to the rollback-tag cleanup already recorded in /home/zyin/momento_refactor/ROLLBACK_CLEANUP.md. APPEND a new phase-2 section to that file. Do not overwrite or delete the existing phase-1 content.

Hosts:
1. Arch local Docker on this machine (user zyin).
2. NAS, via `ssh nas` (user zyin, group docker, cannot sudo).

Keep ONLY these zhuoyin/momento tags, on both hosts:
- zhuoyin/momento:latest
- zhuoyin/momento:20261201-adef50c
Both must remain image ID d2253864c033 (full sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13).

Delete every other zhuoyin/momento:<date>-* tag, including at least:
20261201-1063878, 20261201-270275f, 20261201-7f3cc9c, 20261201-12cb122,
20261130-c674c05, 20261130-c7b795d, 20261130-30ca3d8, 20261130-b263008,
20261130-e215ae1, 20261130-612fde0, 20261130-4721a45, 20261130-5ad39f5,
plus any other zhuoyin/momento:<date>-* tag that is not the current release.

Rules, applied independently on each host:

1. BEFORE changing anything, list all zhuoyin/momento tags and image IDs (size and created time) and record Docker image disk usage (docker system df and/or image layer bytes). Append that before-list to ROLLBACK_CLEANUP.md.

2. Remove the outdated tags, then remove their images, only when no container (running or stopped) uses them. Check docker ps -a / inspect before deleting an image ID. If a container uses an image, leave it, record it, and continue.

3. NEVER touch, retag, or delete:
   - zhuoyin/momento:latest
   - zhuoyin/momento:20261201-adef50c
   - image ID d2253864c033
   - the running momento-api container (do not stop, restart, or recreate it)
   - images from other projects
   - the LLM image (momento-llm or similar)
   - Caddy, compose files, or anything under /data/docker except these docker image tag/image removals

4. After tag removal, remove untagged momento images left behind by this cleanup if no container uses them. If you consider `docker image prune` (dangling only, no -a), first list exactly what it would remove and skip any non-momento dangling images.

5. Measure Docker image disk usage after the cleanup on each host. Record space freed per host.

6. After the cleanup, verify:
   - momento-api is still running on d2253864c033 / zhuoyin/momento:latest. On NAS docker inspect, do not use {{.State.RestartCount}}. Use a safe format: Status, Running, Image, ImageID, Started, Exit. The start time should be unchanged (do not recreate the container).
   - curl https://photos.zhuoyin.info/ and /login return HTTP 200.
   - The only remaining zhuoyin/momento tags on each host are latest and 20261201-adef50c, both d2253864c033.

Append to /home/zyin/momento_refactor/ROLLBACK_CLEANUP.md a phase-2 section covering:
- The complete before-list of zhuoyin/momento tags and IDs, both hosts, plus before disk usage
- What was removed on each host (tag and image ID)
- Which images were skipped and why (if any)
- What was kept
- Space freed on each host (before/after image disk usage and bytes freed)
- Health check results (container inspect + HTTP)
- Any caveats

Do not leave older dated zhuoyin/momento tags behind unless a container blocks the delete, in which case record that clearly.
