# Momento 1.0.32 production deployment

All seven phases passed on December 6, 2026. The NAS serves the signed 1.0.32 APK. The final container inspection showed the new image running with zero restarts.

## Android change

Commit `a8a7f22b8bb15ff503eecc68d2c6533e60c9bba0` is “Android: keep phones in landscape on the modal drawer”. The change covers Android navigation and its tests. The release version stays at 1.0.32 (1000032).

The permanent sidebar requires `widthDp >= 600 && smallestWidthDp >= 600`. Android supplies window-specific dimensions in multi-window mode. In the specified 960 × 552 dp example, the tablet reports a smallest width of 600 dp. A 600 dp height cutoff would switch that tablet to the drawer. The tests use the specified configuration values. [Android layout qualifiers](https://developer.android.com/develop/ui/views/layout/responsive-adaptive-design-with-views#smallest-width)

| Window | Size in dp | Smallest width in dp | Navigation |
|---|---|---:|---|
| Fold inner portrait | 750 × 832 | 750 | Sidebar |
| Fold inner landscape | 832 × 750 | 750 | Sidebar |
| Tablet portrait | 600 × 900 | 600 | Sidebar |
| Tablet landscape with system bars | 960 × 552 | 600 | Sidebar |
| Large tablet | 1280 × 800 | 800 | Sidebar |
| Fold cover portrait | 344 × 882 | 344 | Drawer |
| Fold cover landscape | 882 × 344 | 344 | Drawer |
| Phone portrait | 411 × 914 | 411 | Drawer |
| Phone landscape | 914 × 411 | 411 | Drawer |
| Short split | 700 × 400 | 400 | Drawer |
| Narrow split | 599 × 832 | 599 | Drawer |
| Half Fold | 411 × 750 | 411 | Drawer |

Two additional JVM cases exercise each cutoff independently. A current width of 599 dp with a smallest width of 600 dp selects the drawer. A width of 840 dp with a smallest width of 599 dp also selects the drawer.

The existing dark cover screenshot showed black pixels on both sides of the drawer edge at y = 100, 360, and 680. The drawer sheet has square corners, zero tonal elevation, and no border. The change leaves the drawer drawing code intact.

## Verification

Docker `./build_android_client.sh verify` exited 0. All 316 JVM tests passed with 0 skipped. Lint reported 0 errors, 36 warnings, and 7 hints. [Verification log](verify.log)

Docker `./build_android_client.sh instrumented-test` exited 0. All 101 emulator tests passed with 0 skipped. The forced 914 × 411 dp window exposed the menu button and opened the drawer in both themes. Its configuration reported a smallest width of 411 dp. On the new 344 × 882 dark cover capture, pixels 278 through 281 were black across the 280 dp edge at all three sampled heights. These captures came from the emulator. [Instrumented test log](instrumented-test.log) · [Light landscape drawer](../shots/after_phone_landscape_light.png) · [Dark landscape drawer](../shots/after_phone_landscape_dark.png)

## Git and CI

The clean starting tree matched the two expected commits. The SSH push fast-forwarded `main` from `89157ce` through `1ef5096`, `bff1148`, and `a8a7f22`. Final `main` and `origin/main` both point to `a8a7f22b8bb15ff503eecc68d2c6533e60c9bba0`. The final working tree was clean. [Push log](git-push.log)

The public GitHub Actions API reported success for both jobs on that full SHA in run 47650419316. [frontend-audit](https://github.com/yzard/momento/actions/runs/47650419316/job/146084940022) · [rust-audit](https://github.com/yzard/momento/actions/runs/47650419316/job/146084940217) · [CI record](ci.json)

## Rollback and build

Before deployment, the running NAS container and the Arch production tags matched image ID `sha256:a9511e1b7a845b13a68f6991d4f7606e76e9c1d7f58ce2c850761903be4c5cca`. Both hosts tagged that image as `zhuoyin/momento:rollback-20261206-89157ce`. Arch retains that tag and the older rollback tags. [Rollback record](rollback-tags.txt)

The archive contains a byte-identical copy of the existing 1.0.31 release APK, SHA-256 `e4313a5ce5c5afb8d4f28af5caf6fb3025d53e156dd03f38515436617e5f5679`. There was no existing debug APK to archive. The API-only wrapper ran the Android release entrypoint with signing enabled and skipped the LLM image. [Archived APK](../artifacts/momento-client-android-1.0.31.apk)

| Release artifact | Verified value |
|---|---|
| Sole release APK | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.32.apk` |
| Size | 16,939,664 bytes |
| APK SHA-256 | `b7d53b539add3d0c2cad3bdc52270e66eccf29220d26d62f515ebf5a60399cbc` |
| Manifest from Docker aapt | `io.github.yzard.momento`, versionName `1.0.32`, versionCode `1000032` |
| Arch image tags | `zhuoyin/momento:20261206-a8a7f22`, `zhuoyin/momento:latest` |
| Image ID for both | `sha256:e21e26f0d651b37fd824ffce2c521089a274c169a6306b609bdbdf8bd1a409ad` |

The release build and image inspection both passed. [Release build log](release-build.log) · [Image and APK record](release-image.txt)

## Production and Docker Hub

The NAS loaded both image tags. Compose recreated only `momento-api`. The container logged `Starting Momento API on 0.0.0.0:8000`. [NAS load log](nas-load.log)

| Public request to photos.zhuoyin.info | Result |
|---|---|
| GET / with Accept text/html | 200 HTML |
| GET /login with Accept text/html | 200 HTML |
| Unauthenticated POST /api/v1/user/get | 401 JSON |
| GET /momento-android.apk | 200, 16,939,664 bytes, same SHA-256 and identical bytes as the local APK |

The public file therefore carries the same manifest version and code as the signed local file. [Public APK](https://photos.zhuoyin.info/momento-android.apk) · [Health log](health.log)

Docker Hub accepted the dated and latest tags after the health checks passed. Remote inspection returned `sha256:59ae6ccd0c67c15097e0eea95e56ec4d68b144d79b620f1db0fd30ff8c444b3a` for each tag. [Hub log](hub.log)

NAS cleanup removed only the named local tags `20261206-a8a7f22` and `rollback-20261206-89157ce`. Docker reclaimed the old image when its last NAS tag was removed. Only `zhuoyin/momento:latest` remains for this repository on the NAS. The running container kept the new image ID and zero restarts. [Cleanup log](nas-cleanup.log)

The push used normal SSH fast-forward semantics. No force-push, rebase, amend, orphan removal, registry tag deletion, or credential output occurred. Caddy, the database snapshots, the LLM service, iOS, and web source remained untouched.

## Guidance

The following repository and skill guidance files were opened.

- `/home/zyin/dev/momento/AGENTS.md`
- `/home/zyin/dev/momento/docs/development.md`
- `/home/zyin/dev/skills/general-coding/SKILL.md`
- `/home/zyin/dev/skills/project-structure/SKILL.md`
- `/home/zyin/dev/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/dev/skills/add-modify-codebase/references/client-navigation.md`
- `/home/zyin/dev/skills/docker-build/SKILL.md`
