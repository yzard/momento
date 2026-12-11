# Momento UI R7b — phone-landscape drawer rule, then production deploy of 1.0.32 (Codex astra)

Repo ~/dev/momento. User approved in their own words 「现在部署」 for this 1.0.32 batch, AFTER this one more Android change and passing tests.
State now: main is 2 commits ahead of origin/main 89157cea516a699588b52841a76787c3af22b237, clean:
- 1ef5096ef8ddd08584164db00ec515de4b575ca5 Android: rail arrows, bare Map title, Fold portrait sidebar, pane-style drawer
- bff1148b09b89b81ec7ca9a57bf914774f168a56 Bump Android client to 1.0.32
If this is not the state, STOP and report.

Skills (~/.codex/skills; canonical ~/dev/skills; AGENTS.md wins): general-coding, project-structure,
add-modify-codebase (+ references/client-navigation.md), docker-build (deploy phase). List files opened in the report.

## Hard rules
- No iOS/web changes. If a shared change seems required, STOP and report.
- Never print signing keys, passwords, SECRET_KEY, LLM_SERVICE_API_KEY or any credential; redact logs.
- Android build/test only via ./build_android_client.sh (Docker); TMPDIR/TEMP/TMP = absolute $PWD/build/tmp. Never host gradle/adb/java.
- NEVER force-push, rebase, or amend pushed commits. gh auth for yzard is expired (401): push with git over SSH only.
- Do NOT bump the version again: stays 1.0.32 / 1000032.
- Never --remove-orphans. Don't touch Caddy. Never delete registry/Hub tags or existing rollback tags. Never delete NAS DB snapshots database.before-faces-20260910.sqlite / database.before-faces-layout-fix-20260910.sqlite.
- If any step is blocked, fails, or looks destructive/unexpected: STOP and report. No improvisation around auth.

## Phase 1 — rule change (new local commit C)
Current: `widthDp >= 840 || (widthDp >= 600 && smallestWidthDp >= 600)` in MainShellState.kt — phone landscape 914×411 still gets the sidebar. Required:
- Fold inner both orientations (750×832, 832×750): permanent sidebar (same toggle/persistence).
- Tablets that already get the sidebar keep it: incl. 600×900 portrait, a sw600 tablet in landscape whose screenHeightDp is below 600 after system bars (e.g. 960×552, sw 600), 1280×800.
- Cover 344×882 and cover landscape 882×344: drawer. Normal phone 411×914 AND 914×411: drawer.
- Split-screen windows (e.g. 700×400 sw 400, 599×832, 411×750 half of Fold): drawer.
Use: `permanentNavigation(widthDp, smallestWidthDp) = widthDp >= 600 && smallestWidthDp >= 600` (drop the 840 clause).
Rationale (verify, and put in commit message/report): the user suggested width>=600 && height>=600; that would drop the sidebar from sw600 tablets in landscape (screenHeightDp ~552 after bars), which used to get it. smallestScreenWidthDp is per-window in multi-window, so short split windows fall below 600. If you find this reasoning wrong, evaluate width&&height and pick whichever satisfies ALL cases above; report the choice and why.
Update MainShellStateTest truth table with all the cases above, and any instrumented test that asserted phone/≥840 landscape = permanent (forced windows must set a consistent smallestScreenWidthDp). Check the dark cover drawer has NO edge line (already none; don't add one).
Commit C with a clear message (e.g. "Android: keep phones in landscape on the modal drawer"). Only Android source/tests (and docs/branding.md if it describes the rule).
Then run: `./build_android_client.sh verify` (JVM + lint) and `./build_android_client.sh instrumented-test`. Record JVM pass/fail, lint errors/warnings/hints, instrumented pass/fail. Logs under ~/momento_notes/ui-r7/deploy/. Optional AFTER shot: phone landscape 914×411 showing drawer/hamburger → ~/momento_notes/ui-r7/shots/after_phone_landscape_{light,dark}.png.
If anything fails, STOP — do not push.

## Phase 2 — fast-forward push + CI
Confirm clean tree, main = origin/main + 3 commits (1ef5096, bff1148, C). `git push origin main` over SSH (no force) → deploy/git-push.log; must show `89157ce..<C>  main -> main`. Wait for GitHub Actions rust-audit + frontend-audit on full head SHA to succeed via the public unauthenticated runs API (`/repos/<owner>/<repo>/actions/runs?head_sha=`). Save ci.json and the run id(s)/URLs. If you cannot confirm both passed, STOP.

## Phase 3 — rollback tags
Expected current prod: zhuoyin/momento:20261206-89157ce = latest, image ID sha256:a9511e1b7a845b13a68f6991d4f7606e76e9c1d7f58ce2c850761903be4c5cca. Inspect running NAS momento-api container image ID and Arch tags; if not that identity, STOP. Tag zhuoyin/momento:rollback-20261206-89157ce on Arch and NAS (if it exists on a different ID, STOP). Keep older rollback tags (rollback-20261206-06a4d1b, -afd6fcb, -5d25238, -179b7de, -70a748c). Save deploy/rollback-tags.txt.

## Phase 4 — build API image + signed APK 1.0.32 (LLM unchanged)
Before: cp -n existing dist/android/*.apk (1.0.31 release, SHA-256 e4313a5ce5c5afb8d4f28af5caf6fb3025d53e156dd03f38515436617e5f5679) and dist/android/debug/*.apk into ~/momento_notes/ui-r7/artifacts/ (release script may remove dist/android/debug; expected).
```
WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' /home/zyin/dev/momento/build_docker.sh > "$WRAP"
chmod +x "$WRAP"
cd /home/zyin/dev/momento
mkdir -p build/tmp; export TMPDIR=$PWD/build/tmp TEMP=$PWD/build/tmp TMP=$PWD/build/tmp
SHORT=$(git rev-parse --short=7 HEAD)
TAG=20261206-$SHORT bash "$WRAP" /home/zyin/signs/momento-client-signing
```
(Use the actual local America/New_York date if it changed.) Must run build_android_client.sh release. Expect exactly one APK dist/android/momento-client-android-1.0.32.apk, versionName 1.0.32 / versionCode 1000032 (aapt). Record path, bytes, SHA-256. Save image ID to deploy/release-image.txt; confirm local :latest = new image.

## Phase 5 — NAS load + recreate only momento-api
```
docker save zhuoyin/momento:$TAG zhuoyin/momento:latest | ssh nas docker load
ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
```
Wait for `Starting Momento API on 0.0.0.0:8000`. Inspect status/running/image (redact secrets).

## Phase 6 — health
- https://photos.zhuoyin.info/ and /login (Accept: text/html) → 200; brief 502 during startup may be retried.
- Unauthenticated API → 401 JSON.
- https://photos.zhuoyin.info/momento-android.apk → 200, byte-identical to local 1.0.32 APK (size + SHA-256; versionName/Code).
- Container running, stable restarts. This batch is Android-only; no web change.

## Phase 7 — Hub + NAS cleanup (only after health OK)
docker push zhuoyin/momento:$TAG and :latest; verify Hub digests equal. On NAS remove only the dated tag and rollback-20261206-89157ce tag so only zhuoyin/momento:latest remains (docker rmi by tag name only; never remove the image in use). Never delete Hub tags or DB snapshots; Caddy untouched. Arch keeps dated + latest + all rollbacks.

## Report
~/momento_notes/ui-r7/deploy/deploy_report.md and ~/momento_notes/ui-r7/deploy_status.txt (OK/FAIL + one sentence):
commit C SHA + message; final main/origin/main SHA; rule + truth table; test counts (JVM, lint, instrumented, verify); CI run id/URL + results; rollback tag + ID; image tag, image ID, Hub digest(s); APK path/bytes/SHA-256/version; public URL match; health results; NAS cleanup; confirmations (no force-push, Caddy + DB snapshots untouched, no registry tags deleted, no secrets printed); skills opened.
