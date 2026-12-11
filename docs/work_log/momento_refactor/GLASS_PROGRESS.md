# Momento Apple Glass Redesign — Progress Log

Base revision: `989e8c7` (main)
Design authority: `docs/apple_glass_design.md`

---

## Phase 1: Web tokens and shared primitives (C12, C13) — DONE

### Changes
- Added all §3 color/glass/radius/blur/shadow/motion tokens, §4 utility classes (`.glass-chrome`, `.glass-thick`, `.glass-foreground`, `.glass-secondary`, `.scrim-media`, `.hairline*`, `.press`), retina hairline media query, and §8 accessibility fallbacks to `src/frontend/styles/index.css`.
  - Contrast note: in `.dark`, `--glass-fill: 0 0% 11%` at `--glass-fill-alpha: 0.7` composited over pure `#fff` gives 37.7% lightness; `--glass-secondary-foreground` at `85%` yields 4.44:1 whereas `86%` yields 4.55:1 (>= 4.5 WCAG AA). Used `0 0% 86%` for `.dark --glass-secondary-foreground` so the worst-case contrast regression test passes strictly without decreasing any alpha.
- Added Tailwind scale keys (`fontSize`, `zIndex`, `colors`, `boxShadow.float`, `transitionDuration`, `transitionTimingFunction`, `borderRadius.tile`, `dock-in`/`slide-in` animations) to `src/frontend/tailwind.config.js` while keeping legacy `sm`/`md`/`lg` radii intact for Phase 1.
- Added `src/frontend/hooks/useFocusTrap.ts` and all 8 shared primitives under `src/frontend/components/ui/`:
  - `GlassSurface.tsx`, `Button.tsx`, `PageState.tsx` (moved from `components/common/PageState.tsx`), `Dialog.tsx`, `SearchField.tsx`, `SelectionBar.tsx`, `MediaTile.tsx` (with native `loading="lazy"` + `decoding="async"`, folding in C13), `CollectionCard.tsx`.
- Migrated `ConfirmationDialog`, `AddToAlbumModal`, `PageErrorBoundary`, `PhotoGrid`, `TimelineView`, `Timeline`, `AlbumList`, `AlbumView`, `Places`, `Deduplicate`, and `Trash` onto the shared primitives.
- Split `src/frontend/pages/Faces.tsx` into `Faces.tsx` (thin route), `pages/faces/FaceGroupList.tsx`, and `pages/faces/FaceGroupDetail.tsx`.
- Removed obsolete `components/common/PageState.tsx`, `components/common/MemoryCardOverlay.tsx`, `components/albums/AlbumCard.tsx`, and `components/media/MediaSelectionToolbar.tsx` and moved/updated their tests.
- Extended `tests/frontend/styles/palette.test.ts` with achromatic checks for glass tokens and composited contrast checks over `#000` and `#fff` for chrome, thick, and solid fills in light and dark themes.
- Added unit tests under `tests/frontend/components/ui/` for all 8 primitives.

### Verification
- `pnpm format:check`: PASS
- `pnpm lint`: PASS
- `pnpm exec tsc -b`: PASS
- `pnpm test`: 79 files, 298 tests PASS
- `rg -n "backdrop-blur|backdrop-filter" src/frontend --glob '!node_modules'`: only `styles/index.css` plus the remaining Phase 3/4 chrome & modal files (`DateHeader`, `Header`, `Lightbox`, `MediaDetails`, `MapView`, `Login`, `UserManagement`).

---

## Phase 2: Web typography, radii, and z-layers — DONE

### Changes
- Updated `src/frontend/tailwind.config.js`:
  - Set `fontFamily.sans` and `fontFamily.display` to the system SF-first stack (`ui-sans-serif, system-ui, -apple-system, ...`).
  - Renamed `borderRadius` to `tile/sm/md/lg/xl/full` mapped directly to `--radius-*`.
- Added `-webkit-font-smoothing: antialiased` on `body` in `src/frontend/styles/index.css`.
- Updated `PageHeader` (`src/frontend/components/layout/PageLayout.tsx`) to `text-title md:text-large-title` and `text-callout`.
- Removed decorative `uppercase tracking-widest` / `tracking-[0.2em]` / `uppercase tracking-wider` styling from `Login.tsx`, `TimelineView.tsx`, `AdminLayout.tsx` (removed System Access badge), `AdminComponents.tsx`, `PasswordChangeForm.tsx`, and `DateHeader.tsx`.
- Removed the radial dot pattern from `Layout.tsx`.
- Migrated every numeric `z-*` class across `src/frontend/` to the named §3.8 z-layers (`z-content`, `z-sticky`, `z-chrome`, `z-dock`, `z-nav-scrim`, `z-nav`, `z-viewer`, `z-viewer-chrome`, `z-dialog`).

### Verification
- `pnpm format`, `pnpm lint`, `pnpm exec tsc -b`: PASS
- `pnpm test`: 79 files, 298 tests PASS
- `rg -n "\bz-(\[?\d+\]?)" src/frontend --glob '!node_modules'`: 0 matches

---

## Phase 3: Web glass chrome and accessibility fallbacks (§4, §5.7–§5.10, §8) — DONE

### Changes
- Sticky `DateHeader` (`src/frontend/components/timeline/DateHeader.tsx`): 56 px `.glass-chrome` strip (`z-sticky`, `title3` date, `footnote` tabular count in `glass-secondary`, `hairline-b`, no pill).
- `Timeline.tsx`, `TimelineView.tsx`, `TimelineScrubber.tsx`: replaced timeline search input with `SearchField` (`surface="tinted"`), converted period menu to `.glass-thick` popover with 44 px rows, hairlines, and active check mark, converted "Updating timeline" chip to `.glass-chrome` capsule, updated scrubber track to hairline and label to `filled` capsule with `caption` tabular text.
- `Header.tsx` & `Sidebar.tsx`: mobile menu button uses `Button variant="glass" size="icon"`; desktop sidebar uses opaque `--sidebar` + `hairline-r`, mobile drawer uses `.glass-thick`, active item uses `--glass-pressed-alpha` fill (`radius-sm`), `callout` 500 labels, `title3` wordmark, plain `caption` version text.
- Viewer chrome (`Lightbox.tsx`, `ThumbnailStrip.tsx`, `MediaDetails.tsx`): opaque `bg-background` canvas, floating `.glass-chrome` date/title capsule, `icon` glass info/close and 44 px prev/next buttons, `.glass-chrome` thumbnail strip, 3 s inactivity auto-hide with `--motion-quick` opacity fade (kept visible on control focus or paused video), opaque `bg-card hairline-l` details panel with `footnote` 600 headings and `callout` values.
- Map (`styles/index.css`, `MapView.tsx`): Leaflet zoom/attribution controls styled with `.glass-chrome` tokens plus `@supports` and §8 `@media` fallbacks; map loading indicator uses `.glass-chrome` pill with no raw blur.
- Migrated remaining raw-blur modals (`Login.tsx` change-password modal, `UserManagement.tsx` Add User modal) onto `Dialog`.
- Verified §8 accessibility fallbacks (`prefers-reduced-transparency`, `prefers-contrast: more`, `forced-colors: active`, `prefers-reduced-motion: reduce`, `@supports` default solid path) in `styles/index.css`.

### Verification
- `pnpm format`, `pnpm lint`, `pnpm exec tsc -b`: PASS
- `pnpm test`: 79 files, 298 tests PASS
- `rg -n "backdrop-blur|backdrop-filter" src/frontend --glob '!node_modules'`: **ONLY `src/frontend/styles/index.css`**.

---

## Phase 4: Web screen restyles (§6.1) — DONE

### Changes
- Configured `extendTailwindMerge` in `src/frontend/lib/utils.ts` so custom `fontSize` tokens (`text-button`, `text-callout`, `text-footnote`, etc.), `rounded-tile`, and `shadow-float` do not conflict with `text-*` color utilities when merged through `cn()`.
- Restyled `src/frontend/pages/Login.tsx`: centered 360 px form with no card, 64 px brand mark, `large-title` "Momento", `callout` subtitle, 44 px `tinted` `radius-md` inputs, `footnote` 600 labels, full-width `filled` `Button`, left brand panel on `bg-muted`, no glass.
- Restyled `src/frontend/pages/Settings.tsx`: grouped inset `card` lists (`radius-md`, `hairline`), `footnote` 600 group labels above each group, right-aligned Appearance choice controls, Android app row, Security group, no shadows, no glass.
- Restyled Admin panels (`AdminComponents.tsx`, `ImportPanel.tsx`, `MetadataPanel.tsx`, `AiPanel.tsx`, `UserManagement.tsx`): grouped `card` sections (`radius-md`, `hairline`), hairline table separators, `callout` table cells, `footnote` 600 headers without uppercase tracking, semantic status colors preserved, `Button` (`sm` in dense tables), no glass.
- Verified Timeline, Albums, Places, Faces, Map, Trash, and Deduplicate match §6.1.

### Verification
- `pnpm format`, `pnpm format:check`, `pnpm lint`: PASS
- `pnpm test`: 79 files, 298 tests PASS (no behavior tests modified in Phase 4)
- `pnpm --filter @momento/web build` (`tsc -b` + `vite build`): PASS
- `rg -n "backdrop-blur|backdrop-filter" src/frontend --glob '!node_modules'`: ONLY `src/frontend/styles/index.css`.

---

## Phase 5: Android tokens and glass — DONE

### Changes
- Created `src/android/.../app/designsystem/MomentoTokens.kt` with §3.2 `momentoTypography` scale, §3.3 radii (`6/10/14/20/28 dp`), `momentoMediaScrim` (black 0.55), `momentoGridGap` (2 dp), `momentoGlassBlurRadius` (24 dp), `momentoThickGlassBlurRadius` (40 dp), and `momentoQuickTween()` (`tween(200, CubicBezierEasing(0.2f, 0f, 0f, 1f))`).
- Created `src/android/.../app/designsystem/MomentoGlass.kt` with `MomentoBackdrop`, `rememberMomentoBackdrop()`, `LocalMomentoBackdrop`, `LocalMomentoGlassEnabled`, `isMomentoGlassAvailable()` (API 31+, `!PowerManager.isPowerSaveMode`, `ANIMATOR_DURATION_SCALE > 0`), `Modifier.momentoBackdropSource(backdrop)`, and `MomentoGlassSurface` using Compose `rememberGraphicsLayer()` + `BlurEffect(24.dp, TileMode.Clamp)` with automatic solid fallback when disabled or `backdrop == null`.
- Updated `MomentoTheme.kt`: added `glassContainer` (`#FFFFFF` @ 0.72 light / `#1C1C1E` @ 0.70 dark) to `FloatingControlColors`, updated `momentoShapes` (`10/14/20/28 dp`), wired `momentoTypography`, added `momentoDialogContainerColor()`, and provided `LocalMomentoGlassEnabled`.
- Updated `MomentoChrome.kt`: switched `MomentoFloatingSurface` and `MomentoActionChip` onto `MomentoGlassSurface` with glass-enabled and glass-disabled container color paths.
- Wired `MomentoBackdrop` into `MomentoPageScaffold.kt` and `MomentoApplication.kt` (`MainShell` records `ShellDestination` for sibling `ShellOverlay`), and updated `ShellOverlay.kt` search placeholder alpha from `0.7f` to `0.75f`.
- Updated `MomentoThemeTest.kt`, `MomentoChromeTest.kt`, and `AndroidVisualQaMatrixTest.kt` to cover typography tokens, radii, glass availability signals, and contrast/material behavior for both glass-enabled and glass-disabled paths.

### Verification
- `./build_android_client.sh verify`: PASS (`BUILD SUCCESSFUL in 1m 52s` — compile, JVM unit tests, androidTest compile, and lint passed in Docker).


---

## Phase 6: Android screens (§6.1) — DONE

### Changes
- Created `src/android/.../app/designsystem/MomentoCollectionCard.kt` (`14 dp` rounded container, `1 dp` outline / `2 dp` selected ring, accessible click surface).
- Updated `src/android/.../core/ui/MemoryCardOverlay.kt`: bottom gradient (`0.55..1.0` to black `0.60`), `titleMedium`/`bodySmall`, `momentoMediaScrim` pill with `9 dp` horizontal padding preserving the `21 dp` right inset.
- Updated `src/android/.../feature/media/MediaComponents.kt` and `UiStates.kt`: `momentoTileRadius` (`6 dp`), `momentoGridGap` (`2 dp`), `0.94f` selected tile scale + `2 dp` ring, `momentoMediaScrim` video duration capsule, and refined `UiStates` hierarchy (`40 dp` icon, `titleLarge`, `bodyMedium`, `FilledTonalButton`).
- Updated `TimelineScreen.kt`: `2 dp` grid gap, `gridBackdrop` (`momentoBackdropSource`) on the timeline grid feeding glass `FloatingTimelineHeader` and `TimelineSelectionControl`, opaque `momentoDialogContainerColor()` on dialogs and sheets.
- Updated `AlbumsScreen.kt`, `PlacesScreen.kt`, and `FacesScreen.kt`: migrated onto `MomentoCollectionCard` (preserving `PlacesScreen` 3:2 aspect and two-line region wrap), `momentoMediaScrim` badges/buttons, and `momentoDialogContainerColor()`.
- Updated `TrashScreen.kt` and `DeduplicateScreen.kt`: `momentoMediaScrim` retention capsule, `momentoGridGap`, local `trashBackdrop` feeding glass `TrashSelectionControl` and Empty Trash FAB, and `momentoDialogContainerColor()` on dialogs.
- Updated `ViewerScreen.kt`: `viewerBackdrop` on `HorizontalPager`, `LocalMomentoBackdrop` for top/bottom glass chrome, `MomentoGlassSurface` wrapping `VideoPlaybackControls`/`PlaybackSeekBar`, and `momentoDialogContainerColor()` on Albums sheet & Trash dialog.
- Updated `NativeMapScreen.kt`: `mapBackdrop` on the osmdroid `AndroidView` with floating glass zoom-in/zoom-out `MomentoFloatingButton`s.
- Fixed two issues caught by the API 35 emulator instrumented suite:
  - Converted `momentoTypography` `letterSpacing` values in `MomentoTokens.kt` from `.em` to equivalent `.sp` values so Compose `OutlinedTextField` label interpolation never throws `Cannot perform operation for Em and Sp`.
  - Restored `9.dp` horizontal padding on the badge in `MemoryCardOverlay.kt` so `PlaceCardInstrumentedTest` right-inset assertion (`21 dp`) holds.
- Added `tests/android/instrumented/io/github/yzard/momento/feature/timeline/TimelineGlassPerformanceInstrumentedTest.kt` for the §7.2 2,000-item timeline glass scroll performance gate.

### Verification
- `./build_android_client.sh instrumented-test`: PASS — 67/67 tests passed on `momento-test(AVD) - 15` (API 35) in 57s. `TimelineGlassPerformanceInstrumentedTest` completed both solid and glass 2,000-item scroll passes in `1.033s` with no jank regression; **timeline header stays glass (no solid fallback required)**.
- `./build_android_client.sh verify`: PASS (`BUILD SUCCESSFUL in 1m 52s` — debug compile, JVM unit tests, androidTest compile, and lint passed in Docker).

---

## Phase 7: iOS alignment (§7.3) — DONE (implemented, not built or tested)

### Changes
- Created `src/ios/Core/Interface/InterfaceMetrics.swift` with §3.3 radii (`6/10/14/20/28 pt`), `gridGap` (`2 pt`), and `mediaScrim` (`Color.black.opacity(0.55)`).
- Updated `src/ios/Feature/Library/MediaGrid.swift`: replaced `.ultraThinMaterial` on the video duration badge with `InterfaceMetrics.mediaScrim` capsule + white monospaced-digit caption text, and set grid spacing to `InterfaceMetrics.gridGap`.
- Updated `src/ios/Feature/Library/CollectionCards.swift` and `CollectionsView.swift`: applied `InterfaceMetrics.mediaScrim` (with monospaced digits), `0.60` bottom gradient, `InterfaceMetrics.radiusMedium` continuous corners, and `InterfaceMetrics.gridGap` on Trash.
- Updated `src/ios/App/MainShell.swift`: replaced `cornerRadius: 16` on the navigation drawer with `InterfaceMetrics.radiusLarge` (`.continuous`), wrapped bottom floating controls in `GlassEffectContainer`, and kept `.toolbarBackground(.hidden)`.
- Updated `src/ios/Feature/Library/TimelineView.swift`: wrapped bottom floating chrome cluster in `GlassEffectContainer` and kept `.toolbarBackground(.hidden)`.
- Updated `src/ios/Feature/Viewer/MediaViewer.swift`: wrapped header and footer floating control clusters in `GlassEffectContainer` and added `@Environment(\.accessibilityReduceMotion)` branches to both custom `withAnimation` calls (filmstrip scroll and double-tap zoom).
- Updated `src/ios/Feature/Map/MapClusterMarker.swift` and `src/ios/Core/Interface/SelectionMark.swift`: replaced the two remaining `.system(size:)` calls with Dynamic Type text styles (`.caption.weight(.bold)` and `.footnote.weight(.bold)`) while preserving `SelectionMark`'s 24 pt circle, stroke, and white check.

### Verification
- **Not built or tested on this Linux host** (no Xcode/macOS; did not invoke `build_ios.sh` or `xcrun`).
- Static grep verification confirmed zero remaining `.system(size:)` or `.ultraThinMaterial` calls in `src/ios/`.
- Mac verification needed before release: run `tests/ios/` (`PaletteTests`, `SystemSwitchTests`, `CollectionCardsTests`, `TimelineViewTests`, `MapClusterMarkerTests`, and full unit/UI suites).

---

## Phase 8: Documentation (`docs/branding.md`) and final summary — DONE

### Changes
- Updated `docs/branding.md` concisely with the two deliberate §6.0 deviations (Android floating fill alpha when glass enabled; Web tile grid gap and 6 px radius), the glass vs. opaque content and on-photo `scrim-media` legibility rules, and the Web/Android/iOS reduced-transparency and accessibility fallbacks, referencing `docs/apple_glass_design.md` without duplicating it.
- Wrote `/home/zyin/momento_refactor/IMPLEMENTATION_GLASS.md`.
