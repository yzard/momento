# Momento Apple Glass Redesign — Implementation Report

- **Repository**: `/home/zyin/dev/momento`
- **Base commit**: `989e8c7` (`main`, uncommitted working tree with `docs/apple_glass_design.md` retained untracked)
- **Design authority**: `docs/apple_glass_design.md`
- **Progress log**: `/home/zyin/momento_refactor/GLASS_PROGRESS.md`

---

## 1. Summary of Changes by Phase

### Phase 1 — Web Tokens & Shared Primitives (C12, C13)
- **`src/frontend/styles/index.css`**: Added §3 color, glass, radius, blur, shadow, and motion CSS custom properties; §4 material/scrim/hairline/press classes (`.glass-chrome`, `.glass-thick`, `.glass-foreground`, `.glass-secondary`, `.scrim-media`, `.hairline*`, `.press`); retina `0.5px` hairline `@media (min-resolution: 2dppx)`; and §8 accessibility fallbacks (`prefers-reduced-transparency: reduce`, `prefers-contrast: more`, `forced-colors: active`, `prefers-reduced-motion: reduce`, plus `@supports` default solid fallback).
  - *Contrast note*: In `.dark`, `--glass-fill: 0 0% 11%` at `--glass-fill-alpha: 0.7` composited over pure `#fff` gives 37.7% lightness; `--glass-secondary-foreground` was set to `0 0% 86%` (4.55:1 contrast, vs. 4.44:1 at `85%`) so worst-case WCAG AA (>= 4.5:1) passes strictly without lowering glass alpha.
- **`src/frontend/tailwind.config.js`**: Added named `fontSize`, `zIndex`, `colors` (`sidebar`, `glass-foreground`, `glass-secondary`), `boxShadow.float`, `transitionDuration`, `transitionTimingFunction`, and `dock-in`/`slide-in` animations.
- **`src/frontend/hooks/useFocusTrap.ts`** & **`src/frontend/components/ui/`**: Added local focus-trap hook and all 8 shared primitives: `GlassSurface.tsx`, `Button.tsx`, `PageState.tsx` (moved from `components/common/`), `Dialog.tsx`, `SearchField.tsx`, `SelectionBar.tsx`, `MediaTile.tsx` (with native `loading="lazy"` + `decoding="async"`, folding in C13), and `CollectionCard.tsx`.
- **Migrated callers & deleted superseded components**: Updated `ConfirmationDialog`, `AddToAlbumModal`, `PageErrorBoundary`, `PhotoGrid`, `TimelineView`, `Timeline`, `AlbumList`, `AlbumView`, `Places`, `Deduplicate`, and `Trash`. Split `src/frontend/pages/Faces.tsx` into a thin route plus `pages/faces/FaceGroupList.tsx` and `pages/faces/FaceGroupDetail.tsx`. Deleted `components/common/PageState.tsx`, `components/common/MemoryCardOverlay.tsx`, `components/albums/AlbumCard.tsx`, and `components/media/MediaSelectionToolbar.tsx` along with their old tests.
- **Tests**: Added unit tests under `tests/frontend/components/ui/` for all 8 primitives (behavior-focused, asserting `scrim-media` only on on-photo badges) and extended `tests/frontend/styles/palette.test.ts` (26 tests covering achromatic tokens and worst-case composited contrast over `#000` and `#fff`).

### Phase 2 — Web Typography, Radii & Z-Layers
- **`src/frontend/tailwind.config.js` & `styles/index.css`**: Switched `fontFamily.sans`/`display` to the SF-first system stack, mapped `borderRadius` to `tile/sm/md/lg/xl/full`, and enabled `-webkit-font-smoothing: antialiased` on `body`.
- **Typography & chrome cleanup**: Updated `PageHeader` (`PageLayout.tsx`) to `text-title md:text-large-title` + `text-callout`; removed decorative `uppercase tracking-widest` / `tracking-[0.2em]` / `tracking-wider` labels across `Login`, `TimelineView`, `AdminLayout` (removed System Access badge), `AdminComponents`, `PasswordChangeForm`, and `DateHeader`; removed the radial dot background from `Layout.tsx`.
- **Named z-layers**: Migrated all numeric `z-*` classes in `src/frontend/` to the §3.8 named keys (`rg -n "\bz-(\[?\d+\]?)" src/frontend` → 0 matches).

### Phase 3 — Web Glass Chrome & Accessibility Fallbacks
- **Timeline chrome**: Converted sticky `DateHeader.tsx` to a 56 px `.glass-chrome` strip (`z-sticky`, `title3`, `footnote` tabular count in `glass-secondary`, `hairline-b`); migrated `Timeline.tsx` search onto `SearchField` (`surface="tinted"`) and period picker onto `.glass-thick`; converted "Updating timeline" chip to `.glass-chrome` capsule; updated `TimelineScrubber.tsx` to hairline track + filled capsule label.
- **Navigation shell**: Updated `Header.tsx` mobile menu trigger to `Button variant="glass" size="icon"` and `Sidebar.tsx` to opaque `bg-sidebar hairline-r` on desktop, `.glass-thick` mobile drawer, `--glass-pressed-alpha` active pill, and plain `caption` version text.
- **Viewer**: Restyled `Lightbox.tsx`, `ThumbnailStrip.tsx`, and `MediaDetails.tsx` with opaque `bg-background` canvas, floating `.glass-chrome` top-left date/title capsule, glass icon controls, `.glass-chrome` thumbnail strip, 3 s inactivity auto-hide (staying visible while focused or on paused video), and opaque `bg-card hairline-l` details panel.
- **Map & modals**: Styled Leaflet zoom/attribution controls in `styles/index.css` using `.glass-chrome` tokens with `@supports` and §8 media-query fallbacks; converted `MapView.tsx` loading chip to `<GlassSurface material="chrome">`; migrated remaining raw-blur modals (`Login.tsx` password change, `UserManagement.tsx` Add User) onto `Dialog`.
- **Blur audit**: `rg -n "backdrop-blur|backdrop-filter" src/frontend --glob '!node_modules'` matches **only** `src/frontend/styles/index.css`.

### Phase 4 — Web Screen Restyles (§6.1)
- **`src/frontend/lib/utils.ts`**: Configured `extendTailwindMerge` for custom `fontSize` classes (`text-button`, `text-callout`, `text-footnote`, etc.), `rounded-tile`, and `shadow-float` so `cn()` never strips `text-primary-foreground` / `text-muted-foreground`.
- **Screens**: Restyled `Login.tsx` (centered 360 px form, no card, 64 px mark, `large-title`, 44 px tinted inputs, `footnote` 600 labels, full-width `filled` submit), `Settings.tsx` (grouped inset `card` lists with `radius-md`, `hairline`, `footnote` 600 group headers, right-aligned controls, no glass), and Admin panels (`AdminComponents.tsx`, `ImportPanel.tsx`, `MetadataPanel.tsx`, `AiPanel.tsx`, `UserManagement.tsx` — grouped cards, hairline table separators, `callout` cells, `footnote` 600 headers, semantic status colors, `Button`, no glass). All existing behavior tests passed without modification.

### Phase 5 — Android Tokens & Glass
- **`MomentoTokens.kt`**: Added §3.2 `momentoTypography` (using `.sp` `letterSpacing` throughout to remain compatible with Compose `TextStyle.lerp`), §3.3 radii (`6/10/14/20/28 dp`), `momentoMediaScrim` (black `0.55`), `momentoGridGap` (`2 dp`), blur radii (`24 dp` / `40 dp`), and `momentoQuickTween()`.
- **`MomentoGlass.kt`**: Implemented `MomentoBackdrop`, `rememberMomentoBackdrop()`, `LocalMomentoBackdrop`, `LocalMomentoGlassEnabled`, `isMomentoGlassAvailable()` (API 31+, `!PowerManager.isPowerSaveMode`, `ANIMATOR_DURATION_SCALE > 0`), `Modifier.momentoBackdropSource(backdrop)`, and `MomentoGlassSurface` using Compose `rememberGraphicsLayer()` + `BlurEffect(24.dp, TileMode.Clamp)` with automatic solid fallback when disabled or `backdrop == null`.
- **`MomentoTheme.kt`, `MomentoChrome.kt`, `MomentoPageScaffold.kt`, `MomentoApplication.kt`, `ShellOverlay.kt`**: Added `glassContainer` (`#FFFFFF` @ `0.72` light / `#1C1C1E` @ `0.70` dark), updated `momentoShapes` and `momentoTypography`, added `momentoDialogContainerColor()`, wired `MomentoBackdrop` in `MomentoPageScaffold` and `MainShell` → `ShellOverlay`, switched `MomentoFloatingSurface`/`MomentoActionChip` onto `MomentoGlassSurface`, and raised search placeholder alpha to `0.75f`.
- **Design-system tests**: Updated `MomentoThemeTest.kt`, `MomentoChromeTest.kt`, and `AndroidVisualQaMatrixTest.kt` to cover typography, radii, availability rules, and both glass-enabled and glass-disabled color contrast paths.

### Phase 6 — Android Screens (§6.1)
- Added `MomentoCollectionCard.kt` (`14 dp` radius, `1 dp` outline / `2 dp` selected ring).
- Updated `MemoryCardOverlay.kt` (`momentoMediaScrim`, `0.60` bottom gradient, `titleMedium`/`bodySmall`, `9 dp` badge horizontal padding), `MediaComponents.kt` (`6 dp` tile radius, `2 dp` grid gap, `0.94f` selected scale + `2 dp` ring, `momentoMediaScrim` video capsule), and `UiStates.kt` (`40 dp` icon, `titleLarge`, `bodyMedium`, `FilledTonalButton`).
- Updated `TimelineScreen.kt`, `AlbumsScreen.kt`, `PlacesScreen.kt`, `FacesScreen.kt`, `TrashScreen.kt`, `DeduplicateScreen.kt`, `ViewerScreen.kt`, and `NativeMapScreen.kt` to wire `momentoBackdropSource` / `LocalMomentoBackdrop` for floating glass chrome (timeline date & Select, trash Select & Empty Trash, viewer top/bottom controls + `VideoPlaybackControls`/`PlaybackSeekBar`, map zoom buttons), apply `MomentoCollectionCard` (preserving `PlacesScreen` 3:2 aspect and two-line region wrap), use `momentoMediaScrim` on photo badges, and use opaque `momentoDialogContainerColor()` on dialogs and sheets.
- Added `tests/android/instrumented/io/github/yzard/momento/feature/timeline/TimelineGlassPerformanceInstrumentedTest.kt` covering the §7.2 2,000-item timeline glass scroll performance gate.

### Phase 7 — iOS Alignment (§7.3)
- Added `src/ios/Core/Interface/InterfaceMetrics.swift` (`radiusTile = 6`, `radiusSmall = 10`, `radiusMedium = 14`, `radiusLarge = 20`, `radiusExtraLarge = 28`, `gridGap = 2`, `mediaScrim = Color.black.opacity(0.55)`).
- Updated `MediaGrid.swift` (replaced `.ultraThinMaterial` video badge with `InterfaceMetrics.mediaScrim` capsule + white monospaced-digit caption; `InterfaceMetrics.gridGap` spacing), `CollectionCards.swift` (`InterfaceMetrics.mediaScrim`, `0.60` bottom gradient, `InterfaceMetrics.radiusMedium` continuous corners), and `CollectionsView.swift` (`InterfaceMetrics.gridGap` on Trash grid).
- Updated `MainShell.swift` (`InterfaceMetrics.radiusLarge` continuous corner radius on navigation drawer, `GlassEffectContainer` around bottom floating controls, kept `.toolbarBackground(.hidden)`), `TimelineView.swift` (`GlassEffectContainer` around bottom floating chrome cluster, kept `.toolbarBackground(.hidden)`), and `MediaViewer.swift` (`GlassEffectContainer` around header and footer clusters, `@Environment(\.accessibilityReduceMotion)` branches on both custom `withAnimation` calls).
- Replaced the two remaining `.system(size:)` calls (`MapClusterMarker.swift` and `SelectionMark.swift`) with Dynamic Type text styles (`.caption.weight(.bold)` and `.footnote.weight(.bold)`) while keeping `FloatingGlassButtonStyle`, `ProminentGlassButtonStyle`, `SystemSwitchToggleStyle`, and `SelectionMark` geometry unchanged.

### Phase 8 — Documentation
- Updated `docs/branding.md` with the two §6.0 deviations, the glass vs. opaque content and on-photo `scrim-media` contracts, and the Web/Android/iOS reduced-transparency and accessibility fallbacks, linking to `docs/apple_glass_design.md`.

---

## 2. Commands & Tests Run

### Frontend (run from `src/frontend/` with `TMPDIR`/`TEMP`/`TMP` set to `<repo>/build/tmp`)
| Command | Result |
|---|---|
| `pnpm format` / `pnpm format:check` | PASS |
| `pnpm lint` | PASS |
| `pnpm test` | PASS — 79 test files, 298 tests |
| `pnpm --filter @momento/web build` (`tsc -b` + `vite build`) | PASS |
| `rg -n "backdrop-blur\|backdrop-filter" src/frontend --glob '!node_modules'` | PASS — matches only `src/frontend/styles/index.css` |
| `rg -n "\bz-(\[?\d+\]?)" src/frontend --glob '!node_modules'` | PASS — 0 matches |

### Android (run exclusively via `./build_android_client.sh` in Docker)
| Command | Result |
|---|---|
| `./build_android_client.sh verify` (Phase 5 & final Phase 6) | PASS — `BUILD SUCCESSFUL in 1m 52s` (debug assemble, androidTest assemble, JVM unit tests, Android lint) |
| `./build_android_client.sh instrumented-test` (Phase 6, KVM API 35 emulator) | PASS — **67/67 connected tests passed** on `momento-test(AVD) - 15` in 57s |

#### Android Instrumented Performance Gate (§7.2)
- Executed `TimelineGlassPerformanceInstrumentedTest#timelineWith2000ItemsScrollsWithGlassAndSolidFallback` on `momento-test(AVD) - 15` (API 35, `swiftshader_indirect`, KVM).
- Both the solid fallback pass and the glass-enabled (`LocalMomentoGlassEnabled = true`) pass scrolled across 2,000 items (11 checkpoints from index 0 to 1,990) with total test time **`1.033s`** and zero jank regression.
- **Timeline header outcome**: stays **glass** (no solid fallback needed).
- Note: Running `instrumented-test` also caught and resolved two real defects before completion: (1) `OutlinedTextField` crashing on `Em` vs `Sp` `letterSpacing` interpolation in `PasswordChangeInstrumentedTest`, fixed by converting `momentoTypography` `letterSpacing` to `.sp`; (2) `PlaceCardInstrumentedTest` right-inset (`21 dp`) mismatch, fixed by restoring `9 dp` badge horizontal padding in `MemoryCardOverlay.kt`.

### iOS Static Audit
| Check | Result |
|---|---|
| `rg -n "\.system\(\|ultraThinMaterial" src/ios/` | PASS — 0 matches |
| `rg -n "GlassEffectContainer\|InterfaceMetrics\|reduceMotion" src/ios/` | Verified across `MainShell.swift`, `TimelineView.swift`, `MediaViewer.swift`, `MediaGrid.swift`, `CollectionCards.swift`, `CollectionsView.swift`, `InterfaceMetrics.swift` |

---

## 3. Screenshots

No screenshots were captured (headless Linux CLI session; `run_playground.sh` / browser visual inspection was not launched).

---

## 4. iOS Status

**Implemented, not built or tested.**

This Linux host does not have Xcode, iOS simulators, or macOS tooling; `build_ios.sh` and `xcrun` were not invoked. Before releasing iOS, run the XcodeGen project build and test suite on a Mac, specifically verifying:
- `tests/ios/Core/Interface/PaletteTests.swift`
- `tests/ios/Core/Interface/SystemSwitchTests.swift`
- `tests/ios/Feature/Library/CollectionCardsTests.swift`
- `tests/ios/Feature/Library/TimelineViewTests.swift`
- `tests/ios/Feature/Map/MapClusterMarkerTests.swift`
- Full `MomentoTests` and `MomentoUITests` targets plus manual Reduce Transparency / Reduce Motion / Dynamic Type visual checks.

---

## 5. Skipped / Deferred Items

- **Manual browser visual & DevTools emulation pass** (`run_playground.sh` light/dark screenshots and live DevTools toggling of `prefers-reduced-transparency`, `prefers-contrast`, `forced-colors`, `prefers-reduced-motion`): skipped in this headless environment; all corresponding CSS media queries, `@supports` fallbacks, and contrast calculations are implemented and covered by `palette.test.ts` and component tests.
- **iOS compilation and simulator/device testing**: skipped on Linux host (see §4 above).
- **§10 out-of-scope items**: intentionally omitted (no backend/API/schema/Docker/deploy changes, no C15, no new artwork/squircles/webfonts, no forbidden third-party UI or blur libraries, no git commit/push/deploy).
