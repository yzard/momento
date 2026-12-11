# Momento UI R6 (Android 1.0.31) — production deploy (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento. User approved in their own words: 「现在部署」. This is the 1.0.31 batch only.

Local main is TWO commits ahead of origin/main (06a4d1bf3647f62f16cc20b240e46f4ffd8dd233), working tree clean, HEAD 89157cea516a699588b52841a76787c3af22b237:
- b809ce0bc4e1e75726440703c8241c716be08539 Use a floating Map title and keep the rail visible during zoom
- 89157cea516a699588b52841a76787c3af22b237 Bump Android client to 1.0.31 (version.txt only; versionName 1.0.31 / versionCode 1000031)

Confirm those SHAs are still present and the tree is still clean BEFORE pushing. Do NOT make another feature commit. Do NOT bump Android version again. If the tree is dirty, HEAD is not 89157ce, or the two commits are not a clean fast-forward from origin/main 06a4d1b, STOP and report. Do not force, rebase, or amend.

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins). Load:
- docker-build
- add-modify-codebase
- project-structure
- general-coding
List exact skill files opened in the report. Do not load apple-design, write-swift, animation, wiki, grilling, sql, REST, or fastapi.

## Hard rules
- Push origin/main only as a normal SSH fast-forward of those two existing commits. NEVER force push. gh auth for yzard is expired (HTTP 401); use git SSH. If the push is not a fast-forward, STOP and report; do not force, rebase, or amend.
- Tag a NEW rollback of the CURRENT running production image BEFORE deploying, on Arch and the NAS.
  Expected current prod: zhuoyin/momento:20261206-06a4d1b, also tagged latest (image ID from the previous deploy: sha256:b3d9e5ea35e64cd22caaf0a431fa41c46af90155ae31bcd40a03291c23ee9f9e). Confirm by inspecting the running NAS momento-api container and Arch/NAS image IDs before tagging. If the running image is not that expected identity, STOP and report.
  Name the new tag zhuoyin/momento:rollback-20261206-06a4d1b unless that tag already exists on a different image ID (then STOP and report). If it already exists on the same ID, record it and still ensure both hosts have it.
  Do NOT delete older rollback tags, including rollback-20261206-afd6fcb, rollback-20261206-5d25238, rollback-20261206-179b7de, rollback-20261206-70a748c (or any other rollback/dated tags on Arch).
- The compose flag is `--pull never` (do not pull). Then `--force-recreate --no-deps`. NEVER `--remove-orphans`.
- Do NOT touch Caddy / reverse_proxy.
- Never delete Docker Hub / registry tags. Never print signing keys, passwords, SECRET_KEY, LLM_SERVICE_API_KEY, or any credential. Redact secrets in logs.
- After Hub publish + health: NAS keeps ONLY zhuoyin/momento:latest (remove local dated + this new rollback tag on NAS only; do not docker image rm if that would remove the running latest). Arch may keep dated + latest + previous rollbacks.
- Never delete NAS DB snapshots database.before-faces-20260910.sqlite and database.before-faces-layout-fix-20260910.sqlite. No DB backup needed for this Android-client release.
- Official release script may remove dist/android/debug — EXPECTED, not a stop. First: copy any existing dist/android/debug/*.apk and the current 1.0.30 release APK if present into ~/momento_notes/ui-r6/artifacts/ (cp -n). dist/android must end with exactly one signed 1.0.31 APK for the embed step.
- Keystore: /home/zyin/signs/momento-client-signing
- If something unexpected or destructive appears, or a step is blocked, STOP and report. Confirm before any destructive action.

## Steps (exact order)

### 1. Confirm and fast-forward push, then wait for CI
Confirm clean tree at 89157ce, two commits ahead of 06a4d1b as listed above.
`git push origin main` (no force, over SSH). Log to ~/momento_notes/ui-r6/deploy/git-push.log.
The push must report a fast-forward of those two commits (expected `06a4d1b..89157ce  main -> main`). If not, STOP.

Wait for GitHub Actions rust-audit + frontend-audit on the pushed SHA (89157ce / full 89157cea516a699588b52841a76787c3af22b237) to succeed before building. gh yzard is expired (HTTP 401) — do not use a broken token and do not try interactive login. Confirm via unauthenticated GitHub API or other non-interactive public means if the repo allows it (for example the public Actions/runs API for head_sha). Do not skip a failing audit. If you cannot confirm both jobs passed, STOP and report. Save the Actions run URL in the report.

### 2. Rollback tags (before build/load)
Inspect running NAS momento-api image ID and Arch/NAS tags first. Save to ~/momento_notes/ui-r6/deploy/rollback-tags.txt.
Then docker tag the current latest/running image to zhuoyin/momento:rollback-20261206-06a4d1b on Arch and on NAS. Verify both IDs equal the running prod image. Leave older rollback tags intact on Arch.

### 3. Build API image + signed Android 1.0.31 (LLM unchanged)
```
WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
    -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
    /home/zyin/dev/momento/build_docker.sh > "$WRAP"
chmod +x "$WRAP"
cd /home/zyin/dev/momento
mkdir -p build/tmp; export TMPDIR=$PWD/build/tmp TEMP=$PWD/build/tmp TMP=$PWD/build/tmp
SHORT=$(git rev-parse --short=7 HEAD)
TAG=20261206-$SHORT bash "$WRAP" /home/zyin/signs/momento-client-signing
```
Date is 20261206 in America/New_York (still Dec 6, 2026 unless the calendar day has changed — if it has, use the actual local date). SHA is the short SHA actually pushed (expected 89157ce).
This must call build_android_client.sh release (do NOT patch it out). Expect versionName 1.0.31 / versionCode 1000031 and exactly one APK in dist/android/: momento-client-android-1.0.31.apk. Record path, bytes, SHA-256, and aapt package/versionName/versionCode. Save image id to deploy/release-image.txt. Confirm local :latest points at the new image.

Current public 1.0.30 APK (for comparison): SHA-256 6005594dac03877f318f004ce8681b42a10c8ceca6c1ce71160768ffad8c8a94, 16,923,276 bytes. The new 1.0.31 APK must differ.

### 4. Load to NAS and recreate only momento-api
```
docker save zhuoyin/momento:$TAG zhuoyin/momento:latest | ssh nas docker load
ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
```
Important: the flag is `--pull never` (do not pull). Then `--force-recreate --no-deps`. Never --remove-orphans. Don't touch Caddy. Wait for log line `Starting Momento API on 0.0.0.0:8000`. Inspect status/running/image (redact secrets). If this path is blocked, STOP.

### 5. Health checks
- GET https://photos.zhuoyin.info/ and /login → 200 HTML. (Without Accept: text/html, /login can 404; send HTML Accept. Occasional 502 during startup can be retried briefly, then must be OK.)
- Unauthenticated API calls → 401 JSON
- Public APK https://photos.zhuoyin.info/momento-android.apk must return 200 and match the local 1.0.31 file (bytes, SHA-256, versionName/versionCode)
- This batch is Android-only (Map header + rail clip). There is no web/JS product change. Say that clearly. Do not claim web Map changes. Optionally note the public JS/CSS still matches the already-deployed 06a4d1b web (content-background sidebar, header tint uses --background) if cheap to confirm, but that is not a new-in-this-batch change.
- Container Running, Exit 0, stable restarts.

### 6. Hub publish + NAS cleanup (only after health OK)
- docker push zhuoyin/momento:$TAG and zhuoyin/momento:latest (same digest)
- Verify Hub digests for dated and latest match
- On NAS: remove extra local tags so only zhuoyin/momento:latest remains. Never delete Hub/registry tags. Never delete protected DB snapshots. Confirm Caddy was untouched.
- On Arch: keep new dated + latest and existing rollback tags; do not delete registry tags.

### 7. Report
Write ~/momento_notes/ui-r6/deploy/deploy_report.md and ~/momento_notes/ui-r6/deploy_status.txt (OK/FAIL + one sentence).
Include: final origin/main SHA (full and short) and confirmation it was a fast-forward of the two commits; CI result and Actions URL; rollback tag name and image ID; image tag, image ID, Hub digest; APK 1.0.31 path, size in bytes, SHA-256, versionName/versionCode, public URL, and whether it matches the local file; health-check results; NAS cleanup and confirmation protected snapshots and Caddy were untouched and no registry tags deleted; residuals (iOS unbuilt; Fold still needs a physical retest of the Map zoom with auto-rotate locked); skills opened; confirmation nothing force-pushed and no credentials printed.

Logs under ~/momento_notes/ui-r6/deploy/.
