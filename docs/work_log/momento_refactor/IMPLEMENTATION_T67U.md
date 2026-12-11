# Momento full-resolution JPEG preview release

The NAS started the new API container on December 3, 2026 at 21:37:45 EST. It serves the updated web client and Android 1.0.26. Both Docker Hub release tags were published after the 30-minute production observation.

## Server and clients

- Image imports now publish an upright, quality-90 JPEG. The encoder selects the first frame, flattens transparency onto white, and strips metadata. It uses baseline 4:2:0 encoding. It checks the output width and height against the source and accepts an orientation swap.
- A preview request with active or queued image work returns HTTP 409 with `preview_not_ready`, `Retry-After: 2`, and `Cache-Control: no-store`. A completed image missing its preview can requeue on demand when fewer than eight metadata jobs are active. Terminal image failures return HTTP 404. Download Original still serves the immutable source.
- The backfill starts after 60 seconds. Once per second, a scheduler-owned maintenance step can queue enough completed images to fill the configured window. The default is two active metadata jobs. Zero pauses admission. The driver resumes from durable job and preview state after a restart. Metadata cleanup takes precedence.
- An operator can edit the backfill limit while the API runs. The configuration manager checks the file through the file executor and validates edits through the CPU executor. Deployment used the existing NAS configuration. The application supplied its default limit.
- Web, Android, and iOS retain the loader for the focused photo and poll for retained neighbors. They honor a retry delay of 1 to 10 seconds and cancel polling on navigation. Tile upgrades keep their thumbnail. Animated GIF hover on web was removed. Video hover, compatible video ranges, the thumbnail policy, focused image retention, and the existing mobile 4096-pixel decode limit were preserved.
- The API schema and backend version are unchanged. Existing AI results and canonical AI input files are preserved. Converted legacy images receive a new artifact version, so cached passthrough bytes expire.

## File size and lag

The design measured Nikon D810 JPEGs at the same 36.2-megapixel resolution. The largest used quality 99 and 4:4:4 sampling. Large compressed streams increased transfer time and JPEG decoding work. The 41.8 MB example exceeded the 32 MiB per-item allowance at the 256 MiB Android cache setting.

In the design benchmark, that file fell to 16.0 MB at full resolution. Half-scale decoding on the NAS fell from 0.47 to 0.22 seconds. Another file went from 30.1 to 10.3 MB and from 0.35 to 0.17 seconds. These are server-side measurements. No phone latency benchmark was run for this release. Re-encoding a small input can increase its byte size.

## Verification

| Component | Result |
|---|---|
| Backend | Release formatting check and Clippy passed. The final full run passed 74 library tests and 649 integration tests. Clippy reported warnings. |
| Conversion | Production generation tests exercised rotated EXIF JPEG, transparent PNG, animated and offset GIF, animated WebP, AVIF, BMP, and q99 4:4:4 JPEG. They checked JPEG format, frame count, quality, dimensions, profile removal, and relevant pixel values. |
| Backfill and API | Tests covered pending and terminal responses, missing published files, trash, authorization, on-demand cap, clean guard, batch order, paused and exhausted passes, recovery, AI preservation, query plan, and live configuration edits. |
| Web | ESLint passed with one existing Fast Refresh warning. TypeScript, 379 tests in 94 files, and the production build passed. Tests exercised ten pending replies, cancellation, the tile policy, hover behavior, and the loader-to-image transition. |
| Android | Docker verification passed compilation, all 311 JVM tests, and lint. The Android 15 Docker emulator passed all 94 instrumented tests. Three pending responses kept the loader visible until the blue image arrived. The test recorded zero thumbnail requests. |
| iOS | Swift 6.2 parsed the four changed source and test files. No Xcode build, simulator test, signing, or native device run was performed. |
| Physical devices | Android evidence came from the emulator. No physical device was used. |

The first Android JVM run exposed a missing test main dispatcher. The final run passed with a scoped dispatcher rule. Backend iterations corrected a single-worker fixture, an obsolete passthrough expectation, and the public detail for an unavailable preview. An intermediate fixture-cleanup assertion failed while two verification runs overlapped. The final full run passed.

Evidence is in `/home/zyin/momento_refactor/t67u/`. The emulator frames are `pending_409_loader.png` and `pending_409_image.png`.

## Release identity

| Item | Value |
|---|---|
| Commit on origin/main | `ec9cd8fd13ca4e3e47221c084d03e03dafc36002` |
| Dependency security | GitHub Actions run [47251938492](https://github.com/yzard/momento/actions/runs/47251938492), Rust and frontend audits passed |
| Dated tag | `zhuoyin/momento:20261203-ec9cd8f` |
| API image ID | `sha256:df7f319018961087344dacb3f6d590cc495f9d5fe023e72214d4f32444a5facf` |
| Android APK | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.26.apk` |
| APK bytes | 16,923,276 |
| APK SHA-256 | `c7572855b48981d91a8fecece90edf038fdfd40948f4a33ba8f648c85a7326fd` |
| APK package and version | `io.github.yzard.momento`, versionName 1.0.26, versionCode 1000026 |
| Previous Android files | 1.0.25 APK and AAB archived in `/home/zyin/momento_refactor/dist-android-1.0.25/` |

Compose recreation began at 21:37:33 EST. Both rollback tags referenced the original image ID `e47452e6ae7b` before the build. The deployment recreated only `momento-api`. The log recorded `Starting Momento API on 0.0.0.0:8000`.

The initial public health check received HTTP 200 and HTML for both `/` and `/login`. Unauthenticated POSTs to timeline/list and media/get-batch returned HTTP 401 with a JSON detail. The public APK matched the local SHA-256, byte count, package, and both version fields. Exactly one APK was present in `dist/android/`.

## Production backfill

The read-only baseline at 21:33:18 EST found 7,940 eligible images, 18,936 completed metadata jobs, and 2 failed jobs. No jobs were queued or processing. The container used 0.00% CPU. Its memory usage was 36.16MiB / 29.3GiB.

Each count uses the eligibility query in design section 4.4. A job leaves that count on requeue, before publication. The final published-file count below uses the original baseline IDs.

| Time (EST) | Eligible remaining | Queued | Processing | Failed | Container CPU |
|---|---:|---:|---:|---:|---:|
| 21:33:18 | 7,940 | 0 | 0 | 2 | 0.00% |
| 21:38:49 | 7,940 | 0 | 0 | 2 | 90.10% |
| 21:43:49 | 7,560 | 0 | 2 | 2 | 146.21% |
| 21:48:49 | 7,164 | 0 | 0 | 2 | 157.67% |
| 21:53:49 | 6,678 | 0 | 2 | 2 | 90.07% |
| 21:58:49 | 6,320 | 0 | 1 | 2 | 123.44% |
| 22:03:49 | 5,985 | 0 | 0 | 2 | 117.78% |
| 22:08:49 | 5,619 | 0 | 0 | 2 | 149.12% |

Across the 30-minute window, the eligible count fell from 7,940 to 5,619. This averages 77.4 items per minute. At that rate, the remaining work would take about 73 minutes, until approximately 23:21 EST. File mix and concurrent imports can change that estimate.

The read-only file check at 22:08:57 found 2,333 baseline candidates with a published preview path. The final metadata job counts were 18,936 completed, 2 failed.

The application emitted 23 progress messages through the final log check. The last message was `2026-12-04T03:08:28.272109Z INFO Preview backfill progress queued_total=2300 cursor=4422 window=2`. The two baseline failures were media IDs 14994 and 15915, both with unsupported decoder input. No new failed jobs appeared in the samples. The container logs recorded zero ERROR, DatabaseTimeout, metadata-processing failures, or backfill warnings.

The container CPU snapshots ranged from 15.80% to 157.67%, with a median of 118.29%. Docker reports 100% for one fully used core. The SQLite writer was PID 1464349, TID 1464487. Its average was 4.80% of one core, its 95th percentile was 7.50%, and its two-second peak was 20.00%. The longest continuous period at or above 95% was 0.0 seconds. The monitor recorded 900 intervals over 1800 seconds.

Disk space before and after, from `df -h /data`, was `data             53T   36T   18T  68% /data` and `data             53T   36T   18T  68% /data`. The displayed precision is one TiB. The 31 status samples and 901 writer tick readings are in `t67u/monitor.jsonl`.

## Published preview samples

An anonymous preview request returned HTTP 401. Production verification therefore used the read-only database and ImageMagick inside the NAS container. Each original had a null preview path at baseline. All seven outputs were quality-90 baseline JPEGs and retained the original dimensions. ImageMagick reported embedded XML parsing warnings for the three source JPEGs. It read all three dimensions successfully. The sampled previews produced no such warnings.

| Media ID | Original format | Original bytes | Preview bytes | Original W×H | JPEG W×H | Change |
|---:|---|---:|---:|---|---|---:|
| 2748 | image/jpeg | 30,842,869 | 6,868,617 | 7360×4912 | 7360×4912 | -77.7% |
| 2862 | image/jpeg | 30,090,375 | 6,944,181 | 7360×4912 | 7360×4912 | -76.9% |
| 2142 | image/jpeg | 29,826,160 | 6,517,653 | 4912×7360 | 4912×7360 | -78.1% |
| 760 | image/gif | 15,925,644 | 30,354 | 230×257 | 230×257 | -99.8% |
| 2075 | image/gif | 10,911,167 | 21,110 | 300×299 | 300×299 | -99.8% |
| 2088 | image/png | 10,055,831 | 398,990 | 1242×2208 | 1242×2208 | -96.0% |
| 165 | image/png | 6,099,165 | 196,415 | 828×1792 | 828×1792 | -96.8% |

## Registry and final state

The dated tag and latest both resolved to `sha256:c0a51358b6660dd94029d416d5e0e95965b7dbb22bc987237bb61e20a1469e25` on Docker Hub. The final public health check repeated the two HTML, two JSON authentication, and signed APK checks. All passed. Rollback was unnecessary.

| Retained Docker Hub tag | Verified digest |
|---|---|
| 20261203-ec9cd8f | `sha256:c0a51358b6660dd94029d416d5e0e95965b7dbb22bc987237bb61e20a1469e25` |
| latest | `sha256:c0a51358b6660dd94029d416d5e0e95965b7dbb22bc987237bb61e20a1469e25` |
| 20261203-9f1c907 | `sha256:1639f7d96480edf0ab5048a98b7e149ea65e9d3775d6aac3d059bb7d7bd8a582` |
| 20261203-cc91e02 | `sha256:0077b9101be1e4cbc8492caea32758d8dff959e67e135d4802980b1e9ccea155` |
| 20261203-8114e9f | `sha256:bfbc690401842244d9f7be1324b638fc94bf837212e4149e62fa1126e3acad6f` |
| 20261201-adef50c | `sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116` |
| 1.0.0 | `sha256:9cfbb9f8acde58e4f2e28f62f0927ef755d4df4a9570f91beddf8b0d7dec1900` |

| Host | Local Momento tag | Image ID |
|---|---|---|
| Arch | `zhuoyin/momento:20261203-ec9cd8f` | `df7f31901896` |
| Arch | `zhuoyin/momento:latest` | `df7f31901896` |
| NAS | `zhuoyin/momento:latest` | `df7f31901896` |

The deployed application continues its own backfill. The release monitor exited. The health checks and database queries used no user credentials. Only the application generated production previews and changed metadata.
