# Momento UI R6 — design (Map header shade + Fold pinch/rail flash)

Base: `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` (= origin/main, clean). Design only: no source edits, builds, emulator runs,
device access, commits or pushes were made for this document. All `file:line` refs are at 06a4d1b.
Paths: `A = src/android/app/src/main/java/io/github/yzard/momento`, `TI = tests/android/instrumented/io/github/yzard/momento`,
`TU = tests/android/io/github/yzard/momento`.

## 0. Skill files opened

- `/home/zyin/.reviewer/skills/general-coding/SKILL.md` (applied: no default args, explicit caller updates, no compatibility shim)
- `/home/zyin/.reviewer/skills/project-structure/SKILL.md` (applied: tests mirror source under `tests/android/...`; no layout migration
  needed — every touched file is already in its canonical place)
- `/home/zyin/.reviewer/skills/add-modify-codebase/references/client-navigation.md` — skimmed only. **It does not apply as a
  behavior change**: neither bug touches tab switching, editors, request counts, or view-state reload. The one relevant guard
  is "keep each visited tab mounted / retain view state": the Bug 2 work must not key/remount the page, the `movablePage`,
  or the `MapView` (`remember(context)` at `A/feature/map/NativeMapScreen.kt:238`).
- Not opened: add-modify-codebase/SKILL.md, write-swift, apple-design, animation, sql, docker, REST, wiki, grilling.
- External (read-only, via fetch): osmdroid 6.1.20 `MapView.java`/`Projection.java`/`TilesOverlay.java`, androidx-main
  `AndroidViewHolder.android.kt`, `AndroidViewsHandler.android.kt`, `GraphicsLayerV29.android.kt` (findings in §2.3).

---

## 1. Bug 1 — Map top shade/gradient

### 1.1 Where the band comes from (Android)

| What | file:line |
|------|-----------|
| Map uses the shared page scaffold, title "Map", no actions/back | `A/feature/map/NativeMapScreen.kt:440-451` |
| Map content = full-size `AndroidView(MapView)` recorded into its own `mapBackdrop` (used only by the locate button) | `NativeMapScreen.kt:452-467` |
| Error pill positioned from `contentPadding.top` | `NativeMapScreen.kt:469-482` |
| Scaffold records content into `backdrop`, then **always** draws `MomentoGlassBar` at TopStart | `A/app/designsystem/MomentoPageScaffold.kt:79-110` (bar at `:97`) |
| `MomentoGlassBar` = `MomentoHeaderBackdrop(matchParentSize)` + status-bar-padded header content | `A/app/designsystem/MomentoGlass.kt:431-443` |
| `MomentoHeaderBackdrop`: BLUR → blurred backdrop masked by a vertical gradient (DstIn); TINT/SOLID → vertical gradient of `momentoHeaderFill` | `MomentoGlass.kt:401-429` |
| `momentoHeaderFill` = page background at chrome-glass alpha (R5) | `A/app/designsystem/MomentoTheme.kt:159-161` |
| Title text is `MomentoPageTitle` (headlineLarge, SemiBold, `onBackground` → overridden by glass content colors) | `A/app/designsystem/MomentoChrome.kt:51-61`, header row `:64-127` |
| Other `MomentoGlassBar` user: detail header (scrolling content) | `MomentoChrome.kt:~130-150` (`MomentoDetailPageHeader`) |

R5 made the fill equal the page background, so over the page background the band is invisible, but over map tiles
the blurred/tinted gradient (white-ish in light, black in dark) is exactly the frosted band the user sees.

### 1.2 Can Map opt out while keeping the title row?
Not today: `MomentoPageScaffold` has no header-style input; the bar is unconditional (`MomentoPageScaffold.kt:97`).
A small explicit parameter is enough; `MomentoGlassBar`/`MomentoHeaderBackdrop` stay unchanged for every other page.

### 1.3 Other full-bleed screens on the same path
- 10 `MomentoPageScaffold` call sites (Settings, Map, Faces, CollectionDetail, Albums, Trash, Admin, Places, Timeline, Deduplicate).
  Only **Map** has a full-bleed non-scrolling surface under the header. Timeline / CollectionDetail / Settings
  (`edgeToEdgeContent = true`) scroll content under the header and **keep** the fade (R5 rationale stands).
- No other `MapView`/`AndroidView` map exists (Places uses a grid; Viewer has its own chrome). So Map is the only opt-out.

### 1.4 Readability and the proposed solution
Removing the backdrop leaves bare text: light theme = near-black title on OSM tiles (readable on most tiles, weak over
dark parks/water/labels); dark theme = **white title on light OSM tiles — unreadable**. Text-shadow only partially
fixes dark mode and introduces a new style not used anywhere else.

**Recommendation (A): no header backdrop on Map; render the title inside a hugging floating-glass capsule**, i.e. the same
`MomentoFloatingGlassSurface` the locate button already uses (`A/app/designsystem/MomentoFloatingGlass.kt:28-45`).
`momentoFloatingGlassColors` are theme-independent dark glass + white content (`A/app/designsystem/MomentoTokens.kt:35-43`),
so the title reads on any tile in both themes and visually matches the bottom-right locate capsule.
- Trade-off: it is still a small glass surface (not literally "bare text"), but there is no full-width band or gradient;
  the map is uncovered edge-to-edge apart from a ~title-width pill. The title also no longer follows the page theme color
  (always white on dark glass, like the other floating map controls).
- Rejected (B): bare title + text shadow — fails dark-theme contrast on bright tiles and is a new one-off style.
- Rejected (C): keep a lighter band — the user explicitly wants no band.

### 1.5 Exact Android API change (Codex)
`A/app/designsystem/MomentoPageScaffold.kt`
```kotlin
enum class MomentoPageHeaderStyle { BACKDROP, FLOATING }

fun MomentoPageScaffold(
    title: String, subtitle: String?, titleAction: MomentoPageTitleAction?,
    backContentDescription: String?, onBack: (() -> Unit)?,
    trailingContent: (@Composable RowScope.() -> Unit)?,
    headerStyle: MomentoPageHeaderStyle,          // NEW, required, no default
    reserveBottomControls: Boolean, edgeToEdgeContent: Boolean,
    bottomContent: (@Composable BoxScope.() -> Unit)?, modifier: Modifier,
    content: @Composable BoxScope.(PaddingValues) -> Unit,
)
```
- `BACKDROP`: exactly today's `MomentoGlassBar { MomentoPageHeader(...) }` (no visual change).
- `FLOATING`: `require(subtitle == null && titleAction == null && onBack == null && trailingContent == null)`
  (only what Map needs; fail loudly instead of silently dropping header parts). Render, inside the existing
  `CompositionLocalProvider(LocalMomentoBackdrop provides backdrop)`:
  `Box(Modifier.align(TopStart).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars))` →
  `Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = CenterVertically)` →
  `MomentoFloatingGlassSurface(MomentoFloatingSize.LARGE, Modifier.testTag("page-title-capsule"))` →
  `MomentoPageTitle(title, Modifier.padding(horizontal = 16.dp))`.
  Keep the 64 dp row geometry so the title's left/vertical position matches today's header; `contentPadding.top`
  (`statusBar + 80.dp`, `:90`) is unchanged so the error pill position is unchanged.
- No `MomentoHeaderBackdrop` is composed in FLOATING mode (nothing tints/blurs the top of the map).
- Callers (explicit, per AGENTS.md "new arguments require explicit updates"): `headerStyle = MomentoPageHeaderStyle.BACKDROP` at
  `A/feature/settings/SettingsScreen.kt`, `A/feature/faces/FacesScreen.kt`, `A/feature/media/MomentoCollectionDetail.kt`,
  `A/feature/albums/AlbumsScreen.kt`, `A/feature/trash/TrashScreen.kt`, `A/feature/admin/AdminScreen.kt`,
  `A/feature/places/PlacesScreen.kt`, `A/feature/timeline/TimelineScreen.kt`, `A/feature/deduplicate/DeduplicateScreen.kt`,
  and the 3 calls in `TI/app/designsystem/MomentoPageScaffoldInstrumentedTest.kt` (`:35`, `:65`, `:92`).
  `NativeMapScreen.kt:440` passes `MomentoPageHeaderStyle.FLOATING`.

**Do not touch**: `MomentoGlassBar`, `MomentoHeaderBackdrop`, `momentoHeaderFill`, `MomentoDetailPageHeader`, glass modes,
the R4/R5 rail/pane background work, `ShellOverlay`, the locate control, `mapBackdrop`, MapView setup/lifecycle, iOS.

### 1.6 Web
**Web Map has no top shade — checked, no change.** `src/frontend/pages/Map.tsx:36-42` renders only `MapView` (no
`PageHeader`/`PageTitleBar`); `src/frontend/components/map/MapView.tsx:210` is an inset `m-6 rounded-md overflow-hidden` card.
`.glass-header` (`src/frontend/styles/index.css:127-165`) is used only via `PageTitleBar` (`src/frontend/components/layout/PageLayout.tsx:22-34`),
which Map does not use. The mobile menu button (`Header.tsx`) is a floating button, not a band. No web change for Bug 1.

### 1.7 Bug 1 tests
- Extend `TI/app/designsystem/MomentoPageScaffoldInstrumentedTest.kt`: new test
  `floatingHeaderLeavesContentUncoveredAndTitleReadable` — content = full-size solid fill; for LIGHT and DARK and for both a
  pure-white and a pure-black content fill: (1) `page-title-capsule` exists and contains the "Map"-style title text;
  (2) `captureToImage` of the root: pixels in the header row **outside** the capsule (e.g. x = root.right − 20, y in
  [statusBar, statusBar + 64dp]) equal the content fill exactly (no gradient/tint); (3) a pixel inside the capsule but
  outside the glyphs differs from a white content fill (the dark glass is present). Also assert `require` failure is not
  needed as a test (it's a programming-error guard) — do not add a test for it.
- Existing `TI/app/designsystem/MomentoGlassInstrumentedTest.kt:89` (`headerRevealsSharpStripesAtItsBottom…`) keeps proving the
  BACKDROP band for scrolling pages — run it, don't change it.
- Optional Map-in-shell capture (for shots, see §4) in `TI/app/navigation/AdaptiveNavigationInstrumentedTest.kt`.

---

## 2. Bug 2 — pinch-zoom on Map flashes then hides the sidebar (physical Fold)

### 2.1 How the permanent rail is decided (all Android)

| What | file:line |
|------|-----------|
| `permanent = permanentNavigation(configuration.screenWidthDp, configuration.screenHeightDp)` from `LocalConfiguration` | `A/app/MomentoApplication.kt:574-575` |
| Breakpoint: `widthDp >= 840 \|\| (widthDp >= 600 && widthDp > heightDp)` | `A/app/navigation/MainShellState.kt:105-106` (JVM test `TU/app/navigation/MainShellStateTest.kt:12-16`) |
| `drawerState = key(permanent) { rememberDrawerState(Closed) }` | `MomentoApplication.kt:576` |
| `railCollapsed` = `remember(settingsStore) { settings.navigationRailCollapsed }`; toggle writes `SettingsStore` | `MomentoApplication.kt:640-651`; store `A/core/data/SettingsStore.kt:53,60,72` |
| Page kept across breakpoint via `movableContentOf` | `MomentoApplication.kt:667` |
| Page box records into `shellBackdrop` when on a Collection route (Map is one) | `MomentoApplication.kt:634, 672-676` |
| `permanent` → `Row { PermanentDrawerSheet(80/280dp); Box(weight 1) { page } }`; else `ModalNavigationDrawer` | `MomentoApplication.kt:718-731` / `:732-746` |
| Modal drawer gestures disabled on Map | `MomentoApplication.kt:735-736` |
| Activity declares **no `android:configChanges`** → any size/orientation/density change recreates the Activity | `src/android/app/src/main/AndroidManifest.xml:29` |
| No WindowSizeClass, no `androidx.window`/FoldingFeature, no `onSizeChanged`/`BoxWithConstraints` in the shell | grep at 06a4d1b: none in `A/app/` |

### 2.2 What the Map can and cannot do to the rail (code facts)
- `NativeMapScreen` never reads or writes `LocalConfiguration`, density, insets for layout, `railCollapsed`, or shell state.
  During a pinch it only: sets `moved` on ACTION_MOVE (`:242`), sends viewport requests on `onZoom`/`onScroll` (`:258-268`),
  updates markers/`error` and calls `mapView.invalidate()` (`:277-280`, `:391`). None of these can flip `permanent`.
- osmdroid 6.1.20 pinch (`MultiTouchController` → `setMultiTouchScale` → `setZoomLevel(...)`) changes the zoom level; it does
  **not** change the window/config and does not apply a canvas scale (`Projection.save` only rotates).
- Gesture stealing: in permanent mode there is no drawer to steal into; in modal mode gestures are disabled on Map
  (`:735-736`). Not the cause.
- `railCollapsed` is not cleared by the Map; on Activity recreation it is re-read from the persisted store (collapsed
  rail is still an 80 dp visible rail, not hidden).

**Conclusion: there is no clear in-code cause for "flash then hide" during a pinch.** I am not prescribing a product fix.

### 2.3 Remaining hypotheses (ranked) and how to discriminate
- **H1 — a system configuration change mid-gesture flips `permanent` (most consistent with "Fold only").** The Fold inner
  display is near-square, so with auto-rotate on, small tilts during a two-handed pinch can rotate the screen. With the
  current breakpoint, rotating a near-square ~600–839 dp window swaps `width > height` and flips rail ⇄ modal drawer
  (`MainShellState.kt:106`); the Activity is recreated (`AndroidManifest.xml:29`) → one recreated frame ("flash") then
  no rail ("hidden"). A Samsung window resize (pop-up/split-view gesture, taskbar) would behave the same if it crosses the
  breakpoint. Discriminator (user, 30 s): lock auto-rotate on the Fold and pinch again; or note whether the screen
  orientation actually changed. Emulator analogue: change the forced window from landscape to portrait mid-test (below).
  - If H1 is confirmed, the real fix is a **product decision** for the user, not something Codex should guess: e.g. make the
    rail orientation-independent for medium windows (`widthDp >= 600` regardless of `heightDp`, so Fold inner portrait ~750 dp
    also gets the rail). That changes R4's portrait-medium behavior and `MainShellStateTest:16`; needs user approval first.
- **H2 — page content painting over the rail (overdraw).** Rail is drawn first in the `Row`, page second. Compose adds no clip
  to the page box, the `momentoBackdropSource` GraphicsLayers (`clip = false`, RenderNode `clipToBounds = false` by default),
  or `AndroidView` (holder `drawBehind` → `view.draw(canvas)`), and osmdroid draws edge tiles whole, past its bounds, with no
  `clipRect`. The likely saving clip is the framework's default `clipChildren = true` on `AndroidViewHolder` (a `ViewGroup`)
  around the `MapView` — inferred, not verified in View/ViewGroup source. Weak, but cheaply testable in the emulator.
- **H3 — device-specific render glitch** from re-recording three nested backdrop layers (`shellBackdrop` →
  scaffold `backdrop` → `mapBackdrop`) every map frame on the Fold's GPU/One UI. Speculative; only verifiable on device.

### 2.4 Web
Checked, no similar flash expected; no change. Sidebar width/visibility is pure CSS breakpoints
(`src/frontend/components/layout/Sidebar.tsx:386-390`, `md:` classes) with collapse state in `Layout.tsx:6-27`
(localStorage), independent of the map. Leaflet lives in `overflow-hidden` (`MapView.tsx:210`) so tiles cannot paint over
the sidebar, and Leaflet zoom does not resize the window. (Browser page pinch-zoom on mobile could cross `md` in principle,
but Leaflet captures touch pinch on the map, so the page itself does not zoom.)

### 2.5 What Codex does for Bug 2 (verify first; fix only if the cause is reproduced)
New instrumented test in `TI/app/navigation/AdaptiveNavigationInstrumentedTest.kt` (reuse `withNavigationWindow`, `:290-351`):
`mapPinchKeepsPermanentRail`:
1. Extend the `MockWebServer` dispatcher (`:301-312`) with `/api/v1/map/version` and `/api/v1/map/clusters` fixture bodies
   (empty clusters) so no error pill appears (endpoints: `A/core/network/LibraryApi.kt:31-32`). Tiles are fetched from OSM;
   if the emulator has no network they render as placeholder gray — acceptable for this test.
2. Set window `DpSize(1024.dp, 713.dp)`; select "Map" in the rail; wait for the map node (Codex: add
   `Modifier.testTag("map-view")` on the `AndroidView` at `NativeMapScreen.kt:454` — test hook only).
3. Record: `navigation-panel` bounds, rail-column crop (x ∈ [0, panelWidth), full height) as baseline bitmap, MapView zoom
   (read via the view if needed, or assert the cluster request's zoom changed in the dispatcher).
4. Pinch in multiple steps with `performTouchInput` on `map-view`: `down(0, a)`, `down(1, b)`, several `moveTo` steps
   spreading apart (zoom in), `captureToImage` of `test-window` **mid-gesture** after each step, then pinch-in steps the
   other way, then `up`. After each capture assert: `navigation-panel` exists with unchanged bounds, `"Collapse/Expand
   navigation"` toggle still present, and the rail-column crop equals the baseline (pixel-identical, or ≤2/255 tolerance for
   AA). Finally assert the zoom actually changed (proves the gesture reached osmdroid).
5. Repeat with the pane expanded (280 dp), and in LIGHT and DARK.
6. H1 analogue (documents behavior, not a fix): set window `DpSize(832.dp, 750.dp)` (Fold-like landscape) → rail present;
   switch to `DpSize(750.dp, 832.dp)` → assert today's result (rail gone, modal drawer) and save frames — this shows the
   orientation path is the one that hides the rail. Keep this as an assertion of the current contract only if the user does
   not approve the breakpoint change; otherwise drop it.

Decision rule:
- **BEFORE run (06a4d1b product code + new test) shows rail pixels/bounds change mid-pinch (H2 reproduced)** → ship the
  minimal defensive fix: `Modifier.clipToBounds()` on the page container in the permanent `Row`
  (`MomentoApplication.kt:727`, `Box(Modifier.weight(1f).clipToBounds().consumeWindowInsets(...))`). The same test then
  passes AFTER. Nothing else changes.
- **Test passes on BEFORE (not reproduced)** → keep the test as regression coverage for "rail stays put while zooming",
  ship **no** Bug 2 product change, and STOP: report H1/H3 and ask the user to run the auto-rotate-lock check. Do not change
  `permanentNavigation`, `configChanges`, drawer keys, or MapView ownership on speculation.
- Do not add `android:configChanges` (would skip Activity recreation but `permanent` would still flip on rotation — it hides
  the symptom's "flash" only and changes lifecycle for every screen).

---

## 3. Codex file list

Change:
- `A/app/designsystem/MomentoPageScaffold.kt` — add `MomentoPageHeaderStyle` + required `headerStyle` param; FLOATING branch.
- `A/feature/map/NativeMapScreen.kt` — pass `FLOATING`; add `testTag("map-view")` to the `AndroidView` modifier.
- 9 other screens listed in §1.5 — pass `BACKDROP` (no other edits).
- `TI/app/designsystem/MomentoPageScaffoldInstrumentedTest.kt` — 3 callers + new floating-header test.
- `TI/app/navigation/AdaptiveNavigationInstrumentedTest.kt` — map fixtures, Map shots, `mapPinchKeepsPermanentRail`.
- Only if H2 reproduced: `A/app/MomentoApplication.kt:727` — `clipToBounds()` on the page box.
- If any Android product change ships: `src/android/version.txt` bump to versionName `1.0.31` / versionCode `1000031` in a
  separate commit touching only that file (179b7de / e047afe each changed only `src/android/version.txt`).

Do not touch: `MomentoGlass.kt`, `MomentoTheme.kt`, `MomentoChrome.kt`, `MainShellState.kt` (`permanentNavigation`),
`AndroidManifest.xml`, `SettingsStore`, `ShellOverlay.kt`, any web file, any iOS file, Caddy/NAS/deploy, `playground/`.

## 4. Screenshot plan (`~/momento_notes/ui-r6/shots/`, composites in `cmp/`)

Mechanism: R4/R5 `saveScreenshot` in `AdaptiveNavigationInstrumentedTest` → `additionalTestOutputDir/navigation/*.png`
under the build-state reports dir; Pixel 6 API 35 emulator from `docker/entrypoint_android.sh:154-162`; forced window
1024×713 dp at density 1 (landscape), Map selected.
1. BEFORE: first add only the test-side changes that compile against 06a4d1b product code (map fixtures, Map capture,
   pinch test). The `map-view` tag does not exist yet at 06a4d1b, so the BEFORE pinch targets the page area right of the
   rail on `test-window`. Then run instrumented-test and capture:
   `android-before-map-rail-{light,dark}.png`, `android-before-map-pane-{light,dark}.png`; zoom frames
   `android-before-zoom-step{N}.png` (and `android-before-zoom-flash.png` only if a changed rail frame occurs).
2. AFTER: same names with `after`; `android-after-zoom-stable.png` (a mid-gesture frame with the rail intact).
3. Web: no shade on Map → no web before/after shots; state "web checked, no shade" in the report.
4. Composites (ImageMagick, R5 pattern with trap cleanup):
```bash
cd ~/momento_notes/ui-r6; mkdir -p cmp
tmp="$TMPDIR/r6-cmp"; mkdir -p "$tmp"; trap 'rm -rf "$tmp"' EXIT
label() { magick "$1" -gravity north -background '#808080' -fill white -pointsize 28 -splice 0x44 -annotate +0+6 "$2" "$3"; }
for v in map-rail-light map-rail-dark map-pane-light map-pane-dark; do
  label "shots/android-before-$v.png" BEFORE "$tmp/b.png"
  label "shots/android-after-$v.png"  AFTER  "$tmp/a.png"
  magick "$tmp/b.png" "$tmp/a.png" -background '#808080' -splice 8x0 +append "cmp/android-$v-cmp.png"
done
```
   Plus `cmp/android-zoom-cmp.png` (before-flash-or-step | after-stable) if zoom frames exist.
5. Pixel sanity: in AFTER map shots, the header row outside the title capsule must equal the map pixels directly below it
   (no tint); compare a column at x = 900 between BEFORE (tinted) and AFTER.

## 5. Implementation constraints for Codex (restated)

- Local commit(s) on `main` only, fast-forward from `06a4d1b`. Do NOT push. Do NOT deploy.
- If an Android product change ships: versionName `1.0.31` / versionCode `1000031` (separate bump commit touching only
  `src/android/version.txt` is fine; follow 179b7de / e047afe).
- Android build/test ONLY via `./build_android_client.sh` (Docker). Never host gradle/adb/java/emulator. Before any host tool:
  `mkdir -p build/tmp` and export `TMPDIR`, `TEMP`, `TMP` = absolute `$PWD/build/tmp`.
- Capture BEFORE at 06a4d1b product code, then AFTER. Viewport 1024×713 dp landscape; Map destination selected.
- Zoom flash: try to reproduce per §2.5; document device profile (Pixel 6 AVD, API 35, forced window sizes, density 1),
  gesture steps and frame results. If unreproducible, say exactly what was tried; ship the clip fix only if H2 reproduces;
  otherwise STOP on Bug 2 and report.
- Run `./build_android_client.sh verify` and `./build_android_client.sh instrumented-test` (must include
  `MomentoPageScaffoldInstrumentedTest`, `MomentoGlassInstrumentedTest`, `AdaptiveNavigationInstrumentedTest`, map tests).
  No web change is planned; if web is touched anyway, run `pnpm lint`, `pnpm test`, `pnpm --filter @momento/web exec tsc -b`,
  `pnpm format:check`, `pnpm build`.
- Do not assemble a release APK. Do not contact the Mac. No iOS edits.

## 6. Open items for the user
- Bug 2 needs one device observation to separate H1 from H2/H3: with auto-rotate locked on the Fold, does pinching the
  map still hide the rail? Did the screen rotate when it happened?
- If H1: approve (or not) making the rail orientation-independent for windows ≥ 600 dp wide (affects Fold inner portrait
  and portrait small tablets; changes R4's medium-portrait drawer behavior).
- Bug 1 choice: floating title capsule (recommended) vs. bare title with shadow (dark-theme contrast risk).
