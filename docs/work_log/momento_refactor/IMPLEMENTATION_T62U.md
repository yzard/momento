# T62U viewer release

## Viewer behavior

The main photo now has three states. A decoded preview appears immediately. A centered indicator appears on black during a load. A failed load shows an error. The filmstrip and video posters still use thumbnails.

The previous viewer requested a thumbnail on a local miss. The mobile clients could crossfade from that thumbnail. Android also rebuilt the photo state on focus changes. Its 32 MiB decoded cache could evict the focused preview.

On this emulator, the baseline decoded the 4032 × 3024 fixture at 2400 × 1800. One bitmap occupied 17,280,000 bytes. Loading both neighbors evicted the focused bitmap and reproduced the gray flash on reopen.

- Android now limits the long edge to 4096 pixels and allows hardware bitmaps. The 160 MiB cache pins the focused preview. Concurrent disk readers share one decode. The last reader cancels an unfinished decode.
- Android keeps the focused viewer session across Activity recreation. The application context owns the retained decode. The restored focus plan keeps its server generation. Leaving the viewer releases the pin.
- iOS now uses the same decode limit, memory budget, and focused pin. The page displays the decoded preview with its upright aspect ratio and no fade.
- Web now requests only the preview for the main photo. It keeps the loader visible during a cache-miss decode and uses the decoded aspect ratio. Video posters and the filmstrip keep their existing paths.

## Verification and evidence

| Check | Result |
| --- | --- |
| Web | Lint passed with one existing Fast Refresh warning in GlassSurface.tsx. TypeScript, all 375 tests across 94 files, and the production build passed. |
| Android Docker verification | Compilation, all 307 JVM tests and lint passed. |
| Android 15 Docker emulator | All 93 instrumented tests passed with zero skips. Coverage includes failure, focus changes, cache hits, cold loads, cached recreation, and in-flight recreation. Existing filmstrip and chrome tests passed. |
| Swift | Swift 6.2 parsed all four changed source and test files on Linux. No iOS build or runtime tests ran. |
| Rust | No backend source, schema, or version changed. The conditional Rust checks did not apply. |

The release decoded the fixture at 4032 × 3024 into a 48,771,072-byte hardware bitmap. On cached reopen and recreation, all six sampled frames showed the preview. On a cold load, the viewer showed the black loader and then the blue preview. No normal-thumbnail request occurred. During download, recreation kept the same generation and used one preview request.

The baseline reopen showed gray in frames 0 through 2 after both neighbors loaded. The baseline miss showed the red thumbnail. Baseline recreation also showed blue in all six samples. The recreation test used ActivityScenario.recreate() and a landscape viewport. It did not reproduce a baseline rotation flash. No real-device installation or physical rotation test ran.

Evidence is under /home/zyin/momento_refactor/t62u/. The before/ and after/ directories contain the cached_open_frame0–5, rotate_frame0–5, miss_pending and miss_preview PNGs. The filenames include the before_ or after_ prefix. The side-by-side comparison is t62u/viewer_compare.png. The evidence README describes the fixtures. The final logs are t62u/android-verify-release.log, t62u/after/android-emulator-release.log and t62u/frontend-tests.log.

## Git and build

Commit 9f1c90773ae8e92ebed6ab07016aa1c678d34d3a reached origin/main with the message “Show full-resolution viewer previews without a thumbnail flash”. The commit includes the supplied design and Android version 1.0.25. The previous signed APK and AAB moved to /home/zyin/momento_refactor/dist-android-1.0.24/.

GitHub Actions run 47228406137 passed Dependency security for the release commit in 3m 11s. The frontend audit passed first. The unauthenticated API reached its rate limit during the Rust audit. The GitHub run page confirmed the final result. See [Dependency security](https://github.com/yzard/momento/actions/runs/47228406137).

The API-only wrapper built the signed Android release and API image. Both hosts held the rollback tag at 7a2bfb02fde03a6c711d4a53cd861c58fbef8cdaa2fe336c0481e49ac31fdc14 before the build. The backend version remains 1.0.0.

| Release artifact | Value |
| --- | --- |
| Local APK | /home/zyin/dev/momento/dist/android/momento-client-android-1.0.25.apk |
| APK count in dist/android | 1 |
| APK size | 16,923,276 bytes |
| APK SHA-256 | b992811407a2daed80eae2a87665af58fe667dae598e68f9e422b1c9fe4ecadc |
| APK package | io.github.yzard.momento |
| APK versionName and versionCode | 1.0.25 and 1000025 |
| Signed AAB | dist/android/momento-client-android-1.0.25.aab, 16,337,310 bytes |
| API tags | zhuoyin/momento:20261203-9f1c907 and zhuoyin/momento:latest |
| Image ID | sha256:e47452e6ae7b6037458dbf3a779f239edf3bddca6cd16f420446108e2ddf609f |
| Docker Hub manifest digest for both tags | sha256:1639f7d96480edf0ab5048a98b7e149ea65e9d3775d6aac3d059bb7d7bd8a582 |

## NAS deployment and health

The API deployment began December 3, 2026 at 18:42:10 EST. The replacement container started at 18:42:23 EST. Its log recorded “Starting Momento API on 0.0.0.0:8000”. The final inspection showed status running, Running true, the release image ID, and exit code 0.

| Public check | Result |
| --- | --- |
| GET / and /login with Accept text/html | Both returned 200 and HTML. |
| Public Android APK | Returned 200. Its size, SHA-256, package name, versionName and versionCode matched the signed local file. |
| Unauthenticated POST /api/v1/timeline/list and /api/v1/media/get-batch | Both returned 401 with an application/json body and a detail field. |
| Container logs | Zero ERROR, DatabaseTimeout, or database_timeout matches through the end of sampling. |

The process PID was 1406268. The first SQLite worker TID was 1406376. Momento starts the writer before the readers. The NAS reports 100 CPU ticks per second.

The first series began at 18:43:00 EST. The writer accumulated 280 CPU ticks across that series, all during its early portion. Docker reported up to 55.69% container CPU during startup. The raw observations remain in t62u/writer-cpu.csv.

The settled series ran from 18:44:09 to 18:47:09 EST. All 91 samples, two seconds apart, showed 411 user ticks and 45 system ticks. The writer used 0.00 CPU seconds. All seven Docker samples reported 0.00% CPU. The raw records are in t62u/writer-settled.csv.

## Image retention and completion

Docker Hub inspection confirmed both release tags share the manifest digest above. The historical tags 20261203-cc91e02, 20261203-8114e9f, 20261201-adef50c and 1.0.0 remained available. Their digests are in t62u/hub-digests.txt.

| Host | Final zhuoyin/momento tag | Image ID | Docker size |
| --- | --- | --- | --- |
| Arch | 20261203-9f1c907 | e47452e6ae7b | 302 MB |
| Arch | latest | e47452e6ae7b | 302 MB |
| NAS | latest | e47452e6ae7b | 302 MB |

Cleanup removed only the requested local API tags and the retired NAS image. The new NAS API remains running. The test emulators, release builders, CI watcher, and sampling commands exited. The baseline worktree was removed. No rollback was needed.
