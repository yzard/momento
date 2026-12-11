# Momento UI R1 — investigation (reviewer)

Repo: `~/dev/momento` @ `ec9cd8f` (clean, = origin/main). Investigation only: no source edits, no commit, no push.
Android paths below are relative to `src/android/app/src/main/java/io/github/yzard/momento/`.

**Summary:** The screenshot is the **native Android app**. Bug 1 is Android-only: a Material3 `DatePicker` was given a transparent container color. Bug 2 affects Android and iOS. The web mobile drawer is already full height with no rounded corners. Bug 3 needs new code on Android and iOS. Web already has a permanent left sidebar that collapses at ≥768px, but it does not save the collapsed state.

---

## 1. Root causes

### Bug 1 — the year picker shows over the month calendar (Android)

- **Where:** `feature/timeline/TimelinePeriodPicker.kt:104-140`, `DayPickerDialog` (used for the Day period).
- **Cause:** line **137** passes `colors = DatePickerDefaults.colors(containerColor = Color.Transparent)` to the M3 `DatePicker`. Line 121 gives the dialog surface a separate colors object with the glass `thickFill`.
- **How the M3 DatePicker draws** (`compose-bom 2024.12.01` → material3 1.3.x; read from the androidx-main source of `DatePickerContent` / `YearPicker`):
  - The month calendar (`WeekDays` + `HorizontalMonthsList`) **stays composed** in a `Box`.
  - The year grid is drawn **on top of the calendar** in `AnimatedVisibility(visible = yearPickerVisible, …)`.
  - The only thing that hides the calendar is `YearPicker`'s `LazyVerticalGrid(modifier = modifier.background(colors.containerColor))`. Unselected year cells are `Color.Transparent`.
  - With `containerColor = Transparent`, nothing in the year overlay is opaque. When the user taps the "2026年10月 ▲" header, the year grid appears and the October calendar shows through it. That matches the screenshot exactly.
  - This is not a failed view-mode transition. The mode switches correctly; the overlay is transparent.
- **Fill colors:** `thickFill` is translucent in BLUR/TINT modes (`designsystem/MomentoTheme.kt:143-157`). Reusing it as the picker's container color would still let the calendar show through, only fainter.
- **Year scroll position:**
  - M3 sets `initialFirstVisibleItemIndex = max(0, displayedYear - yearRange.first - 3)`. The displayed year appears in the 2nd row and is highlighted (`selected = year == displayedYear`). The range here is `pickerYearRange` = 1900..2100 (`TimelinePeriodPicker.kt:344`).
  - From the code, opening the year view in Oct 2026 should show 2023 in the first row, not 2029. The 2029 start in the screenshot probably comes from the user scrolling or flinging while the transparent overlay made it confusing. I could not reproduce it from code alone (unverified).
  - After the fix, the current/displayed year is highlighted and near the top. If the requirement is "centered", M3 does not allow it; a custom year mode would be needed (see the alternative below).
- **Other pickers are fine:**
  - The Week, Month and Year pickers (`WeekPickerDialog`, `MonthPickerDialog`, `YearPickerDialog`, lines 142-258) are custom `MomentoAlertDialog` + `LazyVerticalGrid` views with one view each, so they cannot overlap.
  - `YearPickerDialog` already scrolls to the selected year's row (line 234-235) and highlights it.
- **The Day/Week/Month/Year dock is not involved.** `app/navigation/ShellOverlay.kt:189-196` (`TimelinePeriodDock`) only chooses which dialog opens (`TimelinePeriodPicker`, line 96-101).

### Bug 2 — the drawer is not edge-to-edge

**Android** — `app/MomentoApplication.kt`, `MainNavigationDrawer` (line ~735+):
- `drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp)` (line **756-759**, `momentoExtraLargeRadius` = 28dp in `designsystem/MomentoTokens.kt:57`). This rounds the top and bottom corners.
- `ModalDrawerSheet(drawerContainerColor = Color.Transparent, …)` (line **771-777**). The visible panel is a `MomentoGlassSurface(Modifier.fillMaxSize(), shape = drawerShape)` (line **781-788**) placed inside the sheet's *content* slot.
  - M3 `DrawerSheet` applies `Modifier.windowInsetsPadding(windowInsets)` to the content Column, with default `DrawerDefaults.windowInsets` = system bars, Vertical + Start. Only the sheet's own Surface fills the full height, and that Surface is transparent here.
  - So the visible glass panel starts below the status bar and ends above the navigation bar: a floating card with rounded corners. `enableEdgeToEdge()` is on (`app/MainActivity.kt:28`), so the bars themselves are transparent and the gap shows.
  - The gesture/back behavior is fine.

**iOS** — `src/ios/App/MainShell.swift`:
- `NavigationDrawer` is inside `GeometryReader` (line 69). GeometryReader respects the safe area, and there is no `.ignoresSafeArea()`.
- `.frame(maxHeight: .infinity)` (117) stops at the safe-area edges.
- `.glassEffect(.regular, in: .rect(cornerRadius: InterfaceMetrics.radiusLarge /*20*/, style: .continuous))` (line **118**) rounds **all four** corners. The result is a detached card that does not reach the top or bottom.
- The scrim at line ~108 ignores the safe area correctly.

**Web** — not affected:
- The mobile drawer `components/layout/Sidebar.tsx:383-398` uses `fixed inset-y-0 left-0 h-full`, and `GlassSurface` adds no rounded corners.
- Optional: confirm that the safe-area padding is inside the drawer (it only matters for PWA/iOS Safari).

### Bug 3 — large screens have no permanent leading navigation

**Android:**
- There is no window-size handling for navigation. `MainShell` (`app/MomentoApplication.kt:541-713`) always uses `ModalNavigationDrawer` (line 621).
- The drawer can only be opened by:
  - the menu FAB at **BottomStart** of `ShellOverlay` (`app/navigation/ShellOverlay.kt:116-123`), which explains "drawer from bottom", or
  - an edge swipe that only works on Collection routes (line 624-625).
- Nothing changes at ≥600/840dp. The only width logic is padding in `designsystem/MomentoPageScaffold.kt:45-49` and viewer chrome (`<600`).

**iOS:**
- `MainShell` always uses an overlay drawer (`navigationOpen` state, line 107-125). It opens from "Library" buttons placed at the bottom-leading corner (`MainShell.swift:89`, `Feature/Library/TimelineView.swift:115`).
- No `horizontalSizeClass` is read in the shell. It is only used in the viewer.

**Web:**
- Already permanent on the left at `md` (≥768px) with a collapse to an icon-only `md:w-20` rail (`Sidebar.tsx:384-386`).
- Collapsed state is not saved: `Layout.tsx:7` `useState(true)`.

---

## 2. Proposed fix design (minimal; no backend)

### Bug 1 (Android) — `TimelinePeriodPicker.kt` `DayPickerDialog`

1. Compute one **opaque** container color:
   `val pickerContainer = thickFill.compositeOver(colors.container /* or MaterialTheme.colorScheme.surfaceContainerHigh */)`.
2. Use it for **both** `DatePickerDialog(colors = DatePickerDefaults.colors(containerColor = pickerContainer))` and `DatePicker(colors = DatePickerDefaults.colors(containerColor = pickerContainer))`. Keep the other color slots as they are.
3. Result: the year overlay is opaque, so only one view is visible. There is no seam between the dialog padding and the picker body.
4. Trade-off: the Day picker loses translucency, but it already looks like a thick panel. Keep `MomentoDialogWindowBlur()` so the window behind is still blurred.

Alternative (only if glass translucency must stay): replace the M3 DatePicker with a custom picker that has an explicit `enum PickerMode { CALENDAR, YEAR }`, rendered with `when(mode)` / `Crossfade`, so the views are never stacked. The year grid would scroll to and center `displayedYear` with `animateScrollToItem`. This is much more code; not recommended for R1.

Add a pure helper, e.g. `internal fun opaquePickerContainer(fill: Color, base: Color): Color`, and a unit test that asserts `alpha == 1f` for every glass mode/theme. This pins the regression without testing implementation structure.

### Bug 2 (Android) — `MomentoApplication.kt` `MainNavigationDrawer`

- Change `drawerShape` to `RectangleShape`. If a trailing edge treatment is wanted, keep only a hairline border, with no top/bottom rounding.
- Make the glass reach the screen edges:
  - pass `windowInsets = WindowInsets(0)` to `ModalDrawerSheet`, so `MomentoGlassSurface(fillMaxSize)` covers the status and navigation bar areas;
  - inside the glass, wrap the `Column` with `Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))`, so the header and the Logout row stay clear of the bars and cutout.
- Equivalent option: keep the M3 container non-transparent. The approach above preserves the glass look.

### Bug 2 (iOS) — `MainShell.swift:112-124`

- Change to `.glassEffect(.regular, in: .rect)` (square corners).
- Extend the background over the safe area while the content stays inside it:
  `NavigationDrawer(...).frame(width:…).frame(maxHeight: .infinity).background { Color.clear.glassEffect(.regular, in: .rect).ignoresSafeArea(edges: [.vertical, .leading]) }`
- Or apply `.ignoresSafeArea(edges: .vertical)` to the glass container and add `.safeAreaPadding` inside `NavigationDrawer`.
- Remove the all-corner `radiusLarge` shape.

### Bug 3 (Android) — adaptive shell in `MainShell`

- **Breakpoint helper:** add a pure function, e.g. in `app/navigation/MainShellState.kt` or a new `app/navigation/NavigationLayout.kt`, so it can be unit-tested:
  `fun permanentNavigation(widthDp: Int, heightDp: Int): Boolean = widthDp >= 840 || (widthDp >= 600 && widthDp > heightDp)`
  - Read the values from `LocalConfiguration.current.screenWidthDp/screenHeightDp`. This avoids adding a `material3-window-size-class` / `adaptive` dependency, matches the current `<600`/`<840` breakpoints, and covers the Fold landscape case (~1024×713dp → permanent).
- **When permanent:**
  - Render `Row { NavigationPane(collapsed); Box(Modifier.weight(1f)) { existing content } }` **instead of** `ModalNavigationDrawer`.
  - `NavigationPane` is `PermanentDrawerSheet` (280dp) when expanded, or a ~80dp icon rail when collapsed. Reuse the destination list and icons from `MainNavigationDrawer`; extract a shared `NavigationDestinationsList(collapsed: Boolean, …)` rather than duplicating it.
  - In icon-only mode:
    - show the top-level items only: Timeline, collections, Utility, Trash, Admin, Settings, Logout;
    - set `contentDescription` to the label;
    - tapping a group header (Utility/Admin/Timeline subpages) expands the rail or navigates to the group's default.
  - Add a collapse/expand toggle button (chevron) at the top of the pane.
  - Disable the drawer gestures and the `BackHandler(drawerState.isOpen)`.
  - `ShellOverlay`: hide the BottomStart menu FAB (pass `showMenuButton = false`, or `openMenu = null`) so the period dock and search stay centered in the content area.
  - Insets: the pane applies `safeDrawing.only(Vertical + Start)`. Content gets `Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Start))` so `ShellOverlay`/pages don't pad the start edge twice.
  - `ViewerScreen` stays outside the Row (full screen), as it does today.
- **Persist the collapsed state:** in `core/data/SettingsStore.kt` (DataStore `momento_settings` already exists, line 25/47) add `booleanPreferencesKey("navigation_rail_collapsed")`, exposed on `Settings` plus a setter. Default: expanded (or collapsed, to match the web default `true`; pick one and document it).
- **When not permanent** (phone portrait, small windows): keep `ModalNavigationDrawer` with the Bug 2 fixes.

### Bug 3 (iOS) — `MainShell.swift`

- `@Environment(\.horizontalSizeClass)`; `permanent = sizeClass == .regular && geometry.size.width >= 600`. This covers iPad and Plus/Max phones in landscape. Optionally also require `width > height`, to match Android.
- When permanent:
  - use `HStack(spacing: 0) { NavigationDrawer(selected:…, collapsed: railCollapsed, …).frame(width: railCollapsed ? 80 : 280).background(glass rect, ignoresSafeArea vertical+leading); contentZStack }`;
  - do not use the scrim or the `navigationOpen` overlay, and disable the edge-swipe gesture;
  - keep `.environment(\.openLibrary, …)` working: in permanent mode it toggles `railCollapsed`, or the "Library" buttons are hidden (`MainShell.swift:89`, `TimelineView.swift:115`). Pass a `\.navigationPermanent` environment value to hide them.
- `NavigationDrawer.swift`: add `collapsed: Bool`.
  - `label()` shows only the icon, plus `.accessibilityLabel(title)` / `.help(title)`.
  - Groups render icon-only; expanding a group while collapsed sets `railCollapsed = false`.
  - The brand row shows the mark only.
  - Add a collapse toggle row.
- Persist with `@AppStorage("navigation.railCollapsed")`.

### Web (parity; small)

- `Layout.tsx:7`: save `isSidebarCollapsed` to `localStorage` (key e.g. `momento.sidebarCollapsed`), with the initial value read through a `try/catch`-guarded helper.
- No other web layout changes are needed; Bug 1 does not exist on web.

---

## 3. Breakpoints currently in use

| Platform | Where | Value |
|---|---|---|
| Android | `designsystem/MomentoPageScaffold.kt:45-49` | page padding `<600` → 12, `<840` → 20, else 28 (`screenWidthDp`) |
| Android | `feature/viewer/ViewerChrome.kt:262`, `ViewerScreen.kt:288` | `screenWidthDp < 600` = compact viewer |
| Android | `ViewerScreen.kt:308` | orientation landscape |
| Android tests | `tests/android/.../designsystem/AndroidVisualQaMatrixTest.kt:11-12` | matrix includes 840×1180, 1180×840 |
| Android nav | — | **none** (always modal drawer) |
| iOS | `Feature/Viewer/MediaViewer.swift:35`, `ViewerFilmstrip.swift:8` | `horizontalSizeClass == .compact` (viewer only) |
| iOS nav | `MainShell.swift:116` | drawer width `min(280, width-48)`; no size-class logic |
| Web | Tailwind default screens (`tailwind.config` only overrides `container.2xl`) | `sm 640 / md 768 / lg 1024 / xl 1280`; nav switches at `md` (`Sidebar.tsx:384-386`, `Layout.tsx:16`, `Header.tsx:8` `md:hidden`) |

---

## 4. Files Codex should edit

**Android:**
- `src/android/.../feature/timeline/TimelinePeriodPicker.kt` — Bug 1 (opaque container for dialog + DatePicker, helper).
- `src/android/.../app/MomentoApplication.kt` — Bug 2 (drawer shape and insets), Bug 3 (adaptive shell: Row + permanent pane vs `ModalNavigationDrawer`; extract the shared destination list; disable gestures/BackHandler when permanent).
- `src/android/.../app/navigation/ShellOverlay.kt` — hide the menu FAB when navigation is permanent.
- `src/android/.../app/navigation/MainShellState.kt` (or a new `app/navigation/NavigationLayout.kt`) — pure `permanentNavigation(widthDp, heightDp)`.
- `src/android/.../core/data/SettingsStore.kt` — `navigation_rail_collapsed` preference.
- Tests:
  - `tests/android/io/github/yzard/momento/feature/timeline/TimelinePeriodPickerTest.kt`
  - `tests/android/.../app/navigation/` (new `NavigationLayoutTest.kt` or `MainShellStateTest.kt`)
  - instrumented: `tests/android/instrumented/.../app/navigation/` (rail/drawer test) and the existing `TimelineSearchInstrumentedTest` / `SelectionDockInstrumentedTest`, if the menu button tag `timeline-menu-button` changes.

**iOS:**
- `src/ios/App/MainShell.swift` — Bug 2 and Bug 3.
- `src/ios/App/NavigationDrawer.swift` — collapsed/icon-only mode and toggle.
- `src/ios/Feature/Library/TimelineView.swift` — hide or retarget the Library button when permanent (line 115).
- Possibly `src/ios/Core/Interface/InterfaceMetrics.swift` — rail widths.
- Tests: `tests/ios/UI/App/*` (UI tests, if present for the drawer).

**Web (optional parity):**
- `src/frontend/components/layout/Layout.tsx` — save the collapsed state.
- Test: `tests/frontend/components/layout/Layout.test.tsx`.

---

## 5. Test / verification plan

**Android** (Docker only: `./build_android_client.sh`; never host gradle/adb):
- `./build_android_client.sh verify` — unit tests + lint. New unit tests:
  - `opaquePickerContainer(...)` has alpha 1 for SOLID/TINT/BLUR × light/dark.
  - `permanentNavigation`: 411×914 → false; 914×411 → true; 600×900 portrait → false; 1024×713 → true; 840×1180 → true.
  - SettingsStore saves the rail-collapsed state, if covered by existing store tests.
- `./build_android_client.sh instrumented-test` — Compose tests:
  - Day picker: open the year view (click the header's year/month toggle); assert the year cell for the displayed year `isSelected`. Assert the weekday header nodes are not displayed, or are covered by an opaque node; a screenshot check is more reliable.
  - Drawer at a phone size: sheet bounds top == 0 and bottom == root height.
  - Shell at a 1024×713 test size (`DeviceConfigurationOverride` / `ForcedSize`): permanent pane present, menu FAB absent, collapse toggle changes width to ~80dp.
- `./build_android_client.sh assemble-debug` → install on the Fold manually (the user does this). Check:
  - Fold landscape: Day picker → tap the year header → only the year grid is visible, with 2026 highlighted.
  - Permanent left rail; collapse persists after an app restart.
  - Folded/phone portrait: modal drawer flush top/bottom with square corners.

**iOS:**
- Cannot build on Linux. No `swift`/`swiftc` toolchain was found on this host (`which swiftc swift` is empty), so a syntax check is not possible here.
- Verification: code review only, then the user builds in Xcode and checks:
  - iPhone portrait: drawer is full height with square corners;
  - iPad / iPhone Max landscape: permanent rail that collapses, state saved;
  - existing UI tests under `tests/ios/UI`.

**Web** (only if Layout is changed):
- From `src/frontend`, with `TMPDIR` set to `build/tmp`: `pnpm test` (vitest), `pnpm lint`, `pnpm format:check`, `tsc --noEmit` / the build typecheck.
- Optional vite screenshots at 1440×900, 1024×713 and 390×844 to confirm the collapse persists across a reload.

---

## 6. Does Android native code need changes?

**Yes.** All three bugs in the screenshot come from native Compose code; there is no WebView. Fixing the web UI alone would change nothing on the Fold:
- Bug 1 is the M3 `DatePicker` with `containerColor = Transparent`.
- Bug 2 is the `ModalDrawerSheet` with a transparent container plus inset padding and rounded corners.
- Bug 3 is the missing adaptive navigation in `MainShell`.

iOS needs the matching Bug 2 and Bug 3 changes in SwiftUI. iOS has no Bug 1: it uses the system `DatePicker` in a `Form` sheet (`TimelineView.swift:182-198`). Web needs only optional persistence of the collapsed state.

---

## Before-state notes

- Android picker dialog: `DayPickerDialog` uses `DatePickerDialog(colors = containerColor thickFill)` and `DatePicker(colors = containerColor Transparent)`. Week/Month/Year use custom `MomentoAlertDialog` grids.
- Android drawer: `ModalDrawerSheet(width 280dp, drawerShape RoundedCornerShape(topEnd 28, bottomEnd 28), container Transparent, tonalElevation 0)` containing `MomentoGlassSurface(THICK, fillMaxSize, same shape)`; scrim alpha 0.32 light / 0.55 dark. Opened by the BottomStart FAB (`testTag timeline-menu-button`) or an edge swipe on Collection routes (not Map).
- iOS drawer: overlay `ZStack` with `Color.black.opacity(0.3)` scrim, width `min(280, w-48)`, `glassEffect(.regular, rect r=20 continuous)`, move-from-leading transition, swipe open from the x<20 edge, swipe close at < -60.
- Web: permanent sidebar ≥768px (w-72 / collapsed w-20, default collapsed, not saved); mobile overlay drawer full height, `shadow-float`, glass thick.
- M3 source facts were read from androidx-main `DatePicker.kt` and the Android `DatePickerDialog`. The project's 1.3.x may differ in animation specs; the overlay/background structure has existed since 1.0. I did not check the exact 1.3.1 jar locally because Gradle caches are removed after each Docker build.
