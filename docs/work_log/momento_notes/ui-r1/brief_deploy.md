# Momento UI R1 — production deploy (Codex astra)

Repo: ~/dev/momento. UI fix already committed locally as 8258a07 (ahead of origin/main by 1). Working tree should be clean except the version bump you make.
Investigation/implement reports: ~/momento_notes/ui-r1/{investigation,implement_report}.md
Keystore dir: /home/zyin/signs/momento-client-signing (contains .jks + password.txt). NEVER print the password, SECRET_KEY, LLM_SERVICE_API_KEY, or any credential. Redact logs.

## Goal
Deploy the verified UI fixes to NAS production (photos.zhuoyin.info) following the T67U / publish-api standard. User approved: 「改完直接deploy，我更新客户端测」.

## Hard rules
- Tag a rollback of the CURRENT prod image BEFORE deploying. Current Arch tags: zhuoyin/momento:latest and :20261203-ec9cd8f both = df7f31901896. NAS currently has only :latest = same ID.
- Use `--pull never`. NEVER `--remove-orphans`.
- Do NOT touch Caddy / reverse_proxy.
- Never delete registry (Docker Hub) tags.
- After Hub publish + healthy, NAS keeps ONLY zhuoyin/momento:latest (remove local dated/rollback tags on NAS). Arch may keep dated + latest.
- Never delete NAS DB snapshots database.before-faces-20260910.sqlite and database.before-faces-layout-fix-20260910.sqlite. Prefer no DB backup for this UI-only release (same as several recent API-only deploys).
- Push origin/main only with a normal fast-forward push; NEVER force push.
- If anything unexpected/destructive appears, STOP and write FAIL status.

## Steps (exact order)

### 0. Preconditions
- Confirm git status: HEAD 8258a07, clean or only your version bump. Confirm origin/main still ec9cd8f.
- Confirm no leftover reviewer/codex/agy from prior work (kill only if yours are stuck).

### 1. Android version bump (required — 1.0.26 already live)
- Archive existing release artifacts:
  mkdir -p ~/momento_refactor/dist-android-1.0.26
  mv dist/android/momento-client-android-1.0.26.{apk,aab} there if present (leave dist/android/debug alone or ignore).
- Write `1.0.27` into src/android/version.txt.
- Commit on local main: `Bump Android client to 1.0.27` (message only that).
- Record FINAL_SHA=$(git rev-parse HEAD) and SHORT=$(git rev-parse --short=7 HEAD).
- TAG=20261205-$SHORT  (America/New_York date is Dec 5, 2026).

### 2. Push
- `git push origin main` (no force). Log to ~/momento_notes/ui-r1/deploy/git-push.log.
- Wait for GitHub Actions dependency security (rust-audit + frontend-audit) on that commit to succeed before building. Use `gh` if authenticated; if gh auth is broken, check via API/browser-free means or the Actions URL. Do not skip a clearly failing audit. If gh cannot auth, note it and proceed only if you can confirm another way; if you cannot confirm and it normally blocks, STOP and report.

### 3. Rollback tags (before build/load)
ROLLBACK=zhuoyin/momento:rollback-20261203-ec9cd8f
- docker tag zhuoyin/momento:latest "$ROLLBACK"
- ssh nas "docker tag zhuoyin/momento:latest $ROLLBACK"
- Verify both image IDs equal sha256:df7f319018961087344dacb3f6d590cc495f9d5fe023e72214d4f32444a5facf (or whatever `docker image inspect --format '{{.Id}}' zhuoyin/momento:latest` shows before overwrite). Save to deploy/rollback-tags.txt.

### 4. Build API image + signed Android release (LLM unchanged)
Follow T67U:
```
WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
    -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
    /home/zyin/dev/momento/build_docker.sh > "$WRAP"
chmod +x "$WRAP"
cd /home/zyin/dev/momento
mkdir -p build/tmp; export TMPDIR=$PWD/build/tmp TEMP=$PWD/build/tmp TMP=$PWD/build/tmp
TAG=20261205-$SHORT bash "$WRAP" /home/zyin/signs/momento-client-signing
```
This must call build_android_client.sh release (do NOT patch it out — we need the new 1.0.27 APK).
Expect exactly one APK in dist/android/: momento-client-android-1.0.27.apk. Record bytes, sha256, and aapt package/versionName/versionCode (aapt may be under ~/.local/share/.../build-tools/*/aapt or via Docker). Expect versionName 1.0.27, versionCode 1000027.
Save image id: `docker image inspect --format '{{.Repository}}:{{.Tag}} {{.Id}}' zhuoyin/momento:20261205-$SHORT` → deploy/release-image.txt
Also confirm zhuoyin/momento:latest points at the new image locally.

### 5. Load to NAS and recreate only momento-api
```
docker save zhuoyin/momento:20261205-$SHORT zhuoyin/momento:latest | ssh nas docker load
ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
```
Wait for log line `Starting Momento API on 0.0.0.0:8000`. Inspect status/running/image (redact secrets in any log dumps with sed).

### 6. Health checks
- GET https://photos.zhuoyin.info/ and /login → 200 HTML
- Unauthenticated POSTs to a couple /api/v1/... endpoints → 401 JSON detail
- Download https://photos.zhuoyin.info/momento-android.apk — must match local 1.0.27 sha256/bytes/versionName/versionCode
- Optionally confirm the served web bundle reflects the Layout.tsx sidebar persistence (e.g. search built assets for momento.sidebarCollapsed) without needing login if the string is in the public JS.
- Confirm momento-api Running=true RestartCount stable Exit=0.

### 7. Hub publish + NAS cleanup (only after health OK)
Mirror t67u/publish-images.sh pattern:
- docker push zhuoyin/momento:20261205-$SHORT
- docker push zhuoyin/momento:latest
- Verify Hub digests for dated and latest match
- On NAS: remove local dated tag and rollback tag so only :latest remains (do NOT docker image rm if it would remove the running latest's only tag incorrectly — remove the extra tags, keep latest). Never delete Hub tags.
- On Arch: may remove the rollback local tag and old dated 20261203-ec9cd8f after Hub has the new tags; keep new dated + latest.
- Do NOT delete the two protected DB snapshots.

### 8. Report
Write ~/momento_notes/ui-r1/deploy/deploy_report.md and ~/momento_notes/ui-r1/deploy_status.txt (OK/FAIL + one sentence).
Include: FINAL_SHA, what was pushed, TAG, rollback tag, image IDs, APK path/sha256/version, health results, Hub digests, NAS final tags, leftover risks (iOS unbuilt, Fold physical retest), confirmation no credentials printed and no leftover reviewer/codex/agy.

Logs under ~/momento_notes/ui-r1/deploy/.
