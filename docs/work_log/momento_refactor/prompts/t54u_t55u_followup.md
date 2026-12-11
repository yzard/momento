You are continuing AL-13 after mid-run clarifications t54u and t55u. Do the work yourself. Do not start a second Codex process. Do not print secrets, passwords, or registry credentials. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Do not commit, do not bump versions, and do not change the momento git tree. Do not use --remove-orphans. Do not run `docker system prune` or `docker image prune -a`. Do not stop, restart, or recreate momento-api. Do not push any image or tag to any registry (Docker Hub, GHCR, or otherwise). Do not retag or delete anything in any registry. Read-only registry inspect is allowed and required.

Context:
- A previous Codex run (t53u phase 2, started 06:01 America/New_York) was given the older instruction to delete dated release tags on both Arch and NAS, keeping latest and 20261201-adef50c on both. It was stopped mid-run after new user clarifications arrived, but it had already deleted the older dated images on BOTH hosts. Those image IDs are now absent from Arch and NAS. momento-api was not recreated and should still be running on d2253864c033 with start time 2026-12-01T10:49:03.606228174Z.
- Current expected leftover tags (verify yourself): both hosts have only zhuoyin/momento:latest and zhuoyin/momento:20261201-adef50c, both d2253864c033.
- An orchestrator read-only check (you must re-verify) found docker.io/zhuoyin/momento:latest present, and did not find the dated tags (including 20261201-adef50c and the twelve older ones) on Docker Hub or ghcr.io/zhuoyin/momento or ghcr.io/yzard/momento. You are logged in to Docker Hub as zhuoyin locally; use that only for read-only inspect.

User clarifications (must follow):

t54u, verbatim: "hub上才留所有日期和latest 版本"
The remote registry (Docker Hub zhuoyin/momento, and any ghcr.io copy) keeps ALL dated tags and latest. Never delete or retag anything in any registry. Before deleting a dated tag locally, check read-only (`docker buildx imagetools inspect` or `docker manifest inspect`) that the tag exists on the hub, with a matching digest where possible. If a tag is missing from the hub, do NOT push it (not approved) and do NOT delete it locally; keep it and report it.

t55u, verbatim: "nas上只留latest版本"
On the NAS keep ONLY zhuoyin/momento:latest. Also remove the NAS tag 20261201-adef50c: it points to the same image d2253864c033, so this is a tag removal only. The image and the running momento-api must stay untouched.

On Arch local, keep latest + 20261201-adef50c.

Your job now:

1. Read-only inspect Docker Hub zhuoyin/momento (and any ghcr.io copy you can find) for: latest, 20261201-adef50c, and every older dated tag that was listed before the first phase-2 run:
   20261201-1063878, 20261201-270275f, 20261201-7f3cc9c, 20261201-12cb122,
   20261130-c674c05, 20261130-c7b795d, 20261130-30ca3d8, 20261130-b263008,
   20261130-e215ae1, 20261130-612fde0, 20261130-4721a45, 20261130-5ad39f5,
   plus any other zhuoyin/momento date tags you discover on the hub.
   Record for each tag: present or not, registry digest, and whether it matches the last known local image ID/digest if you can determine that. Local latest RepoDigests may be empty because it was built locally (Id sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13). Compare carefully; image ID and manifest digest are not the same field.

2. Because the earlier run already deleted the older dated tags locally: search both hosts (and ~/momento_refactor, backup tarballs, docker save artifacts, leftover dangling images) for any recoverable copy of those image IDs. If you find a complete image, retag it locally only (do not push) so the dated tag is kept, as t54u requires when a tag is missing from the hub. If you cannot recover an image, say so clearly: it was deleted locally, it was not found on the hub, and it cannot be restored without a push (which is not approved) or a backup.

3. On Arch: keep zhuoyin/momento:latest and zhuoyin/momento:20261201-adef50c (d2253864c033). Do not delete those. If you recovered any dated tags missing from the hub, keep those too.

4. On NAS: remove only the tag zhuoyin/momento:20261201-adef50c, leaving the image in place under :latest (d2253864c033). Do not stop or recreate momento-api. If you recovered dated tags that are missing from the hub, keep those on NAS as well (t54u overrides “NAS only latest” for images that would otherwise be lost). If a dated tag exists on the hub with a matching digest, NAS may drop that local tag. If you cannot recover the already-deleted dated images and they are not on the hub, do not invent replacements.

5. Do not touch other projects, the LLM image, or Caddy. No blanket prune.

6. Verify: momento-api still running on d2253864c033, same start time if possible. curl https://photos.zhuoyin.info/ and /login return 200. Record before/after disk usage for this follow-up (NAS untag of 20261201-adef50c should free 0 B because latest still references the image).

APPEND a new section to /home/zyin/momento_refactor/ROLLBACK_CLEANUP.md (do not overwrite phase 1). Cover:
- Hub/GHCR inspect results for every tag (confirmed present vs missing)
- What the first phase-2 run already removed
- Recovery attempts and results
- What this follow-up removed or restored, per host
- What is kept per host
- Space freed
- Health
- Caveats, especially any dated images that are now gone from local Docker and were not on the hub

Hosts: Arch local Docker; NAS via `ssh nas` (zyin, group docker, cannot sudo).
