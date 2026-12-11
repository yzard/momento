You will implement bug t47u and carry the change all the way through independent verify, Android 1.0.21 signed APK, rollback tagging, NAS deploy, commit, push, and a Dependency security check. Do the work yourself. Do not start a second Codex process. Do not print signing keys, passwords, or secrets. Do not edit Caddy. Do not touch /home/zyin/dev/momento-security-ci. Keep git stash@{0} untouched. Do not bump the backend version.txt. Do not use --remove-orphans. Do not invent a new OS thread pool that violates docs/architecture/execution.md.

Repo: /home/zyin/dev/momento
Start HEAD (must be this until you commit the fix): 7f3cc9caff2c5214d11b571e1022b03a023732fd
Branch: main
Git identity if you commit: Zhuo Yin / zhuoyin@gmail.com

## Investigation conclusions to implement

Three independent investigations already ran (do not re-investigate from scratch; read them and implement the agreed fix):

- /home/zyin/momento_refactor/INVESTIGATION_T47U_reviewer.md
- /home/zyin/momento_refactor/INVESTIGATION_T47U_CODEX.md
- /home/zyin/momento_refactor/INVESTIGATION_T47U_GEMINI.md
- Screenshot: /home/zyin/momento_refactor/viewer_small_bug.jpg

They agree:

1. Primary cause, all three clients, regression from 1.0.19 (t43u metadata-sized box), kept in 1.0.20: the backend stores unoriented EXIF/sensor width and height (no Orientation swap for 5–8). Preview/thumbnail JPEGs are generated with ImageMagick `-auto-orient` (or native client decode), so their pixels are already upright. Since 1.0.19, viewers size the display box from metadata `width/height` and then aspect-fit the upright preview inside that box. A phone portrait photo stored as landscape sensor data (e.g. 4000×3000 + Orientation 6) therefore gets a landscape box on a portrait screen; the upright portrait preview is fit-shrunk again. The result is about r² of the correct size, centered, with black margins on all four sides. All three tools measured the screenshot and matched this geometry to about 1 px.

2. The bug is mostly invisible in landscape, because both the correct and swapped boxes are height-limited.

3. Web also has a secondary case: when width/height are missing, the image can be capped at intrinsic CSS pixels and not scale up.

4. Zoom/pan and the t44u cache-first path are not the root cause, but must keep working. Placeholder and preview must share the same correctly fitted box. Do not re-apply EXIF rotation to an already-oriented preview JPEG.

Intended fix (implement this):

- The viewer image is aspect-fit to the full available viewport, at maximum size with preserved ratio, on Android, web, and iOS, for both portrait and landscape, with EXIF orientation honored in the display size.
- Clients must not lock the box to unoriented metadata once a better display aspect is available. Prefer the decoded preview's upright size (Android bitmap, web naturalWidth/naturalHeight, iOS UIImage.size). For older library rows that still have unoriented metadata, the client fix must work immediately without a required reprocess. A square cropped thumbnail must not be used as the aspect source.
- The placeholder and preview share that full-viewport aspect-fit box. Formula: for upright Iw×Ih and viewport Vw×Vh, s = min(Vw/Iw, Vh/Ih), including s > 1 for small images. The rectangle is Iw*s × Ih*s, centered.
- Zoom/pan still works from that correctly fitted base and recomputes on rotation or panel changes.
- If you also fix backend metadata to store display (oriented) dimensions for new imports, do it without a schema change and without breaking existing consumers of raw dimensions. Existing rows will stay wrong until reprocessed, so the client fix is mandatory either way. Do not bump backend version.txt. Do not add a destructive data migration unless it is clearly safe and documented; prefer not to require one.
- Add tests asserting the fitted size equals the viewport-constrained size, including a portrait image with landscape metadata (or Orientation 6) on a portrait viewport, and a landscape image on a portrait viewport. Cover Android JVM-testable layers and web. iOS source tests if feasible (cannot execute on this Linux host). Preserve t43u/t44u behavior: no leftover placeholder peeking, cache-first display still works.

## Independent verify (you run this)

Sequential, not parallel. Set TMPDIR, TEMP, and TMP to /home/zyin/dev/momento/build/tmp.

1. If you touched backend: in src/backend, cargo fmt --check, cargo clippy --release --all-targets, cargo test --release --all-targets.
2. Always: in src/frontend, pnpm lint, pnpm exec tsc -b --pretty false, pnpm test, pnpm build.
3. Always: from the repo root, ./build_android_client.sh verify only (no other Android entrypoint).
Fix any failures yourself, then re-run the failed step. Do not bump 1.0.21 until verify is green.

## Release pipeline (you run this after verify is green)

1. Bump only src/android/version.txt to 1.0.21.
2. Move any existing 1.0.20 apk/aab out of /home/zyin/dev/momento/dist/android/ into /home/zyin/momento_refactor/dist-android-1.0.20/ so official release sees exactly one APK. dist/android may be empty before the signed build.
3. Commit all relevant sources, tests, version 1.0.21, and any doc updates. Message should describe the viewer aspect-fit / oriented-dimension fix. Then git push origin main. Record the full commit SHA.
4. BEFORE building or loading a new image, tag the rollback first, locally and on NAS:
     docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-7f3cc9c
     ssh nas 'docker tag zhuoyin/momento:latest zhuoyin/momento:rollback-20261201-7f3cc9c'
   Current latest must be 14a94d09694d (image 20261201-7f3cc9c). Confirm both tags point at that ID. No DB backup.
5. Build the signed APK and API image only. Recreate the API-only wrapper from /home/zyin/dev/momento/build_docker.sh:
     WRAP=/home/zyin/momento_refactor/build_docker_api_only.sh
     sed -e 's|^ROOT_DIR=.*|ROOT_DIR=/home/zyin/dev/momento|' \
         -e 's/^BUILD_LLM=true$/BUILD_LLM=false/' \
         /home/zyin/dev/momento/build_docker.sh > "$WRAP"
     chmod +x "$WRAP"
   From the repo, with TMPDIR/TEMP/TMP under /home/zyin/dev/momento/build/tmp:
     TAG=20261201-<shortsha> bash "$WRAP" /home/zyin/signs/momento-client-signing
   Use the short SHA of the commit you just made (7 hex chars). BUILD_LLM must be false. Do not rebuild momento-llm unless you changed src/backend_llm (you should not). Never print keystore passwords or signing keys.
6. Confirm dist/android has exactly one APK, record ls -l, sha256sum, and aapt versionName/versionCode (aapt may be at /home/zyin/.local/share/receipt-master-android/build-tools/36.0.0/aapt). Expect 1.0.21 / 1000021.
7. Deploy:
     docker save zhuoyin/momento:20261201-<shortsha> zhuoyin/momento:latest | ssh nas docker load
     ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
   Do not pass --remove-orphans. Wait until logs show "Starting Momento API on 0.0.0.0:8000". On NAS docker inspect, do not use {{.State.RestartCount}} (that template key is missing and previously aborted a script after a successful start). Use a safe inspect format (Status, Running, Image, ImageID, Started, Exit).
8. Health checks:
     curl https://photos.zhuoyin.info/ and /login and /momento-android.apk
     Download the served APK and confirm sha256 and aapt versionName 1.0.21 match the local signed APK.
9. Confirm GitHub Actions "Dependency security" (.github/workflows/security.yml) is green for your commit. If gh is unauthenticated, use another available method or write the run URL and say it still needs confirmation. If it fails, fix the audit issue, commit/push, and wait again. Do not redeploy for a docs-only CI typo; do redeploy if you must rebuild the client or API.

## Report

Write /home/zyin/momento_refactor/IMPLEMENTATION_T47U.md covering:
- What you changed, per client (and backend if any)
- Commit SHA and message
- Tests run and results
- APK path, bytes, sha256, versionName, versionCode
- Rollback tag confirmation (name + image ID local and NAS)
- Deploy tag, image ID, container status, health results, served APK hash
- Dependency security run result/URL
- Caveats (including iOS unexecuted on Linux, and whether existing library rows need reprocess)
- Any deviation from the investigations

If a step fails, fix it and continue until the release is complete or a step is blocked by something you cannot resolve (in that case leave a precise blocker in the report and do not leave the tree half-committed).
