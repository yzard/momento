# t44u viewer preview release

## Client changes

- Android checks the login-scoped decoded preview cache during composition. On a memory miss, it reads and decodes the versioned unit outside the network queue. A focused photo can request a thumbnail only after a local miss. The 150 ms fade applies when a thumbnail precedes the preview. Focused and neighbor loads populate a 32 MiB bitmap cache. Memory hits refresh disk recency off the display path.
- The Android HTTP interceptor commits a known-length body when it copies the final declared byte. Closing at that boundary also completes the writer. A partial transfer aborts. A body with unknown length needs an observed end of stream. The same interceptor handles neighbor downloads.
- Web pins a cached preview URL before the browser paints. On a memory miss, the photo waits for IndexedDB before requesting a thumbnail. The stage starts neighbor previews when the focused preview settles. The filmstrip waits for the focused version when the caller omits it. A running download keeps its writer until the complete Blob commits or the transfer fails. Navigation can detach the viewer immediately.
- iOS checks a decoded image cache owned by the current login. On a memory miss, the cache actor reads the preview before the page can request a thumbnail. A local hit displays at full opacity. Only a download that replaces a visible thumbnail uses the existing fade. Neighbor downloads use the same cache with a 32 MiB cost limit. The download worker owns the reservation and stores validated response bytes before checking for cancellation.

## Scope and evidence limits

The persistent admission limit remains one eighth of the effective budget, about 64 MiB at the default 512 MiB. Unversioned and oversized previews can survive in session memory. Eviction can require another download.

Web still fetches authorized metadata with `POST /api/v1/media/get-batch` before mounting the photo. Clients can send generation updates for an open load session. An uncached filmstrip or neighbor asset can make its own request. The zero-request regression assertion covers photo and thumbnail assets on a warm versioned web reopen.

The implementation follows the agreed cache-first decision and completion boundary. Android keeps the existing Coil decoder and streaming writer. It does not drain an incomplete transfer after the decoder closes. Web keeps the existing metadata request. The broader download and metadata changes suggested as alternatives in the investigations were outside this release.

Linux Swift 6.2 parsed all three changed iOS source files and the new XCTest source. An iOS build, XCTest execution, and device display remain unverified. The Android verification command compiles the instrumented tests. This release did not run an emulator or a physical-device test.

## Source and verification

Commit `7f3cc9caff2c5214d11b571e1022b03a023732fd` on `main` is “Show cached viewer previews first and preserve completed downloads”. The push to `origin/main` succeeded. The backend stayed at 1.0.0. Only the Android release version changed, from 1.0.19 to 1.0.20.

| Command | Result |
| --- | --- |
| `pnpm lint` | Passed with one existing Fast Refresh warning in GlassSurface.tsx. |
| `pnpm exec tsc -b --pretty false` | Passed. |
| `pnpm test` | 347 tests passed across 88 files. |
| `pnpm build` | Production frontend build passed. |
| `./build_android_client.sh verify` | Docker compiled the app and instrumented tests. All 294 JVM tests passed, with zero skips. Android lint passed. |
| `swiftc -frontend -parse` in `swift:6.2` | The changed Swift sources and test file passed syntax checking. |

The web reopen test uses a versioned preview, a missing normal thumbnail, a warm filmstrip, and a blocked image decode. Both memory and IndexedDB reopens show the preview first and issue zero asset requests. The cold-miss test still shows the thumbnail while the preview decodes. A scheduler test cancels a neighbor consumer at body receipt and reads the completed preview from IndexedDB.

Android tests reopen a photo from memory and from disk while the focused network slot is occupied. The interceptor tests read either the exact declared count or part of the body and then close the response without another read. Reopening the real disk store offline succeeds only for the complete body. The iOS XCTest source covers cancellation after receipt, disk-first presentation, synchronous reuse, version isolation, and cache clearing.

The frontend checks and Android verification ran sequentially. Backend source and dependencies did not change, so the conditional Rust checks did not run.

## Rollback

Before the release build, the local host and NAS both tagged `zhuoyin/momento:rollback-20261201-12cb122`. Both tags resolved to `sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc`, the previous `latest` image. The 1.0.19 APK and AAB moved to `/home/zyin/momento_refactor/dist-android-1.0.19/`.

## Signed Android release

The API-only wrapper ran the repository's Android release entrypoint. Its signature verification passed. Exactly one APK was present under `dist/android/`.

```text
-rw-r--r-- 1 zyin zyin 16995796 Dec  1 02:01 dist/android/momento-client-android-1.0.20.apk
```

| Field | Value |
| --- | --- |
| APK | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.20.apk` |
| Bytes | 16,995,796 |
| SHA-256 | `3f1516da30c46e90ec6f60dcff710a56d67ee560afbca28acf6a86cc4e5f4e7e` |
| Package | `io.github.yzard.momento` |
| versionName | `1.0.20` |
| versionCode | `1000020` |

## NAS deployment

The local build produced `zhuoyin/momento:20261201-7f3cc9c` and `zhuoyin/momento:latest`. Both loaded on the NAS with image ID `sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b`. Compose recreated only `momento-api` from `/data/docker/6_photo.yaml`. The wrapper used `BUILD_LLM=false`.

NAS inspection showed `Status=running`, `Running=true`, `Image=zhuoyin/momento:latest`, and `Exit=0`. The container started at `2026-12-01T07:04:20.459930799Z` with the release image ID above. At `2026-12-01T07:04:33.019983Z`, the new container logged `Starting Momento API on 0.0.0.0:8000`.

| Public GET on photos.zhuoyin.info | Result |
| --- | --- |
| `/` | HTTP 200, HTML, 701 bytes, application root present |
| `/login` | HTTP 200, HTML, 701 bytes, application root present |
| `/momento-android.apk` | HTTP 200, Android package, 16,995,796 bytes |

The downloaded APK had SHA-256 `3f1516da30c46e90ec6f60dcff710a56d67ee560afbca28acf6a86cc4e5f4e7e`, identical to the local signed APK. Reading the downloaded package with `aapt` returned `io.github.yzard.momento`, versionName `1.0.20`, and versionCode `1000020`.

## Dependency security

GitHub reports `completed / success` for `.github/workflows/security.yml` on commit `7f3cc9caff2c5214d11b571e1022b03a023732fd`. Both `frontend-audit` and `rust-audit` passed. The public GitHub Actions API supplied the commit, workflow path, job results, and final conclusion. [Dependency security run 46594770275](https://github.com/yzard/momento/actions/runs/46594770275)
