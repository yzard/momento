# Momento UI R1 implementation

Local `main` moved from `ec9cd8fd13ca4e3e47221c084d03e03dafc36002` to `8258a07c4bbb6314267c1c3d1d6f85107a2b7956`. The working tree is clean. Nothing was pushed or deployed.

## Fixes

1. The Android year grid used a transparent background while the calendar stayed underneath it. The picker and dialog now share one opaque color. Momento composites the glass fill over the theme's opaque surface and keeps the dialog window blur.
2. The native drawers had rounded corners, and their visible glass stopped inside the system bars. Android now puts the safe-area padding inside the rectangular glass panel. On iOS, the rectangular glass extends behind the top, bottom, and leading safe areas. The drawer controls stay within those areas.
3. Both native shells always opened a modal drawer. On larger windows they now show a permanent leading pane that collapses to an icon rail. The pane is 280 dp wide on Android and 280 points on iOS. The rail is 80 dp or 80 points. Permanent navigation hides the menu button and disables the modal drawer gestures. The Android viewer still covers the full window.

Android uses the permanent pane at 840 dp width, or at 600 dp width and above when width exceeds height. iOS uses it for a regular horizontal size class at 600 points or wider, including portrait. Both native rails start collapsed to match the web. Android saves the choice under `navigation_rail_collapsed`. iOS uses `navigation.railCollapsed`.

The web sidebar previously lost its state on reload. It now saves the desktop choice under `momento.sidebarCollapsed` and still toggles when the browser blocks storage.

## Verification

Host commands started with `TMPDIR`, `TEMP`, and `TMP` set to `/home/zyin/dev/momento/build/tmp`. Android commands ran through the repository's Docker wrapper.

| Command | Result |
| --- | --- |
| `./build_android_client.sh verify` | Passed debug compilation, instrumented-test compilation, 313 JVM tests, and Android lint. |
| `./build_android_client.sh instrumented-test` | All 96 tests passed on the Android 15 emulator. |
| `./build_android_client.sh assemble-debug` | Built the version 1.0.26 debug APK. |
| `pnpm --filter @momento/web lint` | Passed with one existing Fast Refresh warning in `GlassSurface.tsx`. |
| `pnpm --filter @momento/web test` | All 381 tests in 94 files passed. |
| `pnpm --filter @momento/web format:check` | Passed. |
| `pnpm --filter @momento/web exec tsc -b` | Passed TypeScript compilation. |
| `pnpm --filter @momento/web build` | Built the production web assets locally. |
| `git diff --check` | Passed. |

The Android unit tests cover picker opacity across three glass modes and two themes. They also cover the window size boundaries. The emulator tested the phone drawer bounds, both landscape widths, the stored preference, group expansion, and selecting another year. The web tests cover remounting with either saved choice and a browser that blocks storage.

## Debug APK

[Download the debug APK](/home/zyin/dev/momento/dist/android/debug/momento-android-1.0.26-debug.apk)

SHA-256 `982bf6f9668b29b15eac607392974774b154862f89079f4afd9896f9b29f93a0`

## Screenshots

These Android emulator captures use a local fixture. The dimensions below describe the app window in dp.

| Capture | File |
| --- | --- |
| October 2026 year grid with the selected year highlighted | [year-picker.png](shots/year-picker.png) |
| Edge-to-edge drawer at 411 × 914 | [phone-drawer.png](shots/phone-drawer.png) |
| Collapsed rail at 1024 × 713 | [landscape-rail.png](shots/landscape-rail.png) |
| Expanded pane at 1024 × 713 | [landscape-pane.png](shots/landscape-pane.png) |

## Platform limits

A physical Fold retest remains open. The emulator used forced window sizes and a fixture library. iOS received source review only. Its build, safe-area rendering, and saved rail choice still need verification in Xcode or on a device.

## Changed files

Paths are relative to `/home/zyin/dev/momento`.

- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/navigation/MainShellState.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/navigation/ShellOverlay.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/core/data/SettingsStore.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/admin/AdminScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/SettingsScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/timeline/TimelinePeriodPicker.kt`
- `src/frontend/components/layout/Layout.tsx`
- `src/ios/App/MainShell.swift`
- `src/ios/App/NavigationDrawer.swift`
- `src/ios/Feature/Library/TimelineView.swift`
- `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/feature/settings/AppearanceSettingsInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/feature/settings/SettingsTrailingActionsInstrumentedTest.kt`
- `tests/android/io/github/yzard/momento/app/navigation/MainShellStateTest.kt`
- `tests/android/io/github/yzard/momento/feature/timeline/TimelinePeriodPickerTest.kt`
- `tests/frontend/components/layout/Layout.test.tsx`
- `tests/ios/UI/App/PhysicalBrowsingTests.swift`
