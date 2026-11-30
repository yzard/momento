# Android glass implementation plan

- Date: 2026-11-30
- Base revision: `4721a45` (main). The glass redesign landed in `5ad39f5`.
- Scope: Android only (`src/android/`, `tests/android/`), plus the Android-specific sentences
  in `docs/apple_glass_design.md` and `docs/branding.md` (§5.1).
- Status: plan only. Do not bump `versionName` or `version.txt`. Do not commit.

Every value and decision that the implementation needs is in this file. If a value is missing,
use the nearest existing token. Do not add a third-party blur library (Haze or another one),
`RenderScript`, or a screenshot framework.

Paths are relative to `src/android/app/src/main/java/io/github/yzard/momento/` unless they
start with `docs/`, `tests/`, or `src/`.

---

## 1. Why `5ad39f5` does not look like glass on Android

The investigation (`ANDROID_GLASS_FINDINGS.md`) is mostly correct. The code confirms these
items, and it corrects or extends some of them as follows.

1. **Glass is usually off.** `isMomentoGlassAvailable` (`app/designsystem/MomentoGlass.kt:46`)
   requires API 31+, power-save off, **and** `ANIMATOR_DURATION_SCALE > 0`. Confirmed. The
   value is read once (`remember(context)`), so it does not update when power-save changes.
   Correction/addition: `docker/entrypoint_android.sh:191` sets `animator_duration_scale 0` on
   the test emulator. As a result, every instrumented test that uses the real `MomentoTheme`
   ran with glass off. Only `TimelineGlassPerformanceInstrumentedTest` exercised the blur path,
   because it overrides the local.
2. **The fallback is solid.** When glass is off, `MomentoGlassSurface` uses
   `FloatingControlColors.container` (white 0.98 / `#1C1C1E` 0.97). That is opaque to the eye.
   There is no translucent-tint path. Confirmed.
3. **A null backdrop also makes the surface solid.** `useRealGlass` also requires
   `backdrop != null`. `MomentoPageScaffold` creates a backdrop only when `trailingContent` or
   `bottomContent` is present (`MomentoPageScaffold.kt:80`). Timeline and Settings pass neither,
   so they have no backdrop. The shell backdrop is installed only for `MainRoute.Collection`.
4. **The page header is not glass.** Correction: the investigation says the shared header
   was restyled. It was not. `MomentoPageHeader` is a plain `Row` with no fill. On Timeline,
   Albums, collection details, Places, Faces, Trash, and Settings, the title is drawn
   directly over the scrolling content. The opaque `colorScheme.background` on the page canvas
   is correct (web also has an opaque canvas) and is not a cause.
5. **Direct `MomentoGlassSurface` uses.** There are three: `MomentoActionChip`,
   `MomentoFloatingSurface`, and the viewer `VideoPlaybackControls`. Correction: this is
   misleading as a measure of coverage, because `MomentoFloatingButton`,
   `MomentoFloatingDock`, and `MomentoSelectionDock` call `MomentoFloatingSurface`. Docks,
   floating buttons, the shell overlay, and the viewer capsules therefore *are* on the glass
   path. They render solid only for the reasons in items 1–3.
6. **Dialogs and sheets are translucent without blur.** `momentoDialogContainerColor()`
   gives `AlertDialog`/`ModalBottomSheet` the 0.72/0.70 chrome fill. It does this without any
   blur, over the Material scrim. The result is a muddy panel when glass is on and a solid
   panel when it is off. Six `AlertDialog` call sites do not use it at all (for example
   `BackupHistoryDialog`, `AccountSettingsSection`, `MediaCacheSettingsSection`, the viewer
   error dialog, and `MomentoApplication.kt:261`). Menus (`DropdownMenu`) and the navigation
   drawer (`ModalDrawerSheet`, `MomentoApplication.kt:703`) are opaque.
7. **Even when blur runs, it reads as milky.** The fill is 0.72/0.70 over a blur that has no
   saturation boost. Web uses `saturate(180%)`, which is the main reason the web glass looks
   colored and alive. `BlurEffect` is allocated on every draw
   (`MomentoGlass.kt:149`). The surface records only its own bounds with `TileMode.Clamp`, so
   the edges smear. The 16 dp elevation shadow is drawn under a translucent surface, and it has
   not been checked whether that shadow shows through.
8. **Backdrop freshness is not guaranteed.** The glass surface's draw block reads no state that
   changes when the source re-records. Whether a scrolled backdrop shows up in the blur depends
   on HWUI's shared-RenderNode damage propagation, and no test checks it.
9. **Login is solid.** `LoginScreen` and `ForcedPasswordChangeScreen` use a plain
   `Surface(color = background)`. `docs/apple_glass_design.md` §6 specified "no glass" for
   login. This plan changes that because the user asked for it (§4.6).
10. **The performance test is a budget only.** `TimelineGlassPerformanceInstrumentedTest`
    compares the scroll time of solid and glass rendering. It does not install a runtime gate.
    Confirmed.
11. **Video cannot be captured.** `PlayerView` uses a `SurfaceView` by default. A
    `GraphicsLayer` cannot capture `SurfaceView` frames, so glass over a playing video shows
    only the fill over the unblurred video.

Conclusion: the user is right. On most devices and on most screens, the user sees a solid
0.97/0.98 capsule, a fill-less header, and opaque dialogs. Where blur does run, it is too
washed out to read as the web material.

---

## 2. Design rules for this plan (Android-only deviations)

These replace the corresponding Android statements in `apple_glass_design.md` §5.9, §6 (Login
row), §7.2, and §8, and in `branding.md` "Glass chrome, scrims, and accessibility". Shared token
*names* and the web/iOS values do not change.

1. Three render modes replace the Boolean:
   - `BLUR`: real backdrop blur plus saturation, with the web fills (chrome 0.72/0.70, thick
     0.86/0.84).
   - `TINT`: no blur. A visibly translucent fill is used, plus an edge scrim on photo pages.
   - `SOLID`: the existing near-opaque `container` (0.98/0.97). Used only for reduce
     transparency.
2. The animator duration scale is **not** an input. Reduced motion keeps static glass, and the
   existing fades already follow the animator scale.
3. Power-save gives `TINT`. A real reduce-transparency signal gives `SOLID` (web parity:
   `prefers-reduced-transparency` → solid).
4. Sheets, dialogs, the navigation drawer, login, and menus are glass. They use the thick
   material. Settings rows, admin cards, the viewer information pane, and the forms inside
   the panels stay opaque content.
5. Only one glass layer is drawn at each point. A glass surface nested inside another glass
   surface renders "plain": transparent, with a 1 dp outline and no blur or shadow. This is
   enforced in the primitive, not at each call site.
6. Brand: all fills are black, white, or `#1C1C1E` at some alpha. Red is used only for
   destructive actions and errors. The selection mark (one circle with a white check) is
   unchanged. The 56 dp control height is unchanged.

---

## 3. Primitive changes (`app/designsystem/`)

### 3.1 Enablement: `MomentoGlass.kt`

Delete `LocalMomentoGlassEnabled`, `isMomentoGlassAvailable`, and
`currentAnimatorDurationScale`. Add:

```kotlin
enum class MomentoGlassMode { BLUR, TINT, SOLID }
enum class MomentoGlassMaterial { CHROME, THICK }

data class MomentoGlassState(
    val mode: MomentoGlassMode,
    val crossWindowBlur: Boolean,   // true only when mode == BLUR and WindowManager allows it
)

val LocalMomentoGlassState = staticCompositionLocalOf {
    MomentoGlassState(MomentoGlassMode.SOLID, crossWindowBlur = false)
}
internal val LocalMomentoGlassNesting = staticCompositionLocalOf { false }

internal fun momentoGlassMode(
    sdkInt: Int,
    powerSaveMode: Boolean,
    reduceTransparency: Boolean,
): MomentoGlassMode = when {
    reduceTransparency -> MomentoGlassMode.SOLID
    sdkInt < Build.VERSION_CODES.S || powerSaveMode -> MomentoGlassMode.TINT
    else -> MomentoGlassMode.BLUR
}

internal fun momentoSurfaceMode(mode: MomentoGlassMode, hasBackdrop: Boolean): MomentoGlassMode =
    if (mode == MomentoGlassMode.BLUR && !hasBackdrop) MomentoGlassMode.TINT else mode

internal fun momentoDialogMode(state: MomentoGlassState): MomentoGlassMode =
    if (state.mode == MomentoGlassMode.BLUR && !state.crossWindowBlur) MomentoGlassMode.TINT else state.mode

internal fun samsungReduceTransparency(settingValue: Int): Boolean = settingValue == 1
internal const val SAMSUNG_REDUCE_TRANSPARENCY_KEY = "accessibility_reduce_transparency"
```

`@Composable internal fun rememberMomentoGlassState(): MomentoGlassState` (it replaces
`rememberMomentoGlassEnabled`):

- `powerSaveMode`: start from `PowerManager.isPowerSaveMode`. Update it from a
  `BroadcastReceiver` for `PowerManager.ACTION_POWER_SAVE_MODE_CHANGED`. Register the receiver
  with `ContextCompat.registerReceiver(..., ContextCompat.RECEIVER_NOT_EXPORTED)` in a
  `DisposableEffect(context)` and unregister it in `onDispose`.
- `reduceTransparency`: `Settings.System.getInt(resolver, SAMSUNG_REDUCE_TRANSPARENCY_KEY, 0)`
  through `samsungReduceTransparency`. Keep it current with a `ContentObserver` (main-looper
  `Handler`) on `Settings.System.getUriFor(KEY)`, registered in the same `DisposableEffect`.
  This is best-effort. AOSP has no public reduce-transparency API, and other OEMs return the
  default 0. Verify it on the user's Samsung device (§5.4). Do not add a Settings row.
- `crossWindowBlur` (API 31+ only): `WindowManager.isCrossWindowBlurEnabled`, kept current with
  `addCrossWindowBlurEnabledListener(ContextCompat.getMainExecutor(context), listener)` and
  removed in `onDispose`. Below API 31 it is `false`. The final value is
  `mode == BLUR && crossWindowBlurEnabled`.
- No new threads or coroutines are needed. Everything is main-thread callbacks.

`MomentoTheme` provides `LocalMomentoGlassState provides rememberMomentoGlassState()` instead of
`LocalMomentoGlassEnabled`.

### 3.2 Tokens: `MomentoTheme.kt` / `MomentoTokens.kt`

Extend `FloatingControlColors` with required fields (update every constructor call, including
`tests/.../MomentoChromeTest.kt:14`):

| Field | Light | Dark | Use |
|---|---|---|---|
| `container` (existing) | white 0.98 | `#1C1C1E` 0.97 | `SOLID`, both materials |
| `glassContainer` (existing) | white 0.72 | `#1C1C1E` 0.70 | `BLUR` chrome (= web `--glass-fill-alpha`) |
| `glassThickContainer` (new) | white 0.86 | `#1C1C1E` 0.84 | `BLUR` thick (= web `--glass-thick-alpha`) |
| `tintContainer` (new) | white 0.80 | `#1C1C1E` 0.78 | `TINT` chrome |
| `tintThickContainer` (new) | white 0.90 | `#1C1C1E` 0.88 | `TINT` thick (sheets, dialogs, menus, drawer, login card) |
| `secondaryContent` (new) | `#3A3A3C` | `#E5E5EA` | subtitles and secondary text on any glass |
| `highlight` (new) | white 0.55 | white 0.10 | 1 px inner top highlight (= web `--glass-highlight-alpha`) |
| `separator` (new) | black 0.12 | white 0.16 | glass bar bottom hairline (= web `--separator-alpha`) |

`content`, `selected`, and `outline` are unchanged.

```kotlin
fun momentoGlassFill(colors: FloatingControlColors, mode: MomentoGlassMode, material: MomentoGlassMaterial): Color
```

`SOLID` maps to `container`. `BLUR` maps to `glassContainer`/`glassThickContainer`. `TINT` maps
to `tintContainer`/`tintThickContainer`.

New values in `MomentoTokens.kt`:

- `momentoGlassSaturation = 1.8f` (= web `--glass-saturate`).
- `momentoModalScrimAlphaLight = 0.32f` and `momentoModalScrimAlphaDark = 0.55f`
  (= web `--scrim-modal-alpha`).
- `momentoEdgeScrimAlpha = 0.60f` (TINT edge scrim, §3.5).
- `momentoViewerEdgeScrimAlpha = 0.45f`.
- `momentoAuthArtworkAlphaLight = 0.50f` and `momentoAuthArtworkAlphaDark = 0.35f` (§4.6).

`momentoGlassBlurRadius` (24 dp) and `momentoThickGlassBlurRadius` (40 dp) stay.

Delete `momentoDialogContainerColor()`. Its callers move to the §3.6 wrappers.

Contrast check (this is what the JVM test asserts, §5.2): composite every fill over pure black
and pure white. `content` must reach ≥ 4.5:1 and `secondaryContent` must reach ≥ 4.5:1 against
every result. The values above pass. The worst case is dark `secondaryContent` on dark
`glassContainer` over white, at about 4.9:1.

### 3.3 Backdrop capture: `MomentoBackdrop` / `momentoBackdropSource`

- Add `internal var contentVersion by mutableIntStateOf(0)` to `MomentoBackdrop`. In the
  source's `drawWithContent`, increment it after each `layer.record`. Every glass surface reads
  `contentVersion` in its draw block. This guarantees a redraw (one frame later at most) when
  the backdrop changes. Do not rely on shared-RenderNode damage propagation.
- `momentoBackdropSource` records only when `LocalMomentoGlassState.current.mode == BLUR`.
  Otherwise it returns `this`, as today.
- Rule (KDoc on the modifier): the source must be a sibling *under* its glass surfaces, never
  an ancestor of them. Put `.background(...)` **after** `.momentoBackdropSource(...)` in the
  chain, so that the recorded layer is opaque and transparent gaps do not blur into halos.
- `rememberMomentoBackdrop()` is unchanged.

### 3.4 `MomentoGlassSurface` (replace the body)

New signature. All parameters are required; update every caller explicitly:

```kotlin
@Composable
fun MomentoGlassSurface(
    modifier: Modifier,
    shape: Shape,
    material: MomentoGlassMaterial,
    fillOverride: Color?,          // pressed/disabled chip color; null = momentoGlassFill(...)
    edge: MomentoGlassEdge,        // OUTLINE (capsules/panels) or BOTTOM_HAIRLINE (bars)
    elevated: Boolean,             // false for bars and nested surfaces
    backdrop: MomentoBackdrop?,    // pass LocalMomentoBackdrop.current explicitly at call sites
    content: @Composable () -> Unit,
)
enum class MomentoGlassEdge { OUTLINE, BOTTOM_HAIRLINE }
```

Rendering by effective mode, where `mode = momentoSurfaceMode(state.mode, backdrop != null)`:

- **Nested** (`LocalMomentoGlassNesting.current == true`): draw a `Box` with `clip(shape)`,
  the `fillOverride` if one is given (otherwise transparent), a 1 dp `outline` border when
  `edge == OUTLINE`, and no shadow or blur. This is how chips inside bars, sheets, and dialogs
  render.
- **SOLID**: today's solid `Surface`, with the `container` fill, 1 dp outline, and 16 dp
  elevation when `elevated`.
- **TINT**: a `Surface(color = fill, shadowElevation = if (elevated) momentoFloatingElevation else 0.dp)`
  with a 1 dp `outline` (or a bottom hairline in `separator`), plus the inner top highlight (a
  1 px line in `highlight`, inset by the shape's corner radius for capsules and drawn
  edge-to-edge for bars).
- **BLUR**: the same as TINT, but the transparent `Surface` body first draws the blurred
  backdrop:
  - Create the effect once: `remember(blurPx) { blurSaturateEffect(blurPx) }`, where
    `@RequiresApi(31) blurSaturateEffect` builds
    `android.graphics.RenderEffect.createChainEffect(createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(momentoGlassSaturation) })), createBlurEffect(r, r, Shader.TileMode.CLAMP))`
    and returns `.asComposeRenderEffect()`. Assign it to `surfaceLayer.renderEffect` in a
    `SideEffect`, not in draw.
  - `blurPx` is `momentoGlassBlurRadius` for CHROME and `momentoThickGlassBlurRadius` for THICK.
  - Edge padding: `pad = ceil(blurPx)`. Record `IntSize(w + 2*pad, h + 2*pad)`, translated by
    `(dx + pad, dy + pad)`, where `dx`/`dy` are the source minus the surface window positions.
    Then draw it with `translate(-pad, -pad) { drawLayer(surfaceLayer) }` inside
    `clip(shape)`. This removes the clamp smear at the edges.
  - Order: blurred layer, then the fill, then the highlight, then the edge, then the content.
  - Before the first record (`hasRecorded == false`), draw the TINT fill for that frame instead
    of the thinner BLUR fill.
- **Content**: wrap `content` in `ProvideMomentoGlassContent` (§3.6).

Elevation shadow: keep 16 dp on elevated TINT/BLUR surfaces. §5.3 test 2 checks that the shadow
does not show through. If that test fails on the API 35 emulator, set `shadowElevation = 0.dp`
for TINT/BLUR surfaces (SOLID keeps 16 dp) and note this in `branding.md`. Make no other change
for that case.

Callers to update: `MomentoChrome.kt` (`MomentoActionChip`, `MomentoFloatingSurface`) and
`feature/viewer/ViewerScreen.kt` (`VideoPlaybackControls`). `MomentoFloatingSurface`,
`MomentoFloatingButton`, and `MomentoFloatingDock` keep their public signatures and pass
`CHROME`, `CircleShape`, `OUTLINE`, `elevated = true`, and `LocalMomentoBackdrop.current`.

`momentoActionChipContainerColor(colors, pressed, enabled, glassEnabled)` becomes
`momentoActionChipContainerColor(base: Color, colors, pressed, enabled)`. The caller passes
`momentoGlassFill(colors, effectiveMode, CHROME)`, or `Color.Transparent` when nested. The
disabled and pressed rules are unchanged.

### 3.5 New shared pieces in `MomentoGlass.kt`

- `@Composable fun ProvideMomentoGlassContent(content)`: provides `LocalContentColor = content`
  and `LocalMomentoGlassNesting = true`. It also provides `MaterialTheme` with a copied
  `colorScheme` in which `surface`, `surfaceContainer*`, and `surfaceVariant` are
  `Color.Transparent`, `onSurface`/`onBackground` are `content`, and `onSurfaceVariant` is
  `secondaryContent`. This makes `ListItem`, `OutlinedTextField`, and `NavigationDrawerItem`
  inside glass transparent and readable without per-call changes. `error`/`primary` are kept.
- `@Composable fun MomentoGlassBar(modifier, content: @Composable () -> Unit)`: a full-bleed
  `MomentoGlassSurface(shape = RectangleShape, CHROME, fillOverride = null, BOTTOM_HAIRLINE,
  elevated = false, backdrop = LocalMomentoBackdrop.current)`. The content applies
  `windowInsetsPadding(WindowInsets.statusBars)` inside the surface, so the glass also covers
  the status bar.
- `@Composable fun MomentoEdgeScrim(edge: MomentoScrimEdge /* TOP, BOTTOM */, height: Dp, color: Color, modifier)`:
  a vertical `Brush` from `color` to transparent (reversed for BOTTOM). It draws **only** when
  `LocalMomentoGlassState.current.mode == TINT`. It is one gradient per edge, never one per
  tile.

### 3.6 New file `app/designsystem/MomentoDialogs.kt`

It replaces every direct Material dialog, sheet, and menu in the app:

- `MomentoAlertDialog(onDismissRequest, title: String, text: @Composable () -> Unit, confirmLabel, confirmDestructive, confirmEnabled, confirm, dismissLabel: String?, dismissEnabled, dismiss)`:
  `BasicAlertDialog` (OptIn `ExperimentalMaterial3Api`) containing `MomentoDialogWindowBlur()`.
  Inside it is a `Surface(shape = RoundedCornerShape(momentoLargeRadius), color = momentoGlassFill(colors, momentoDialogMode(state), THICK), border = 1 dp outline)`.
  The surface content is `ProvideMomentoGlassContent { Column(padding 24 dp) }` with the title
  (`titleMedium` = web `headline`), the text (`bodyMedium` = `callout`, `secondaryContent`), and
  a right-aligned `Row` with a dismiss `TextButton` and a confirm `TextButton` (`colorScheme.error`
  when `confirmDestructive`). The width is `widthIn(max = 420.dp)`.
- `MomentoModalBottomSheet(onDismissRequest, sheetState, sheetMaxWidth, modifier, content: @Composable ColumnScope.() -> Unit)`:
  `ModalBottomSheet` with `containerColor = momentoGlassFill(..., momentoDialogMode(state), THICK)`,
  `scrimColor = Color.Black.copy(alpha = modalScrimAlpha)`, and `tonalElevation = 0.dp`. The
  content calls `MomentoDialogWindowBlur()` first, then `ProvideMomentoGlassContent { content() }`.
- `MomentoDropdownMenu(expanded, onDismissRequest, modifier, content: @Composable ColumnScope.() -> Unit)`:
  `DropdownMenu` with `containerColor = momentoGlassFill(colors, if (mode == SOLID) SOLID else TINT, THICK)`,
  `shape = RoundedCornerShape(momentoMediumRadius)`, a 1 dp `outline` border, and its content in
  `ProvideMomentoGlassContent`. Popups have no blur-behind, so menus use the thick tint.
- `@Composable internal fun MomentoDialogWindowBlur()`: on API 31+ when
  `state.crossWindowBlur`:
  1. Find the host window. Walk `LocalView.current` and its parents for a
     `DialogWindowProvider`. If one is found, call
     `window.addFlags(FLAG_BLUR_BEHIND)` and set `window.attributes.blurBehindRadius = px(momentoThickGlassBlurRadius)`.
  2. Otherwise (a Popup-hosted sheet), take `LocalView.current.rootView.layoutParams as? WindowManager.LayoutParams`,
     set the same flag and radius, and call `windowManager.updateViewLayout(rootView, params)`.
  3. Clear the flag in `onDispose` and when `crossWindowBlur` becomes false.
  This blurs the app behind the dialog. The dialog's own scrim/dim stays.

Callers to migrate, so that no `AlertDialog`, `ModalBottomSheet`, or `DropdownMenu` remains in
`feature/` or `app/` outside `MomentoDialogs.kt`:
`feature/timeline/TimelineScreen.kt` (2 dialogs, 1 sheet),
`feature/timeline/TimelinePeriodPicker.kt` (`PeriodPickerDialog`; for `DatePickerDialog`, keep
the Material component, set `colors = DatePickerDefaults.colors(containerColor = <thick fill>)`,
and call `MomentoDialogWindowBlur()` at the top of its content),
`feature/viewer/ViewerScreen.kt` (2 dialogs, 1 sheet, 1 menu),
`feature/albums/AlbumsScreen.kt` (`AlbumEditorDialog` with text fields in the `text` slot, and
3 dialogs), `feature/trash/TrashScreen.kt` (2), `feature/deduplicate/DeduplicateScreen.kt`
(2), `feature/faces/FacesScreen.kt` (4), `feature/admin/AdminScreen.kt`
(`ConfirmationDialog`), `feature/admin/AdminUsersSection.kt` (3),
`feature/settings/AccountSettingsSection.kt` (2), `feature/settings/MediaCacheSettingsSection.kt`
(1), `feature/settings/BackupSettingsSection.kt` (`BackupHistoryDialog`),
`feature/settings/SettingsControlRow.kt` (menu), and `app/MomentoApplication.kt:261`.
Verify with `rg -n "\bAlertDialog\(|ModalBottomSheet\(|DropdownMenu\(" src/android/app/src/main`.
It must return results only in `MomentoDialogs.kt`.

### 3.7 `MomentoPageScaffold` and `MomentoPageHeader` (`MomentoPageScaffold.kt`, `MomentoChrome.kt`)

- Always call `rememberMomentoBackdrop()`. Delete `hasOverlayChrome`.
- Content box: `Modifier.fillMaxSize().momentoBackdropSource(backdrop).background(colorScheme.background)`.
  Remove the background from the outer `Box`.
- Header: `MomentoGlassBar { MomentoPageHeader(...) }`, aligned `TopStart` and provided with
  `LocalMomentoBackdrop provides backdrop`. Remove the `windowInsetsPadding(statusBars)` that
  the scaffold now applies to the header modifier, because the bar applies it.
- Add `MomentoEdgeScrim(TOP, statusBar + 80.dp, background.copy(alpha = momentoEdgeScrimAlpha))`
  between the content and the bar. When `reserveBottomControls || bottomContent != null`, also
  add a `BOTTOM` scrim with height `navigationBar + 92.dp`. These are no-ops outside TINT.
- New required parameter `titleAction: MomentoPageTitleAction?`:
  `data class MomentoPageTitleAction(val contentDescription: String, val icon: ImageVector, val testTag: String, val perform: () -> Unit)`.
  When it is set, `MomentoPageHeader` makes the title column a 56 dp-high
  (`height(momentoFloatingControlHeight)`) clickable region with `Role.Button`, the given
  content description, and `testTag`. A trailing 18 dp `icon` is shown after the title text.
  Pass `null` at every other caller: Albums, MomentoCollectionDetail, Settings, Trash,
  Deduplicate, Faces, Places, Map, and Admin.
- `MomentoPageHeader` gets the same new parameter. The subtitle color changes from
  `onSurfaceVariant` to `momentoFloatingControlColors().secondaryContent`.
  `MomentoDetailPageHeader` passes `null`.
- `momentoPageLayout` and the 80/92 dp paddings are unchanged.

---

## 4. Per-screen plan

Each screen lists the glass surfaces, the composables to change, the backdrop source, and the
look before API 31 (TINT mode).

### 4.1 Timeline (`feature/timeline/TimelineScreen.kt`)

- **Glass**: the full-bleed top bar (scaffold). It holds the visible period as the title (tap to
  choose the period) and the page label as the subtitle, and it nests the Select control. The
  bottom shell controls are covered in §4.7.
- **Changes**:
  - Hoist out of `ContinuousTimelineGrid` into `TimelineScreen`: the flattening
    (`flattenTimelineGroups`), `leadingItemCount`, and the `visiblePeriod` `derivedStateOf`
    (it already uses the hoisted `gridState`). `ContinuousTimelineGrid` takes
    `timelineMedia: List<TimelineMediaItem>` instead of `groups`.
  - `MomentoPageScaffold(title = visiblePeriod ?: page.label, subtitle = if (visiblePeriod != null) page.label else null, titleAction = visiblePeriod?.let { MomentoPageTitleAction("Choose period", Icons.Default.CalendarMonth, "timeline-date-control") { choosePeriod(it) } }, trailingContent = if (ready && nonEmpty) { { TimelineSelectionControl(...) } } else null, ...)`.
    Here `choosePeriod` is the existing picker-opening lambda, moved from the grid call.
  - Delete `FloatingTimelineHeader`. In `TimelineSelectionControl`, remove
    `windowInsetsPadding(statusBars).padding(top = 10.dp)`. It stays a `MomentoFloatingDock`
    with `testTag("timeline-selection-control")`. Because it is nested, it renders plain and
    keeps 56 dp.
  - In `ContinuousTimelineGrid`, delete `gridBackdrop`, its `momentoBackdropSource`, the
    `CompositionLocalProvider`, and the `background` on `BoxWithConstraints`. The scaffold's
    source now covers the grid.
  - The dialogs and the sheet move to `MomentoAlertDialog`/`MomentoModalBottomSheet` (§3.6).
- **Backdrop**: the scaffold content box, which records the `LazyVerticalGrid` and
  `PullToRefreshBox` in one display list. There is no per-tile work.
- **Pre-31**: the bar uses `tintContainer` (0.80) with a bottom hairline, over the top edge
  scrim (background at 0.60 → 0). Thumbnails are visibly softened under the bar. Text is at
  least 4.5:1.

### 4.2 Viewer (`feature/viewer/ViewerScreen.kt`)

The theme is always dark (`LocalMomentoDarkTheme provides true`).

- **Glass**: the back button, the date/place capsule, the more button, the filmstrip bar (new),
  `VideoPlaybackControls`, the share and trash buttons, `ViewerActionDock`, the more-actions
  menu (thick tint), the albums sheet, the information bottom sheet, and the trash/error
  dialogs. The right-side `ResizableMediaInformationPane` stays opaque content.
- **Changes**:
  - `ViewerFilmstrip`: wrap the `BoxWithConstraints` in
    `MomentoGlassSurface(RoundedCornerShape(momentoLargeRadius), CHROME, null, OUTLINE, elevated = true, LocalMomentoBackdrop.current)`.
    Its height becomes 60 dp (52 dp strip plus 4 dp vertical padding). Replace the two
    `Brush.horizontalGradient(Color.Black → Transparent)` edge boxes with an alpha mask on the
    `LazyRow`: `graphicsLayer(compositingStrategy = Offscreen).drawWithContent { drawContent(); drawRect(Brush.horizontalGradient(...), blendMode = BlendMode.DstIn) }`,
    with a 36 dp fade on each visible edge (the same `filmstripEdgeVisibility` rules). Black
    boxes over glass would look opaque.
  - `VideoPlaybackControls`: pass the new `MomentoGlassSurface` parameters
    (`RoundedCornerShape(momentoLargeRadius)`, CHROME, OUTLINE, `elevated = true`).
  - Video pages: when `items[index]` is a video, provide `LocalMomentoBackdrop provides null` to
    both control groups. The surfaces then become TINT, because a `SurfaceView` cannot be
    captured (§1.11). Do not change `PlayerView`'s surface type.
  - `MomentoFloatingSurface` for the date capsule: the subtitle uses `secondaryContent`.
  - `DropdownMenu` → `MomentoDropdownMenu`. Both sheets → `MomentoModalBottomSheet`. The
    information sheet also becomes glass, and `MediaInformationContent` gets readable colors
    from `ProvideMomentoGlassContent`. Both dialogs → `MomentoAlertDialog`.
  - TINT edge scrims: add `MomentoEdgeScrim(TOP, safeTop + 80.dp, Color.Black.copy(alpha = momentoViewerEdgeScrimAlpha))`
    and `MomentoEdgeScrim(BOTTOM, safeBottom + 160.dp, same color)`. Put them inside the
    `AnimatedVisibility` blocks so that they fade with the chrome.
- **Backdrop**: the `HorizontalPager` (already the source). Images are captured. Video is not.
- **Pre-31**: dark tint `#1C1C1E` 0.78 capsules over a black 0.45 edge scrim. The photo stays
  visible around the controls.

### 4.3 Albums (`feature/albums/AlbumsScreen.kt`, `feature/media/MomentoCollectionDetail.kt`)

- **Glass**: the album list top bar (scaffold). The "Create album" chip is nested in the bar
  and renders plain. On album detail: the top bar, plus `AlbumPrimaryActionDock` and
  `AlbumSelectionActionDock` (scaffold `bottomContent`, already glass docks). The album editor
  dialog and the add-to-album sheet are glass. Album cards (`MomentoCollectionCard`) stay
  opaque content with their gradient scrim.
- **Changes**: pass `titleAction = null`. `AlbumEditorDialog` and the three `AlertDialog`s →
  `MomentoAlertDialog` (the delete confirmation uses `confirmDestructive = true`).
  `AlbumAddMediaSheet` itself is unchanged: its `ListItem`s become transparent through
  `ProvideMomentoGlassContent`, and its "Create new album" `MomentoActionChip` renders nested.
  `MomentoCollectionDetail` needs no change beyond the scaffold.
- **Backdrop**: the scaffold content box (the album grid / `MediaGrid`).
- **Pre-31**: the tint bar and tint docks over the top and bottom edge scrims.

### 4.4 Settings (`feature/settings/SettingsScreen.kt`, `SettingsControlRow.kt`, `AccountSettingsSection.kt`, `MediaCacheSettingsSection.kt`, `AppearanceSettingsSection.kt`)

- **Glass**: the top bar (scaffold). The shell menu button floats over the list (§4.7). The
  `SettingsDropdownRow` menu, the password dialog, the logout and cache confirmation dialogs.
  The rows and dividers stay opaque content. Over plain rows, the effect is a subtle frosted
  bar while scrolling, which is the expected look (iOS Settings looks the same).
- **Changes**: `titleAction = null`. In `SettingsControlRow.kt`, `DropdownMenu` →
  `MomentoDropdownMenu`. In `AccountSettingsSection.kt`, `PasswordDialog` and the logout
  confirmation → `MomentoAlertDialog`. In `MediaCacheSettingsSection.kt`, the clear
  confirmation → `MomentoAlertDialog`.
- **Backdrop**: the scaffold content box (the `LazyColumn`).
- **Pre-31**: the tint bar. The top edge scrim fades the rows under the bar.

### 4.5 Backup (`feature/settings/BackupSettingsSection.kt`, `BackupControlRows.kt`, `BackupProgressContent.kt`, `BackupRunButton.kt`)

- **Glass**: the clear-history and re-verify dialogs (`BackupHistoryDialog`) and the backup
  dropdown rows (through `SettingsControlRow`). The progress, status, diagnostics, and history
  rows stay opaque content inside Settings. Their `onSurfaceVariant` and `error` colors are
  unchanged.
- **Changes**: rewrite `BackupHistoryDialog` on `MomentoAlertDialog(confirmDestructive = destructive, confirmEnabled = !busy, dismissEnabled = !busy, onDismissRequest = { if (!busy) dismiss() })`.
  Keep every string, the busy labels, and the error color. `BackupControlRows.kt`,
  `BackupProgressContent.kt`, and `BackupRunButton.kt` do not change.
- **Backdrop**: the dialog window blur-behind (API 31+ with cross-window blur), otherwise none.
- **Pre-31 / no cross-window blur**: the `tintThickContainer` (0.90) panel over the black modal
  scrim (0.32 light / 0.55 dark).

### 4.6 Login and forced password change (`app/MomentoApplication.kt`)

- **Glass**: a single thick glass card that holds the brand mark, the title, the fields, the
  error, and the button. It sits over a decorative backdrop of the brand artwork.
- **Changes**:
  - Rewrite `AuthFormLayout(content: @Composable ColumnScope.() -> Unit)`. It is shared by
    `LoginScreen` and `ForcedPasswordChangeScreen`, so both screens get the same treatment.
    1. A root `BoxWithConstraints(fillMaxSize)` holds `val authBackdrop = rememberMomentoBackdrop()`.
    2. Layer 1, the backdrop source: `Box(fillMaxSize().momentoBackdropSource(authBackdrop).background(colorScheme.background))`.
       It contains `Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.align(Center).size(min(maxWidth, maxHeight) * 1.2f).alpha(if (dark) momentoAuthArtworkAlphaDark else momentoAuthArtworkAlphaLight), colorFilter = momentoArtworkKnockoutWhite)`.
       Here `momentoArtworkKnockoutWhite = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(1f,0f,0f,0f,0f, 0f,1f,0f,0f,0f, 0f,0f,1f,0f,0f, -1f,-1f,-1f,0f,765f)))`.
       The PNG is RGB with an opaque white background. This matrix maps white to transparent
       and keeps the ribbons, so the artwork works on the black canvas too. Add it to
       `MomentoBrandMark.kt`.
    3. Layer 2: the existing `safeDrawing` + `imePadding` box, centered. It contains
       `MomentoGlassSurface(Modifier.widthIn(max = 420.dp).fillMaxWidth(), RoundedCornerShape(momentoExtraLargeRadius), THICK, null, OUTLINE, elevated = true, authBackdrop)`.
       Inside it is a `Column(verticalScroll, padding(horizontal = 28.dp, vertical = 24.dp))`
       with the content.
  - `LoginScreen`/`ForcedPasswordChangeScreen`: replace the outer `Surface` with a plain
    `Box`. `AuthFormLayout` paints the canvas. The `OutlinedTextField`s become transparent
    through `ProvideMomentoGlassContent`. The `Button` stays a filled primary (black on light,
    white on dark). The autofill wiring does not change.
- **Backdrop**: the artwork layer (static, so the cost is one blur of the card area per frame
  when the IME animates).
- **Pre-31**: the `tintThickContainer` card over the sharp, faded artwork. **SOLID**: the
  `container` card. The artwork is still drawn around it.

### 4.7 Nav bar / top bar / drawer (`app/navigation/ShellOverlay.kt`, `app/MomentoApplication.kt` `MainShell` + `MainNavigationDrawer`, scaffold bar)

- **Glass**: the menu button, the period dock, the search button and expanded search field, the
  published selection dock (`MomentoSelectionDock`), all page top bars (§3.7), and the
  navigation drawer (thick).
- **Changes**:
  - `MainShell`: hoist `val shellBackdrop = rememberMomentoBackdrop()` above
    `ModalNavigationDrawer`. Shell source box:
    `.momentoBackdropSource(if (showShellOverlay) shellBackdrop else null)`. Keep `ShellOverlay`
    as a sibling. Set `ModalNavigationDrawer(scrimColor = Color.Black.copy(alpha = modalScrimAlpha))`.
  - `MainNavigationDrawer`: `ModalDrawerSheet(drawerContainerColor = Color.Transparent, drawerTonalElevation = 0.dp, drawerShape = RoundedCornerShape(topEnd = momentoExtraLargeRadius, bottomEnd = momentoExtraLargeRadius))`.
    Its content is
    `CompositionLocalProvider(LocalMomentoBackdrop provides if (showShellOverlay) shellBackdrop else null) { MomentoGlassSurface(Modifier.fillMaxSize(), drawerShape, THICK, null, OUTLINE, elevated = false, LocalMomentoBackdrop.current) { existing Column } }`.
    Pass `showShellOverlay` and `shellBackdrop` as new explicit parameters. Set
    `NavigationDrawerItemDefaults.colors(selectedContainerColor = colors.selected, unselectedContainerColor = Color.Transparent)`.
    The drawer is a sibling of the content (not a descendant), so the capture is valid.
  - `ShellOverlay.kt`: the search placeholder uses `floatingColors.secondaryContent` instead of
    `content.copy(alpha = 0.75f)`. There are no structural changes. The surfaces already go
    through `MomentoFloatingButton`/`Dock`/`Surface`.
  - `MomentoSelectionDock.kt`: the destructive color `Color(0xFFFF453A)` becomes
    `MaterialTheme.colorScheme.error` (no new literal). The selection mark is unchanged.
- **Backdrop**: `shellBackdrop` (`ShellDestination`, which includes the nested page sources).
  It is installed for `MainRoute.Collection`. On other routes the overlay is not shown and the
  drawer falls back to TINT.
- **Pre-31**: tint capsules and docks over the scaffold's bottom edge scrim. The drawer uses
  `tintThickContainer` over the modal scrim.

### 4.8 Sheets and dialogs (all screens)

This is covered by §3.6. In summary:

| Mode | Panel fill | Behind the panel |
|---|---|---|
| BLUR + cross-window blur | `glassThickContainer` 0.86/0.84 | Window blur-behind at 40 dp, plus the modal scrim |
| BLUR without cross-window blur, or TINT | `tintThickContainer` 0.90/0.88 | Modal scrim 0.32/0.55 |
| SOLID | `container` 0.98/0.97 | Modal scrim |

Menus always use the TINT or SOLID row (popups have no blur-behind). Panel content is in
`ProvideMomentoGlassContent`, so nested chips render plain and `ListItem`s are transparent.

### 4.9 Other screens affected by the shared changes

Trash, Deduplicate, Faces, Places, Map, and Admin get the glass bar through the scaffold (pass
`titleAction = null`) and the dialog migration through §3.6. Their floating buttons and docks
already use the shared primitives. There are no other edits. `TrashScreen` and
`NativeMapScreen` keep their own backdrop sources for their floating controls. Each of those
sources is inside the scaffold source, which is valid nesting.

---

## 5. Files and tests

### 5.1 Files to touch

| File | Change |
|---|---|
| `app/designsystem/MomentoGlass.kt` | §3.1, §3.3, §3.4, §3.5 |
| `app/designsystem/MomentoDialogs.kt` (new) | §3.6 |
| `app/designsystem/MomentoTheme.kt` | color fields, `momentoGlassFill`, provide `LocalMomentoGlassState`, delete `momentoDialogContainerColor` |
| `app/designsystem/MomentoTokens.kt` | §3.2 tokens |
| `app/designsystem/MomentoChrome.kt` | header `titleAction`, chip color, surface parameters |
| `app/designsystem/MomentoPageScaffold.kt` | §3.7 |
| `app/designsystem/MomentoSelectionDock.kt` | error color |
| `app/designsystem/MomentoBrandMark.kt` | `momentoArtworkKnockoutWhite` |
| `app/MomentoApplication.kt` | §4.6, §4.7, dialog at line 261 |
| `app/navigation/ShellOverlay.kt` | §4.7 |
| `feature/timeline/TimelineScreen.kt`, `TimelinePeriodPicker.kt` | §4.1, §3.6 |
| `feature/viewer/ViewerScreen.kt` | §4.2 |
| `feature/albums/AlbumsScreen.kt`, `feature/media/MomentoCollectionDetail.kt` | §4.3 |
| `feature/settings/{SettingsScreen,SettingsControlRow,AccountSettingsSection,MediaCacheSettingsSection,BackupSettingsSection}.kt` | §4.4, §4.5 |
| `feature/{trash/TrashScreen,deduplicate/DeduplicateScreen,faces/FacesScreen,places/PlacesScreen,map/NativeMapScreen,admin/AdminScreen,admin/AdminUsersSection}.kt` | `titleAction = null`, dialog migration |
| `docs/apple_glass_design.md` | Android cells only: §5.9 Android bullet, §6 Login row (Android cell), §7.2 "When glass is disabled" and gate paragraphs, §8 Android row of "Reduce transparency" and "Reduce motion". Link to this plan. |
| `docs/branding.md` | "Glass chrome…": rewrite the Android floating-fill bullet (BLUR/TINT/SOLID) and the Android accessibility bullet (no animator gate; power-save → tint; Samsung reduce transparency → solid). In "Glass vs. opaque content", add for Android: "sheets, dialogs, menus, the drawer, and the login card use the thick material". No token names change. |

### 5.2 JVM tests (`tests/android/io/github/yzard/momento/app/designsystem/`)

- `MomentoGlassTest.kt` (new, mirrors `MomentoGlass.kt`):
  - `momentoGlassMode`: (31,false,false)→BLUR; (35,false,false)→BLUR; (30,false,false)→TINT;
    (26,false,false)→TINT; (31,true,false)→TINT; (31,false,true)→SOLID; (26,true,true)→SOLID.
  - `momentoSurfaceMode`: BLUR without a backdrop → TINT; TINT and SOLID are unchanged.
  - `momentoDialogMode`: BLUR without cross-window blur → TINT; with it → BLUR.
  - `samsungReduceTransparency`: 1 → true; 0 and 2 → false.
- `MomentoThemeTest.kt`: delete `glassAvailabilityHonorsApiLevelPowerSaveAndAnimatorScale`.
  Extend `floatingControlsStayReadableInBothGlassEnabledAndDisabledPaths` (rename it
  `…InEveryGlassModeAndMaterial`) to loop over all modes × materials × themes ×
  {black, white} backdrops, with `content` ≥ 4.5 and `secondaryContent` ≥ 4.5. Add a test that
  TINT is visibly translucent but thicker than BLUR: `glass < tint < container` alpha for each
  material, and `tintThickContainer.alpha <= 0.90f`. Keep the existing web-synced alpha
  assertions, and add 0.86/0.84 for thick.
- `MomentoChromeTest.kt`: update the `FloatingControlColors` constructor and
  `momentoActionChipContainerColor` for the new signature. Cover pressed and disabled for
  every mode's base fill.
- `AndroidVisualQaMatrixTest.kt`: `glassStates` → `MomentoGlassMode.entries`. Update the
  scenario count and the alpha assertions at lines 76–80.

### 5.3 Instrumented tests (`tests/android/instrumented/...`)

These run only through `./build_android_client.sh instrumented-test`. The emulator is API 35
with SwiftShader, so `RenderEffect` is available. Every test sets `LocalMomentoGlassState`
explicitly, so the emulator's animator scale of 0 has no effect.

1. `feature/timeline/TimelineGlassPerformanceInstrumentedTest.kt`: keep the 2,000-item grid
   and the step list. Replace `FloatingTimelineHeader` with
   `MomentoGlassBar { MomentoPageHeader(title = "2026-11-07", …, titleAction = MomentoPageTitleAction("Choose period", Icons.Default.CalendarMonth, "timeline-date-control") {}) }`
   under `LocalMomentoBackdrop provides backdrop`. Measure SOLID, TINT, and BLUR. Assert that
   TINT and BLUR are each `<= maxOf(solidMs * 4, solidMs + 4_000)`. Print
   `MOMENTO_GLASS_PERF solidMs= tintMs= blurMs=`.
2. `app/designsystem/MomentoGlassInstrumentedTest.kt` (new). The backdrop is vertical 8 dp
   stripes, alternating black and white, recorded through `momentoBackdropSource`. A 200×100 dp
   `MomentoGlassSurface` (CHROME, light theme) sits over it. Use
   `onNodeWithTag(...).captureToImage()` and measure the inner 60% region (this avoids the
   edge and highlight).
   - BLUR: the luminance standard deviation is < 0.25 × that of the raw stripes, and the mean
     is < the SOLID mean − 0.05. This proves that the blur and the translucency are visible.
   - TINT: the standard deviation is > 0.03 (stripes show through) and the mean lies between
     the fill composited over black and over white.
   - SOLID: the standard deviation is < 0.03.
   - Shadow check: over a pure white backdrop, BLUR/TINT center luminance ≥
     (fill over white) − 0.03. If this fails, apply the §3.4 elevation rule.
   - Freshness: scroll the source by 8 dp (half a stripe pair) and capture again. The mean
     changes by more than 0.02, or the pattern phase changes. This proves that
     `contentVersion` re-blurs.
   - Nesting: a surface inside `ProvideMomentoGlassContent` captures as transparent (its
     center equals the parent region within 0.03).
3. `app/designsystem/MomentoDialogsInstrumentedTest.kt` (new): for each mode,
   `MomentoAlertDialog`, `MomentoModalBottomSheet`, and `MomentoDropdownMenu` show their title
   or item, and the confirm and dismiss callbacks fire. In BLUR mode on API 31+, read the dialog
   root `WindowManager.LayoutParams`. Assert that `FLAG_BLUR_BEHIND` is set exactly when
   `windowManager.isCrossWindowBlurEnabled`. Do not assume a value for the flag; it may be
   false on SwiftShader.
4. `feature/timeline/FloatingControlsInstrumentedTest.kt`: replace `FloatingTimelineHeader`
   with the header described in item 1. `TimelineSelectionControl` renders inside a
   `MomentoGlassBar`. All five tags must still be exactly 56 dp high.
5. `app/designsystem/MomentoChromeInstrumentedTest.kt` and
   `MomentoPageScaffoldInstrumentedTest.kt`: pass `titleAction = null`, and add one assertion
   that the title action exposes `Role.Button` with "Choose period".

### 5.4 Verification sequence

1. `mkdir -p build/tmp && export TMPDIR="$PWD/build/tmp" TEMP="$PWD/build/tmp" TMP="$PWD/build/tmp"`.
2. `rg -n "LocalMomentoGlassEnabled|isMomentoGlassAvailable|momentoDialogContainerColor|ANIMATOR_DURATION_SCALE" src/android tests/android`
   returns nothing. The §3.6 `rg` check passes.
3. `./build_android_client.sh verify` (assemble, unit tests, lint).
4. `./build_android_client.sh instrumented-test`. Report the `MOMENTO_GLASS_PERF` line.
5. Manual check, to be done by the user (it cannot be automated here): install with
   `./build_android_client.sh assemble-debug` on the Z Fold 8. Check the Timeline, Viewer,
   Albums, Settings, and Login screens in light and dark themes, with animations off,
   power-save on, and Samsung "Reduce transparency" on (which must give solid surfaces).
   Report any of these that were not checked.

---

## 6. Out of scope

- Backend, API, schema, Room, configuration, and data migration. Web and iOS code. Shared
  token names and their web/iOS values.
- A new Settings row or in-app transparency toggle. A collapsing large title.
- Blur behind `DropdownMenu` popups and the `CapabilityErrorBanner` (it stays `inverseSurface`).
- Changing `PlayerView` to `TextureView` so video can be blurred.
- Per-thumbnail blur, blurring Coil bitmaps, `Modifier.blur` on photo content, and Haze or
  other blur libraries.
- A screenshot framework (Paparazzi/Roborazzi). A runtime performance gate that turns glass
  off on slow devices.
- Removing the unused `MomentoDetailPageHeader` (it only gets the new parameter).
- A `versionName` bump, commits, pushes, and deployment.
