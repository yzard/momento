# Momento UI R6 implementation

Android Map uses a floating title capsule. The permanent navigation column stays visible during the reproduced pinch gesture. Both changes are local on `main`.

## Bug 1. Map header

The shared scaffold drew a full-width glass gradient above the map tiles. The required `MomentoPageHeaderStyle` argument now makes each caller choose its header. Map selects `FLOATING`. The nine other product callers and three existing scaffold tests select `BACKDROP`. The floating branch uses the existing large glass surface and page title. It keeps the status bar inset, row height, and content padding. It rejects unsupported header controls. [Design §§1.1–1.7](design.md)

The scaffold test paints a white or black page in each theme. It finds the Map title inside the capsule and samples outside the capsule across its height. Every sample equals the page fill. A sample inside the capsule also differs from a white page. The existing glass test still passes for the scrolling header.

The following screenshot samples use x = 900. The header sample uses y = 32. The map sample uses y = 96. Values are RGB.

| View | Original header | Patched header | Map below in both captures |
|---|---|---|---|
| Light rail | 230, 224, 224 | 216, 208, 208 | 216, 208, 208 |
| Dark rail | 157, 156, 151 | 242, 239, 233 | 242, 239, 233 |
| Light pane | 246, 245, 240 | 242, 239, 233 | 242, 239, 233 |
| Dark pane | 154, 155, 152 | 242, 239, 233 | 242, 239, 233 |

The light rail overview captured the tile loading grid in both runs. The zoom comparison shows loaded map tiles.

## Bug 2. Map tiles painted over the navigation column

The original product code reproduced H2 from the design. Map pixels covered the rail while the navigation panel kept its bounds and toggle. The only Bug 2 product change adds `clipToBounds()` to the permanent page box in `MomentoApplication.kt`. The breakpoint, drawer state, activity configuration, and map ownership keep their existing behavior. The client navigation reference requires no tab or editor behavior change here. The page and MapView keep their existing owners and keys. [Design §§2.2–2.5](design.md)

The test used a Pixel 6 virtual device with Android API 35 and the repository's SwiftShader renderer. The forced landscape window measured 1024 × 713 dp at one pixel per dp. MockWebServer supplied the map version and empty photo clusters. The test used the native osmdroid map with its normal tiles.

The original run used product commit `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` with test changes only. It targeted the map through window coordinates. The patched run used the `map-view` tag at the same map-relative position. The first baseline attempt opened Android's location permission dialog before the pinch. The test fixture now marks the permission prompt as previously shown and restores that preference afterward.

Two fingers started 48 px on either side of the map center. Each move placed the fingers at the next radius on opposite sides. The radii were 52, 72, 104, 140, 104, 72, and 48 px, with 48 ms of input time per move. After each move, both fingers remained down for the screenshot, panel measurement, toggle assertion, and native zoom reading.

| Theme and width | Original changed frames | Patched changed frames | Native zoom at start → peak, both runs |
|---|---|---|---|
| Light, 80 dp rail | 2–7 of 7 | 0 of 7 | 3.000 → 4.429 |
| Light, 280 dp pane | 2–7 of 7 | 0 of 7 | 2.885 → 4.313 |
| Dark, 80 dp rail | 2–7 of 7 | 0 of 7 | 2.769 → 4.198 |
| Dark, 280 dp pane | 2–7 of 7 | 0 of 7 | 2.654 → 4.082 |

The navigation bounds and toggle stayed in place in all 56 captures. On original light-rail steps 2 and 4, every pixel in the 80 × 713 column changed. An independent comparison of the saved PNGs found zero differing navigation pixels in all 28 patched frames. [Original measurements](before-zoom-measurements.txt) · [Patched measurements](after-zoom-measurements.txt)

The H1 resize test passed in both runs. It showed the permanent rail at 832 × 750 dp and opened the modal drawer at 750 × 832 dp. This test simulated window sizes. The physical Fold and its GPU remain untested. To distinguish a rotation or resize on the Fold, lock auto-rotate and repeat the pinch. Record whether the rail disappears and whether the window changes size. H3, a device-specific rendering issue, remains unverified. [Design §2.3](design.md)

## Web and iOS

Web Map has no top shade. `Map.tsx` renders `MapView` without a page header. The map container clips overflow, and the sidebar uses independent CSS breakpoints. Source inspection covered both bugs. Web code received no changes or test run. iOS received no changes or build. [Design §§1.6 and 2.4](design.md)

## Screenshots

All paths below are relative to this report. The four header comparisons place the original on the left. The zoom comparison uses the same held gesture at step 4.

| Comparison | Original | Patched | Side by side |
|---|---|---|---|
| Rail, light | [PNG](shots/android-before-map-rail-light.png) | [PNG](shots/android-after-map-rail-light.png) | [Composite](cmp/android-map-rail-light-cmp.png) |
| Rail, dark | [PNG](shots/android-before-map-rail-dark.png) | [PNG](shots/android-after-map-rail-dark.png) | [Composite](cmp/android-map-rail-dark-cmp.png) |
| Pane, light | [PNG](shots/android-before-map-pane-light.png) | [PNG](shots/android-after-map-pane-light.png) | [Composite](cmp/android-map-pane-light-cmp.png) |
| Pane, dark | [PNG](shots/android-before-map-pane-dark.png) | [PNG](shots/android-after-map-pane-dark.png) | [Composite](cmp/android-map-pane-dark-cmp.png) |
| Mid-pinch | [Rail covered](shots/android-before-zoom-flash.png) | [Rail visible](shots/android-after-zoom-stable.png) | [Composite](cmp/android-zoom-cmp.png) |

The [shots directory](shots/) also contains the seven frames per gesture and both Fold window sizes for each run. The light rail frames use `android-{before,after}-zoom-step{1..7}.png`. The other frames include the mode and theme. ImageMagick produced the five labeled composites. An exit trap removed the temporary label images.

## Tests

- Original `./build_android_client.sh instrumented-test` ran 99 tests. Only `mapPinchKeepsPermanentRail` failed in the complete baseline run. It detected 24 changed frames. [Baseline log](before-matrix.log)
- Patched `./build_android_client.sh instrumented-test` passed all 100 tests with zero skips. The run included the scaffold, glass, adaptive navigation, location, and floating map control tests. [Instrumented log](after-tests.log)
- `./build_android_client.sh verify` passed debug compilation, test compilation, all 315 JVM tests, and Android lint. Lint reported 36 warnings, seven hints, and zero errors. [Verification log](verify.log)

Both final commands used Android 1.0.31, version code 1000031. Each command reused its installed Docker image. All Android tools ran through the repository script. No image build, retag, release APK, push, or deployment occurred.

## Skills opened

- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/references/client-navigation.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/code-formatting/SKILL.md`

These paths resolve under `/home/zyin/dev/skills/`. The changes use existing Kotlin source and mirrored test directories. The Python formatting skill had no modified Python files to format. Initial read-only file and Git inspection preceded the temporary directory export. All builds and host fixture work used the repository's build directory.

## Local commits and files

The two commits descend directly from the requested base on local `main`. The worktree is clean and two commits ahead of `origin/main`.

### Use a floating Map title and keep the rail visible during zoom

`b809ce0bc4e1e75726440703c8241c716be08539`

- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoPageScaffold.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/admin/AdminScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/albums/AlbumsScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/deduplicate/DeduplicateScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/faces/FacesScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/map/NativeMapScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/media/MomentoCollectionDetail.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/places/PlacesScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/SettingsScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/timeline/TimelineScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/trash/TrashScreen.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoPageScaffoldInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`

### Bump Android client to 1.0.31

`89157cea516a699588b52841a76787c3af22b237`

- `src/android/version.txt`

