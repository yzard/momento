# Momento UI R4+R5 batch — production deploy (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento. User approved in their own words: 「现在部署」.

Local main is FOUR commits ahead of origin/main (b2f220b57173655b8c3c4d91141e48a880a50597), working tree clean, HEAD 06a4d1bf3647f62f16cc20b240e46f4ffd8dd233:
- b62ad8f878612ec71bf80408a0c51fcf3bbff36d Make Android and web navigation share the content background
- e047afe452816f1e70223296f9d4cb6d9f908548 Bump Android client to 1.0.30
- 8321f9b2c95f20ce708b3abec9f3a68c7b6318f1 Make the iPad navigation rail share the content background
- 06a4d1bf3647f62f16cc20b240e46f4ffd8dd233 Tint the dark page header with the content background

Confirm those SHAs are still present and the tree is still clean BEFORE pushing. Do NOT make another feature commit. Do NOT bump Android version (already 1.0.30 / 1000030 in e047afe). If the tree is dirty, HEAD is not 06a4d1b, or the four commits are not a clean fast-forward from origin/main b2f220b, STOP and report. Do not force, rebase, or amend.

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins). Load:
- docker-build
- add-modify-codebase
- project-structure
- general-coding
List exact skill files opened in the report. Do not load apple-design, write-swift, animation, wiki, grilling, sql, REST, or fastapi.

## Hard rules
- Push origin/main only as a normal SSH fast-forward of those four existing commits. NEVER force push. gh auth for yzard is expired (HTTP 401); use git SSH. If the push is not a fast-forward, STOP and report; do not force, rebase, or amend.
- Tag a NEW rollback of the CURRENT running production image BEFORE deploying, on Arch and the NAS.
  Expected current prod: zhuoyin/momento:20261206-5d25238, also tagged latest / 20261206-afd6fcb (same image; afd6fcb was iOS-only and reused 5d25238). Confirm by inspecting the running NAS momento-api container and Arch/NAS image IDs before tagging. If the running image is not that expected identity, STOP and report.
  Because rollback-20261206-5d25238 already exists, name the new tag zhuoyin/momento:rollback-20261206-afd6fcb unless that tag already exists on the same image ID (then record it and choose a distinct new name that clearly identifies this pre-06a4d1b rollback). Do NOT delete older rollback tags: rollback-20261206-179b7de, rollback-20261206-5d25238, rollback-20261206-70a748c (or any other rollback/dated tags on Arch).
- `--pull never`. NEVER `--remove-orphans`.
- Do NOT touch Caddy / reverse_proxy.
- Never delete Docker Hub / registry tags. Never print signing keys, passwords, SECRET_KEY, LLM_SERVICE_API_KEY, or any credential. Redact secrets in logs.
- After Hub publish + health: NAS keeps ONLY zhuoyin/momento:latest (remove local dated + this new rollback tag on NAS only; do not docker image rm if that would remove the running latest). Arch may keep dated + latest + previous rollbacks.
- Never delete NAS DB snapshots database.before-faces-20260910.sqlite and database.before-faces-layout-fix-20260910.sqlite. No DB backup needed for this UI client/web release.
- Official release script may remove dist/android/debug — EXPECTED, not a stop. First: copy any existing dist/android/debug/*.apk and the current 1.0.29 release APK if present into ~/momento_notes/ui-r5/artifacts/ (cp -n). dist/android must end with exactly one signed 1.0.30 APK for the embed step.
- Keystore: /home/zyin/signs/momento-client-signing
- If something unexpected or destructive appears, or a step is blocked, STOP and report.

## Steps (exact order)

### 1. Confirm and fast-forward push, then wait for CI
Confirm clean tree at 06a4d1b, four commits ahead of b2f220b as listed above.
`git push origin main` (no force, over SSH). Log to ~/momento_notes/ui-r5/deploy/git-push.log.
The push must report a fast-forward of those four commits (expected `b2f220b..06a4d1b  main -> main`). If not, STOP.

Wait for GitHub Actions rust-audit + frontend-audit on the pushed SHA (06a4d1b / full 06a4d1bf3647f62f16cc20b240e46f4ffd8dd233) to succeed before building. gh yzard is expired (HTTP 401) — do not use a broken token and do not try interactive login. Confirm via unauthenticated GitHub API or other non-interactive public means if the repo allows it (for example the public Actions/runs API for head_sha). Do not skip a failing audit. If you cannot confirm both jobs passed, STOP and report. Save the Actions run URL in the report.

### 2. Rollback tags (before build/load)
Inspect running NAS momento-api image ID and Arch/NAS tags first. Save to ~/momento_notes/ui-r5/deploy/rollback-tags.txt.
Then docker tag the current latest/running image to the new rollback name on Arch and on NAS (`ssh nas "docker tag ..."`). Verify both IDs equal the running prod image. Leave older rollback tags intact on Arch.

### 3. Build API image + signed Android 1.0.30 (LLM unchanged)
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
Date is 20261206 in America/New_York (still Dec 6, 2026 unless the calendar day has changed — if it has, use the actual local date). SHA is the short SHA actually pushed (expected 06a4d1b).
This must call build_android_client.sh release (do NOT patch it out). Expect versionName 1.0.30 / versionCode 1000030 and exactly one APK in dist/android/: momento-client-android-1.0.30.apk. Record path, bytes, SHA-256, and aapt package/versionName/versionCode. Save image id to deploy/release-image.txt. Confirm local :latest points at the new image.

Current public 1.0.29 APK (for comparison): SHA-256 4b49eb9d6982717f668f84504f0a148c17529c918610ae83252c6685559c06d2, 16,923,276 bytes. The new 1.0.30 APK must differ.

### 4. Load to NAS and recreate only momento-api
```
docker save zhuoyin/momento:$TAG zhuoyin/momento:latest | ssh nas docker load
ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
```
Never --remove-orphans. Don't touch Caddy. Wait for log line `Starting Momento API on 0.0.0.0:8000`. Inspect status/running/image (redact secrets). If this path is blocked, STOP.

### 5. Health checks
- GET https://photos.zhuoyin.info/ and /login → 200 HTML. (Without Accept: text/html, /login can 404; send HTML Accept. Occasional 502 during startup can be retried briefly, then must be OK.)
- Unauthenticated API calls → 401 JSON
- Public APK https://photos.zhuoyin.info/momento-android.apk must match the local 1.0.30 file (bytes, SHA-256, versionName/versionCode)
- Served JS/CSS consistent with the new web: content-background sidebar, no sidebar hairline, header tinted with the page background so the dark header is black. Check the public bundle and/or fetch pages as practical (e.g. bg-background and no hairline-r on the desktop aside; --header-tint uses --background).
- Container Running, Exit 0, stable restarts.

### 6. Hub publish + NAS cleanup (only after health OK)
- docker push zhuoyin/momento:$TAG and zhuoyin/momento:latest (same digest)
- Verify Hub digests for dated and latest match
- On NAS: remove extra local tags so only zhuoyin/momento:latest remains. Never delete Hub/registry tags. Never delete protected DB snapshots. Confirm Caddy was untouched.
- On Arch: keep new dated + latest and existing rollback tags; do not delete registry tags.

### 7. Report
Write ~/momento_notes/ui-r5/deploy/deploy_report.md and ~/momento_notes/ui-r5/deploy_status.txt (OK/FAIL + one sentence).
Include: final origin/main SHA (full and short) and confirmation it was a fast-forward of the four commits; CI result and Actions URL; rollback tag name and image ID; image tag, image ID, Hub digest; APK path, size in bytes, SHA-256, versionName/versionCode, public URL, and whether it matches the local file; health-check results; NAS cleanup and confirmation protected snapshots and Caddy were untouched and no registry tags deleted; residuals (iOS unbuilt on Arch — Mac still needs to verify 8321f9b/06a4d1b; Fold untested); skills opened; confirmation nothing force-pushed and no credentials printed.

Logs under ~/momento_notes/ui-r5/deploy/.
