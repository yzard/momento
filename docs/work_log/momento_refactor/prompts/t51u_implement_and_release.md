You will implement t51u and t52u together from the design document, then carry the change through independent verify, Android 1.0.23 signed APK (Android will change), rollback tagging, NAS deploy, commit, push, Dependency security, comparison screenshots, and t52u swipe evidence. Do the work yourself. Do not start a second Codex process. Do not print signing keys, passwords, or secrets. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Keep git stash@{0} untouched. Do not bump the backend version.txt. Do not use --remove-orphans. Do not invent a new OS thread pool that violates docs/architecture/execution.md.

Repo: /home/zyin/dev/momento
Start HEAD (must be this until you commit the fix): 10638781b824ec27696e750ac7ad1bf6cff0a5ee
The uncommitted design file docs/period_locate_design.md is already in the working tree. Read it fully and implement it. Include that design doc in the commit.
Branch: main
Git identity if you commit: Zhuo Yin / zhuoyin@gmail.com
Android currently shipping: 1.0.22

Bug screenshots:
- /home/zyin/momento_refactor/t51u_period_selector.jpg
- /home/zyin/momento_refactor/t51u_locate_me.jpg

Investigation reports (already reconciled into the design; follow the design if anything differs):
- /home/zyin/momento_refactor/INVESTIGATION_T52U_reviewer.md
- /home/zyin/momento_refactor/INVESTIGATION_T52U_CODEX.md
- /home/zyin/momento_refactor/INVESTIGATION_T52U_GEMINI.md

## Design to implement

Follow /home/zyin/dev/momento/docs/period_locate_design.md. Do not invent tokens or offsets. Follow the documented decisions in §10; do not ask the user and do not diverge:
- Do not move the web Locate control to the bottom right (web is unaffected for t51u; leave its placement as-is).
- Keep the selected filmstrip item centered (t48u settle-to-center). Do not switch to a stay-still highlight.

t51u — period-selector end highlight and map Locate-me mirror:
- When Day (first) or Year (last) is selected, the highlight pill must sit flush to that end of the outer capsule, with a matching end radius. No gutter/padding gap at the selected end. Middle items stay visually even.
- Map Locate-me must be the hamburger's exact mirror: same size, same bottom offset, same edge inset (right inset equals the hamburger's left inset), honoring safe areas. Reuse t49u shared glass components. Follow the design on OSM attribution so the mirror is preserved without a collision.
- The design's audit: the user screenshots are Android; Android and iOS have both bugs; web is unaffected for t51u. Fix every client the design says is affected so they stay unified. Do not "fix" web period/Locate geometry if the design says it is already correct.

t52u — viewer filmstrip must not flicker when changing items:
- Root cause (design Part B): the strip is already a stable viewer-owned overlay, not a pager child. On every page change a new media-load generation is treated as "reload everything visible", which drops ready thumbnail URLs/images even on cache hits (web is a hard full-strip blank; Android/iOS have the generation/reload/placeholder issues the design names).
- The filmstrip stays mounted for the lifetime of the viewer session. It must not remount, blank, or flash placeholders when the current item changes.
- Only the selection moves, smoothly. Keep settle-to-center as specified; scrolling must not reset or flicker the whole strip.
- Thumbnails in the strip come from the existing media-unit / thumbnail cache on a hit, with no blank or placeholder flash for already-cached items. Follow the design's generation-semantics, warm-window, and same-version normal-thumbnail fallback rules.
- Fix web, Android, and iOS as the design specifies.

Do not regress t43u placeholder geometry, t44u cache-first preview, t47u full-viewport aspect-fit, t48u/t49u glass look, t50u square mobile tiles, zoom/pan, accessibility, safe areas, reduce-motion, or reduced transparency.

Add the tests the design asks for (t51u layout/flush/mirror assertions and t52u no-blank/stable-strip tests, including a screen recording or frame sequence if feasible).

## Screenshots and t52u evidence (you capture these)

Create both output directories (mkdir -p). /workspace may not exist on this host; if you cannot write /workspace, still write the Arch path /home/zyin/momento_refactor/period_locate/. If /workspace exists, write there too.

- /workspace/momento_shots/period_locate/
- /home/zyin/momento_refactor/period_locate/

Capture, as the design's screenshot/evidence plans require, at least:
- Period selector with Day selected and with Year selected, before and after, on every client you change (Android emulator; web if you capture it for comparison even if t51u web is unaffected).
- Map with hamburger + Locate-me, before and after, on every client you change.
- t52u: before/after evidence of a left/right swipe (or equivalent item change) in the viewer: a screen recording and/or a frame sequence, on every client you change. Name files clearly. If iOS cannot be captured on this Linux host, say so and still fix the iOS source.

Do not block the release if the emulator cannot be started, but try, and record what you captured vs what you could not.

## Independent verify (you run this)

Sequential, not parallel. Set TMPDIR, TEMP, and TMP to /home/zyin/dev/momento/build/tmp.

1. If you touched backend: in src/backend, cargo fmt --check, cargo clippy --release --all-targets, cargo test --release --all-targets.
2. Always: in src/frontend, pnpm lint, pnpm exec tsc -b --pretty false, pnpm test, pnpm build.
3. Always: from the repo root, ./build_android_client.sh verify only (no other Android entrypoint).
Fix any failures yourself, then re-run the failed step. Do not bump 1.0.23 until verify is green.

## Release pipeline (you run this after verify is green)

1. Bump only src/android/version.txt to 1.0.23 (Android changes in this work).
2. Move any existing 1.0.22 apk/aab out of /home/zyin/dev/momento/dist/android/ into /home/zyin/momento_refactor/dist-android-1.0.22/ so official release sees exactly one APK. dist/android may be empty before the signed build.
3. Commit all relevant sources, tests, docs/period_locate_design.md, version 1.0.23. Message should describe the flush period highlight, mirrored Locate-me, and the stable (non-flickering) viewer filmstrip. Then git push origin main. Record the full commit SHA.
4. BEFORE building or loading a new image, tag the rollback first, locally and on NAS:
     docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-1063878
     ssh nas 'docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-1063878'
   Current latest must be f5eeea83bbdf (image 20261201-1063878). Confirm both tags point at that ID. No DB backup.
5. Build the signed APK and API image only. Recreate the API-only wrapper from /home/zyin/dev/momento/build_docker.sh:
     WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
     sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
         -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
         /home/zyin/dev/momento/build_docker.sh > "$WRAP"
     chmod +x "$WRAP"
   From the repo, with TMPDIR/TEMP/TMP under /home/zyin/dev/momento/build/tmp:
     TAG=20261201-<shortsha> bash "$WRAP" /home/zyin/signs/momento-client-signing
   Use the short SHA of the commit you just made (7 hex chars). BUILD_LLM must be false. Do not rebuild momento-llm unless you changed src/backend_llm (you should not). Never print keystore passwords or signing keys.
6. Confirm dist/android has exactly one APK, record ls -l, sha256sum, and aapt versionName/versionCode (aapt may be at /home/zyin/.local/share/receipt-master-android/build-tools/36.0.0/aapt). Expect 1.0.23 / 1000023.
7. Deploy:
     docker save zhuoyin/momento:20261201-<shortsha> zhuoyin/momento:latest | ssh nas docker load
     ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
   Do not pass --remove-orphans. Wait until logs show "Starting Momento API on 0.0.0.0:8000". On NAS docker inspect, do not use {{.State.RestartCount}}. Use a safe inspect format (Status, Running, Image, ImageID, Started, Exit).
8. Health checks:
     curl https://photos.zhuoyin.info/ and /login and /momento-android.apk
     Download the served APK and confirm sha256 and aapt versionName 1.0.23 match the local signed APK.
   If a health-check command would use rm -rf / mktemp-and-trap-rm, use a safer path (a prior Auto-review blocks rm -f style cleanup).
9. Confirm GitHub Actions "Dependency security" (.github/workflows/security.yml) is green for your commit. If gh is unauthenticated, use another available method or write the run URL and say it still needs confirmation. If it fails, fix the audit issue, commit/push, and wait again.

## Report

Write /home/zyin/momento_refactor/IMPLEMENTATION_T51U.md covering t51u and t52u:
- What you changed, per client, for each ticket
- Commit SHA and message
- Tests run and results
- APK path, bytes, sha256, versionName, versionCode
- Rollback tag confirmation (name + image ID local and NAS)
- Deploy tag, image ID, container status, health results, served APK hash
- Dependency security run result/URL
- Screenshot and t52u evidence paths (what was captured, what could not)
- Caveats (including iOS unexecuted on Linux)
- Any deviation from the design

If a step fails, fix it and continue until the release is complete or a step is blocked by something you cannot resolve (in that case leave a precise blocker in the report and do not leave the tree half-committed).
