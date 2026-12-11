You will push the current local Momento release to Docker Hub. Do the work yourself. Do not start a second Codex process. Do not print credentials, tokens, passwords, or signing keys. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Do not commit, do not bump versions, and do not change the momento git tree. Do not change the NAS in any way. Do not stop, restart, or recreate any container, including momento-api. Do not run docker system prune or docker image prune.

The user (Zhuo Yin) explicitly approved this. Verbatim: "把当前版本推到 Docker Hub，打 latest 和 20261201-adef50c"

This is AL-13 phase 3. APPEND a new section to /home/zyin/momento_refactor/ROLLBACK_CLEANUP.md. Do not overwrite earlier sections.

Task:
Push the local Arch images
  zhuoyin/momento:20261201-adef50c
  zhuoyin/momento:latest
to docker.io/zhuoyin/momento. Push from this Arch box only.

Rules:
1. BEFORE pushing, verify that both local tags are the same image and that its ID is d2253864c033 (full sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13). If they are not, stop and report. Do not push a different image.
2. Docker Hub must keep all of its existing tags. Do not delete, untag, or overwrite any tag other than `latest`. Overwriting `latest` is approved. Leave `1.0.0` as is (do not retag or overwrite it).
3. If Docker login to Hub is missing or a push is rejected for auth, STOP and report that. Never print credentials. Do not try to extract or display the auth token from config.json.
4. Do not change the NAS or the running container.

After a successful push:
- Record local RepoDigests for both tags (`docker image inspect`).
- Verify read-only with:
    docker buildx imagetools inspect docker.io/zhuoyin/momento:latest
    docker buildx imagetools inspect docker.io/zhuoyin/momento:20261201-adef50c
  Both tags must resolve to the same registry digest, and the image config digest must be sha256:d2253864c033.... Record the inspect output (digests) in the report.
- Confirm `1.0.0` is still the previous image (config sha256:ddc152dea7c66..., registry digest sha256:9cfbb9f8acde58e4f2e28f62f0927ef755d4df4a9570f91beddf8b0d7dec1900) and was not overwritten.
- Do not touch NAS.

Append to /home/zyin/momento_refactor/ROLLBACK_CLEANUP.md a phase-3 section covering:
- Pre-push local verification (tag → image ID)
- What was pushed, from where
- Registry digest(s) for latest and 20261201-adef50c
- Config digest confirmation (must be d2253864c033…)
- Local RepoDigests after the push
- Confirmation that 1.0.0 and other existing Hub tags were left alone
- Any blocker, if the push did not complete

If a step fails, stop, leave registries and NAS unchanged beyond any successful approved push already done, and write the blocker in the report.
