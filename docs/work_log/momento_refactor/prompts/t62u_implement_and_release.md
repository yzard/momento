You will implement the viewer full-resolution loading design, verify it, capture evidence, and release it (Android 1.0.25 + API image; iOS source only; web is included because it still flashes a blurry thumbnail on a cache miss). Do the work yourself. Do not start a second Codex or any reviewer process. Never print signing keys, keystore passwords, registry credentials, or other secrets. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Keep git stash@{0} untouched. Do not bump the backend version. Do not use --remove-orphans. Do not run docker system/image prune. Never delete any Docker Hub tag. Do not delete the NAS files /data/docker/data/momento/database.before-faces-20260910.sqlite or database.before-faces-layout-fix-20260910.sqlite. Do not write to the production DB. Do not send the user any download link.

Repo: /home/zyin/dev/momento, branch main, start HEAD cc91e0230542a53e49eb7221a43133153bf27d07 (must be HEAD until you commit). Git identity if needed: Zhuo Yin / zhuoyin@gmail.com. Android currently shipping 1.0.24 (versionCode 1000024). Currently deployed API image: zhuoyin/momento:latest = 20261203-cc91e02 = 7a2bfb02fde0 (Hub digest sha256:0077b9101be1e4cbc8492caea32758d8dff959e67e135d4802980b1e9ccea155).

User request (verbatim): "我发现在mobile client查看器里看大图的时候，即使我们已经有cache了，还是先显示模糊的图，然后显示大图，而且换了orient也会这样，这部分的代码应该很简单，第一我们应该不现实粗糙的模糊图，直接显示居中的loading 图标，等收到大图或者有cache的大图就立刻显示"

## Design
Implement /home/zyin/dev/momento/docs/viewer_fullres_loading_design.md exactly (it is uncommitted; include it in the commit). Do not invent a different architecture. Implement §3.1 Android, §3.2 iOS, and §3.3 Web (include web: it still shows the blurry thumbnail on a cache miss, and the contract is never to paint the rough placeholder in the viewer). Follow every "must not regress" item (t47u upright aspect-fit geometry exactly, filmstrip thumbs may stay, grid tiles unchanged, glass chrome, square tiles, date capsule, etc.).

The 4096 long-edge viewer decode cap, 160 MiB preview memory budget, and focused-preview pin are part of the design (they are what make cache-hit / rotation paint the large image on the first frame, and they avoid the 100 MB canvas crash). Implement them as written. Do not add a Retry button (out of scope). Failed loads show the design's error state, not a thumbnail.

Add the tests the design asks for (§4), including cache-hit open, cache-miss (loader then large image, never a blurry placeholder), and orientation/config-change with a cached large image.

## Evidence (you capture)
mkdir -p /home/zyin/momento_refactor/t62u/before /home/zyin/momento_refactor/t62u/after. Follow §5. At least:
- before/after frames of opening a cached large image
- before/after of orientation/recreate with a cached large image
- before/after of a cache-miss sequence (after: loader on black, then preview; never a thumbnail)
- a clearly named side-by-side comparison PNG, e.g. t62u/viewer_compare.png
iOS is source-only; say so. Do not block the release if the emulator cannot start; record what you captured.

## Independent verify (sequential; TMPDIR/TEMP/TMP=/home/zyin/dev/momento/build/tmp)
1. If backend touched: cargo fmt --check, cargo clippy --release --all-targets, cargo test --release --all-targets in src/backend.
2. src/frontend: pnpm lint, pnpm exec tsc -b --pretty false, pnpm test, pnpm build.
3. Repo root: ./build_android_client.sh verify (the only Android entrypoint). Fix failures and re-run. If the design's instrumented tests require ./build_android_client.sh instrumented-test, run that too when the emulator is available.

## Release (after verify is green; Android changes, so ship 1.0.25)
1. Bump only src/android/version.txt to 1.0.25. Move the existing 1.0.24 apk/aab from dist/android/ to /home/zyin/momento_refactor/dist-android-1.0.24/ so the build sees exactly one APK.
2. Commit everything relevant (sources, tests, design doc, version) with a clear message; git push origin main; record full SHA. Confirm GitHub Actions "Dependency security" is green for the commit (gh run list/view; if it fails, fix, commit, push, and wait again).
3. BEFORE building/loading: tag rollback locally and on NAS: `docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261203-cc91e02` and `ssh nas 'docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261203-cc91e02'`; confirm both = 7a2bfb02fde0.
4. Build API image + signed APK with the API-only wrapper:
   WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh; sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' /home/zyin/dev/momento/build_docker.sh > "$WRAP"; chmod +x "$WRAP"
   TAG=20261203-<shortsha> bash "$WRAP" /home/zyin/signs/momento-client-signing
   Confirm dist/android has exactly one APK; record ls -l, sha256sum, aapt versionName/versionCode (aapt at /home/zyin/.local/share/receipt-master-android/build-tools/36.0.0/aapt). Expect 1.0.25 / 1000025.
5. Deploy: `docker save zhuoyin/momento:20261203-<shortsha> zhuoyin/momento:latest | ssh nas docker load`; `ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'`. Record deploy time in America/New_York. Wait for "Starting Momento API on 0.0.0.0:8000". Safe inspect formats only (Status, Running, Image, Started, Exit; not RestartCount).
6. Health: https://photos.zhuoyin.info/ and /login 200 (Accept text/html); download /momento-android.apk and confirm sha256 + aapt 1.0.25 match the local signed APK; unauthenticated API POSTs return 401 JSON; logs: no ERROR, no DatabaseTimeout. Then sample the momento-sqlite-writer thread (find the momento-api host pid and the first momento-sqlite- thread, /proc/<pid>/task/<tid>/stat every 2s for 3 minutes after startup settles) and docker stats: it must be idle (no CPU regression). If unhealthy, roll back to rollback-20261203-cc91e02 and report.
7. Image policy: push zhuoyin/momento:20261203-<shortsha> and :latest to Docker Hub; verify with docker buildx imagetools inspect (same digest) and that 20261203-cc91e02, 20261203-8114e9f, 20261201-adef50c, 1.0.0 remain. After healthy verify + push: NAS keeps ONLY zhuoyin/momento:latest (remove rollback tag, dated tag, and old image 7a2bfb02fde0 via specific rmi only); Arch keeps only latest + the new dated tag (remove 20261203-cc91e02 and rollback tags after Hub has them). Leave momento-llm-service and other images alone. Report final docker images on both hosts.

## Report
Write /home/zyin/momento_refactor/IMPLEMENTATION_T62U.md: cause of the flash, what changed per client, tests and results, screenshot paths, commit SHA+message, CI run, image tag/ID/Hub digest, APK path/bytes/sha256/versionName/versionCode, deploy time ET, health, writer CPU samples, final image lists, anything not done (especially iOS / real-device install). Leave no background processes (local or NAS). Then stop.
