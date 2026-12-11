# Momento 1.0.29 production deploy (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento. UI work is committed locally as 8132e1d (ahead of origin/main 70a748c by 1). Working tree should be clean except the version bump you make.
Implement report: ~/momento_notes/ui-r2/r29/implement_report.md
Keystore: /home/zyin/signs/momento-client-signing. NEVER print the password or any credential. Redact logs.

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins).
Load: docker-build, add-modify-codebase, project-structure, general-coding.
Do not load animation, wiki, grilling, sql, REST, fastapi, apple-design, or write-swift.
List exact skill files opened in the report.

## Hard rules
- Tag rollback of CURRENT prod BEFORE deploying:
  Rollback tag: zhuoyin/momento:rollback-20261206-70a748c
  Current Arch: :latest and :20261206-70a748c = sha256:501cd061e601ab57e6d18f32444ebb7d82330b270bc9668cc95e7584d2353db7
  NAS has only :latest, same ID, running. Confirm by inspect before tagging.
- `--pull never`. NEVER `--remove-orphans`.
- Do NOT touch Caddy. Never delete Docker Hub tags.
- After Hub + health: NAS keeps ONLY zhuoyin/momento:latest.
- Never delete NAS DB snapshots database.before-faces-20260910.sqlite and database.before-faces-layout-fix-20260910.sqlite. No DB backup needed.
- Push origin/main only as a normal fast-forward; NEVER force push.
- The official release script may remove dist/android/debug. That is EXPECTED, not a stop condition.
  First: mkdir -p ~/momento_notes/ui-r2/artifacts && cp -n dist/android/debug/momento-android-1.0.28-debug.apk ~/momento_notes/ui-r2/artifacts/ if present.
- If something actually unexpected or destructive appears, STOP and report.

## Steps
1. Archive 1.0.28 release artifacts:
   mkdir -p ~/momento_refactor/dist-android-1.0.28
   mv dist/android/momento-client-android-1.0.28.{apk,aab} there if present.
   Write 1.0.29 into src/android/version.txt.
   Commit: `Bump Android client to 1.0.29`
   FINAL_SHA=$(git rev-parse HEAD); SHORT=$(git rev-parse --short=7 HEAD)
   TAG=20261206-$SHORT  (America/New_York date is still Dec 6, 2026)

2. git push origin main (no force). Log to ~/momento_notes/ui-r2/r29/deploy/git-push.log
   Wait for GitHub Actions rust-audit + frontend-audit on that commit (gh as yzard). Do not skip a failing audit. If you cannot confirm CI, STOP.

3. Rollback tags on Arch and NAS. Verify IDs equal sha256:501cd061e601ab57e6d18f32444ebb7d82330b270bc9668cc95e7584d2353db7 (or the current latest ID before overwrite). Save to deploy/rollback-tags.txt

4. Build API + signed Android 1.0.29, LLM unchanged:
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
Expect dist/android/momento-client-android-1.0.29.apk, versionName 1.0.29, versionCode 1000029. Record bytes, sha256, aapt. Save image id to deploy/release-image.txt. Confirm local :latest is the new image.

5. docker save zhuoyin/momento:20261206-$SHORT zhuoyin/momento:latest | ssh nas docker load
   ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
   Wait for Starting Momento API on 0.0.0.0:8000. Redact secrets.

6. Health: GET / and /login 200 HTML; unauthenticated POSTs 401 JSON; public APK matches local 1.0.29; optional check that served JS contains nav-arrow or similar new web marker if present; container Running, Exit 0, stable restarts.

7. After health: docker push dated tag and latest; verify Hub digests match; NAS cleanup so only :latest remains. Never delete Hub tags or protected DB snapshots.

Write ~/momento_notes/ui-r2/r29/deploy/deploy_report.md and ~/momento_notes/ui-r2/r29/deploy_status.txt (OK/FAIL + one sentence). Logs under ~/momento_notes/ui-r2/r29/deploy/.
