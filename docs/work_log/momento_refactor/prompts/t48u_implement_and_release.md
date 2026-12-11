You will implement t48u, t49u and t50u together, then carry the change through independent verify, Android 1.0.22 signed APK, rollback tagging, NAS deploy, commit, push, Dependency security, and comparison screenshots. Do the work yourself. Do not start a second Codex process. Do not print signing keys, passwords, or secrets. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Keep git stash@{0} untouched. Do not bump the backend version.txt. Do not use --remove-orphans. Do not invent a new OS thread pool that violates docs/architecture/execution.md.

Repo: /home/zyin/dev/momento
Start HEAD (must be this until you commit the fix): 270275f424675bb880052c36a07a4459959be936
The uncommitted design file docs/viewer_chrome_design.md is already in the working tree. Read it fully and implement it. Include that design doc in the commit.
Branch: main
Git identity if you commit: Zhuo Yin / zhuoyin@gmail.com

Reference screenshot: /home/zyin/momento_refactor/viewer_reference_ios_photos.png

## Design to implement

Follow /home/zyin/dev/momento/docs/viewer_chrome_design.md. Do not invent tokens. Summary of the agreed design:

t48u — viewer/media player chrome, all clients, unified with the iOS Photos reference:
- Remove the obvious bordered/panel background behind the bottom media slider/filmstrip; the strip floats over the media/black background.
- Restyle ALL viewer floating buttons/controls: dark translucent glass fill, white icons and text, title/date capsule, grouped capsule for middle actions, circular single buttons, no hard borders, shared tokens.
- Viewer is always dark (every app theme, every client). Use the documented dark glass over media.

t49u — app-wide floating buttons, not only the viewer:
- EVERY floating button on web, Android and iOS uses the same glass tokens and one shared floating-button component/token set per client. Migrate every usage the design lists (hamburger/sandwich, search, period selector, FABs, map Locate-me, floating back/close, selection-mode action bars, Empty Trash, album bars, and the other listed overlays).
- Named size variants only (regular/large/compact as in the doc). No ad-hoc colors.
- Delete/trash icons stay white on the glass (red stays in dialogs/menus).
- Do not restyle non-floating chrome excluded by the doc (page headers, drawer/sidebar, dialogs, sheets, menus, in-page buttons, selection checkmarks, tile badges, face-rejection panels, system map controls).
- Follow the doc on Locate-me becoming an icon button, and on removing the extra iOS system locate control.

t50u / AL-12 — mobile media grid tiles:
- Android and iOS: every media grid tile is square-cornered again (corner radius 0). This is a regression from commit 5ad39f5 (`momentoTileRadius = 6.dp` on SelectableMediaThumbnail). Apply it to every grid the design lists (timeline, albums, faces/places detail, trash, and any other media tile grid that shares that component). Selected-tile borders must also be square. Delete the 6 dp token.
- iOS: only Trash tiles currently use a rounded collection card; make those square. Other iOS grids are already square.
- Do not change the grid gap (the same commit widened 1 dp to 2 dp; the design only fixes corners).
- Do not change web tile radius (web tiles were already rounded; not a mobile regression).
- Do not reintroduce rounding on mobile media grids as part of the glass-button work.
- Duplicate comparison cards stay rounded, as the design says they are cards with file details.

Do not regress t43u placeholder geometry, t44u cache-first preview, t47u full-viewport aspect-fit, zoom/pan, accessibility labels, safe areas, reduce-motion, or reduced transparency.

Add the tests the design asks for (theme invariance, no outline/shadow on glass, tile-corner pixel/radius assertions where feasible).

## Screenshots (you capture these)

Create both output directories (mkdir -p). /workspace may not exist on this host; if you cannot write /workspace, still write the Arch path and also copy into /home/zyin/momento_refactor/viewer_chrome/. If /workspace exists, write there too.

- /workspace/momento_shots/viewer_chrome/
- /home/zyin/momento_refactor/viewer_chrome/

Capture, as the design's screenshot plan requires, at least:
- Web viewer, light app theme and dark app theme, mobile width and desktop width (viewer itself stays dark).
- Android emulator viewer.
- Hamburger/sandwich, a FAB or selection bar, and map Locate-me, light and dark, web mobile + desktop and Android emulator.
- At least one Android timeline/grid shot showing square-cornered tiles (and web grid only if useful for comparison).

Name files clearly. Do not block the release if the emulator cannot be started, but try, and record what you captured vs what you could not.

## Independent verify (you run this)

Sequential, not parallel. Set TMPDIR, TEMP, and TMP to /home/zyin/dev/momento/build/tmp.

1. If you touched backend: in src/backend, cargo fmt --check, cargo clippy --release --all-targets, cargo test --release --all-targets.
2. Always: in src/frontend, pnpm lint, pnpm exec tsc -b --pretty false, pnpm test, pnpm build.
3. Always: from the repo root, ./build_android_client.sh verify only (no other Android entrypoint).
Fix any failures yourself, then re-run the failed step. Do not bump 1.0.22 until verify is green.

## Release pipeline (you run this after verify is green)

1. Bump only src/android/version.txt to 1.0.22.
2. Move any existing 1.0.21 apk/aab out of /home/zyin/dev/momento/dist/android/ into /home/zyin/momento_refactor/dist-android-1.0.21/ so official release sees exactly one APK. dist/android may be empty before the signed build.
3. Commit all relevant sources, tests, docs/viewer_chrome_design.md, version 1.0.22. Message should describe the unified glass floating chrome, borderless filmstrip, and square mobile media tiles. Then git push origin main. Record the full commit SHA.
4. BEFORE building or loading a new image, tag the rollback first, locally and on NAS:
     docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-270275f
     ssh nas 'docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-270275f'
   Current latest must be 67111b280729 (image 20261201-270275f). Confirm both tags point at that ID. No DB backup.
5. Build the signed APK and API image only. Recreate the API-only wrapper from /home/zyin/dev/momento/build_docker.sh:
     WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
     sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
         -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
         /home/zyin/dev/momento/build_docker.sh > "$WRAP"
     chmod +x "$WRAP"
   From the repo, with TMPDIR/TEMP/TMP under /home/zyin/dev/momento/build/tmp:
     TAG=20261201-<shortsha> bash "$WRAP" /home/zyin/signs/momento-client-signing
   Use the short SHA of the commit you just made (7 hex chars). BUILD_LLM must be false. Do not rebuild momento-llm unless you changed src/backend_llm (you should not). Never print keystore passwords or signing keys.
6. Confirm dist/android has exactly one APK, record ls -l, sha256sum, and aapt versionName/versionCode (aapt may be at /home/zyin/.local/share/receipt-master-android/build-tools/36.0.0/aapt). Expect 1.0.22 / 1000022.
7. Deploy:
     docker save zhuoyin/momento:20261201-<shortsha> zhuoyin/momento:latest | ssh nas docker load
     ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
   Do not pass --remove-orphans. Wait until logs show "Starting Momento API on 0.0.0.0:8000". On NAS docker inspect, do not use {{.State.RestartCount}}. Use a safe inspect format (Status, Running, Image, ImageID, Started, Exit).
8. Health checks:
     curl https://photos.zhuoyin.info/ and /login and /momento-android.apk
     Download the served APK and confirm sha256 and aapt versionName 1.0.22 match the local signed APK.
9. Confirm GitHub Actions "Dependency security" (.github/workflows/security.yml) is green for your commit. If gh is unauthenticated, use another available method or write the run URL and say it still needs confirmation. If it fails, fix the audit issue, commit/push, and wait again.

## Report

Write /home/zyin/momento_refactor/IMPLEMENTATION_T48U.md covering t48u, t49u and t50u:
- What you changed, per client
- Commit SHA and message
- Tests run and results
- APK path, bytes, sha256, versionName, versionCode
- Rollback tag confirmation (name + image ID local and NAS)
- Deploy tag, image ID, container status, health results, served APK hash
- Dependency security run result/URL
- Screenshot paths (what was captured, what could not)
- Caveats (including iOS unexecuted on Linux)
- Any deviation from the design

If a step fails, fix it and continue until the release is complete or a step is blocked by something you cannot resolve (in that case leave a precise blocker in the report and do not leave the tree half-committed).
