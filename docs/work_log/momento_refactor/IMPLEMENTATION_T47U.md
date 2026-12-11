# Momento t47u release

Android 1.0.21 and the web and iOS viewers derive the display aspect from the decoded, upright preview. Existing libraries can display the corrected size without reprocessing.

## Source and behavior

Commit `270275f424675bb880052c36a07a4459959be936` on `main` has the message “Fit viewer images to the viewport using upright preview dimensions”. Its parent is `7f3cc9caff2c5214d11b571e1022b03a023732fd`. The push to `origin/main` succeeded.

- Android uses the decoded bitmap dimensions for both layers. Compose measures one centered frame against the current viewport. The thumbnail fades within that frame after the preview paints. Cache hits use the same layout.
- Web uses the preview element’s natural width and height. Until those dimensions arrive, the preview fills the stage with CSS `object-fit: contain`. The single image element then takes the fitted size, including when the browser enlarges a small preview. The browser recalculates the fit as the stage changes.
- iOS uses the displayed `UIImage.size` for the shared SwiftUI frame. Zoom scales the fitted frame. The scroll view handles pan. The memory-cache and download paths supply the same layout.

The shared rule is `s = min(viewportWidth / imageWidth, viewportHeight / imageHeight)`. The centered image measures `imageWidth × s` by `imageHeight × s`. The scale can exceed one. Each client draws the already-oriented pixels directly.

The implementation takes the client-side option from the investigations. The backend still records raw dimensions for consumers. There was no schema change or library migration. On a cache miss, a thumbnail can briefly use the old metadata aspect. Missing or invalid metadata leaves a loading indicator until a preview is available. The square thumbnail never supplies a display aspect.

## Independent verification

I ran the requested commands sequentially before the Android version bump. Host temporary files used `/home/zyin/dev/momento/build/tmp`.

| Check | Result |
|---|---|
| Frontend `pnpm lint` | Passed with one existing Fast Refresh warning in `GlassSurface.tsx` |
| Frontend `pnpm exec tsc -b --pretty false` | Passed |
| Frontend `pnpm test` | 348 passed in 88 files, including thumbnail replacement, orientation, missing metadata, and cache-first reopen |
| Frontend `pnpm build` | Passed |
| Root `./build_android_client.sh verify` | Docker compilation, 297 JVM tests, and lint passed. Android instrumented tests compiled. No emulator or physical device run. |
| iOS | Added Swift tests for both viewport orientations, landscape previews, small previews, and invalid metadata. The iOS app and tests were not built or run on Linux. |
| Backend | No backend source or version change. The conditional Rust checks did not apply. |

A separate headless Chrome run opened the built frontend through its Timeline viewer. A local fixture server supplied a 40 × 30 JPEG with EXIF Orientation 6 and a 40 × 25 JPEG without library dimensions. The run compared each rendered rectangle and its center to the fit formula, with a tolerance of one CSS pixel.

| Chrome case | Available stage (CSS px) | Measured image (CSS px) |
|---|---|---|
| Upright portrait, landscape metadata | 428 × 735 | 428 × 570.65625 |
| Rotated viewport | 728 × 355 | 266.25 × 355 |
| Details panel open | 408 × 355 | 266.25 × 355 |
| Landscape image, missing dimensions | 428 × 735 | 428 × 267.5 |
| Landscape image at 2× zoom | 428 × 735 | 856 × 535 |
| After pan and zoom reset | 428 × 735 | 428 × 267.5 |

The browser also applied a 25 × 15 CSS pixel drag offset at 2× zoom. The fixture used disposable images and a fresh browser profile.

## Rollback

Before the release build, the local Docker host and the NAS each tagged the previous API image as `zhuoyin/momento:rollback-20261201-7f3cc9c`. Both tags resolved to `sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b`. The previous release tag and `latest` also matched that ID on each host at that point. No database backup was taken.

The previous Android APK and AAB moved to `/home/zyin/momento_refactor/dist-android-1.0.20/`.

## Signed Android release

The release wrapper set `BUILD_LLM=false`, invoked the repository’s signed Android release entrypoint, and built the API image with that APK embedded. The release directory contained exactly one APK.

| APK detail | Value |
|---|---|
| Path | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.21.apk` |
| Bytes | 16,995,800 |
| SHA-256 | `8ab3aebc43154abcc47e2971442c92e5ada347b64e7a3f3e55ab2d6af7e4dbff` |
| Package | `io.github.yzard.momento` |
| aapt versionName / versionCode | `1.0.21` / `1000021` |

Local file listing from `ls -l`:

```text
-rw-r--r-- 1 zyin zyin 16995800 Dec  1 02:44 dist/android/momento-client-android-1.0.21.apk
```

## Dependency security

GitHub Actions marked the push workflow successful for `270275f424675bb880052c36a07a4459959be936`. Both `frontend-audit` and `rust-audit` passed. [Dependency security run 46600459465](https://github.com/yzard/momento/actions/runs/46600459465)

## NAS deployment and public health

The NAS loaded `zhuoyin/momento:20261201-270275f` and `zhuoyin/momento:latest`. Both names resolved to the local release image ID, `sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc`. Compose recreated only `momento-api` from `/data/docker/6_photo.yaml` with `--pull never --force-recreate --no-deps`.

| NAS container field | Observed value |
|---|---|
| Status / running / exit | `running` / `true` / `0` |
| Configured image | `zhuoyin/momento:latest` |
| Running image ID | `sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc` |
| Started | `2026-12-01T07:52:14.212593157Z` |
| Startup log | `2026-12-01T07:52:30.686144Z INFO Starting Momento API on 0.0.0.0:8000` |

| Public GET on photos.zhuoyin.info | HTTP result | Response validation |
|---|---|---|
| `/` | 200, text/html, 701 bytes | Byte-for-byte match with the built frontend index |
| `/login` | 200, text/html, 701 bytes | Byte-for-byte match with the built frontend index |
| `/momento-android.apk` | 200, application/vnd.android.package-archive, 16,995,800 bytes | SHA-256 matched the local signed APK. aapt read versionName 1.0.21 and versionCode 1000021. |

The downloaded public APK had SHA-256 `8ab3aebc43154abcc47e2971442c92e5ada347b64e7a3f3e55ab2d6af7e4dbff`. Public checks covered these three endpoints. The measured viewer session used local fixtures. The NAS release included the web and Android clients. The iOS change is in source only.
