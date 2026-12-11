# Momento Android UI R7

Android 1.0.32 uses versionCode `1000032`. The version formula is major × 1,000,000 + minor × 1,000 + patch. The baseline was Android 1.0.31 at `89157cea516a699588b52841a76787c3af22b237`.

## Changes and evidence

1. Collapsed rail. The previous rail drew chevrons for groups but discarded leaf badges. One row now reserves a 32 × 48 dp trailing cell. Albums, Map, Places, Faces, and Trash show a 16 dp right arrow. The icon and arrow select the same destination. Timeline, Utility, and Admin keep independent expand and collapse buttons. Settings and the navigation toggle leave that cell empty. Child icons remain 18 dp. The bottom controls use the same 8 dp horizontal inset as the collapsed list. See `cmp/rail_collapsed_light.png` and `cmp/pane_expanded_dark.png`.

2. Map title. The former floating header placed the title inside a glass capsule at x = 36 dp. The bare title begins at x = 20 dp below the status bar. The row has a 64 dp minimum height and 8 dp vertical padding. The title uses the default font family, headlineLarge at 28 sp, SemiBold (600), 34 sp line height, and −0.56 sp letter spacing. It fits one line and uses an ellipsis on overflow. The title accepts no pointer input. The backdrop header on other pages keeps its previous style. See `cmp/map_title_light.png` and `cmp/map_title_dark.png`.

| Theme | Text | Shadow | Opacity | Offset in dp | Blur in dp |
| --- | --- | --- | ---: | --- | ---: |
| Light | #000000 | #FFFFFF | 0.90 | (0, 0) | 6 |
| Dark | #FFFFFF | #000000 | 0.70 | (0, 1) | 6 |

   Compose converts the offset and blur to pixels at the current density. The scaffold test samples two columns to the right of the glyphs and samples two pixels left of the first glyph on matching-color fills. It also captures white, black, and gray backgrounds in both themes.

3. Fold portrait navigation. The old condition selected the permanent sidebar for a medium landscape window or any window at least 840 dp wide. The new condition reads `Configuration.smallestScreenWidthDp` and applies `widthDp >= 840 || (widthDp >= 600 && smallestWidthDp >= 600)`. The same persisted setting chooses the 80 dp rail or the 280 dp pane in either orientation. The Map test compares the live MapView identity across rotation of the forced window and after expanding the pane. See `cmp/fold_portrait_light.png` and `cmp/fold_portrait_dark.png`.

| Window in dp | Smallest width in dp | New navigation |
| --- | ---: | --- |
| Fold inner portrait 750 × 832 | 750 | Permanent |
| Fold inner landscape 832 × 750 | 750 | Permanent |
| Cover portrait 344 × 882 | 344 | Modal |
| Phone portrait 411 × 914 | 411 | Modal |
| Phone landscape 914 × 411 | 411 | Permanent |
| Tablet portrait 600 × 900 | 600 | Permanent |
| Narrow landscape 700 × 400 | 400 | Modal |
| Split window 599 dp wide | 750 | Modal |
| Window 839 dp wide | 411 | Modal |
| Window 840 dp wide | 411 | Permanent |

4. Cover drawer and motion. The former modal sheet used thick glass, and the permanent pane changed width instantly. Both sheets now draw the same opaque content background with zero tonal elevation. The dark drawer has no edge line. The pane holds its expanded layout at 280 dp and clips it from the start edge as the width changes. The rail appears when the width reaches 80 dp. The page stays mounted. The modal retains Material's slide, drag, and fling. Its black scrim uses alpha 0.32 in light mode and 0.55 in dark mode. Tapping the scrim, pressing Back, or selecting a destination closes the drawer. Map and detail routes keep their gesture exclusions. The modal retains safe-drawing insets and omits the collapse toggle. See `cmp/cover_drawer_vs_pane_after_dark.png` and `cmp/animation_parity_after_light.png`.

## Animation measurement

Inside `./build_android_client.sh shell`, Gradle resolved `material3-android:1.3.1` and `animation-core-android:1.7.6`. I inspected the classes.jar in each resolved AAR with javap. DrawerState references NavigationDrawerKt.AnimationSpec. The static initializer constructs a TweenSpec with duration 256 ms and default arguments for delay and easing. The TweenSpec constructor supplies zero delay and FastOutSlowInEasing. The permanent pane uses these values. A hamburger tap calls Material's open function on the next composition frame. This aligns its start with the state-driven pane reveal. Direct dragging still uses Material's drawer state. The test compares the visible modal fraction (right edge / 280) with the permanent pane fraction ((width − 80) / 200) at 128 ms. Each must lie between 0.2 and 0.95, with absolute difference at most 0.08.

The light-theme screenshot measurements below use one pixel per dp. The pane starts at 80 dp. At 128 ms the final modal fraction was 157/280 (56.1%) and the permanent pane fraction was 112/200 (56.0%).

| Time after tap | Before drawer edge | Before pane width | After drawer edge | After pane width |
| ---: | ---: | ---: | ---: | ---: |
| 64 ms | 32 px | 280 px | 12 px | 89 px |
| 128 ms | 191 px | 280 px | 157 px | 192 px |
| 192 ms | 261 px | 280 px | 250 px | 259 px |

## Test environment

All Android commands ran through `./build_android_client.sh` in Docker with the checkout's `build/tmp` environment. The emulator ran Android 15 (API 35). The tests forced width and height and set `smallestScreenWidthDp` to their minimum. They used a density of 1 and consumed the host safe-drawing insets in every forced navigation window. The screenshots show the real Android UI with an admin test account and mock API responses. The Map page used the native MapView. Physical Fold behavior and vendor-specific configurations remain untested.

| Check | 1.0.31 baseline | 1.0.32 |
| --- | --- | --- |
| JVM | 315 passed | 316 passed |
| Lint | 0 errors, 36 warnings, 7 hints | 0 errors, 36 warnings, 7 hints |
| Android emulator | 101 passed, including the capture test | 101 passed |

The lint IDs, messages, and counts match the baseline. Neither final suite had failures or skips. The first 1.0.32 emulator run had 99 passes and two new failures. The title test sampled a native-density shadow 16 physical pixels beyond the title. The test now uses the specified density of 1. The drawer reached 68.2% at 128 ms while the pane reached 56.0%. Starting the hamburger action on the composition frame corrected the difference. Both fixes are in commit A. The final tests use the original pixel and motion tolerances.

## Files opened

The two task files were `~/momento_notes/ui-r7/brief_implement.md` and `~/momento_notes/ui-r7/design.md`. The repository guidance was `AGENTS.md` and `docs/development.md`.

Canonical skill files:

- `~/dev/skills/general-coding/SKILL.md`
- `~/dev/skills/project-structure/SKILL.md`
- `~/dev/skills/add-modify-codebase/SKILL.md`
- `~/dev/skills/add-modify-codebase/references/client-navigation.md`

Build and dependency references:

- `build_android_client.sh`
- `docker/entrypoint_android.sh`
- `docker/lib/build_lifecycle.sh`
- `src/android/gradle/libs.versions.toml`
- `src/android/app/build.gradle.kts`

Changed files, including tests and branding:

- `docs/branding.md`
- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoChrome.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoPageScaffold.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoTokens.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/navigation/MainShellState.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/map/NativeMapScreen.kt`
- `src/android/version.txt`
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoPageScaffoldInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt`
- `tests/android/io/github/yzard/momento/app/navigation/MainShellStateTest.kt`

## Local commits and delivery

1. `1ef5096ef8ddd08584164db00ec515de4b575ca5` Android: rail arrows, bare Map title, Fold portrait sidebar, pane-style drawer
2. `bff1148b09b89b81ec7ca9a57bf914774f168a56` Bump Android client to 1.0.32

The second commit changes only `src/android/version.txt`. Final `git status -sb`:

```text
## main...origin/main [ahead 2]
```

Both commits are local. Nothing was pushed or deployed. No release APK was built. The baseline worktree was removed. The Docker containers and emulator started for this task exited.

`shots_manifest.txt` lists the file name, dimensions, byte size, and contents of each PNG in `shots/` and `cmp/`. The manifest covers 30 baseline screenshots, 44 final screenshots, and 38 comparisons. The baseline pane frames show the completed pane at all three sample times because the original pane snapped open.
