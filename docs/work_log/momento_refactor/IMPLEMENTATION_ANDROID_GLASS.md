# Android Glass Implementation Report

- Date: 2026-11-30
- Repository: `/home/zyin/dev/momento` (`main`, base revision `4721a45`)
- Contract: `/home/zyin/dev/momento/docs/android_glass_plan.md`

## What Was Implemented

### 1. Designsystem primitives and tokens (`src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/`)
- **Enablement & state (`MomentoGlass.kt`)**:
  - Removed `LocalMomentoGlassEnabled`, `isMomentoGlassAvailable`, `currentAnimatorDurationScale`, and `rememberMomentoGlassEnabled`.
  - Added `MomentoGlassMode` (`BLUR`, `TINT`, `SOLID`), `MomentoGlassMaterial` (`CHROME`, `THICK`), `MomentoGlassEdge` (`OUTLINE`, `BOTTOM_HAIRLINE`), `MomentoScrimEdge` (`TOP`, `BOTTOM`), `MomentoGlassState`, `LocalMomentoGlassState`, `LocalMomentoGlassNesting`, `momentoGlassMode`, `momentoSurfaceMode`, `momentoDialogMode`, `samsungReduceTransparency`, and `SAMSUNG_REDUCE_TRANSPARENCY_KEY`.
  - Implemented `rememberMomentoGlassState()` with live `BroadcastReceiver` (`ACTION_POWER_SAVE_MODE_CHANGED` via `ContextCompat.registerReceiver(..., RECEIVER_NOT_EXPORTED)`), main-looper `ContentObserver` for Samsung `accessibility_reduce_transparency`, and API 31+ `WindowManager` cross-window blur listener, all cleaned up in `DisposableEffect`.
- **Tokens & theme (`MomentoTokens.kt`, `MomentoTheme.kt`, `MomentoBrandMark.kt`, `MomentoSelectionDock.kt`)**:
  - Added `momentoGlassSaturation = 1.8f`, `momentoModalScrimAlphaLight = 0.32f`, `momentoModalScrimAlphaDark = 0.55f`, `momentoEdgeScrimAlpha = 0.60f`, `momentoViewerEdgeScrimAlpha = 0.45f`, `momentoAuthArtworkAlphaLight = 0.50f`, and `momentoAuthArtworkAlphaDark = 0.35f`.
  - Extended `FloatingControlColors` with `glassThickContainer` (0.86/0.84), `tintContainer` (0.80/0.78), `tintThickContainer` (0.90/0.88), `secondaryContent` (`#3A3A3C`/`#E5E5EA`), `highlight` (white 0.55/0.10), and `separator` (black 0.12 / white 0.16).
  - Added `momentoGlassFill(...)`, switched `MomentoTheme` to provide `LocalMomentoGlassState`, and removed `momentoDialogContainerColor()`.
  - Added `momentoArtworkKnockoutWhite` color-matrix filter to `MomentoBrandMark.kt`.
  - Replaced hardcoded destructive literal `Color(0xFFFF453A)` in `MomentoSelectionDock.kt` with `MaterialTheme.colorScheme.error`.
- **Backdrop capture & rendering (`MomentoGlass.kt`)**:
  - Added `contentVersion` (backed by a non-snapshot `recordCount` so the source's `drawWithContent` increments it without reading snapshot state or self-invalidating) to `MomentoBackdrop`; glass surfaces read `contentVersion` in draw to guarantee redraws when the backdrop changes.
  - Restricted `momentoBackdropSource` to `MomentoGlassMode.BLUR` and documented sibling/background ordering rules.
  - Rewrote `MomentoGlassSurface` with explicit required parameters (`modifier`, `shape`, `material`, `fillOverride`, `edge`, `elevated`, `backdrop`, `content`), supporting nested plain rendering (`LocalMomentoGlassNesting`), `SOLID`, `TINT`, and `BLUR` (cached `remember(blurPx)` chained saturation + clamp blur `RenderEffect` assigned in `SideEffect`, `ceil(blurPx)` edge padding, first-frame `TINT` fallback before first record, 1 px inner top highlight, bottom hairline/outline, and `ProvideMomentoGlassContent`).
  - Elevation shadow remained `16.dp` on elevated `TINT`/`BLUR` surfaces because the API 35 emulator shadow check (`MomentoGlassInstrumentedTest.elevatedShadowDoesNotDarkenCenterOverPureWhiteBackdrop`) passed.
  - Added `ProvideMomentoGlassContent`, `MomentoGlassBar`, and `MomentoEdgeScrim`.
- **Dialogs, sheets, and menus (`MomentoDialogs.kt`)**:
  - Created `MomentoAlertDialog` (`BasicAlertDialog` + thick glass `Surface`, 420 dp max width, `titleMedium`/`bodyMedium`/`secondaryContent`, destructive confirm color, `ProvideMomentoGlassContent`), `MomentoModalBottomSheet` (thick glass container, modal scrim alpha, `ProvideMomentoGlassContent`), `MomentoDropdownMenu` (thick tint/solid, 14 dp radius, 1 dp outline, `ProvideMomentoGlassContent`), and `MomentoDialogWindowBlur` (API 31+ `FLAG_BLUR_BEHIND` with 40 dp radius on `DialogWindowProvider` or Popup `rootView`, cleared on dispose).
- **Page header & scaffold (`MomentoChrome.kt`, `MomentoPageScaffold.kt`)**:
  - Added `MomentoPageTitleAction` and required `titleAction` parameter to `MomentoPageHeader` and `MomentoPageScaffold`; updated `MomentoDetailPageHeader`.
  - Updated `MomentoPageHeader` subtitle color to `secondaryContent`, and rendered interactive `titleAction` as a 56 dp `Role.Button` with `contentDescription`, `testTag`, and trailing 18 dp icon.
  - Updated `MomentoActionChip` and `momentoActionChipContainerColor(base, colors, pressed, enabled)` for all glass modes and nested rendering, and updated `MomentoFloatingSurface` to pass explicit `MomentoGlassSurface` arguments.
  - Updated `MomentoPageScaffold` to always allocate `rememberMomentoBackdrop()`, put `.background(colorScheme.background)` after `.momentoBackdropSource(backdrop)` on the content box, wrap the header in `MomentoGlassBar`, and insert `MomentoEdgeScrim` for top and (when bottom controls are reserved/present) bottom edges.

### 2. Per-screen migrations
- **Timeline (`TimelineScreen.kt`, `TimelinePeriodPicker.kt`)**:
  - Hoisted `flattenTimelineGroups`, `leadingItemCount`, `visiblePeriod`, and `choosePeriod` into `TimelinePageContent`, passing them to `MomentoPageScaffold` with `titleAction` (`timeline-date-control`) and `trailingContent` (`TimelineSelectionControl`).
  - Removed `FloatingTimelineHeader`, removed status-bar padding from `TimelineSelectionControl`, and removed duplicate `gridBackdrop` from `ContinuousTimelineGrid`.
  - Migrated dialogs and the add-to-album sheet to `MomentoAlertDialog`/`MomentoModalBottomSheet`, updated `PeriodPickerDialog` to `MomentoAlertDialog`, and styled `DayPickerDialog`'s `DatePickerDialog` with thick glass container + `MomentoDialogWindowBlur()`.
- **Viewer (`ViewerScreen.kt`)**:
  - Wrapped `ViewerFilmstrip` in `MomentoGlassSurface` (60 dp height, 4 dp vertical padding) and replaced opaque black gradient edge boxes with an `Offscreen` `BlendMode.DstIn` alpha fade mask (36 dp per visible edge).
  - Provided `LocalMomentoBackdrop provides null` to top/bottom control groups when the active item is a video (falling back to `TINT` because `SurfaceView` cannot be captured).
  - Added `MomentoEdgeScrim` (`momentoViewerEdgeScrimAlpha`) inside both `AnimatedVisibility` chrome blocks.
  - Updated date capsule subtitle to `secondaryContent`, updated `VideoPlaybackControls` `MomentoGlassSurface` parameters, and migrated menu, bottom sheets (both Albums and Information), and dialogs to `MomentoDropdownMenu`, `MomentoModalBottomSheet`, and `MomentoAlertDialog`.
- **Login & Forced Password Change (`MomentoApplication.kt`)**:
  - Rewrote `AuthFormLayout` with a root `BoxWithConstraints`, `authBackdrop` source layer showing `ic_launcher_foreground` with `momentoArtworkKnockoutWhite` at `momentoAuthArtworkAlphaLight`/`Dark`, and a centered thick `MomentoGlassSurface` card (`maxWidth = 420.dp`, `momentoExtraLargeRadius`).
  - Replaced outer `Surface` wrappers with `Box` on `ServerScreen`, `LoginScreen`, and `ForcedPasswordChangeScreen`; migrated the unencrypted server dialog to `MomentoAlertDialog`.
- **Shell & Navigation Drawer (`MomentoApplication.kt`, `ShellOverlay.kt`)**:
  - Hoisted `shellBackdrop` and `showShellOverlay` above `ModalNavigationDrawer`, set drawer scrim alpha to `momentoModalScrimAlphaLight`/`Dark`, and rendered `MainNavigationDrawer` inside a transparent `ModalDrawerSheet` backed by a thick `MomentoGlassSurface` with explicit `showShellOverlay` and `shellBackdrop` parameters and monochrome `NavigationDrawerItemDefaults.colors(...)`.
  - Updated `ShellOverlay.kt` search placeholder color to `floatingColors.secondaryContent`.
- **Albums, Settings, Backup, and remaining screens**:
  - Passed `titleAction = null` to `MomentoPageScaffold` in `AlbumsScreen.kt`, `MomentoCollectionDetail.kt`, `SettingsScreen.kt`, `TrashScreen.kt`, `DeduplicateScreen.kt`, `FacesScreen.kt`, `PlacesScreen.kt`, `NativeMapScreen.kt`, and `AdminScreen.kt`.
  - Migrated all remaining `AlertDialog`, `ModalBottomSheet`, and `DropdownMenu` usages across `AlbumsScreen.kt`, `SettingsControlRow.kt`, `AccountSettingsSection.kt`, `MediaCacheSettingsSection.kt`, `BackupSettingsSection.kt`, `TrashScreen.kt`, `DeduplicateScreen.kt`, `FacesScreen.kt`, `AdminScreen.kt`, and `AdminUsersSection.kt`.

### 3. Documentation updates
- Updated the Android-specific entries in `docs/apple_glass_design.md` (§5.9, §6 Login row, §7.2 fallback and performance paragraphs, §8 Reduce transparency and Reduce motion rows) and linked to `docs/android_glass_plan.md`.
- Updated the Android bullets in `docs/branding.md` ("Glass chrome, scrims, and accessibility") for `BLUR`/`TINT`/`SOLID`, thick-material surfaces, and accessibility rules without changing any shared token names.

### 4. Tests
- Added JVM test `MomentoGlassTest.kt`; updated `MomentoThemeTest.kt`, `MomentoChromeTest.kt`, and `AndroidVisualQaMatrixTest.kt`.
- Added instrumented tests `MomentoGlassInstrumentedTest.kt` and `MomentoDialogsInstrumentedTest.kt`; updated `TimelineGlassPerformanceInstrumentedTest.kt`, `FloatingControlsInstrumentedTest.kt`, `MomentoChromeInstrumentedTest.kt`, and `MomentoPageScaffoldInstrumentedTest.kt`.

## Deviations From Plan

None.

Note on 8-bit color quantization in two JVM test assertions (`MomentoThemeTest.kt` and `AndroidVisualQaMatrixTest.kt`): Compose `Color` stores sRGB alpha in 8 bits (`0.84f -> 214/255 ≈ 0.8392f` and `0.90f -> 230/255 ≈ 0.9020f`), so the alpha inequality assertions include a `1f / 255f` rounding tolerance while keeping the exact token values `0.84f` and `0.90f` in `MomentoTheme.kt`.

## Test Commands and Results

All commands were run from `/home/zyin/dev/momento` with `TMPDIR`, `TEMP`, and `TMP` set to `$PWD/build/tmp`.

1. **Removed-symbol grep check (§5.4 #2)**:
   ```sh
   rg -n "LocalMomentoGlassEnabled|isMomentoGlassAvailable|momentoDialogContainerColor|ANIMATOR_DURATION_SCALE" src/android tests/android
   ```
   Result: **PASS** (no matches).

2. **Direct Material dialog/sheet/menu grep check (§3.6)**:
   ```sh
   rg -n "\b(AlertDialog|ModalBottomSheet|DropdownMenu)\(" src/android/app/src/main
   ```
   Result: **PASS** (matches only in `app/designsystem/MomentoDialogs.kt`: `ModalBottomSheet(` line 136 and `DropdownMenu(` line 163).

3. **Android verify (Docker)**:
   ```sh
   ./build_android_client.sh verify
   ```
   Result: **PASS** (`BUILD SUCCESSFUL in 45s`; debug APK compile, 273 JVM unit tests, androidTest compile, and Android lint all passed).

4. **Android instrumented tests (Docker + KVM API 35 emulator)**:
   ```sh
   ./build_android_client.sh instrumented-test
   ```
   Result: **PASS** (`BUILD SUCCESSFUL in 2m 3s`; **76/76 tests passed**, 0 skipped, 0 failed).
   - `MOMENTO_GLASS_PERF` output from `TimelineGlassPerformanceInstrumentedTest` logcat:
     ```
     MOMENTO_GLASS_PERF solidMs=294 tintMs=275 blurMs=255
     ```
   - `MomentoGlassInstrumentedTest` verified BLUR, TINT, SOLID optical output, elevated shadow center luminance over pure white, backdrop scroll freshness/phase update, and nested glass transparency.
   - `MomentoDialogsInstrumentedTest` verified `MomentoAlertDialog`, `MomentoModalBottomSheet`, and `MomentoDropdownMenu` across all three modes and verified `FLAG_BLUR_BEHIND` matches `WindowManager.isCrossWindowBlurEnabled`.

5. **Manual on-device verification (§5.4 #5 — not automated here)**:
   Not run (requires physical Z Fold 8 device). To verify manually: install via `./build_android_client.sh assemble-debug` and inspect Timeline, Viewer, Albums, Settings, and Login in light and dark themes with animations off, power-save on, and Samsung "Reduce transparency" enabled.

## Files Changed

### Created
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoDialogs.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoGlassTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoGlassInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoDialogsInstrumentedTest.kt`

### Modified
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoGlass.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoTheme.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoTokens.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoChrome.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoPageScaffold.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoSelectionDock.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoBrandMark.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/navigation/ShellOverlay.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/timeline/TimelineScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/timeline/TimelinePeriodPicker.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/albums/AlbumsScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/media/MomentoCollectionDetail.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/SettingsScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/SettingsControlRow.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/AccountSettingsSection.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/MediaCacheSettingsSection.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/settings/BackupSettingsSection.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/trash/TrashScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/deduplicate/DeduplicateScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/faces/FacesScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/places/PlacesScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/map/NativeMapScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/admin/AdminScreen.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/admin/AdminUsersSection.kt`
- `docs/apple_glass_design.md`
- `docs/branding.md`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoChromeTest.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/AndroidVisualQaMatrixTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/feature/timeline/TimelineGlassPerformanceInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/feature/timeline/FloatingControlsInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoChromeInstrumentedTest.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoPageScaffoldInstrumentedTest.kt`
