You will clean up Momento rollback Docker images on two hosts. Do the work yourself. Do not start a second Codex process. Do not print secrets. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Do not commit, do not bump versions, and do not change the momento git tree. Do not use --remove-orphans. Do not run a blanket `docker system prune` or `docker image prune -a` (or `docker image prune` without a specific filter that is limited to the untagged images created by this cleanup).

The user (Zhuo Yin) explicitly approved deleting the momento rollback images. Request t53u / AL-13, verbatim:
"你可以把那个roll, rollback的那些，呃，image都清理掉了。"

Hosts:
1. Arch local Docker on this machine (user zyin).
2. NAS, via `ssh nas` (user zyin, group docker, cannot sudo).

Scope, applied independently on each host:

1. BEFORE changing anything, list all `zhuoyin/momento` tags and image IDs (include size and created time). Save that complete before-list for both hosts to:
     /home/zyin/momento_refactor/ROLLBACK_CLEANUP.md
   Overwrite or create that file. Keep updating it as you go so it also becomes the final report.

2. Remove every `zhuoyin/momento:rollback-*` tag (`docker rmi` / `docker image rm` of that tag only).

3. After those tag removals, remove a momento image only if it is now untagged (dangling) *because of those rollback-tag removals*, and only if no container (running or stopped) uses that image. Check `docker ps -a` / inspect before deleting an image ID. If an image still has any remaining tag (for example a dated release tag such as `20261201-1063878`), leave the image in place.

4. NEVER touch, retag, or delete:
   - `zhuoyin/momento:latest`
   - `zhuoyin/momento:20261201-adef50c`
   - image ID `d2253864c033` (full sha256 starts `d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13`)
   - the running `momento-api` container (do not stop, restart, recreate, or inspect-with-side-effects)
   - images from other projects
   - the LLM image (`momento-llm` or similar)
   - Caddy, compose files, or anything under /data/docker except the docker image tag removals above

5. Older dated release tags (e.g. `20261130-*`, `20261201-<older sha>` such as `20261201-1063878`) are OUT OF SCOPE: do not delete them. Just list them with their sizes in the report so the user can decide later. Removing a `rollback-*` tag that shares an image ID with a dated release tag must leave that dated tag and that image intact.

6. Measure disk space used by Docker images before and after on each host (for example `docker system df` and/or the sum of unique momento image sizes). Record the space reclaimed on each host. If reclaim is zero or small because almost every rollback tag was only an extra name on a still-tagged dated release image, say so clearly.

7. After the cleanup, verify:
   - `momento-api` is still running on the current image (`zhuoyin/momento:latest` / `20261201-adef50c` / `d2253864c033`). On NAS docker inspect, do not use `{{.State.RestartCount}}`. Use a safe format: Status, Running, Image, ImageID, Started, Exit.
   - `curl` https://photos.zhuoyin.info/ returns HTTP 200. Also check /login if convenient.
   - No `rollback-*` tags remain on either host for `zhuoyin/momento`.

Final report in /home/zyin/momento_refactor/ROLLBACK_CLEANUP.md must include:
- The complete before-list of zhuoyin/momento tags and IDs, both hosts
- What was removed on each host (tag and image ID)
- Which untagged images were then deleted (if any), and which were skipped and why
- What was kept (especially latest, 20261201-adef50c, momento-api, and all dated release tags)
- Space freed on each host
- Health check results (container inspect + HTTP)
- The list of remaining older dated release tags with sizes, for the user to decide
- Any caveats

Do not leave rollback-* tags behind. If a delete is refused because a container uses the image, leave it, record it, and continue.
