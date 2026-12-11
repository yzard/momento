# Momento UI R5 — remove the dark top header shade (design)

Repo: `~/dev/momento` at `8321f9b` (main, clean, 3 ahead of `origin/main` `b2f220b`). Design only: no source edits,
no builds, no commits, no new screenshots taken in this pass.

## 0. Skill and reference files opened

- `/home/zyin/dev/momento/AGENTS.md` (repo contracts; these take precedence)
- `/home/zyin/.reviewer/skills/general-coding/SKILL.md`
- `/home/zyin/.reviewer/skills/project-structure/SKILL.md`
- `/home/zyin/.reviewer/skills/apple-design/SKILL.md`
- `/home/zyin/.reviewer/skills/write-swift/SKILL.md`
- `/home/zyin/momento_notes/ui-r5/brief_design.md`
- `add-modify-codebase` was **not** loaded. `add-modify-codebase/references/client-navigation.md` was **not opened**
  because the change does not apply to it. It only changes a header tint color. Tabs, view-state retention,
  editor overlays, navigation and scroll restoration stay the same.
- Other inputs: `docs/development.md` (commands), `~/momento_notes/ui-r4/{design.md,implement_report.md,brief_implement.md}`
  (capture procedure), and the R4 shots `android-after-pane-dark.png` and `web-after-expanded-dark.png`.

## 1. Summary and decision

The faint band is a **header tint gradient whose top color is the glass panel gray**, not the page background:

| Platform | Tint at top (dark) | Measured on R4 dark shots (x=700) |
|---|---|---|
| Android | `#1C1C1E` @ 0.70 (BLUR), 0.78 (TINT), 0.97 (SOLID) → transparent | y0 `#141415`, y20 `#0E0E0E`, y40 `#070708`, y60 `#010101`, y80 `#000000` |
| Web | `hsl(0 0% 11%)` (= `#1C1C1C`) @ 0.70 → transparent (mask) | y0 `#131313`, y20 `#0F0F0F`, y40 `#0B0B0B`, y60 `#060606`, y80 `#020202`, y100 `#000000` |
| iOS | none (navigation bar background hidden, top scroll-edge effect hidden) | — |

In light theme the same gradient uses white, and the page background is white, so no band is visible. That is why the user sees the band only in dark theme.

The gradient **does** have a purpose. On Android and web, page content (photo grid) scrolls under the
header, and the **title/subtitle are bare text** with no surface of their own (§3). The tint and
backdrop blur keep the title readable over scrolled photos.

**Decision (recommended): tint the header with the page background color instead of the glass panel gray.**
The header keeps its alpha, gradient, blur, and mask. Only the top RGB of the tint changes from the panel gray to
`background`:

- **Dark at rest:** black tint over a black page gives `#000000` at every pixel. The header area becomes
  one black surface with the rail/sidebar and content, which fixes the reported problem.
- **Dark while scrolled:** photos under the header are blurred and **darkened toward black** (tint alpha 0.70).
  The darkening is stronger than the current gray tint. Contrast for white title text over a pure-white photo
  at the top row improves from about 6.0:1 to about 8.2:1 (web token math). Readability is the same or better.
- **Light:** `background` is `#FFFFFF` and the current light tint is already white at the same alphas.
  The result is **visually identical in light** on both platforms. This is a single shared code path that
  stays visually identical in light, which is the case the brief allows.

**Trade-off (state this to the user):** the shade is not deleted. It becomes invisible on the black page and shows
only as a soft black fade over photos that scroll under the title. If the user wants no shade over photos at all,
the alternative is to drop the header backdrop in dark only. That makes the white title (and on Android the
`timeline-date-control` chevron) sit directly on bright photos while scrolling, with no scrim, and readability
fails on light images. A "solid only when scrolled" variant would need scroll state from every
`MomentoPageScaffold` caller (10 screens with different scroll containers) and from every web page. It adds a
hard edge and new plumbing for no visible benefit over a black tint, because the black tint is already invisible at rest.
Not recommended.

The R4 claim that "the gradient exists for legibility" is **correct**. This design keeps that behavior and removes the visible band.

## 2. Android — what exists today (file:line at 8321f9b)

Paths relative to `src/android/app/src/main/java/io/github/yzard/momento/`.

- Tokens: `app/designsystem/MomentoTheme.kt:126-138` `momentoGlassPanelColors(darkTheme)`. Dark
  `glassContainer = #1C1C1E@0.70`, `tintContainer = #1C1C1E@0.78`, `container = #1C1C1E@0.97`. Light uses white at
  0.72 / 0.80 / 0.98. `momentoGlassFill(colors, mode, material)` is at `MomentoTheme.kt:143-156`. Page background:
  `darkColors.background = #000000` (`MomentoTheme.kt:~76`), `lightColors.background = #FFFFFF` (`:~40`).
  These panel tokens are also used by sheets, dialogs, chips and `MomentoGlassSurface`. **Do not change them.**
- Gradient: `app/designsystem/MomentoGlass.kt:401-402` `momentoHeaderGradient(top)` = vertical `top → top@0`.
- Backdrop: `app/designsystem/MomentoGlass.kt:404-428` `MomentoHeaderBackdrop(modifier)`:
  - BLUR (API 31+, backdrop present) at `:411-424`: `BlurredGlassBackdrop(fill = momentoGlassFill(colors, mode, CHROME),
    firstFrameFill = momentoGlassFill(colors, TINT, CHROME))`, masked by a black→transparent `DstIn` gradient.
  - TINT/SOLID at `:425-427`: `Box(background(momentoHeaderGradient(fill)))`.
  - There is no light/dark branch in this function. The theme enters only through `momentoGlassPanelColors()`.
- Bar: `app/designsystem/MomentoGlass.kt:430-442` `MomentoGlassBar`. It draws the backdrop with `matchParentSize()` under a
  status-bar-padded content row.
- Applied on **every `MomentoPageScaffold` page** (`app/designsystem/MomentoPageScaffold.kt:96-110`), not only on Timeline:
  `feature/timeline/TimelineScreen.kt:281`, `feature/albums/AlbumsScreen.kt`, `feature/media/MomentoCollectionDetail.kt`,
  `feature/places/PlacesScreen.kt`, `feature/faces/FacesScreen.kt`, `feature/map/NativeMapScreen.kt`,
  `feature/settings/SettingsScreen.kt`, `feature/admin/AdminScreen.kt`, `feature/deduplicate/DeduplicateScreen.kt`,
  `feature/trash/TrashScreen.kt`. It is also used by `MomentoDetailPageHeader` (`app/designsystem/MomentoChrome.kt:130-148`), which only
  `MomentoChromeInstrumentedTest` calls. The media viewer does not use it (`docs/viewer_chrome_design.md:357`).
- Content scrolls under the header: the scaffold content box fills the screen (`MomentoPageScaffold.kt:81-95`) with
  `top = statusBar + 80.dp` content padding. Timeline passes that padding to its `LazyVerticalGrid`
  (`TimelineScreen.kt:342,446-449`). At rest the header covers only the black page background. While scrolling,
  photos pass under it. The scaffold content box is also the blur source (`momentoBackdropSource`, `:84`), and its
  `.background(colorScheme.background)` makes the recorded backdrop black at rest in dark.

## 3. Android/web — how header controls get contrast today

- Android title: `MomentoPageTitle` (`app/designsystem/MomentoChrome.kt:~20-31`) is bare text in
  `colorScheme.onBackground` (white in dark). The subtitle (`colors.secondaryContent`) and the title-action icon
  (`timeline-date-control`, tint `colors.content`) are also bare. **These depend on the header tint while photos
  scroll under them.**
- Android trailing/back controls: `MomentoFloatingIconButton` / floating groups draw their own capsule surfaces
  (`app/designsystem/MomentoFloatingGlass.kt:~40-74`, `MomentoFloatingGlassSurface`: blur, tint, or solid capsule). They are
  readable without the header tint.
- Web title: `PageHeader` (`src/frontend/components/layout/PageLayout.tsx:42-53`). `h1.text-foreground` and the
  description `text-muted-foreground` are bare text. **They depend on the header tint while content scrolls under the sticky bar.**
- Web actions (Timeline `src/frontend/pages/Timeline.tsx:92-130`): `SearchField surface="tinted"` and
  `Button variant="tinted"` have their own surfaces and do not depend on the header tint.

## 4. Web — what exists today

- Component: `src/frontend/components/ui/GlassSurface.tsx:7-11` maps `material="header"` → class `glass-header`. The only
  user is `PageTitleBar` (`src/frontend/components/layout/PageLayout.tsx:22-35`, `sticky top-0 z-sticky … pt-16 md:pt-6`).
  `PageTitleBar` is used by every page header (Timeline, Albums/AlbumView/AlbumList, Places, Faces list/detail,
  Deduplicate, Trash, Settings, AdminLayout). `DateHeader` no longer uses `glass-header` (asserted by
  `tests/frontend/components/timeline/DateHeader.test.tsx:12`).
- CSS: `src/frontend/styles/index.css:131-170`:
  - `:138` `--header-tint: hsl(var(--glass-fill) / var(--glass-fill-alpha));`
  - `:139` fallback `background: linear-gradient(to bottom, var(--header-tint), transparent)`
  - `:142-153` (mask supported) solid `--header-tint` + `backdrop-filter: blur(24px) saturate(180%)` + mask black→transparent
  - `:155-161` reduced transparency/contrast/forced colors: `--header-tint: hsl(var(--glass-fill) / var(--glass-solid-alpha));`, no blur
  - `:163-170` forced colors: `background: Canvas`, no mask (leave unchanged)
- Tokens: light `--glass-fill: 0 0% 100%` (`:49`) equals light `--background: 0 0% 100%` (`:22`). Dark `--glass-fill: 0 0% 11%`
  (`:101`) differs from dark `--background: 0 0% 0%` (`:77`). `--glass-fill` is also used by `glass-chrome`/`glass-thick`
  and solid fallbacks (`:271,283,288,340,356,456,473,480`). **Do not change `--glass-fill`.**

## 5. iOS — finding: no comparable shade; recommend **no iOS code change**

Paths relative to `src/ios/`:
- `App/MainShell.swift:143-144`: every page in the shell's `NavigationStack` has `.toolbarBackground(.hidden, for: .navigationBar)`
  and `.scrollEdgeEffectHidden(true, for: .top)`.
- `Feature/Library/TimelineView.swift:90-91`: Timeline repeats both modifiers on its `ScrollView`. Its top controls (date
  button in `.principal`, Select/Done in `.topBarTrailing`) use `FloatingGlassButtonStyle` capsules
  (`Core/Interface/FloatingGlass.swift:21-44`, `.glassEffect(... in: .capsule)`) with
  `.sharedBackgroundVisibility(.hidden)`. These controls have their own glass surface.
- `Feature/Library/CollectionDetail.swift:48-49`: same two modifiers.
- No `LinearGradient`, `Material`, `safeAreaInset/safeAreaBar(edge: .top)`, or `UINavigationBarAppearance` sits over a page
  header. The only top `safeAreaBar` is the media viewer (`Feature/Viewer/MediaViewer.swift:75`, with top/bottom scroll-edge effects
  hidden at `:71`). It is out of scope. The remaining `LinearGradient`s are the viewer filmstrip side fades and the collection-card
  bottom label scrim (`Feature/Library/CollectionCards.swift:34`). Neither is a header shade.
- The iPad permanent rail already uses `Color(uiColor: .systemBackground)` (`App/MainShell.swift:117`, R4 commit `8321f9b`).

The Apple-design read matches the current iOS setup: the bar is transparent, controls float on their own
glass capsules, and the large/inline title follows system behavior. Adding or removing anything here would only cause churn. **Do not touch iOS.**

## 6. Implementation file list for Codex (exact changes)

### Android

1. `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoTheme.kt`
   Add one pure token function next to `momentoGlassFill` (no default arguments):
   ```kotlin
   /** Page-header tint: the page background color at the chrome glass alpha for [mode]. */
   fun momentoHeaderFill(colors: GlassPanelColors, mode: MomentoGlassMode, background: Color): Color =
       background.copy(alpha = momentoGlassFill(colors, mode, MomentoGlassMaterial.CHROME).alpha)
   ```
   Do not modify `GlassPanelColors`, `momentoGlassPanelColors`, or `momentoGlassFill`.
2. `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoGlass.kt`, `MomentoHeaderBackdrop` (`:404-428`):
   - `val background = MaterialTheme.colorScheme.background` (`MaterialTheme` is already imported).
   - Replace `val fill = momentoGlassFill(colors, mode, chrome)` with `momentoHeaderFill(colors, mode, background)`.
   - Replace `firstFrameFill = momentoGlassFill(colors, MomentoGlassMode.TINT, chrome)` with
     `momentoHeaderFill(colors, MomentoGlassMode.TINT, background)`.
   - Keep the `chrome` material (blur radius), the BLUR mask, the TINT/SOLID gradient, `momentoHeaderGradient`, and
     `MomentoGlassBar`. No new branch on dark/light is needed because the background token drives the theme.
   - Note: `MomentoGlassBar` sets the glass `ProvideMomentoGlassContent` scheme only for its **content** child
     (`:437-440`). `MomentoHeaderBackdrop` is composed outside that provider, so `MaterialTheme.colorScheme.background`
     there is the real page background (`#000000` / `#FFFFFF`). Keep `MomentoHeaderBackdrop` outside the provider.
3. Do not touch: `MomentoPageScaffold.kt`, `MomentoChrome.kt` (title colors), `MomentoFloatingGlass.kt`, the
   R4 rail/pane code in `app/navigation/*` (selected highlight, widths, collapse persistence),
   `momentoGlassPanelColors` tokens, the glass mode logic, the version (`1.0.30` / `1000030`), or any screen file.

### Web

4. `src/frontend/styles/index.css`:
   - `:138` → `--header-tint: hsl(var(--background) / var(--glass-fill-alpha));`
   - `:157` → `--header-tint: hsl(var(--background) / var(--glass-solid-alpha));`
   - Leave the fallback gradient (`:139`), blur/mask (`:142-153`), forced-colors `Canvas` (`:163-170`), every `--glass-fill`
     token and its other users, and `.glass-header { color: … }` (`:131-134`) unchanged.
   - Light: `--background` = `--glass-fill` = `0 0% 100%`, so output is byte-identical in the computed color.
5. Do not touch `PageLayout.tsx`, `GlassSurface.tsx`, `Sidebar.tsx`/`Layout.tsx` (R4 sidebar work), the page components, or tokens.

### Docs

6. `docs/date_header_icon_design.md:34` states the header material as "`--glass-fill` at `--glass-fill-alpha`". Update that
   cell to "`--background` at `--glass-fill-alpha`". Leave other historical plan docs alone. No architecture topic in
   `AGENTS.md` covers this styling.

### iOS

7. No change (§5).

Layout: every touched file is already in its canonical location (`src/android/...`, `src/frontend/...`,
mirrored tests under `tests/android/...` and `tests/frontend/...`). No directory migration is triggered.

## 7. Tests

Existing tests that cover this area. Expected effect:
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoGlassInstrumentedTest.kt`
  `headerRevealsSharpStripesAtItsBottomAndKeepsForegroundOpaque` (light+dark × BLUR/TINT/SOLID). The stripe contrast is
  `(1 − α)` for any tint RGB because the helper measures gamma-encoded luminance differences, so the black tint leaves
  top/middle/bottom contrast unchanged. **Expected to pass unchanged.**
- `tests/android/io/github/yzard/momento/app/designsystem/{MomentoThemeTest,MomentoChromeTest,AndroidVisualQaMatrixTest}.kt`
  assert the panel tokens (`#1C1C1E` etc.). Those tokens do not change. **Unaffected.**
- `TimelineGlassPerformanceInstrumentedTest`, `FloatingControlsInstrumentedTest`, `MomentoChromeInstrumentedTest`: structural
  and performance checks. **Unaffected.**
- `tests/frontend/components/layout/PageLayout.test.tsx:37`, `tests/frontend/pages/Timeline.test.tsx:94` assert the
  `glass-header` class. **Unaffected.**
- `tests/frontend/styles/palette.test.ts` parses tokens from `index.css`. **Unaffected**, and it gets the extension below.

Add or extend these (behavior, not wording):
1. **Android JVM**, `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt` (it already covers
   `momentoGlassFill`). For each theme × each `MomentoGlassMode`:
   - `momentoHeaderFill(colors, mode, momentoColorScheme(dark).background).compositeOver(background) == background`
     (no band at rest).
   - Light: `momentoHeaderFill(...) == momentoGlassFill(colors, mode, CHROME)` (light unchanged).
   - Dark: alpha equals the chrome glass alpha for that mode (the scrim strength over photos is kept), and white `onBackground`
     over `momentoHeaderFill(...).compositeOver(Color.White)` has contrast ≥ 4.5.
2. **Android instrumented**, `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
   `permanentNavigationSharesTheContentBackground` / `assertContinuousBackground` (`:231-285`): also assert that
   header pixels equal `background` at `(panelWidth + 2, 2)`, `(900, 2)`, and `(900, 40)` (the title is at x≈300–404, y≈15–50
   in the pane shot, so these points avoid text). This **fails at 8321f9b in dark** (`#141415`) and passes in light. That makes
   it the regression test for this change. Add it **after** the before-captures (see §8 step 1) so the before run still
   produces screenshots. Use exact equality like the existing helper. If BLUR rounding yields ±1/255, report the observed
   value and use a documented 1/255 tolerance only for the header points.
3. **Web**, `tests/frontend/styles/palette.test.ts`: add a per-theme case. Read the `--header-tint` declarations from the
   `.glass-header::before` rules (`hsl(var(--X) / var(--Y))`), resolve `X`/`Y` from that theme's tokens, then assert:
   (a) the tint composited over `--background` equals `--background` (no band) for both the normal and the reduced-transparency
   tint, and (b) `--foreground` and `--glass-foreground` contrast against the tint composited over a 100% (white photo)
   backdrop is ≥ 4.5. This uses color math, not a string match on the variable name.
No iOS tests (no iOS change).

## 8. Implementation constraints, screenshot plan, and checks (Codex must follow)

Constraints:
- Make local commit(s) on `main` only, on top of `8321f9b`, fast-forward-able from `b2f220b`. **Do NOT push. Do NOT deploy.**
  Do not build or retag Docker images.
- **Do NOT bump the Android version** (stays `1.0.30` / `1000030`).
- Run Android build/test **only** through `./build_android_client.sh` (Docker). Never run host gradle/adb/java/emulator.
  Do not invoke Android Dockerfiles directly. Do not assemble a release APK.
- Before any host tool, run `mkdir -p build/tmp` and export `TMPDIR`, `TEMP`, and `TMP` as the absolute `$PWD/build/tmp`.
- iOS: no source change (none needed). Do not build or UI-test iOS. Do not contact the Mac or any other machine.
- Do not change the R4 continuous rail/sidebar work, selected-item highlights, rail widths, or persistence.

Screenshots (`~/momento_notes/ui-r5/shots/`), using the R4 capture mechanism (`AdaptiveNavigationInstrumentedTest`
`saveScreenshot` → `$MOMENTO_BUILD_STATE/android/reports/instrumented-test/…/navigation/{rail,pane}-{light,dark}.png`;
web via Playwright against the built app with a local fixture account, theme set through the app setting):
1. **BEFORE at 8321f9b product code** (no product change and no new header assertion yet): run
   `./build_android_client.sh instrumented-test`. Copy `navigation/rail-dark.png` → `android-before-rail-dark.png` and
   `navigation/pane-dark.png` → `android-before-pane-dark.png` (1024×713 dp window). Capture web at 1440×900 in dark:
   `web-before-expanded-dark.png`, `web-before-collapsed-dark.png`.
2. Make the product change and add the tests from §7.
3. **AFTER**: rerun `./build_android_client.sh instrumented-test`. Copy `android-after-rail-dark.png`, `android-after-pane-dark.png`,
   `android-after-pane-light.png`. Capture `web-after-expanded-dark.png`, `web-after-collapsed-dark.png`,
   `web-after-expanded-light.png`.
4. Optional but recommended for the readability claim: one dark capture **scrolled** so photos sit under the header (web Timeline
   with fixture media, e.g. `web-after-scrolled-dark.png`). Report it if taken. Do not claim readability from it if it was not captured.
5. Sanity check by sampling: in each dark AFTER shot, pixels at x=700 (Android) / x=900 (web) for y=0..100 must be `#000000`.
   The light AFTER shots must match the R4 light after shots in the header band.

Composites (`~/momento_notes/ui-r5/cmp/`). Build them from the captured shots with ImageMagick. Do not hand-draw them. Example:
```bash
cd ~/momento_notes/ui-r5
label() { magick "$1" -gravity north -background '#808080' -fill white -pointsize 28 -splice 0x44 -annotate +0+6 "$2" "$3"; }
for pv in android:rail android:pane web:expanded web:collapsed; do
  p=${pv%%:*}; v=${pv##*:}
  label "shots/$p-before-$v-dark.png" BEFORE "$TMPDIR/r5-before.png"
  label "shots/$p-after-$v-dark.png"  AFTER  "$TMPDIR/r5-after.png"
  magick "$TMPDIR/r5-before.png" "$TMPDIR/r5-after.png" -background '#808080' -splice 8x0 +append "cmp/$p-$v-dark-cmp.png"
done
rm -f "$TMPDIR/r5-before.png" "$TMPDIR/r5-after.png"
```
Required outputs: `android-rail-dark-cmp.png`, `android-pane-dark-cmp.png`, `web-expanded-dark-cmp.png`,
`web-collapsed-dark-cmp.png`. Each is a labeled BEFORE | AFTER pair built from the matching shots. The mid-gray label
strip and divider stay visible on black. Delete the temporary files on both success and failure (use a trap).

Checks:
- `./build_android_client.sh verify` (compile, JVM tests incl. new `MomentoThemeTest` cases, lint).
- `./build_android_client.sh instrumented-test` (must include `AdaptiveNavigationInstrumentedTest` with the new header
  assertions and `MomentoGlassInstrumentedTest`). If the full suite is impractical, say so in the report.
- Web (TMPDIR set, same set as R4): `pnpm lint`, `pnpm test`, `pnpm --filter @momento/web exec tsc -b` (repo root),
  `pnpm format:check`, `pnpm build`.
- Report: commits, check results, sampled header pixels before/after, the readability trade-off from §1, and that iOS was
  intentionally not changed.
