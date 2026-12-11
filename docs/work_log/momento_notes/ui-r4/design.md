# Momento UI R4: navigation background matches content (design)

Repo: `~/dev/momento` at `b2f220b57173655b8c3c4d91141e48a880a50597` (main = origin/main, clean).
This is a design-only pass. I did not edit source, commit, push, deploy, capture new screenshots, or contact another machine.

## Skill files opened

- `/home/zyin/.reviewer/skills/general-coding/SKILL.md`
- `/home/zyin/.reviewer/skills/project-structure/SKILL.md`
- I did not open `apple-design`. The brief asks for a Google Photos / Material look, and the contrast numbers below come from WCAG luminance math. The skill would not change the decision.
- I did not open `add-modify-codebase`, as the brief instructs. Both skills link to its `references/client-navigation.md` for tab and editor flows. This change only restyles navigation, so that contract does not apply.

Repository instructions read: `AGENTS.md`, plus the Android and frontend command sections of `docs/development.md`.

## Summary

| Surface | Current state at b2f220b | Change? |
|---|---|---|
| Android permanent rail (80dp) and pane (280dp) | Glass panel: translucent `#1C1C1E` / white fill, a 1dp outline border on all four edges, and a 1px top highlight line | **Yes.** Use a plain `colorScheme.background` container with no border, glass, or elevation |
| Android phone modal drawer | The same glass panel over a scrim | **No.** Keep it as a sheet (reason in §4) |
| Web desktop sidebar (expanded `w-72`, collapsed `w-20`) | `bg-sidebar` (97% / 6% lightness) and a `hairline-r` right divider | **Yes.** Use `bg-background` and remove `hairline-r` |
| Web mobile sheet | `GlassSurface` thick with `shadow-float` | **No.** Keep it as a sheet. Change only its `md:` fallback token |

Web does **not** already match the content. The r3 capture `ui-r3/shots/web-sidebar-collapsed-after.png` shows a visible `#F7F7F7` strip against the white content.

---

## 1. Android rail and pane backgrounds (file:line)

All paths are under `src/android/app/src/main/java/io/github/yzard/momento/app/`.

- `MomentoApplication.kt:712`: the outer shell is `Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))`.
- `MomentoApplication.kt:713-724` (permanent case):
  `PermanentDrawerSheet(width = if (railCollapsed) 80.dp else 280.dp, drawerShape = RectangleShape, drawerContainerColor = Color.Transparent, drawerContentColor = momentoGlassPanelColors().content, windowInsets = 0)`.
  The sheet itself is transparent and adds no tonal elevation (M3 `PermanentDrawerElevation` is 0dp, and a transparent container gets no tonal overlay).
- `MomentoApplication.kt:726-739` (modal case): `ModalNavigationDrawer(scrimColor = Color.Black.copy(alpha = momentoModalScrimAlpha{Light,Dark}))` holds a `ModalDrawerSheet(280.dp, transparent, drawerTonalElevation = 0.dp)`.
- **The source of the visible panel is `MomentoApplication.kt:820-827`.** `NavigationDestinations` wraps everything in
  `MomentoGlassSurface(modifier = fillMaxSize().testTag("navigation-panel"), shape = RectangleShape, material = THICK, fillOverride = null, elevated = false, backdrop = backdrop)`.
  In permanent mode `backdrop` is `null` (`MomentoApplication.kt:651`: `backdrop = if (showShellOverlay && !permanent) shellBackdrop else null`). As a result, `momentoSurfaceMode` (`designsystem/MomentoGlass.kt:110-115`) yields TINT, or SOLID when Reduce Transparency is on. `MomentoGlassSurface` (`designsystem/MomentoGlass.kt:301-353`) then draws:
  - fill `tintThickContainer` (`designsystem/MomentoTheme.kt:131`): dark `#1C1C1E @ 0.88` ≈ `#191919` over black, light `White @ 0.90` (SOLID mode: `container`, `:127`);
  - **`border = BorderStroke(1.dp, colors.outline)`** (`MomentoGlass.kt:333`): dark `White @ 0.30`, light `Black @ 0.20` (`MomentoTheme.kt:135`), drawn on all four edges. The right edge of this border is the vertical divider in `ui-r2/shots/landscape-rail.png` and `landscape-pane.png`;
  - a 1px top highlight line in non-SOLID modes (`MomentoGlass.kt:347-349`, `drawGlassHighlight`);
  - `tonalElevation = 0.dp` and `shadowElevation = 0` (`elevated = false`). The panel has no tonal elevation. The separation comes from the fill and the border.
- Footer separator `HorizontalDivider()` (`MomentoApplication.kt:899`, default color `outlineVariant`) sits between the destinations list and Settings/toggle. It is internal to the navigation, not a rail/content boundary. **Keep it.** It matches the web footer's `border-t`, which a test asserts (§6).

## 2. Theme tokens: content vs header vs rail

`designsystem/MomentoTheme.kt`:

| Token | Light | Dark | Used by |
|---|---|---|---|
| `colorScheme.background` | `#FFFFFF` (`:39`) | `#000000` (`:78`) | shell `Box` (`MomentoApplication.kt:712`), page `Box` (`:671`), page scaffold content (`designsystem/MomentoPageScaffold.kt:85`) |
| `colorScheme.surface` | `#FFFFFF` (`:41`) | `#000000` (`:80`) | (equal to background) |
| `momentoGlassPanelColors().tintThickContainer` | White@0.90 | `#1C1C1E`@0.88 | **rail/pane/drawer fill today** |
| `momentoGlassPanelColors().outline` | Black@0.20 | White@0.30 | **rail/pane/drawer border today** |
| `momentoGlassPanelColors().content` | Black | White | nav icon/text tint (`MomentoApplication.kt:719,737,813-818,971,993`) |
| `momentoGlassPanelColors().selected` | Black@0.12 | White@0.22 | nav selected highlight |
| Header: `MomentoGlassBar` → `MomentoHeaderBackdrop` (`designsystem/MomentoGlass.kt:404-442`, used by `MomentoPageScaffold.kt:97`) | `glassContainer` White@0.72 gradient → transparent | `#1C1C1E`@0.70 gradient → transparent | page header (content side only) |

Target: the rail/pane must use **`MaterialTheme.colorScheme.background`**, the same token as the content.

Header residual (do not change in this round): in dark mode the page header is a vertical gradient that starts at about `#141414` over black and fades to transparent. Its contrast against pure black is about 1.1:1. It exists for legibility when photos scroll under it, and it belongs to the content area in both the old and new layouts. After the fix the rail is pure black next to that faint top gradient. The AFTER dark shots must show whether a seam is visible at the rail edge near the top. If it is, report it as a follow-up item. Do not widen this change.

## 3. Selected-item highlight

- Collapsed rail: `RailItem` (`MomentoApplication.kt:975-992`): `background(if (selected) panel.selected else Transparent, MaterialTheme.shapes.large)`, a rounded rectangle 48dp tall (36dp for sub-items) inside 8dp side padding. Icons always use `panel.content`.
- Expanded pane and modal: `NavigationDrawerItem` with `NavigationDrawerItemDefaults.colors(selectedContainerColor = colors.selected, unselected = Transparent, icon/text = colors.content)` (`MomentoApplication.kt:809-819`, `:1024-1033`). This uses the M3 default pill shape.

Contrast (WCAG relative luminance; computed):

| | Highlight vs. surrounding | Icon/text on highlight |
|---|---|---|
| Light, before (panel ≈ white) | `#E0E0E0` vs white: **1.32:1** | black on `#E0E0E0`: 16.0:1 |
| Light, after (white bg) | unchanged: **1.32:1** | 16.0:1 |
| Dark, before (panel ≈ `#191919`) | `#4B4B4B` vs `#191919`: 2.03:1 | white on it: ~8:1 |
| Dark, after (black bg) | `#383838` vs black: **1.79:1** | white on `#383838`: **11.7:1** |

Decision: **keep `momentoGlassPanelColors().selected` unchanged.** The light result is identical to what users see today. Dark becomes slightly subtler, and that matches the reference's "subtle rounded highlight". Icon and label contrast stays at or above 11.7:1 in both themes. Do not add indicators, outlines, or other chrome. If the user later wants a stronger dark highlight, change the single `selected` token. That is out of scope here.

## 4. Phone / modal drawer: keep the sheet

`ModalDrawerSheet` + `NavigationDestinations` with `backdrop = shellBackdrop` (`MomentoApplication.kt:651, 727-739`). On Collection routes this is blurred glass in BLUR mode. Otherwise it is TINT/SOLID with the same 1dp outline.

Recommendation: **no change.** The modal drawer slides over live content and dims it with a scrim (`momentoModalScrimAlpha{Light,Dark}` 0.32/0.55). A sheet needs its own surface and edge to read as a temporary layer. If it shared the content background, the drawer and the dimmed content would look the same, and the edge would be hard to see during the swipe gesture. The user's request and the reference cover only the persistent tablet rail. Google Photos' phone drawer also stays a sheet. The design must preserve this through an explicit choice at the call site (see §7), not as a side effect.

## 5. Web sidebar (src/frontend)

- `src/frontend/components/layout/Sidebar.tsx:386-390` `sharedClasses`: `w-72` expanded, `md:w-20` collapsed. Keep these.
- **`Sidebar.tsx:404`**: desktop/permanent `<aside className={cn(sharedClasses, 'hairline-r bg-sidebar')}>`. This gives a separate background **and** a right divider.
  - `bg-sidebar` → `hsl(var(--sidebar))` (`src/frontend/tailwind.config.js:59`); `--sidebar: 0 0% 97%` light (`src/frontend/styles/index.css:64`), `0 0% 6%` dark (`index.css:117`). Contrast against the content is 1.07:1 light and 1.10:1 dark. The difference is visible as a separate panel.
  - `hairline-r` (`index.css:320-322`): `border-right: var(--hairline) solid hsl(var(--separator) / var(--separator-alpha))`.
- `Sidebar.tsx:392-401`: the mobile open sheet is `GlassSurface material="thick"` + `shadow-float`, with fallback `md:bg-sidebar md:shadow-none` for when the viewport grows past `md` while the sheet is open. **Keep the sheet styling** (same reason as §4). Change only the `md:` fallback to the content token.
- Content: `src/frontend/components/layout/Layout.tsx:31` and `:46` use `bg-background` (`--background` 100% / 0%, `index.css:22`, `:82`).
- Selected item: `Sidebar.tsx:119-123` and `:186-190` use `bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))]` (0.08 light / 0.14 dark). After the fix the highlight is 1.18:1 against the background in light (unchanged) and 1.34:1 in dark (was 1.45:1). Text on the highlight is ≥ 14.9:1, and unselected `muted-foreground` text is 5.74:1 light and 9.4:1 dark against the new background. **Keep the highlight tokens.**
- Footer `hairline-t border-t` (`Sidebar.tsx:310-311`) is internal. Keep it (asserted by `Sidebar.test.tsx:165`).
- After the change, `--sidebar` and the `sidebar` Tailwind color have no remaining users. Remove them rather than leaving an obsolete token (general-coding: replace obsolete internal APIs completely).

## 6. Tests that break or should be extended

Android (mirrored under `tests/android/`):
- `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
  - `phoneDrawerBecomesAPersistentLandscapeRail` (`:91-277`) uses the `navigation-panel` tag (`:143`) for bounds and widths (80/280). **It must keep passing unchanged.** Keep the tag on both containers.
  - `saveScreenshot` (`:296-302`) writes `additionalTestOutputDir/navigation/<name>.png`. Reuse it.
  - The test fixture (MockWebServer dispatcher, settings/tokens setup and restore, the `DeviceConfigurationOverride` window at `:99-139`) is inline. **Extract it into a private helper in this file** so the new test does not duplicate it (general-coding: extract shared behavior).
  - **Add** a test, for example `permanentNavigationSharesTheContentBackground`. For each `ThemePreference.LIGHT` and `DARK` (set with `SettingsStore.setThemePreference`, and restore the previous value in `finally`), at 1024×713 dp with `Density(1f)`:
    - Collapsed rail: capture `test-window` to a bitmap. Assert that the pixels at x = 0, 2, and 79 (the former border column) for y ∈ {360, 680}, and a content pixel at (900, 500), all **equal `momentoColorScheme(dark).background`** exactly. These columns stay outside the 8dp item padding, so they never hit a highlight.
    - Expanded pane: the same check at x = 0, 2, and 279.
    - Selected highlight: on the selected `Timeline` rail item, sample a pixel inside its bounds but away from the icon (for example `left + 4`, `centerY`). Assert that it ≠ background and is within ±2 per channel of `panel.selected.compositeOver(background)`.
    - Phone 411×914 with the drawer open: assert that the drawer still differs from the content. A pixel inside the drawer at its 1dp right edge should be ≠ the scrimmed content pixel. This guards the §4 decision.
    - Save the screenshots `rail-{light,dark}`, `pane-{light,dark}`, `phone-drawer-{light,dark}`.
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt` (JVM; has a `contrast()` helper at `:20`). **Add** `navigationSelectionStaysVisibleOnTheContentBackground`. For both themes: `selected = momentoGlassPanelColors(dark).selected.compositeOver(momentoColorScheme(dark).background)`. Assert that `selected != background`, `contrast(content, selected) >= 4.5`, and `contrast(content, background) >= 4.5`. This checks the contrast requirement, not the code's structure.
- `MomentoGlassInstrumentedTest.kt` is unaffected because `MomentoGlassSurface` itself does not change.

Web (`tests/frontend/`, mirrored):
- `tests/frontend/components/layout/Sidebar.test.tsx`: **add** a case that renders the desktop (not mobile-open) sidebar expanded and collapsed. Assert that the `<aside>` has `bg-background` and has neither `bg-sidebar` nor `hairline-r`. Keep `:165` (`border-t` footer) as is.
- `tests/frontend/styles/palette.test.ts:33`: the `neutral` list contains `'sidebar'`. **Remove that entry** when the token is removed, or the test will look for a missing token.
- `tests/frontend/components/layout/Layout.test.tsx` covers persistence and the mobile drawer. No change is expected, but run it.

---

## 7. Codex file list

### Android: edit

1. `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
   - Replace the `backdrop: MomentoBackdrop?` parameter of `NavigationDestinations` (`:787-797`) with an explicit container choice. For example, a private
     `sealed interface NavigationContainer { data object Continuous; data class Sheet(val backdrop: MomentoBackdrop?) }`.
     No default value. Update its single caller (`:640-660`): `if (permanent) NavigationContainer.Continuous else NavigationContainer.Sheet(if (showShellOverlay) shellBackdrop else null)`.
   - Inside `NavigationDestinations`, extract the existing `Column { … }` (`:828-911`) into one local lambda or composable. Wrap it as follows:
     - `Sheet` → the existing `MomentoGlassSurface(..., backdrop = container.backdrop)`. Its behavior stays unchanged.
     - `Continuous` → `Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("navigation-panel"), propagateMinConstraints = true)` with `CompositionLocalProvider(LocalContentColor provides colors.content)`. No border, glass, highlight line, or elevation. Keep the `navigation-panel` tag on both branches.
   - Keep `PermanentDrawerSheet(drawerContainerColor = Color.Transparent, …)` (`:715-721`) and its widths of 80dp / 280dp.
   - Do **not** change `RailItem`, `DrawerItem`, `drawerItemColors`, `HorizontalDivider`, destinations, toggle placement, `navigationRailCollapsed` persistence, or `ModalDrawerSheet`/scrim.
2. `src/android/version.txt`: `1.0.29` → `1.0.30`. `versionCode` is derived as `1_000_000*major + 1_000*minor + patch` = **1000030** (`src/android/app/build.gradle.kts`). Follow the 179b7de pattern: a separate follow-up commit "Bump Android client to 1.0.30" that touches only `version.txt`.
3. Tests: `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt` and `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt` (§6).

### Android: do not touch

`designsystem/MomentoTheme.kt` color tokens (`selected`, `outline`, glass fills), `designsystem/MomentoGlass.kt` (`MomentoGlassSurface` is shared with dialogs, auth, and chrome), `MomentoPageScaffold.kt` / header gradient, `MomentoTokens.kt` scrim alphas, `navigation/*` destinations, `SettingsStore`, Room schema, and all of `src/ios/`.

### Web: edit

1. `src/frontend/components/layout/Sidebar.tsx`
   - `:404`: `'hairline-r bg-sidebar'` → `'bg-background'`.
   - `:397`: `'shadow-float md:bg-sidebar md:shadow-none'` → `'shadow-float md:bg-background md:shadow-none'`. The mobile sheet below `md` stays glass with a shadow.
2. `src/frontend/styles/index.css`: remove `--sidebar` at `:64` and `:117`.
3. `src/frontend/tailwind.config.js`: remove `sidebar: 'hsl(var(--sidebar))'` at `:59`.
4. Tests: `tests/frontend/components/layout/Sidebar.test.tsx` (add the case) and `tests/frontend/styles/palette.test.ts` (drop `'sidebar'`).

### Web: do not touch

Selected and hover highlight classes, widths (`w-72` / `md:w-20`), collapse persistence in `Layout.tsx`, the scrim, the footer `hairline-t`, `GlassSurface`, `hairline-*` utilities (used elsewhere), and routes.

No backend, iOS, Docker, or config changes.

## 8. Implement constraints for Codex

- Make local commits on `main` only, fast-forward-able from `b2f220b`. **Do not push. Do not deploy. Do not build or retag Docker images.**
- Android product code changes, so bump to **versionName 1.0.30 / versionCode 1000030** in the same work. Use a follow-up commit that edits only `src/android/version.txt`, matching 179b7de.
- Run every Android build and test **only** through `./build_android_client.sh` (Docker). Never use host gradle, adb, java, SDK, or emulator, and never invoke Android Dockerfiles directly.
- Before any host tool, run `mkdir -p "$PWD/build/tmp"` and set `TMPDIR`, `TEMP`, and `TMP` to that **absolute** path.
- Capture BEFORE screenshots at b2f220b product code, before any product change. Order:
  1. Add only the test-side changes (fixture extraction and the themed capture calls, **without** the new background/highlight assertions, which would fail on b2f220b). Run `./build_android_client.sh instrumented-test`. Copy `navigation/{rail,pane,phone-drawer}-{light,dark}.png` from the reports directory (`$MOMENTO_BUILD_STATE/android/reports/instrumented-test/…`) to `~/momento_notes/ui-r4/shots/android-before-*.png`.
  2. Make the product change and add the assertions. Rerun and copy the results to `android-after-*.png`.
- Landscape viewport: 1024×713 dp at density 1 for rail and pane. Phone viewport: 411×914 as in the existing test.
- Run `./build_android_client.sh verify` (JVM tests and lint). Run `./build_android_client.sh instrumented-test`, which must at least include `AdaptiveNavigationInstrumentedTest` with the new assertions. If the full suite is impractical, say so in the report.
- Web changes, so run the following from `src/frontend` with TMPDIR set: `pnpm lint`, `pnpm test`, `pnpm --filter @momento/web exec tsc -b` (from the repo root, as in r2/r3), `pnpm format:check`, and `pnpm build`.
- Do not assemble a release APK. Do not touch iOS. Do not contact the MacBook Pro or any other machine. `playground/` is not disposable.

## 9. Screenshot plan (`~/momento_notes/ui-r4/shots/`)

Android, from the instrumented test (BEFORE at b2f220b product code, AFTER with the fix):
- `android-before-rail-light.png`, `android-before-rail-dark.png`
- `android-before-pane-light.png`, `android-before-pane-dark.png`
- `android-before-phone-drawer-light.png`, `android-before-phone-drawer-dark.png`
- matching `android-after-*` names

Web (Playwright against the built app with a local fixture account, as in r3; 1440×900 desktop; set the theme via the app's theme setting):
- `web-before-expanded-light.png`, `web-before-expanded-dark.png`, `web-before-collapsed-light.png`, `web-before-collapsed-dark.png`
- matching `web-after-*`
- optional: `web-after-mobile-sheet-{light,dark}.png` at 390×844 to confirm the sheet is unchanged

Expected AFTER results: no vertical line at the rail/pane edge. Rail and pane pixels equal the content background (`#FFFFFF` light, `#000000` dark), and the rounded selected highlight is still visible. The phone drawer and web mobile sheet are visually unchanged from BEFORE. Check for the dark header seam (§2) and report it.

## 10. Open points for the user (not blocking)

- Dark selected-highlight contrast against the surroundings drops from 2.03:1 to 1.79:1, and light stays at 1.32:1. Both are below the WCAG 1.4.11 3:1 guidance for state indicators. That was already true before this change, and it matches the "subtle" reference. Raise the `selected` token in a separate change only if requested.
- The dark page-header gradient (§2) may show a faint seam against the pure-black rail at the top. Decide after viewing `android-after-*-dark.png`.
