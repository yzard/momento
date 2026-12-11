# Momento UI R7 — Android design (Fold rail arrows, Map title, Fold portrait sidebar, cover drawer)

Base: `89157cea516a699588b52841a76787c3af22b237` (origin/main, Android 1.0.31, clean tree).
Scope: Android only. I did not edit source, commit, push, deploy, or contact any device or other machine.
I did not take screenshots. This document gives the plan for them.

## Skill files opened

- `/home/zyin/.reviewer/skills/general-coding/SKILL.md`
- `/home/zyin/.reviewer/skills/project-structure/SKILL.md`
- `/home/zyin/.reviewer/skills/add-modify-codebase/references/client-navigation.md`

All three are byte-identical to the canonical `~/dev/skills/<same path>` (checked with `cmp`).
I did not load `code-formatting` because it covers Python isort/black and this work is Kotlin.
I loaded no other skills. Repository `AGENTS.md` was read and takes precedence.

Contracts these skills impose on this work:
- Navigation: visited pages and the Map `MapView` stay mounted across breakpoint and drawer changes.
  The existing `movableContentOf` page holder in `MainShell` stays. Do not add `key(...)` around
  pages or the map, and do not add any reload when the window changes. Back closes the modal drawer
  first, as it does today.
- general-coding: new parameters have no defaults, and every caller is updated explicitly. The
  obsolete API is removed completely (`NavigationContainer`, `MomentoPageHeaderStyle.FLOATING`, the
  `heightDp` argument), with no compatibility aliases.
- project-structure: tests stay in their mirrored paths. No new directories are needed.

## SHARED CHANGE NEEDED

None. All four items are Android-only. iOS (`src/ios`) and web (`src/frontend`) keep their glass
mobile drawer and stay unchanged. The only doc change is the Android sentence in `docs/branding.md`.

---

## 1) Collapsed 80 dp rail: arrows missing on some items

### Root cause (exact)

`MomentoApplication.kt` at 89157ce:

- Groups (Timeline, Utility, Admin) are drawn by `DrawerGroup` (lines 935–982). In `collapsed`
  mode it draws a `Row { RailItem(weight 1f); Box(32×48 dp, clickable toggle) { NavArrowIcon(16 dp) } }`
  (lines 951–959). **The chevron is shown.**
- Leaves (Albums, Map, Places, Faces, and Trash) are drawn by
  `DrawerDestinationItem(..., leafArrow = true, ...)` (lines 871 and 887). That function only passes a badge when
  `leafArrow && !collapsed` (line 1025). `DrawerItem`'s collapsed branch (lines 1043–1044) then
  calls the bare `RailItem`, which has **no trailing slot at all**. **Collapsed leaves get no arrow
  twice over:** the badge is dropped (line 1025), and the rail branch would ignore it anyway
  (line 1044).
- Settings uses `leafArrow = false` (line 905) and has no arrow in the pane. The pane/rail toggle
  ("Expand/Collapse navigation") is itself an arrow icon and has no badge.
- Group children (Photos…Documents, Deduplicate, Import…User Management) have no arrows in the
  pane (`leafArrow = false`, line 977). In the rail they are 18 dp `RailItem`s (line 971), so the
  two forms already match.

The user saw "some items" with arrows. Those are the three groups. Albums, Map, Places, Faces, and
Trash have none.

### Rule (unchanged from the earlier round, now applied to the rail as well)

| Top-level item | Pane (280 dp) today | Rail (80 dp) after |
|---|---|---|
| Timeline / Utility / Admin (have a submenu) | DOWN when open, RIGHT when closed. It is a separate toggle button ("Expand/Collapse X"). | Same, unchanged: a 32×48 toggle box with a 16 dp chevron |
| Albums / Map / Places / Faces / Trash (no submenu) | Always RIGHT. It is decorative, and a tap navigates. | **New:** always RIGHT, 16 dp, in the same 32×48 slot. It never toggles, and a tap on the icon or the arrow navigates. |
| Settings | No arrow | No arrow (same as the pane). The 32 dp trailing slot is empty so that its icon lines up with the column. |
| Expand/Collapse navigation | No arrow badge | Same as Settings: an empty trailing slot |
| Group children | No arrow | No arrow (unchanged, 18 dp centred) |

### Implementation design

Replace the ad-hoc collapsed paths with one rail row composable that every collapsed top-level item uses:

```kotlin
private sealed interface RailTrailing {
    data object None : RailTrailing                       // Settings, nav toggle
    data object Navigate : RailTrailing                   // leaf: RIGHT arrow, part of the tap target
    data class Toggle(val direction: NavArrowDirection,   // group: separate chevron button
                      val actionLabel: String,
                      val toggle: () -> Unit) : RailTrailing
}

@Composable
private fun RailRow(title: String, icon: ImageVector, active: Boolean,
                    onClick: () -> Unit, trailing: RailTrailing)
```

- Layout: `Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(48.dp))`. The icon cell is
  `Box(Modifier.weight(1f).fillMaxHeight().background(if (active) panel.selected else Transparent, MaterialTheme.shapes.large))`
  with a 24 dp `Icon(contentDescription = title)`. The trailing cell is a `Box(Modifier.size(32.dp, 48.dp))`.
- `Navigate`: put `.selectable(active, role = Role.Tab, onClick = onClick)` on the **whole Row**.
  A tap on the arrow then navigates. The merged node keeps `contentDescription = title` and the
  selected state, so the existing `onNodeWithContentDescription("Albums")` queries still work. The
  arrow is `NavArrowIcon(RIGHT, title, 16.dp)`, which keeps the `nav-arrow-$title-right` tag.
- `Toggle`: `.selectable` goes on the icon cell only, as today. The trailing box keeps
  `clickable(role = Button) + contentDescription = actionLabel` and `NavArrowIcon(direction, title, 16.dp)`.
  This keeps the current behaviour and the "Expand Timeline"/"Collapse Timeline" semantics.
- `None`: `.selectable` (Settings) or `.clickable(role = Button)` (the nav toggle) goes on the icon
  cell. The trailing box stays empty.
- Bottom section: `Column(Modifier.padding(horizontal = if (collapsed) 8.dp else 12.dp))`. Today it
  is always 12 dp. The 8 dp value matches the LazyColumn's collapsed content padding, so the
  Settings and toggle icons line up with the column above.
- `RailItem` stays only for the 18 dp group children. It becomes the inner icon cell helper.
  Do not keep two top-level rail implementations.
- `DrawerDestinationItem` and `DrawerItem`: rename the `leafArrow: Boolean` parameter to
  `trailingArrow: Boolean` and use it in **both** modes. In collapsed mode it maps to
  `RailRow(trailing = if (trailingArrow) Navigate else None)`. In pane mode it keeps the current
  48 dp badge box with the 24 dp RIGHT arrow. The `badge` lambda parameter of `DrawerItem` goes
  away for leaves. `DrawerGroup` builds its own pane badge (the IconButton toggle) as today.

---

## 2) Map title: remove the capsule and draw a bare title with a legibility shadow

### Today

`MomentoPageScaffold.kt:119–133` (`MomentoPageHeaderStyle.FLOATING`) wraps `MomentoPageTitle` in a
`MomentoFloatingGlassSurface(MomentoFloatingSize.LARGE)` tagged `page-title-capsule`. The only
production caller is `NativeMapScreen.kt:449`. This style applies on every form factor. It is not
limited to unfolded windows, so the change also reaches the cover screen. That is fine because on
the cover the hamburger is at the bottom.

Map tiles are **not** darkened in the dark theme. `NativeMapScreen` applies no tile colour filter, so
OSM tiles stay light in both themes. In the dark theme the text is white over light tiles, so the
shadow carries most of the legibility.

### Design

- Rename `MomentoPageHeaderStyle.FLOATING` to **`BARE_TITLE`**, giving
  `enum class MomentoPageHeaderStyle { BACKDROP, BARE_TITLE }`. Use no alias. The name now describes
  what is drawn: a title only, with no surface. The `require(subtitle == null && titleAction == null && onBack == null && trailingContent == null)`
  guard stays, with the message changed to "Bare-title page headers support a title only".
- Layout matches the BACKDROP header, so the title sits where other pages put it:
  `Box(Modifier.align(TopStart).fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars))` →
  `Row(Modifier.heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = CenterVertically)`
  → `MomentoPageTitle(title, momentoBareTitleShadow(), Modifier.testTag("page-title"))`.
  The text starts at x = 20 dp, the same as `MomentoPageHeader` (`MomentoChrome.kt:77`). The old
  capsule put it at x = 36 dp. There is no background, no band, no blur, and no `MomentoBackdrop`
  read. No pointer input is added, so map gestures under the title still pass through as they did.
- Typography is unchanged from every other page title (`MomentoPageTitle`): `headlineLarge`
  (Momento type scale), `FontWeight.SemiBold`, 1 line, ellipsis, colour
  `colorScheme.onBackground` (light `#000000`, dark `#FFFFFF`).
- The shadow is a Compose `TextStyle.shadow`. Its `blurRadius` and `offset` are in **pixels**, so
  convert the dp tokens below with `LocalDensity`:

| Theme | Text | Shadow colour | Alpha | Offset (x, y) | Blur |
|---|---|---|---|---|---|
| Light | `#000000` | `#FFFFFF` (halo) | 0.90 | (0 dp, 0 dp) | 6 dp |
| Dark | `#FFFFFF` | `#000000` | 0.70 | (0 dp, 1 dp) | 6 dp |

  Reasoning: the light theme needs a halo so black text survives dark map features (dense labels,
  water, and parks at low zoom). The dark theme needs a dark drop shadow so white text survives
  light tiles. A single shadow pass at 6 dp blur gives a soft local scrim of about 6 dp around each
  glyph. That is not a band. If on-device text over pale tiles still looks weak in dark, step 1 is to
  raise the dark alpha to 0.80. Do not add a second shadow pass or a background.
- New tokens in `MomentoTokens.kt`, following the light/dark naming already used for scrim alphas:
  `momentoBareTitleShadowAlphaLight = 0.90f`, `momentoBareTitleShadowAlphaDark = 0.70f`,
  `momentoBareTitleShadowBlur = 6.dp`, `momentoBareTitleShadowOffsetLight = DpOffset(0.dp, 0.dp)`,
  `momentoBareTitleShadowOffsetDark = DpOffset(0.dp, 1.dp)`, and a
  `@Composable fun momentoBareTitleShadow(): Shadow` that reads `LocalMomentoDarkTheme` and `LocalDensity`.
- `MomentoPageTitle(text, modifier)` becomes `MomentoPageTitle(text: String, shadow: Shadow?, modifier: Modifier)`.
  Its two existing callers in `MomentoChrome.kt` (lines 101 and 110) pass `null` explicitly.
  BACKDROP is unchanged: every other page still uses `MomentoGlassBar` and the content-tinted
  backdrop from 06a4d1b.
- `MomentoFloatingGlassSurface` stays because `ShellOverlay` and `ViewerChrome` still use it. Only
  the import in `MomentoPageScaffold.kt` goes.

---

## 3) Unfolded portrait always gets the permanent rail/pane

### Signal investigation

- `androidx.window` is **not** a dependency (`gradle/libs.versions.toml`, `app/build.gradle.kts`).
  `FoldingFeature`/posture would add `androidx.window:window`. Posture also answers the wrong
  question: the inner display is "unfolded" in both orientations, and the problem is only portrait.
  The issue is window width. Do not add the dependency.
- `targetSdk = 36`. From API 35, `Configuration.screenWidthDp/HeightDp` include the system bars, so
  the values below are the full window in dp.
- `smallestScreenWidthDp ≥ 600` is ≈ inner display. For any window that is ≥ 600 wide and portrait,
  `smallestScreenWidthDp ≈ widthDp`. The proposed "OR sw ≥ 600" term therefore reduces to
  **`widthDp >= 600`**. That is the Material "medium width" class, where a rail is the canonical
  pattern. It needs no new input, and it follows multi-window resizing because `LocalConfiguration`
  is the activity window's configuration.

Fold dp values are computed from the panel pixels at Samsung's default 420 dpi (×2.625). I did
**not** measure them on the user's device. The Fold7 numbers match the 750×832 window that the R6
test used. Samsung Screen zoom raises the density. Even at about ×3.0 the Fold7 inner width is
≈ 656 dp, which is still ≥ 600.

| Device / window | px | dp (w×h) |
|---|---|---|
| Z Fold7 inner, portrait / landscape | 1968×2184 | **750×832** / 832×750 |
| Z Fold6 inner | 1856×2160 | 707×823 / 823×707 |
| Z Fold5 inner | 1812×2176 | 690×829 / 829×690 |
| Z Fold7 cover | 1080×2520 | 411×960 / 960×411 |
| Z Fold5 cover | 904×2316 | 344×882 / 882×344 |
| Typical phone (S24/Pixel) | 1080×2400 | 411×914 / 914×411 |
| Small phone | — | 360×800 / 800×360 |
| 11" Android tablet | — | 800×1280 / 1280×800 |
| Fold7 inner split 50/50 (portrait inner) | — | ≈371×832 |
| Fold7 inner split 50/50 (landscape inner) | — | ≈412×750 |
| Tablet landscape split 50/50 | — | ≈636×800 |

### Predicate and truth table

```kotlin
internal fun permanentNavigation(widthDp: Int): Boolean = widthDp >= 600
```
The `heightDp` parameter is removed, and the caller `MomentoApplication.kt:576` changes to
`permanentNavigation(configuration.screenWidthDp)`.

| Window (w×h dp) | Old `w≥840 ‖ (w≥600 ∧ w>h)` | New `w≥600` | Change |
|---|---|---|---|
| Fold7 inner portrait 750×832 | modal | **permanent** | ← the fix |
| Fold6 inner portrait 707×823 | modal | **permanent** | fix |
| Fold5 inner portrait 690×829 | modal | **permanent** | fix |
| Fold7 inner landscape 832×750 | permanent | permanent | — |
| Fold7 cover 411×960 | modal | modal | — |
| Fold5 cover 344×882 | modal | modal | — |
| Cover landscape 960×411 / 882×344 | permanent | permanent | — (existing phone-landscape rule) |
| Phone 411×914 / 360×800 | modal | modal | — |
| Phone landscape 914×411 / 800×360 | permanent | permanent | — |
| Tablet portrait 800×1280 | modal | **permanent** | intended (medium width) |
| Tablet landscape 1280×800 | permanent | permanent | — |
| Fold inner split 371×832 / 412×750 | modal | modal | — |
| Tablet split 636×800 | modal | **permanent** | intended |
| (599, 400) | modal | modal | — |
| (600, 900) | modal | **permanent** | test flips |
| (839, 839) | modal | **permanent** | test flips |

No phone in portrait becomes permanent, because phone portrait widths are ≤ about 480 dp. Phone
*landscape* already used the permanent rail before this change and still does. I flag that only
because it is unchanged. It is out of scope.

Behaviour that is kept: there is one shared `railCollapsed` state, persisted through
`settingsStore.setNavigationRailCollapsed`, the same toggle at the bottom, and the same 80/280 dp
widths in portrait. `ShellOverlay`'s hamburger already hides when `openMenu == null` (permanent).
The page and `MapView` stay mounted across the switch through the existing `movablePage`. A real
fold or unfold recreates the Activity anyway, because the manifest declares no `configChanges`;
`MainShellState` survives as a ViewModel. In a 750-wide portrait window the 280 dp pane leaves
470 dp of content, and the collapsed rail leaves 670 dp.

---

## 4) Folded cover drawer = the unfolded expanded pane

### Today

Both containers already render the same `NavigationDestinations` composable. The differences are:
- Container: `NavigationContainer.Continuous` draws `background(colorScheme.background)` (pane).
  `NavigationContainer.Sheet` draws `MomentoGlassSurface(THICK, backdrop = shellBackdrop)` (modal
  drawer), at `MomentoApplication.kt:916–932`.
- Arrows: the modal is never `collapsed`, so it already uses the pane's per-item arrows and
  chevrons. The existing `phone-drawer-arrows` assertion proves this for Albums. No arrow work is
  needed beyond item 1.
- Width: both are 280 dp, but as separate literals (lines 722 and 740).
- Motion: the permanent pane does **not animate**. `Modifier.width(if (railCollapsed) 80.dp else 280.dp)`
  snaps. The modal uses Material3's `DrawerState.open()/close()`. With compose-bom 2024.12.01
  (material3 1.3.1) that is `TweenSpec(durationMillis = 256)` with the default
  `FastOutSlowInEasing`, plus fling and settle when the user drags it.

### Design

- Delete `NavigationContainer` and the `container` parameter. `NavigationDestinations` always draws
  the continuous pane: `Box(Modifier.fillMaxSize().background(colorScheme.background).testTag("navigation-panel"), propagateMinConstraints = true)`
  with `LocalContentColor = colors.content`. There is no glass and no backdrop. Both
  `PermanentDrawerSheet` and `ModalDrawerSheet` keep `drawerContainerColor = Color.Transparent`
  and `drawerTonalElevation = 0.dp`, so one pane composable draws everything, and the two cannot
  drift apart. Remove the `MomentoBackdrop` import. `shellBackdrop` stays because `ShellOverlay`
  needs it.
- Width tokens go in `MomentoTokens.kt`: `momentoNavigationRailWidth = 80.dp` and
  `momentoNavigationPaneWidth = 280.dp`. Both sheets use the pane token.
- **Modal parts kept:** the black scrim (`momentoModalScrimAlphaLight/Dark`, 0.32/0.55), tap on the
  scrim to dismiss, `BackHandler(modalOpen)`, the edge-swipe gesture (still disabled on Map and
  detail routes), close-on-select, no collapse toggle (`toggleRail = null`), and the
  safe-drawing insets. None of these conflict with the pane style.
- **Not added:** an edge hairline or shadow. The permanent pane has neither. Consequence: in the
  dark theme, where the background is `#000` and the scrim is black, the drawer edge cannot be seen
  over empty black content, although it can be seen over photos. This is deliberate parity, and it
  is the one open product question (see Open questions).
- **Animation parity, meaning "same pane, same width, same direction, same clock."** A permanent
  pane that pushes content and a modal that overlays content cannot share a single transform. The
  concrete parity is:
  1. Both move the same 280 dp pane, with its left edge anchored, horizontally to the right.
  2. Both use the same duration and easing, from one token:
     `fun <T> momentoNavigationPaneTween(): TweenSpec<T> = tween(durationMillis = 256, easing = FastOutSlowInEasing)`.
     The value is chosen to equal material3 1.3.1's internal drawer spec.
     **Codex step 0:** inside `./build_android_client.sh shell`, confirm the value in the material3
     sources (`NavigationDrawer.kt`, `AnimationSpec`). If it differs, change the *token* to the
     M3 value. Do not fork the drawer.
  3. The permanent pane animates its width with
     `animateDpAsState(if (railCollapsed) rail else pane, momentoNavigationPaneTween(), label = "navigation-pane-width")`.
     The `Row` content `weight(1f)` box follows, and the page stays mounted.
  4. Content during the transition: `val showRail = railCollapsed && animatedWidth == momentoNavigationRailWidth`.
     Pass `collapsed = permanent && showRail`. When expanding, the full pane appears at once and is
     clipped by the growing width. Lay it out at
     `Modifier.requiredWidth(momentoNavigationPaneWidth)` aligned to the start inside a
     `clipToBounds()` container, so the labels do not reflow. When collapsing, the pane is
     clipped down, and the rail content replaces it on the final frame. The result is a
     left-anchored reveal with the same timing as the modal's slide.
  5. The modal keeps `drawerState.open()/close()`, so drag, fling, and accessibility behaviour
     stay Material's.
  6. A regression test (below) checks parity at the same clock time on both paths. A future BOM
     bump that changes M3's spec will make the test fail instead of drifting silently.
  - Risk: the width animation re-lays out the page for 256 ms. Timeline grids may change column
    count partway through. This is acceptable, and it is how M3's expanding rails behave. If
    `TimelineGlassPerformanceInstrumentedTest` regresses, report it. Do not silently remove the
    animation.
- This overrides the R4 decision that "the modal drawer stays glass", **for Android only**.
  Update `docs/branding.md:48–49`: remove "the drawer" from the Android thick-material list, and
  say that the Android navigation drawer uses the same opaque content-background pane as the
  permanent sidebar. `docs/android_glass_plan.md` is a historical plan, so leave it.

---

## Existing tests that change

| Test | Today | After |
|---|---|---|
| `tests/android/io/.../app/navigation/MainShellStateTest.kt` `permanentPaneUsesExpandedWidthOrMediumLandscape` | 2-arg cases, (600,900) → false, (839,839) → false | Rename it to `permanentNavigationStartsAtMediumWidth`. Use 1-arg calls: 411 → F, 344 → F, 599 → F, 600 → T, 690 → T, 707 → T, 750 → T, 832 → T, 914 → T, 1024 → T, 371 → F (split) |
| `AdaptiveNavigationInstrumentedTest.phoneDrawerBecomesAPersistentLandscapeRail` | Asserts arrows on pane leaves only | After `landscape-rail-submenu` (line 147), for Albums, Map, Places, Faces, and Trash in the **collapsed rail**: `arrow(leaf,"right")` is displayed, `arrow(leaf,"down")` does not exist, and "Expand/Collapse $leaf" does not exist. Tap `arrow("Albums","right")`, then `railItem("Albums").assertIsSelected()`. Timeline, Utility, and Admin each have exactly one chevron. Settings has no `nav-arrow-Settings-*` |
| same, `permanentNavigationSharesTheContentBackground` (the R4 "drawer edge must differ from the scrim" assertion, lines 253–256) | Edge pixel ≠ scrim pixel. This would **fail in dark**, where both are `#000` | Replace it with an exact contract. Drawer pixels at x ∈ {0, 2, 279} and y ∈ {360, 680} == `momentoColorScheme(dark).background`. Scrim pixel (x = width − 2) == `Color.Black.copy(scrimAlpha).compositeOver(background)` ± 2/255. Keep the rail and pane checks |
| same, `foldSizedMapSwitchesFromRailToModalWhenDimensionsSwap` (R6 H1) | 750×832 → modal | Rename it to `foldSizedMapKeepsRailInBothOrientations`. At 832×750 and 750×832, "Expand navigation" is displayed and "Open navigation menu" does not exist. Capture `System.identityHashCode` of the `MapView` through `onView(isAssignableFrom(MapView::class.java))` before and after the swap, and assert they are equal (no remount). Toggle to the pane in portrait and assert width 280 and that the setting persisted |
| **new** `coverDrawerAnimatesLikeThePermanentPane` | — | At 411×914, set `rule.mainClock.autoAdvance = false`, tap the menu, `advanceTimeBy(128)`, and read the drawer's right edge, giving fraction f₁ = right/280. Then at 832×750 with the rail collapsed, tap "Expand navigation", `advanceTimeBy(128)`, and read the panel width, giving f₂ = (w − 80)/200. Assert both are in (0.2, 0.95) and |f₁ − f₂| ≤ 0.08. Save `anim-drawer-t128` and `anim-pane-t128` (and t64/t192) |
| `MomentoPageScaffoldInstrumentedTest.floatingHeaderLeavesContentUncoveredAndTitleReadable` | Asserts the `page-title-capsule` exists and that a glass pixel ≠ background | Rename it to `bareTitleHeaderDrawsNoSurface`. Use `BARE_TITLE`. Assert `page-title-capsule` does not exist. For {light, dark} × {white, black, `#808080`}: at x = width − 20 and at x = titleBounds.right + 16, every y in the title row == the background (no band). The pixel 2 px left of the title's first glyph differs from the background by the halo/shadow on contrasting fills (light/black fill and dark/white fill). Save `bare-title-<theme>-<fill>` |
| `tests/android/io/.../app/designsystem/MomentoThemeTest.kt` | — | Add `bareTitleShadowOpposesTitleColour`. For each theme, `contrast(title, shadowColour opaque) ≥ 7`, shadow alpha ≥ 0.6, and blur > 0 |
| `MomentoGlassInstrumentedTest` and `MomentoFloatingGlassInstrumentedTest` | — | Unchanged. They do not use the drawer or the capsule |

Harness change in `withNavigationWindow`: use `Density(1f)` and
`consumeWindowInsets(WindowInsets.safeDrawing)` for **every** forced window, not only landscape.
Then portrait shots are also 1 px = 1 dp. Re-check the phone geometry assertions after this
change. They use bounds rather than fixed pixels, so they should still hold.

---

## Screenshot plan

The mechanism is the existing `saveScreenshot` (`captureToImage`, written to
`additionalTestOutputDir/navigation/<name>.png`, and to `.../designsystem/` for the scaffold
test). The script copies the files to
`$MOMENTO_BUILD_STATE/android/reports/instrumented-test/outputs/connected_android_test_additional_output/`.
Each run clears that reports directory, so copy the BEFORE files out before the AFTER run.
Use density 1 and forced windows, with the admin fixture, so that every group shows.

Sizes: Fold-inner landscape **832×750**, Fold-inner portrait **750×832**, legacy landscape
1024×713, cover **411×914** (≈ Fold7 cover width, the harness default), and narrow cover **344×882**
(Fold5 cover).

| # | Shot names (`shots/{before,after}/`) | Window | Theme |
|---|---|---|---|
| 1 | `rail-arrows-light`, `rail-arrows-dark` (collapsed rail, Timeline open) | 832×750 | L, D |
| 2 | `map-title-light`, `map-title-dark` (rail, Map) + `map-title-cover-light` | 832×750, 411×914 | L, D |
| 2b | `bare-title-{light,dark}-{white,black,grey}` (scaffold test; AFTER only, BEFORE = capsule) | test default | L, D |
| 3 | `fold-portrait-rail-light`, `fold-portrait-pane-light`, `fold-portrait-rail-dark` | 750×832 | L, D |
| 4 | `cover-drawer-{light,dark}`, `cover-drawer-narrow-light`, `pane-{light,dark}` | 411×914, 344×882, 832×750 | L, D |
| 5 | `anim-drawer-t{64,128,192}`, `anim-pane-t{64,128,192}` (BEFORE pane snaps, so t64 already shows the full width) | 411×914, 832×750 | L |

BEFORE at 89157ce product code: create a disposable worktree,
`git worktree add --detach "$PWD/build/tmp/r7-before" 89157ce`. Add an **uncommitted**
capture-only instrumented test there that drives the same sequences and only calls
`saveScreenshot`. Run `./build_android_client.sh instrumented-test` from that worktree with
TMPDIR/TEMP/TMP set to that worktree's `build/tmp`. Copy the PNGs to `~/momento_notes/ui-r7/shots/before/`.
Then run `git worktree remove --force build/tmp/r7-before`. AFTER shots come from the committed
regression tests, copied to `shots/after/`.

Composites go in `~/momento_notes/ui-r7/cmp/`. Use ImageMagick 7 (`magick`) with a temporary
directory under `$PWD/build/tmp` and `trap 'rm -rf -- "$work"' EXIT`:

```bash
label() { magick "$1" -background '#202020' -fill white -font DejaVu-Sans -pointsize 18 \
  -gravity north -splice 0x30 -annotate +0+6 "$2" "$3"; }
# BEFORE|AFTER pair for every shot name present in both dirs
for f in ~/momento_notes/ui-r7/shots/after/*.png; do n=$(basename "$f" .png)
  b=~/momento_notes/ui-r7/shots/before/$n.png; [[ -f $b ]] || continue
  label "$b" "BEFORE $n" "$work/b.png"; label "$f" "AFTER $n" "$work/a.png"
  magick "$work/b.png" "$work/a.png" -background '#202020' -gravity north +append \
    ~/momento_notes/ui-r7/cmp/$n.png; done
# Folded drawer | unfolded pane, once for BEFORE and once for AFTER
for s in before after; do d=~/momento_notes/ui-r7/shots/$s
  label "$d/cover-drawer-light.png" "${s^^} folded drawer 411×914" "$work/l.png"
  label "$d/pane-light.png" "${s^^} unfolded pane 832×750" "$work/r.png"
  magick "$work/l.png" "$work/r.png" -background '#202020' -gravity north +append \
    ~/momento_notes/ui-r7/cmp/drawer-vs-pane-$s.png; done
```
Also produce `cmp/anim-parity-{before,after}.png`: a 2×3 grid of drawer and pane at t64, t128,
and t192, built with `magick montage -tile 3x2 -geometry +4+4 -label '%t'`.
Shots come from the emulator. They are not device photos, so device validation on the Z Fold
is still the user's step.

---

## Codex implementation file list

Do these steps in order, as local commits on top of 89157ce. Do not push, deploy, or force anything.

**Commit A, "Android: rail arrows, bare Map title, medium-width sidebar, pane-style drawer".**
Product source:
1. `src/android/app/src/main/java/io/github/yzard/momento/app/navigation/MainShellState.kt`:
   `permanentNavigation(widthDp: Int): Boolean = widthDp >= 600`. Remove `heightDp`.
2. `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`:
   - `MainShell`: `permanentNavigation(configuration.screenWidthDp)`. Make the pane width an
     `animateDpAsState` with `momentoNavigationPaneTween()`. Derive `showRail`. Use the pane token
     for both `PermanentDrawerSheet` and `ModalDrawerSheet`. Lay out the inner pane at
     `requiredWidth(pane)` with start alignment inside a clip. Remove the `container =` argument.
   - Delete `NavigationContainer`. `NavigationDestinations(destination, capabilityState, user, collapsed, toggleRail, select)`
     always draws the background pane (item 4).
   - Add `RailTrailing` and `RailRow`. Change `DrawerGroup`'s collapsed branch to use
     `RailRow(Toggle)`. In `DrawerDestinationItem` and `DrawerItem`, rename `leafArrow` to
     `trailingArrow` and apply it in collapsed mode too (item 1). Settings and the nav toggle use
     `RailRow(None)` when collapsed. The bottom Column padding is 8 dp when collapsed and 12 dp
     otherwise. Keep `RailItem` only for the 18 dp children.
   - Remove the now-unused imports (`MomentoBackdrop`). Keep `MomentoGlassSurface` and
     `MomentoGlassMaterial`, because `AuthFormLayout` still uses them.
3. `.../app/designsystem/MomentoTokens.kt`: add `momentoNavigationRailWidth`,
   `momentoNavigationPaneWidth`, `momentoNavigationPaneTween()` (256 ms `FastOutSlowInEasing`,
   value checked in step 0), the bare-title shadow tokens, and `momentoBareTitleShadow()`.
4. `.../app/designsystem/MomentoPageScaffold.kt`: `{ BACKDROP, BARE_TITLE }`. Write the bare-title
   branch (item 2). Drop the `MomentoFloatingGlassSurface` import.
5. `.../app/designsystem/MomentoChrome.kt`: change the signature to
   `MomentoPageTitle(text, shadow: Shadow?, modifier)` and pass `null` at lines 101 and 110.
6. `.../feature/map/NativeMapScreen.kt:449`: `MomentoPageHeaderStyle.BARE_TITLE`.
7. `docs/branding.md:48–49`: update the Android drawer sentence (item 4).

Tests (mirrored paths, same commit):
8. `tests/android/io/github/yzard/momento/app/navigation/MainShellStateTest.kt`
9. `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt`
10. `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
11. `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoPageScaffoldInstrumentedTest.kt`

**Commit B, "Bump Android client to 1.0.32".** Change only `src/android/version.txt` to `1.0.32`.
`app/build.gradle.kts:13–37` derives `versionCode` from it: 1.0.32 gives 1000032. No file
hard-codes 1000031. I checked this with grep.

**Do not touch:** `src/ios/**`, `src/frontend/**`, backend, `ShellOverlay.kt` (its hamburger
already hides when permanent), `MomentoGlass.kt`, `MomentoFloatingGlass.kt`, `Routes.kt`,
`SettingsStore`, BACKDROP callers, `docs/android_glass_plan.md`, Gradle dependencies (no
`androidx.window`), and the `movablePage` holder. Add no `key(...)` around the page or the map.
Do not build a release APK.

**Verification:** set `mkdir -p "$PWD/build/tmp"; export TMPDIR="$PWD/build/tmp" TEMP="$PWD/build/tmp" TMP="$PWD/build/tmp"`.
Run `./build_android_client.sh verify`, then `./build_android_client.sh instrumented-test`.
Record the JVM, lint, and instrumented pass/fail counts. Run the same commands on an 89157ce
worktree, or use the BEFORE run, to tell pre-existing failures apart from new ones. Report both
sets. Build and test Android only through the script.

## Open questions for the user

1. Dark-theme cover drawer: should it have no edge, for exact parity with the pane? Over empty
   black content it then blends with the scrim. The alternative is a 1 dp `outlineVariant`
   trailing hairline on the modal only. The design above chooses no edge.
2. Width ≥ 600 also gives Android tablets in portrait and wide split windows the permanent
   sidebar, as Material medium-width guidance recommends. Confirm this is wanted. The only
   alternative that limits it to Fold portrait would be a device or posture check, and I
   recommend against that.
3. Phone landscape (and the cover screen in landscape) already uses the permanent rail before and
   after this change. Confirm this is still intended.
