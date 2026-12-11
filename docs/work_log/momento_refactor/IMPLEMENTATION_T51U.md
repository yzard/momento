# Momento t51u and t52u release

Android 1.0.23 and the updated web client went live on December 1, 2026. The NAS serves the same signed APK as the local release build.

## Changes by client

| Client | t51u period and map controls | t52u viewer filmstrip |
| --- | --- | --- |
| Android | The period group starts and ends at the selected pill edge. Ordinary action groups retain their padding. Menu and Locate share the large glass button and safe-area placement. The denied hint stays above Locate. The map draws OSM attribution inward to clear the button. | The viewer owns the strip position across page changes and control visibility changes. User drags and automatic centering have separate navigation paths. Ready cells draw their cached bitmap on the first layout. |
| iOS | The period group uses zero end padding. The shell places the map action opposite the menu. It keeps selection actions in their existing group. The status hint clears the button. | The viewer owns the selected scroll position. The strip centers the selected item and honors Reduce Motion. Ready cells use the decoded image immediately. A canceled tiny-image request can retry on a later load generation. |
| Web | The header period menu and map control keep their existing positions. Before and after screenshots matched pixel for pixel on the tested layouts. | The viewer retains ready thumbnail URLs across page changes. Cells read the cache before the first paint. The selected item glides to center. Reduced motion makes the move immediate. |

Each client keeps thumbnail work for the selected item and up to 12 neighbors on each side. A missing tiny thumbnail can use the normal thumbnail for the same account, item, and version. Android and iOS each use an 8 MiB cache for decoded tiny images. The browser retains object URLs while their cells need them.

## Source and release

| Item | Result |
| --- | --- |
| Base | `10638781b824ec27696e750ac7ad1bf6cff0a5ee` |
| Commit on origin/main | [adef50ca9880ab7a743b442d87131b0b2213b4ed](https://github.com/yzard/momento/commit/adef50ca9880ab7a743b442d87131b0b2213b4ed) |
| Message | Make period highlights flush, mirror Locate me, and keep the viewer filmstrip stable |
| Author | Zhuo Yin, zhuoyin@gmail.com |
| Design | [period_locate_design.md](/home/zyin/dev/momento/docs/period_locate_design.md) |
| APK | [momento-client-android-1.0.23.apk](/home/zyin/dev/momento/dist/android/momento-client-android-1.0.23.apk) |
| APK file listing | `-rw-r--r-- 1 zyin zyin 17012180 Dec 1 05:46 momento-client-android-1.0.23.apk` |
| Size | 17,012,180 bytes |
| SHA-256, local and served | `e2095034f044f780062879332bb1fd013e81e0007c8df83e75eeb896e9535920` |
| Android package | `io.github.yzard.momento`, versionName `1.0.23`, versionCode `1000023`, from both files with `aapt` |
| Signature | The Docker release entrypoint passed `apksigner verify` on the APK and `jarsigner -verify` on the AAB. |
| Release directory | Exactly one APK. The signed build also produced its standard 1.0.23 AAB. |
| Previous APK and AAB | [dist-android-1.0.22](/home/zyin/momento_refactor/dist-android-1.0.22) |

## NAS deployment

The API-only build used `BUILD_LLM=false`. Both rollback tags pointed to the expected image before the build. After deployment both hosts still retained that image.

| Item | Result |
| --- | --- |
| Rollback tag on both hosts | `zhuoyin/momento:rollback-20261201-1063878` |
| Local rollback image | `sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586` |
| NAS rollback image | `sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586` |
| Deploy tag | `zhuoyin/momento:20261201-adef50c` and `zhuoyin/momento:latest` |
| Local image and NAS container image | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` |
| NAS container | `momento-api`, Status=running, Running=true, Exit=0, Started=2026-12-01T10:49:03.606228174Z |
| Startup | `Starting Momento API on 0.0.0.0:8000` at 10:49:13 UTC |
| Public HTTP results | `/` 200 (701 bytes), `/login` 200 (701 bytes), `/momento-android.apk` 200 (17,012,180 bytes) |
| Served files | The downloaded APK matched the signed file byte for byte. The public entry JavaScript and CSS matched the independently built frontend. |
| Dependency security | Frontend and Rust audits passed for the release commit. [GitHub Actions run 46629581102](https://github.com/yzard/momento/actions/runs/46629581102) |

## Tests

The independent release checks ran in order. Android stayed at 1.0.22 until all five commands passed.

| Command or test | Result |
| --- | --- |
| Frontend `pnpm lint` | Exit 0. One existing Fast Refresh warning in `GlassSurface.tsx:7`. |
| Frontend `pnpm exec tsc -b --pretty false` | Passed. |
| Frontend `pnpm test` | 364 tests passed across 90 files. |
| Frontend `pnpm build` | Production build passed. |
| Root `./build_android_client.sh verify` | Compilation and lint passed. All 303 JVM tests passed across 59 suites. |
| Android API 35 emulator | Baseline 90/90. Implementation 94/94. Each total includes six temporary capture scenarios. Both runs used the repository Docker entrypoint. |
| Android geometry | Pixel and layout assertions passed for both ends of the selector. Mirror assertions passed in both layout directions, with and without the denial hint. |
| Android viewer | Across 122 frames, 2,057 cell samples matched their expected colors. The test also tracked node identity across adjacent frames and checked final centering within one pixel. |
| Browser viewer | Across 300 sampled frames after the fix, every previously ready thumbnail stayed ready. The observed thumbnail URL removals fell from 727 to zero. |
| iOS | Swift 6.2 parsed the app and test files. Linux lacks Xcode, the iOS SDK, and the simulator. Native compilation, XCTest, and visual behavior remain unverified. |
| Backend | The release changed no backend source or backend version. The API image build compiled the existing backend. |

The Android test samples cell centers outside the intentional edge fade. On reveal, it checks image semantics on the first layout and exact pixels after the shell fade. The browser baseline recorded URL removals between paint samples. The sampled baseline browser frames did not show a blank thumbnail.

## Visual evidence

The [evidence directory](/home/zyin/momento_refactor/period_locate/) contains raw screenshots, recordings, extracted frames, and comparison images. Names beginning with `before_` identify the base revision. Names beginning with `after_` identify the implementation. The captures used disposable libraries with 64 colored items, including one video. They used no personal library data.

| Evidence | Files |
| --- | --- |
| Android period | Dark and light Day and Year, the 360 dp layout, and enlarged dock ends. [Period comparison](/home/zyin/momento_refactor/period_locate/comparison_android_period.png) |
| Android map | Portrait, landscape, three-button navigation, and the location denial state. [Map comparison](/home/zyin/momento_refactor/period_locate/comparison_android_map.png) |
| Android filmstrip, fresh entry | The baseline displayed placeholders when the cache contained normal thumbnails. The release displayed the colored images. [First frames](/home/zyin/momento_refactor/period_locate/comparison_android_grid_entry.png) |
| Android filmstrip, swipes | Grid and warm runs each have before and after MP4s, frame sequences, and change/settle stills. [Before](/home/zyin/momento_refactor/period_locate/before_android_viewer_swipe_warm.mp4) · [After](/home/zyin/momento_refactor/period_locate/after_android_viewer_swipe_warm.mp4) · [Frame samples](/home/zyin/momento_refactor/period_locate/after_android_viewer_strip_framelog.json) |
| Web period and map | Mobile at 390 × 844 with DPR 3, desktop map at 1440 × 900. [Period comparison](/home/zyin/momento_refactor/period_locate/comparison_web_period.png) · [Map comparison](/home/zyin/momento_refactor/period_locate/comparison_web_map.png) |
| Web filmstrip | The mobile and desktop WebM recordings cover grid entry, warm reentry, next-button clicks, arrow keys, and strip selection. Each run has cropped frames and a JSON log. [Mobile recording](/home/zyin/momento_refactor/period_locate/after_web_mobile_viewer_nav.webm) · [Desktop recording](/home/zyin/momento_refactor/period_locate/after_web_desktop_viewer_nav.webm) · [Measured results](/home/zyin/momento_refactor/period_locate/web_viewer_strip_summary.json) |
| iOS | [Capture limits and source paths](/home/zyin/momento_refactor/period_locate/ios_NOT_CAPTURED.txt) |

## Evidence limits and design decisions

The implementation follows the two decisions in section 10. Web Locate retains its position. The viewer centers the selected item after navigation.

The Android capture driver used the real media grid, map, shell, and viewer. For the swipe captures it opened the viewer at index 30 with a prepared cache. The Android video item exercised the video controls. The offline fixture did not exercise video decoding or playback. The browser used a fixture API and a local video.

The Android recordings ran at 15.42 to 18.75 frames per second with animation scales set to 1. The clock-stepped test supplied the per-frame evidence. The browser sampler began when visible thumbnails were ready. [Recording details](/home/zyin/momento_refactor/period_locate/android_viewer_swipe_NOTE.txt)

The host could not create `/workspace/momento_shots/period_locate/` because the account lacks write access to the root directory. All evidence is under the Arch path. Linux did not provide an iOS simulator or a physical iOS device.

On the 1080 × 2400 light world-map screenshot, both released controls measured 137 × 137 pixels. Their outside edge insets measured 42 pixels. Both bottom edges ended at row 2315. In the baseline, Locate ended at row 2157, 158 pixels higher than the menu.

The dark and light grid interiors matched pixel for pixel across revisions. The comparison used x=12 through 1067 and y=350 through 1979. The portrait capture driver recorded BLUR mode for both revisions. The 360 dp shell capture had no backdrop and used the tint fallback. The viewer selects tint for video controls.

The close-up map fixture placed a native marker beside the menu. It used the production cluster drawable and anchor. The cached cluster also appeared, so the close-ups show two sample markers. The world-map files preserve the independent control measurements. [Baseline world map](/home/zyin/momento_refactor/period_locate/before_android_light_map_locate_world.png) · [Release world map](/home/zyin/momento_refactor/period_locate/after_android_light_map_locate_world.png)
