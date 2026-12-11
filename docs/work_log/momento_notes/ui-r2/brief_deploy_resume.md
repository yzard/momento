# Momento UI R2 — RESUME 1.0.28 production deploy (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento at 70a748cc647fd2b4cf0f20a473cef9c2fd2d1b15 (= origin/main, clean). Version is already 1.0.28. CI already passed: https://github.com/yzard/momento/actions/runs/47612991611

Previous run: ~/momento_notes/ui-r2/deploy/deploy_report.md. It STOPPED before rollback tags, image build, NAS, and Hub because the operator treated the release script's cleanup of dist/android/debug as a blocker.

## This is NOT a blocker. Continue the standard deploy.
The earlier brief's "leave dist/android/debug alone" meant: when archiving 1.0.27 *release* APKs, do not touch the debug folder yourself. The official `./build_android_client.sh release` cleanup that removes dist/android/debug is EXPECTED and is how the last successful 1.0.27 production build worked. It is not a stop condition.

Before the release build:
  mkdir -p ~/momento_notes/ui-r2/artifacts
  cp -n ~/dev/momento/dist/android/debug/momento-android-1.0.27-debug.apk ~/momento_notes/ui-r2/artifacts/  (if still present)
Then proceed. Do not bump the version again. Do not create a new commit. Do not force push. origin/main is already 70a748c.

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins).
Load: docker-build, add-modify-codebase, project-structure, general-coding.
Do not load animation, wiki, grilling, sql, REST, fastapi, apple-design, or write-swift.
List exact skill files opened in the report.

## Hard rules (unchanged)
- Tag rollback BEFORE deploying: zhuoyin/momento:rollback-20261205-7553fca
  Current prod: Arch :latest and :20261205-7553fca = sha256:b711d0449ec46887336939f8288650ba042fc2e22b116e04784336e405031cda
  NAS has only :latest, same ID, running. Confirm by inspect before tagging.
- `--pull never`. NEVER `--remove-orphans`.
- Do NOT touch Caddy. Never delete Docker Hub tags.
- After Hub + health: NAS keeps ONLY zhuoyin/momento:latest.
- Never delete NAS DB snapshots database.before-faces-20260910.sqlite and database.before-faces-layout-fix-20260910.sqlite. No DB backup needed.
- Never print credentials or keystore passwords. Keystore: /home/zyin/signs/momento-client-signing
- If something *actually* unexpected or destructive appears (beyond the known debug-dir cleanup), STOP and report.

## Resume from step 3
CI and git push are done. 1.0.27 release artifacts are already in ~/momento_refactor/dist-android-1.0.27/.
TAG=20261206-70a748c

3. Rollback tags on Arch and NAS, verify IDs, save to ~/momento_notes/ui-r2/deploy/rollback-tags.txt
4. Build API + signed Android 1.0.28 (LLM unchanged):
```
WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
    -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
    /home/zyin/dev/momento/build_docker.sh > "$WRAP"
chmod +x "$WRAP"
cd /home/zyin/dev/momento
mkdir -p build/tmp; export TMPDIR=$PWD/build/tmp TEMP=$PWD/build/tmp TMP=$PWD/build/tmp
TAG=20261206-70a748c bash "$WRAP" /home/zyin/signs/momento-client-signing
```
Expect dist/android/momento-client-android-1.0.28.apk, versionName 1.0.28, versionCode 1000028. Record bytes, sha256, aapt. Save image id to deploy/release-image.txt. Confirm local :latest is the new image.
5. docker save zhuoyin/momento:20261206-70a748c zhuoyin/momento:latest | ssh nas docker load
   ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
   Wait for Starting Momento API on 0.0.0.0:8000. Redact secrets in logs.
6. Health: GET / and /login 200; unauthenticated POSTs 401 JSON; public APK matches local 1.0.28; container Running, Exit 0, stable restarts.
7. After health: docker push dated tag and latest; verify Hub digests match; NAS cleanup so only :latest remains. Never delete Hub tags. Do not delete protected DB snapshots.

Write ~/momento_notes/ui-r2/deploy/deploy_report.md (replace/update) and ~/momento_notes/ui-r2/deploy_status.txt. Logs under ~/momento_notes/ui-r2/deploy/.
