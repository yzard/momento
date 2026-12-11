# Momento web Sign out + User Management table — production deploy (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento. Local main is THREE commits ahead of origin/main (179b7de):
- f8640fd Add a confirmed Sign out action to web Settings
- b410b8d Remove Sign out from the web sidebar footer
- 5d25238 Keep Admin user-management columns aligned
Working tree clean. HEAD should be 5d25238. Do NOT make another feature commit. Do NOT bump Android version (stays 1.0.29 / 1000029).

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins). Load:
- docker-build
- add-modify-codebase
- project-structure
- general-coding
List exact skill files opened. Do not load apple-design/write-swift/animation/wiki/grilling/sql/REST/fastapi.

## Hard rules
- Tag a NEW rollback of CURRENT prod BEFORE deploying:
  Rollback tag name: zhuoyin/momento:rollback-20261206-179b7de
  Current Arch/NAS image: zhuoyin/momento:latest = sha256:76dc99525f586ad7d83ccbf43573cb998a136981fb1215631dab338d117ef204 (= 20261206-179b7de)
  Confirm by inspect before tagging. Do NOT delete the previous rollback tag rollback-20261206-70a748c (or any other rollback/dated tags on Arch).
- `--pull never`. NEVER `--remove-orphans`.
- Do NOT touch Caddy. Never delete Docker Hub registry tags.
- After Hub + health: NAS keeps ONLY zhuoyin/momento:latest (remove local dated + this new rollback tag on NAS only).
- Never delete NAS DB snapshots database.before-faces-20260910.sqlite and database.before-faces-layout-fix-20260910.sqlite. No DB backup needed for this web-only release.
- Push origin/main only as a normal fast-forward of the three existing commits; NEVER force push. No new commits except if somehow needed (should not be).
- Official release script may remove dist/android/debug — EXPECTED, not a stop.
  First: mkdir -p ~/momento_notes/ui-r3/artifacts && cp -n dist/android/debug/*.apk there if any exist.
- If Android release rebuilds with same 1.0.29, that is OK. Do NOT change src/android/version.txt. Record whether the public APK SHA-256 changed vs current prod APK (download current https://photos.zhuoyin.info/momento-android.apk first and compare to the new one).
- Never print credentials. Keystore: /home/zyin/signs/momento-client-signing
- If something unexpected/destructive appears, STOP and report.

## Steps
1. Confirm clean tree at 5d25238, three commits ahead. Record PREV_APK_SHA by downloading the current public APK (or reading from known 1.0.29: 4b49eb9d6982717f668f84504f0a148c17529c918610ae83252c6685559c06d2).
2. git push origin main (no force). Log to ~/momento_notes/ui-r3/deploy/git-push.log
   Wait for rust-audit + frontend-audit on 5d25238. Use gh as yzard if available; if gh auth fails, confirm another way or STOP. Do not skip a failing audit.
3. Rollback tags on Arch and NAS: docker tag latest → rollback-20261206-179b7de. Verify IDs. Save deploy/rollback-tags.txt. Leave rollback-20261206-70a748c intact on Arch.
4. Build API image + signed Android (same 1.0.29), LLM unchanged:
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
Expect versionName 1.0.29 / versionCode 1000029. Record APK path/bytes/sha256/aapt. Save image id to deploy/release-image.txt.
5. docker save zhuoyin/momento:$TAG zhuoyin/momento:latest | ssh nas docker load
   ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
   Wait for Starting Momento API on 0.0.0.0:8000. Redact secrets.
6. Health:
   - GET / and /login → 200 HTML
   - Unauthenticated POSTs → 401 JSON
   - Public APK download; compare sha256 to previous; report CHANGED or UNCHANGED
   - Confirm served JS includes Settings Sign out (e.g. string "Sign out?" or the Settings button label in the bundle) AND that sidebar Logout/Sign out is gone from the layout code path (bundle should not expose a sidebar Logout control; check for absence of the old pattern if practical, or load /settings and / and note).
   - Optional: confirm User Management related class/string if present.
   - Container Running, Exit 0, stable restarts.
7. After health: docker push dated tag and latest; verify Hub digests match; NAS cleanup so only :latest remains. Never delete Hub tags or protected DB snapshots. Do not delete Arch rollback tags.

Write ~/momento_notes/ui-r3/deploy/deploy_report.md and ~/momento_notes/ui-r3/deploy_status.txt (OK/FAIL + one sentence). Logs under ~/momento_notes/ui-r3/deploy/.
