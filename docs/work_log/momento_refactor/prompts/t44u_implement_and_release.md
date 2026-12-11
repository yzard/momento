You will implement bug t44u and carry the change all the way through independent verify, Android 1.0.20 signed APK, rollback tagging, NAS deploy, commit, push, and a Dependency security check. Do the work yourself. Do not start a second Codex process. Do not print signing keys, passwords, or secrets. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Keep git stash@{0} untouched. Do not bump the backend version. Do not use --remove-orphans. Do not invent a new OS thread pool that violates docs/architecture/execution.md.

Repo: /home/zyin/dev/momento
Start HEAD (must be this until you commit the fix): 12cb1221f859b62d22b55d033babe96b01200441
Branch: main
Git identity if you commit: Zhuo Yin / zhuoyin@gmail.com

## Investigation conclusions to implement

Three independent investigations already ran (do not re-investigate from scratch; read them and implement the agreed fix):

- /home/zyin/momento_refactor/INVESTIGATION_T44U_reviewer.md
- /home/zyin/momento_refactor/INVESTIGATION_T44U_CODEX.md
- /home/zyin/momento_refactor/INVESTIGATION_T44U_GEMINI.md

They agree on the following. Implement all of it on Android, web, and iOS.

1. Presentation race (all three clients, primary user-visible bug): the viewer is thumbnail-first. On open or swipe-back it mounts with empty state, starts thumbnail and preview lookups in parallel, usually paints the blurry thumbnail, then shows the preview (Android/iOS also run a 150 ms crossfade from the 1.0.19 fix). This happens even on a perfect persistent cache hit with zero preview network. The viewer must check the cache for the preview FIRST. On a hit, display the preview immediately with no thumbnail placeholder, no crossfade, and zero network. Use a synchronous memory-cache check plus a fast disk/IDB lookup before deciding to show the placeholder (hold empty / a few frames until the cache answers). Only a confirmed miss may show the thumbnail and the existing miss crossfade.

2. Android persistence gap: MediaCacheInterceptor tee calls editor.complete() only when read returns -1, and close() always abort()s. If the decoder consumes the exact declared length and closes without an EOF read, a fully received preview is discarded. Fix: for a known-length body, complete when all declared bytes have been written, including on close at that boundary. Unknown-length still requires observed EOF. Partial responses still abort. Once bytes are fully received, the write must survive navigation/cancel. Neighbor prefetches must persist with the same rule.

3. Android has no decoded preview memory cache (neighbors LRU stores priorities 1 and 3 only; Coil memory/disk caches are disabled). Add a small, byte-bounded decoded-preview memory cache so a warm reopen can display the preview synchronously. Touch disk recency off the first-frame path. Do not re-enable Coil caches as a substitute for the unit LRU.

4. Web and iOS have a cancellation window after the full body is received and before the unit is committed. Transfer ownership of a validated complete body to the cache writer and commit before treating cancellation as a reason to drop the bytes. UI delivery may still cancel immediately. iOS NSCache is only used for unversioned assets; add a bounded login-scoped decoded preview cache with synchronous lookup for versioned previews.

5. Keep the existing per-unit admission policy (budget/8, ~64 MiB at the default 512 MiB). Do not silently raise it. Unversioned or oversized previews remain memory/session-only as today. Do not change Caddy, schema, or backend version. Avoid redundant thumbnail or preview GETs on a warm versioned reopen; if a metadata/session request is still required, say so in the report rather than expanding scope unless it is cheap and safe.

## Tests to add

- Web: open-close-reopen a versioned viewer item shows the preview as the first photo, no placeholder, no preview/thumbnail asset request.
- Android JVM-testable layers: (a) presentation decision: after open-close-reopen, preview is shown directly with no placeholder and no request, including a disk-hit path that does not depend on a free network-queue slot; (b) interceptor/unit store: reading exactly the declared byte count then closing without another read persists the preview; a short body does not.
- iOS source tests for commit-before-cancel and cache-first presentation if feasible (cannot be executed on this Linux host).
- Preserve a true miss path: thumbnail may still appear while the preview downloads.

## Independent verify (you run this)

Sequential, not parallel (prior races deleted build/tmp mid-test). Set TMPDIR, TEMP, and TMP to /home/zyin/dev/momento/build/tmp.

1. If you touched backend: cargo fmt --check, cargo clippy --release --all-targets, cargo test --release --all-targets in src/backend.
2. Always: in src/frontend, pnpm lint, pnpm exec tsc -b --pretty false, pnpm test, pnpm build.
3. Always: from the repo root, ./build_android_client.sh verify only (no other Android entrypoint).
Fix any failures yourself, then re-run the failed step. Do not bump 1.0.20 until verify is green.

## Release pipeline (you run this after verify is green)

1. Bump only src/android/version.txt to 1.0.20.
2. Move any existing 1.0.19 apk/aab out of /home/zyin/dev/momento/dist/android/ into /home/zyin/momento_refactor/dist-android-1.0.19/ so official release sees exactly one APK. dist/android may be empty before the signed build.
3. Commit all relevant sources, tests, version 1.0.20, and any doc updates. Message should describe the cache-first preview fix. Then git push origin main. Record the full commit SHA.
4. BEFORE building or loading a new image, tag the rollback first, locally and on NAS:
     docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-12cb122
     ssh nas 'docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-12cb122'
   Current latest must be 9d80fd71d153 (image 20261201-12cb122). Confirm both tags point at that ID. No DB backup.
5. Build the signed APK and API image only. Recreate the API-only wrapper from /home/zyin/dev/momento/build_docker.sh:
     WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
     sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
         -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
         /home/zyin/dev/momento/build_docker.sh > "$WRAP"
     chmod +x "$WRAP"
   From the repo, with TMPDIR/TEMP/TMP under /home/zyin/dev/momento/build/tmp:
     TAG=20261201-<shortsha> bash "$WRAP" /home/zyin/signs/momento-client-signing
   Use the short SHA of the commit you just made (7 hex chars, like 12cb122). BUILD_LLM must be false. Do not rebuild momento-llm unless you changed src/backend_llm (you should not). Never print keystore passwords or signing keys.
6. Confirm dist/android has exactly one APK, record ls -l, sha256sum, and aapt versionName/versionCode (aapt may be at /home/zyin/.local/share/receipt-master-android/build-tools/36.0.0/aapt). Expect 1.0.20 / 1000020.
7. Deploy:
     docker save zhuoyin/momento:20261201-<shortsha> zhuoyin/momento:latest | ssh nas docker load
     ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
   Do not pass --remove-orphans. Wait until logs show "Starting Momento API on 0.0.0.0:8000". On NAS docker inspect, do not use {{.State.RestartCount}} (that template key is missing and previously aborted a script after a successful start). Use a safe inspect format (Status, Running, Image, ImageID, Started, Exit).
8. Health checks:
     curl https://photos.zhuoyin.info/ and /login and /momento-android.apk
     Download the served APK and confirm sha256 and aapt versionName 1.0.20 match the local signed APK.
9. Confirm GitHub Actions "Dependency security" (.github/workflows/security.yml) is green for your commit. If gh is unauthenticated, try another available method or write the run URL and say it still needs confirmation. If it fails, fix the audit issue, commit/push, and wait again. Do not redeploy for a docs-only CI typo; do redeploy if you must rebuild the client or API.

## Report

Write /home/zyin/momento_refactor/IMPLEMENTATION_T44U.md covering:
- What you changed, per client
- Commit SHA and message
- Tests run and results
- APK path, bytes, sha256, versionName, versionCode
- Rollback tag confirmation (name + image ID local and NAS)
- Deploy tag, image ID, container status, health results, served APK hash
- Dependency security run result/URL
- Caveats (including iOS unexecuted on Linux)
- Any deviation from the investigations

If a step fails, fix it and continue until the release is complete or a step is blocked by something you cannot resolve (in that case leave a precise blocker in the report and do not leave the tree half-committed).
