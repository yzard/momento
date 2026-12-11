# Momento UI R2 — production deploy (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento. UI R2 is committed locally as 4603e8f (ahead of origin/main 7553fca by 1). Working tree should be clean except the version bump you make.
Design/implement: ~/momento_notes/ui-r2/{design,implement_report}.md
Keystore: /home/zyin/signs/momento-client-signing (one .jks + password.txt). NEVER print the password, SECRET_KEY, LLM_SERVICE_API_KEY, or any credential. Redact logs.

## Installed skills — USE THESE
Skills live in ~/.codex/skills (canonical also at ~/dev/skills/<name>/SKILL.md; AGENTS.md still wins).
Load and follow:
- docker-build
- add-modify-codebase
- project-structure
- general-coding
Do not load animation, wiki, grilling, sql, REST, fastapi, apple-design, or write-swift (no code/UI in this step besides version.txt).
In deploy_report.md, list the exact skill files you opened.

## Hard rules
- Tag a rollback of the CURRENT prod image BEFORE deploying.
  Current: Arch zhuoyin/momento:latest and :20261205-7553fca = b711d0449ec4 (full sha256:b711d0449ec46887336939f8288650ba042fc2e22b116e04784336e405031cda). NAS has only :latest, same ID, container running.
  Rollback tag name: zhuoyin/momento:rollback-20261205-7553fca
- Use `--pull never`. NEVER `--remove-orphans`.
- Do NOT touch Caddy / reverse_proxy.
- Never delete Docker Hub registry tags.
- After Hub publish + healthy, NAS keeps ONLY zhuoyin/momento:latest (remove local dated/rollback tags on NAS). Arch may keep dated + latest (and may keep previous dated/rollback).
- Never delete NAS DB snapshots database.before-faces-20260910.sqlite and database.before-faces-layout-fix-20260910.sqlite. No DB backup needed for this UI-only release.
- Push origin/main only as a normal fast-forward; NEVER force push.
- If anything unexpected/destructive appears, STOP and write FAIL status.

## Steps (exact order)

### 1. Android version bump
- Archive existing release artifacts:
  mkdir -p ~/momento_refactor/dist-android-1.0.27
  mv dist/android/momento-client-android-1.0.27.{apk,aab} there if present (leave dist/android/debug alone).
- Write `1.0.28` into src/android/version.txt.
- Commit on local main: `Bump Android client to 1.0.28`
- FINAL_SHA=$(git rev-parse HEAD); SHORT=$(git rev-parse --short=7 HEAD)
- TAG=20261206-$SHORT  (America/New_York date is Dec 6, 2026)

### 2. Push
- `git push origin main` (no force). Log to ~/momento_notes/ui-r2/deploy/git-push.log
- Wait for GitHub Actions dependency security (rust-audit + frontend-audit) on that commit to succeed before building. Use `gh` as account yzard if needed. Do not skip a failing audit. If you cannot confirm CI, STOP.

### 3. Rollback tags (before build/load)
ROLLBACK=zhuoyin/momento:rollback-20261205-7553fca
- docker tag zhuoyin/momento:latest "$ROLLBACK"
- ssh nas "docker tag zhuoyin/momento:latest $ROLLBACK"
- Verify both IDs equal sha256:b711d0449ec46887336939f8288650ba042fc2e22b116e04784336e405031cda (or current latest ID before overwrite). Save to deploy/rollback-tags.txt

### 4. Build API image + signed Android 1.0.28 (LLM unchanged)
```
WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
    -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
    /home/zyin/dev/momento/build_docker.sh > "$WRAP"
chmod +x "$WRAP"
cd /home/zyin/dev/momento
mkdir -p build/tmp; export TMPDIR=$PWD/build/tmp TEMP=$PWD/build/tmp TMP=$PWD/build/tmp
TAG=20261206-$SHORT bash "$WRAP" /home/zyin/signs/momento-client-signing
```
Do NOT patch out the Android release build. Expect exactly one APK in dist/android/: momento-client-android-1.0.28.apk. Record bytes, sha256, aapt package/versionName/versionCode (expect 1.0.28 / 1000028). Save image id to deploy/release-image.txt. Confirm local :latest points at the new image.

### 5. Load to NAS and recreate only momento-api
```
docker save zhuoyin/momento:20261206-$SHORT zhuoyin/momento:latest | ssh nas docker load
ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
```
Wait for `Starting Momento API on 0.0.0.0:8000`. Inspect status (redact secrets in logs).

### 6. Health checks
- GET https://photos.zhuoyin.info/ and /login → 200 HTML
- Unauthenticated POSTs to a couple /api/v1/... endpoints → 401 JSON detail
- Download https://photos.zhuoyin.info/momento-android.apk — must match local 1.0.28 sha256/bytes/version
- Container Running=true, RestartCount stable, Exit=0
- Optional: confirm web bundle still healthy (200 HTML is enough; no frontend JS change this time)

### 7. Hub publish + NAS cleanup (only after health OK)
- docker push zhuoyin/momento:20261206-$SHORT
- docker push zhuoyin/momento:latest
- Verify Hub digests for dated and latest match
- On NAS: remove local dated tag and rollback tag so only :latest remains. Never delete Hub tags.
- Arch may keep new dated + latest; optional cleanup of older local tags is OK if not the running/new image.
- Do NOT delete the two protected DB snapshots.

### 8. Report
Write ~/momento_notes/ui-r2/deploy/deploy_report.md and ~/momento_notes/ui-r2/deploy_status.txt (OK/FAIL + one sentence).
Include: FINAL_SHA, what was pushed, TAG, rollback tag, image IDs, APK path/sha256/version/size, health results, Hub digests, NAS final tags, leftover risks, skills opened, confirmation no credentials printed and no leftover reviewer/codex/agy (except this session until it exits).
Logs under ~/momento_notes/ui-r2/deploy/.
