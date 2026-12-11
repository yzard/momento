# Momento UI R2 — Remove sidebar Sign out, move rail toggle to the bottom slot

Repo: `~/dev/momento` @ `7553fca` (clean, = origin/main). Investigation only; no source edited.

Skills loaded: general-coding, project-structure, apple-design, write-swift (all from
`~/.reviewer/skills/<name>/SKILL.md`, identical size to `~/dev/skills` copies).
Each skill links `../add-modify-codebase/references/client-navigation.md`; the brief forbids
loading add-modify-codebase, so I did not open that file. This change does not touch tab
state, page reloads, or editor overlays. Only the drawer chrome changes.

## Summary

| Platform | Sidebar Sign out | Rail toggle today | Settings Sign out | Action |
|---|---|---|---|---|
| Android | Yes. "Logout" item in the bottom slot of the shared drawer (permanent pane, collapsed rail, and phone modal drawer) | Top header row (permanent only) | Yes, with a confirmation dialog | Remove Logout; move the toggle into the bottom slot |
| iOS | Yes. "Logout" button in the bottom slot (all three modes) | Separate row under the brand header (permanent only) | Yes, with a confirmation dialog | Remove Logout; move the toggle into the bottom slot |
| Web | Icon button next to the account avatar in the footer (expanded only) | **Already at the bottom** (footer, after the version) | **No.** Web Settings has no sign out | **No change** (reasons below) |

Side benefit: on both mobile clients the sidebar Logout signed out immediately, with no
confirmation. The Settings path asks for confirmation first. So after this change the only
sign-out path on both clients asks for confirmation.

## 1. Android — current state (file:line)

File: `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`.
The brief says "MainNavigationDrawer / NavigationPane". The actual composable is
`NavigationDestinations`. One composable serves the permanent pane, the collapsed rail, and
the modal drawer.

- `:38` imports `Icons.AutoMirrored.Filled.Logout`. It is used only at `:911`.
- `:569` `permanent = permanentNavigation(...)`. `:634-653` builds `navigation`:
  - `:639` `collapsed = permanent && settings.navigationRailCollapsed`
  - `:640-642` `toggleRail` is non-null only when `permanent`. It persists
    `settingsStore.setNavigationRailCollapsed(!…)` (DataStore key `navigation_rail_collapsed`,
    default `true`, `core/data/SettingsStore.kt:53,60,71`).
  - `:651` `logout = performLogout`
- `:572-579` `performLogout` closes the modal drawer (`if (!permanent) drawerState.close()`),
  then calls `repository.logout { clearBackupStateForLogout(...) }`. Settings also uses it,
  via `ShellDestination` (`:683`, `:1025`, `:1059`).
- `:708-714` permanent: `PermanentDrawerSheet` width 80/280 dp. `:720-735` modal:
  `ModalDrawerSheet` 280 dp. Both pass `navigation()`.
- `:780-915` `NavigationDestinations(…, logout: () -> Unit)` (param `:788`).
  - **Top toggle**: header `Row` `:827-851`. Padding is 24 dp when `toggleRail == null`
    (modal), otherwise h 4/16 dp and v 8 dp. When collapsed, the row shows **only** the
    chevron. When expanded, it shows brand mark, "Momento", and chevron.
    `IconButton` `:843-850`: `KeyboardArrowRight`/`KeyboardArrowLeft`, contentDescription
    "Expand navigation" / "Collapse navigation".
  - Bottom slot `:908-912`: `HorizontalDivider()`, then a `Column(padding h 12dp)` holding
    `DrawerDestinationItem(SETTINGS)` `:910` and
    **`DrawerItem("Logout", Icons.AutoMirrored.Filled.Logout, …, logout)` `:911`**.
- `DrawerItem` `:960-988`: when collapsed, an icon-only 48 dp `Box` with `contentDescription = title`
  (`Role.Tab`). When expanded, a `NavigationDrawerItem` whose label is the title text (icon has null description).

Settings Sign out (Android):
- `feature/settings/AccountSettingsSection.kt:52-54` `TextButton` with "Sign out" and the Logout icon.
  `:63-78` confirmation dialog "Sign out?". Confirm calls `logout()`.
- `feature/settings/SettingsScreen.kt:28,59` threads `logout` through.
- Tests: `tests/android/instrumented/io/github/yzard/momento/feature/settings/AccountSettingsInstrumentedTest.kt:24-39`
  checks **layout only** (Sign out is below Change password and right-aligned). No test taps
  Sign out → dialog → logout. Repository logout behavior is covered by
  `tests/android/io/github/yzard/momento/core/data/MomentoRepositoryTest.kt:47` and
  `AuthenticationStateTest.kt:8`.

## 2. iOS — current state (file:line)

`src/ios/App/NavigationDrawer.swift`
- `:10` `toggleRail: (() -> Void)?`, `:12` `let logout: () -> Void`
- `:16-19` brand header. The brand mark is always shown, and the "Momento" title only when expanded.
- **Top toggle** `:20-29`: separate row under the header. Label/icon
  `chevron.forward`/`chevron.backward`, a11y label + `.help` "Expand navigation"/"Collapse navigation",
  identifier `navigationRailToggle`.
- Bottom slot `:56-61`: `Divider()`, `VStack(spacing: 4) { row(.settings); Logout button }.padding(12)`.
  **Logout** `:59-60` (`rectangle.portrait.and.arrow.right`, id `nav.Logout`).

`src/ios/App/MainShell.swift`
- `:67` `@AppStorage("navigation.railCollapsed") private var railCollapsed = true`
- `:72` `permanent = sizeClass == .regular && width >= 600`. `:77` permanent drawer 80/280.
  `:86` modal drawer.
- `:104-121` `drawer(width:permanent:)`: `collapsed: permanent && railCollapsed`,
  `toggleRail: permanent ? { railCollapsed.toggle() } : nil`, **`logout:` closure `:110-113`**
  (closes the modal drawer, then `Task { await model.logout(localOnly: false) }`). Glass background `:117-120`.

Settings Sign out (iOS): `src/ios/Feature/Settings/SettingsView.swift:75` button
(`signOut`). `:133-136` confirmation dialog with `confirmSignOut` and "Remove local session (offline)".
`AppModel.logout(localOnly:)` is at `src/ios/App/AppModel.swift:105`.
Tests: `tests/ios/UI/App/LaunchTests.swift:244-245,265,269,396-399,415-416` (layout + tap +
confirm). `tests/ios/UI/App/PhysicalBrowsingTests.swift:86-87` (layout).

## 3. Web — current state, and why it stays unchanged

`src/frontend/components/layout/Sidebar.tsx`
- Header `:339-347`: brand mark + title only. **There is no toggle at the top.**
- Footer `SidebarFooter` `:300-327`: Android download link, then `SidebarAccountControls`
  `:262-298` (avatar link to `/settings` + **Logout icon button `:285-295`, rendered only
  when expanded**), then the version and **`SidebarCollapseButton` `:323`** ("Collapse Sidebar" /
  "Expand Sidebar", `:243-260`).
- `src/frontend/components/layout/Layout.tsx:6-27` persists `momento.sidebarCollapsed`
  (default collapsed: `!== 'false'`).

The web sidebar stays as it is, for three reasons:
1. The toggle **already sits in the bottom slot** (`Sidebar.tsx:323`). The web layout already
   has the requested end state for the toggle.
2. **The web Settings page has no Sign out.** A grep of `src/frontend` finds `logout` only in
   `Sidebar.tsx:266-294`, `context/AuthContext.tsx`, and `api/auth.ts`. `pages/Settings.tsx` has none.
   The request is justified by "Settings already has it", and that is false on web. Removing
   the sidebar button would leave web with no way to sign out.
3. The layout is different: Logout is an inline icon next to the account avatar, and it is
   already hidden in the collapsed rail (`:285`).
   It is not a stand-alone bottom row like on Android/iOS.

If web parity is wanted later, the order is: add Sign out to web Settings first, then remove
the footer icon. That is a separate request. Existing web tests stay valid:
`tests/frontend/components/layout/Sidebar.test.tsx:56-57,71-72,81-84`,
`Layout.test.tsx:35-65`, `Header.test.tsx:23`.

## 4. Design

Principles applied:
- apple-design: familiarity/consistency. The same control sits in the same place in the pane
  and in the rail, at the bottom next to Settings, as on web. The chevron points the way the
  pane will move ("hint in the direction of the gesture").
- apple-design: hit targets keep the existing 48 dp/pt rows.
- general-coding: replace the obsolete API completely. Drop the `logout` parameter and update
  every caller. Do not add defaulted parameters.

Persistence keys and defaults do not change: `navigation_rail_collapsed` (default true),
`navigation.railCollapsed` (default true), `momento.sidebarCollapsed`. Glass surfaces,
widths (80/280), and window insets do not change.

### Android (`MomentoApplication.kt`)
1. Remove the `logout` parameter from `NavigationDestinations` (`:788`) and its argument at
   the call site (`:651`). Delete the Logout `DrawerItem` (`:911`) and the unused import (`:38`).
   Keep `performLogout`, because Settings still uses it (`:683`).
   - Optional cleanup: the `if (!permanent) drawerState.close()` in `performLogout` (`:574`)
     no longer does anything. Its only caller is Settings, where the modal drawer is already
     closed. Remove it, or keep it as a harmless guard. Recommendation: remove it.
2. Header row `:827-851`: delete the `IconButton` (`:843-850`). Then the header shows:
   - expanded (pane and modal): brand mark + "Momento", with the same 24 dp padding as the
     modal drawer has today (the reduced padding was only there to fit the 48 dp chevron);
   - collapsed rail: the **brand mark alone, centered** (36 dp, vertical padding about 16 dp).
     This matches iOS (`NavigationDrawer.swift:17-19`) and web (`Sidebar.tsx:345`), and it
     avoids an empty strip at the top of the rail.
   - Simplest form: `Row(Modifier.fillMaxWidth().padding(if (collapsed) PaddingValues(vertical = 16.dp) else PaddingValues(24.dp)), horizontalArrangement = if (collapsed) Center else spacedBy(12.dp))`,
     always containing `MomentoBrandMark(36.dp)`, plus the title only when `!collapsed`.
3. Bottom slot `:909-912`: after the Settings item, add the toggle when `toggleRail != null`:
   ```kotlin
   if (toggleRail != null) DrawerItem(
       if (collapsed) "Expand navigation" else "Collapse navigation",
       if (collapsed) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
       false, collapsed, drawerItemColors, toggleRail,
   )
   ```
   This reuses the existing `DrawerItem`, so it has the 48 dp icon cell in the rail and a full
   row in the pane. The accessible name is unchanged ("Expand navigation"/"Collapse navigation").
   In the rail it is the icon's `contentDescription`. In the pane it is the visible label
   text. The modal drawer passes `toggleRail = null`, so it shows only Settings.
4. No changes to `DrawerGroup` rail-expansion behavior (`:860-862`, `:879-880`, `:895-897`).

### iOS
1. `NavigationDrawer.swift`: delete `let logout` (`:12`) and the Logout button (`:59-60`).
   Move the `if let toggleRail { … }` block (`:20-29`) unchanged into the bottom
   `VStack` right after `row(.settings)` (`:58`). Keep the label, icon, `.help`,
   `accessibilityLabel`, and identifier `navigationRailToggle` as they are. The header
   (`:16-19`) already shows the brand mark when collapsed, so it needs no change.
2. `MainShell.swift`: remove the `logout:` argument (`:110-113`). This also removes an
   unstructured `Task {}` from the shell closure. There is no new state or concurrency, and
   `toggleRail` stays a plain optional closure (write-swift: simplest single-threaded form).
3. Behavior is unchanged: `railCollapsed` animation, glass background, modal drawer gestures.

### Web
No change (see §3).

## 5. Codex file list

Edit:
1. `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
2. `src/ios/App/NavigationDrawer.swift`
3. `src/ios/App/MainShell.swift`
4. `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
5. `tests/ios/UI/App/LaunchTests.swift`
6. `tests/ios/UI/App/PhysicalBrowsingTests.swift`

Do not touch: `src/frontend/**`, `tests/frontend/**`, Settings sources, `SettingsStore.kt`, docs
(no doc describes the sidebar Logout or the toggle position. I grepped `docs/`).

Layout (project-structure): the files stay in place. `MomentoApplication.kt` is in `app/`,
and its navigation test is in `tests/android/instrumented/.../app/navigation/`. That is the
existing, established mapping. This change adds no new source file, so no migration is
triggered. Do not move `NavigationDestinations` as part of this change.

## 6. Test plan

### Android (`./build_android_client.sh instrumented-test`; Docker only, never host Gradle/ADB)
Extend `AdaptiveNavigationInstrumentedTest` (current flow `:118-145`):
- Phone modal drawer (after `menu.performClick()`, `:120`): assert no node has text or
  contentDescription "Logout"/"Sign out", and that "Settings" exists.
  Assert no "Expand navigation"/"Collapse navigation" node. Keep `saveScreenshot("phone-drawer")`.
- Landscape rail (`:129-134`): assert "Logout" is absent. Get the bounds of
  `onNodeWithContentDescription("Expand navigation")` and `onNodeWithContentDescription("Settings")`.
  Assert toggle.top >= settings.bottom, and toggle.bottom is in the lower part of the panel
  (e.g. `> panel.top + panel.height/2`). Keep `saveScreenshot("landscape-rail")`.
- Expand (`:135`): unchanged, because the contentDescription still matches in the rail.
- Landscape pane (`:136-141`): the toggle is now a labelled `NavigationDrawerItem`, so **change
  `:141`** to `rule.onNodeWithText("Collapse navigation").performClick()`. Before clicking,
  assert that its bounds are below `onNodeWithText("Settings")` and that "Logout" is absent.
  Keep `saveScreenshot("landscape-pane")`.
- Persistence assertions stay as they are: `:139` and the `:149` restore.
- Optional, to cover the meaningful failure path: tap Settings → "Sign out" → assert the
  dialog "Sign out?" appears. Nothing covers this tap path today. With the sidebar Logout
  gone, Settings is the only sign-out entry point. Cancel the dialog so the fixture session
  is not destroyed.
- Re-run `AccountSettingsInstrumentedTest` (unchanged) and `./build_android_client.sh verify`
  (lint/unit tests, which catch the unused import and unused parameter).

### iOS (needs macOS/Xcode; cannot run on this Linux host, so report it as unverified)
- `LaunchTests.swift:104`: change to `XCTAssertFalse(app.buttons["nav.Logout"].exists)`, and
  assert `app.buttons["navigationRailToggle"]` does not exist in the phone drawer.
- `PhysicalBrowsingTests.swift:49-60` (landscape): inside `if toggle.exists`, assert
  `toggle.frame.minY >= app.buttons["nav.Settings"].frame.maxY` and that `nav.Logout` is
  absent, both before and after the tap (rail and pane). The relaunch persistence check
  (`:56-59`) stays.
- Existing Settings sign-out coverage stays: `LaunchTests.swift:265-269,415-416`.

### Web
No code change. Optionally run `pnpm` frontend tests for `Sidebar.test.tsx`/`Layout.test.tsx`
as a sanity check. They must pass unchanged.

### Screenshots (store under `~/momento_notes/ui-r2/shots/`)
Android, from instrumented-test output (`additionalTestOutputDir/navigation/`):
- `phone-drawer.png`: Settings is the last row, with no Logout and no toggle.
- `landscape-rail.png`: brand mark at the top, then icons, then Settings, then a `>` chevron at the bottom.
- `landscape-pane.png`: "Momento" header, with "Collapse navigation" `<` below Settings at the bottom.
- Optional: `landscape-rail-dark.png` to check the glass contrast of the chevron row.
iOS (XCTest attachments): the "Android parity drawer" (phone), and "Timeline landscape" in
both rail and pane states.
Before/after pairs: take the "before" shots from `7553fca` so the review shows the toggle
moving from top to bottom and the Logout row disappearing.

## 7. Risks / notes
- Android pane: the toggle row uses `NavigationDrawerItem`, so TalkBack announces it the same
  way as the destination items (tab-like). It was already like this for the Logout row, so this
  is not a regression. A dedicated `Role.Button` would need a new `DrawerItem` parameter and
  explicit decisions at all of its callers. That is out of the minimal scope.
- iOS: `label()` already handles both collapsed and expanded, so the moved toggle gets the 48 pt row/cell automatically.
- No server, API, schema, or config impact.
