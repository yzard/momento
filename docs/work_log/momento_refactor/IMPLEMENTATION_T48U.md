# Momento t48u, t49u, and t50u

The NAS serves Android 1.0.22 and the new web viewer from `zhuoyin/momento:20261201-1063878`. The served APK matches the local signed APK byte for byte.

## Source and changes

| Item | Value |
|---|---|
| Branch | `main` |
| Parent | `270275f424675bb880052c36a07a4459959be936` |
| Pushed commit | `10638781b824ec27696e750ac7ad1bf6cff0a5ee` |
| Author | Zhuo Yin <zhuoyin@gmail.com> |
| Message | Unify floating glass chrome, remove filmstrip panels, and square mobile media tiles |

The commit includes the agreed [viewer design](/home/zyin/dev/momento/docs/viewer_chrome_design.md). Each client uses regular, large, and compact sizes. Floating controls use white icons and text, including trash actions.

| Client | Viewer and floating controls | Grid corners |
|---|---|---|
| Web | The viewer stays dark in both app themes. The filmstrip floats over photos. The date and place share a capsule. Video controls keep their space. Navigation, selection, album deletion, map zoom, Locate me, and location status use the shared glass styles. | Media tiles keep their existing web radius. |
| Android | The viewer has a floating title, grouped actions, circular buttons, video controls, and a borderless filmstrip. Timeline navigation, search, periods, selection, albums, Trash, and Locate me use the shared glass components. | The thumbnail and its selection border are square in the timeline, Trash, and shared detail grids. The grid gap stays at 2 dp. Duplicate comparison cards retain rounded corners. |
| iOS | Native dark glass supplies the viewer controls, action groups, search, library controls, and location status. The map has one app-owned Locate me button. | Trash uses square tiles. The other media grids already use square tiles. Collection cards retain their shape. |

## Independent verification

The commands ran in this order with `TMPDIR`, `TEMP`, and `TMP` set to `/home/zyin/dev/momento/build/tmp`. The version bump followed the successful Android run.

| Command | Result |
|---|---|
| `pnpm lint` | Passed. ESLint reported one existing Fast Refresh warning in `GlassSurface.tsx`. |
| `pnpm exec tsc -b --pretty false` | Passed. |
| `pnpm test` | All 356 tests passed across 89 files. |
| `pnpm build` | Passed. |
| `./build_android_client.sh verify` | Passed in Docker. All 300 JVM tests passed. Android lint reported 51 warnings, seven hints, and zero errors. |

The backend source and version did not change. The release built the API image with the new web assets and signed APK.

### Additional coverage

- Android ran on a Pixel 6 emulator with API 35. All 83 repository tests in the initial emulator suite passed. A subsequent focused run passed the additional blur-edge test, the tint test, and the corrected screenshot scenario.
- Android pixel tests cover the edge of blurred and tinted glass, the filmstrip background, and both selected and unselected tile corners. The emulator also exercised video controls and navigation.
- A header pixel test also failed on the original commit. Its fixture now supplies opaque image content above the sample. The original appearance thresholds still apply.
- The screenshot driver initially left album detail too early. The final capture used the album back button and waited for navigation to finish.
- Chrome tested the released assets at both viewport sizes and in both themes. It measured a black viewer, white control text, a transparent borderless strip, and an unobstructed back button.
- Swift 6.2 parsed the iOS source and tests. This Linux host has no Xcode or iOS simulator. The iOS build, type checks, UI tests, and visual result remain unverified.

## Signed Android release

| Item | Value |
|---|---|
| APK | [momento-client-android-1.0.22.apk](/home/zyin/dev/momento/dist/android/momento-client-android-1.0.22.apk) |
| Bytes | 16,995,792 |
| SHA-256, local and served | `c8983b7bb161a7494fa7fe8459dc1d8f4fdf1ee021c6ed4dab7b9a8d7b81e52c` |
| Package | `io.github.yzard.momento` |
| versionName / versionCode | `1.0.22` / `1000022` |
| Prior APK and AAB | [1.0.21 archive](/home/zyin/momento_refactor/dist-android-1.0.21/) |

The release directory contained exactly one APK. The Android build also produced the signed 1.0.22 AAB. Local `ls -l` output follows.

```text
-rw-r--r-- 1 zyin zyin 16995792 Dec  1 04:21 dist/android/momento-client-android-1.0.22.apk
```

## Rollback, deployment, and public health

Both hosts tagged the prior image before the build. The API-only wrapper used `BUILD_LLM=false`. NAS Compose recreated only `momento-api`.

| Item | Value |
|---|---|
| Rollback tag on both hosts | `zhuoyin/momento:rollback-20261201-270275f` |
| Local rollback ID | `sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc` |
| NAS rollback ID | `sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc` |
| Release tags | `zhuoyin/momento:20261201-1063878` and `zhuoyin/momento:latest` |
| Release image ID on both hosts | `sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586` |
| NAS container | `momento-api` |
| Container ID | `841ab5a0b14086f7af7c078d6f1ea96cea5055063d1718221d6dc861cc626008` |
| Container state | `running`, `Running=true`, `Exit=0`, configured image `zhuoyin/momento:latest` |
| Started (UTC) | `2026-12-01T09:24:07.306435773Z` |
| Startup log | `Starting Momento API on 0.0.0.0:8000` |

Public HTTPS GET requests to `photos.zhuoyin.info` gave the following results.

| Path | HTTP | Body |
|---|---|---|
| `/` | 200 | 701 bytes, HTML |
| `/login` | 200 | 701 bytes, HTML |
| `/momento-android.apk` | 200 | 16,995,792 bytes, Android package |
| `/assets/index-DOiTJBcP.js` | 200 | 353,808 bytes, web application |

The public APK passed a byte comparison and a second `aapt dump badging` inspection. The public JavaScript file also matched the local production build byte for byte.

## Dependency security

GitHub reported success for the push of `10638781b824ec27696e750ac7ad1bf6cff0a5ee`. [Dependency security run 46615282146](https://github.com/yzard/momento/actions/runs/46615282146)

## Comparison screenshots

The [screenshot directory](/home/zyin/momento_refactor/viewer_chrome/) contains 85 PNG files. These include 35 baseline captures, 23 new web captures, 25 new Android captures, and two comparison sheets. Files with `before_` use the starting commit. Other screenshots show the new implementation. The web captures use assets extracted from the release image. Android captures use the instrumented build of the same application source.

| Evidence | Files in the screenshot directory |
|---|---|
| Side-by-side comparisons | [Web and Android viewers](/home/zyin/momento_refactor/viewer_chrome/comparison_web_android_viewers.png) and [Android timeline](/home/zyin/momento_refactor/viewer_chrome/comparison_android_grid.png) |
| Web viewer | `web_{mobile,desktop}_{light,dark}_photo.png`, bright photo, video, details, and reduced-transparency examples |
| Web floating controls | Light and dark selection bars and maps at both sizes, mobile hamburger buttons, and desktop album delete buttons. The desktop layout uses its sidebar. |
| Android viewer | Portrait and landscape photos, light app theme, bright media, and video |
| Android floating controls | Light and dark timeline shell, search, selection dock, Trash, albums, and Locate me |
| Android grid | Both themes, selected tiles, album detail, Trash, and [4× tile junction](/home/zyin/momento_refactor/viewer_chrome/android_light_timeline_tiles_corner_4x.png) |
| Web grid | [Mobile timeline](/home/zyin/momento_refactor/viewer_chrome/web_mobile_light_timeline_tiles.png) |

The mobile reduced-transparency example uses Chrome’s `prefers-contrast: more` setting to select the opaque fallback. Web viewport sizes were 1440 × 900 and 390 × 844. The mobile browser used a device pixel ratio of three. Screenshots used a disposable fixture library with sample photos and video. The Android emulator used blur for normal photo and library controls. Video and the power-save example used tint.

## Deviations and limits

- On narrow web screens, the open details pane uses at most half the viewer width. This keeps the back and details buttons reachable. Its desktop limit is 320 px.
- The mobile web viewer hides the underlying timeline hamburger while open. Chrome tested the hit area at the center of the viewer back button.
- The Android emulator displayed the map controls but did not load the base map. The Android map screenshots establish control placement only.
- This account could not create `/workspace`. All screenshots are in the requested Arch directory. There are no iOS screenshots.

