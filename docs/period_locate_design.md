# Flush period highlight, mirrored Locate me (t51u), and a stable viewer filmstrip (t52u)

- Date: 2026-12-01
- Base revision: `1063878` (main). Android shipping version: 1.0.22. This is a design only;
  nothing here is implemented, versioned, or committed.
- **Release:** implement Part A (t51u, §1–§10) and Part B (t52u, §11–§18) together in one
  release, **1.0.23**. The implementation pass bumps `src/android/version.txt` 1.0.22 → 1.0.23.
  The design pass does not.
- Follows [viewer_chrome_design.md](viewer_chrome_design.md) (t48u/t49u/t50u). All glass
  tokens, sizes, and components come from that document (§3, §10). Part A adds one spacing
  token (§3) and one placement rule (§4). Part B adds no visual token. Neither part changes any
  glass value.

---

# Part A: t51u, period highlight and Locate me

User request (verbatim):
"还要改下，web client的timeline view的下面的period selector选最左边和最右边的时候highlight没有cover到最左边，你看截图，还有就是locate me 图标和sandwich 按钮不同级高度，截图也有，应该改成sandwich按钮对称的位置"

Screenshots:
- `/home/zyin/momento_refactor/t51u_period_selector.jpg` (1248 × 1862 px)
- `/home/zyin/momento_refactor/t51u_locate_me.jpg` (1248 × 1862 px)

---

## 1. Which client the screenshots show

The user wrote "web client", but both screenshots are the **Android** client:

- The web client has no bottom period selector. On web the period is a dropdown button
  ("Group timeline by period: Day") in the page header (`pages/Timeline.tsx`). The bottom row
  with hamburger, Day/Week/Month/Year capsule, and search exists only in Android
  `ShellOverlay` and iOS `TimelineView`.
- The web mobile hamburger is at the **top** left (`components/layout/Header.tsx`). In both
  screenshots the hamburger is at the bottom left.
- The map attribution "© OpenStreetMap contributors" is drawn as plain text at the bottom
  right with no Leaflet box. This is the osmdroid `CopyrightOverlay`. Leaflet draws a boxed
  attribution with a link.
- The scale fits Android `LARGE` = 52 dp at 2.625 px/dp (420 dpi). The hamburger is 136 px
  = 52 dp, and its left inset is 42 px = 16 dp.

### 1.1 Measurements

| Item | Measured (px) | dp at 2.625 | Source |
|---|---|---|---|
| Period capsule | x 340–908 (568 wide) | 216 = 4 × 52 + 2 × 4 | `MomentoFloatingGroup`: four 52 dp slots + `padding(horizontal = 4.dp)` |
| "Day" highlight | x 350–487 (137 wide) | 52 × 52 circle | `MomentoFloatingGroupTextSlot(selected = true)`, `widthIn(min = 52.dp)` |
| Gap between capsule left end and highlight | 10 px | 4 | the group padding. This is the visible gutter |
| Hamburger | x 42–178, y 1704–1840 | 52, left inset 16, bottom = safe + 8 | `ShellOverlay` |
| Locate me | x 1069–1206, y 1546–1682 | 52, right inset 16, bottom 60 dp higher than the hamburger | `NativeMapScreen` |
| OSM attribution | x ≈ 820–1240, baseline ≈ y 1850 | ≈ 160 dp wide, 12 dp text | `CopyrightOverlay.setOffset(8, 12)` in px |
| Selected-cluster thumbnail ("102") | x 178–352, y 1720–1862 | – | an osmdroid marker (map content) |

The Locate size and the horizontal inset are already correct (52 dp, 16 dp). Only the bottom
offset is wrong.

---

## 2. Audit: which clients have each bug

| Client | Bug 1: period highlight gutter | Bug 2: Locate not mirrored with the hamburger |
|---|---|---|
| **Android** | **Yes** (screenshot) | **Yes** (screenshot): 60 dp too high; the horizontal side and inset are correct |
| **iOS** | **Yes** (from source): same 4 pt group padding | **Yes** (from source): the Locate is at the bottom **leading** edge (the same side as the hamburger), and its bottom is 68 pt higher |
| **Web** | **No**: there is no floating period group | **No**: the web has no bottom hamburger to mirror |

iOS cannot be built or captured on this Linux host. The iOS findings come from reading the
source. The implementer must confirm them with screenshots on macOS (§7).

### 2.1 Android: period gutter

- `app/designsystem/MomentoFloatingGlass.kt`, `MomentoFloatingGroup`:
  `Row(Modifier.padding(horizontal = 4.dp), …)` inside `MomentoFloatingGlassSurface`
  (`heightIn(min = 52.dp).clip(CircleShape)`).
- `MomentoFloatingGroupTextSlot(selected != null)`: `heightIn(min = 52.dp)`,
  `widthIn(min = 52.dp)`, and the `floatingAction` overlay
  `clip(CircleShape).background(momentoFloatingGlassColors.selected)`.
- `app/navigation/ShellOverlay.kt`, `TimelinePeriodDock` (`timeline-period-dock`) uses
  `MomentoFloatingGroup(LARGE)` with four selectable text slots.
- Math: capsule = 4 + 4 × 52 + 4 = 216 dp; capsule end radius = 26. The Day highlight starts
  at x = 4 and its left cap is centered at x = 30. The capsule's left cap is centered at x = 26.
  The two caps are not concentric, and a 4 dp crescent of plain glass is visible at each end.
  There is no vertical padding, so the gap is horizontal only. Because of this the highlight
  looks offset, not inset.
- Side effect: on a 360 dp phone the bottom row is 16 + 52 (hamburger), then the 216 dp dock
  centered (72–288), then 52 + 16 (search). The dock-to-control gap is 4 dp. The token
  `floating-control-gap` is 8 dp.

### 2.2 Android: Locate offset

- Hamburger: `ShellOverlay` → `Box(fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding())`
  → `MomentoFloatingIconButton(LARGE)` with
  `align(BottomStart).padding(horizontal = 16.dp, vertical = 8.dp)`.
  Its bottom is `safeDrawing.bottom + 8`, and its left edge is `safeDrawing.left + 16`.
- Locate: `feature/map/NativeMapScreen.kt` → `MomentoPageScaffold(reserveBottomControls = true)`
  → `Column(align(BottomEnd).padding(end = 16.dp, bottom = contentPadding.calculateBottomPadding()))`
  → `CurrentLocation` → `MomentoFloatingIconButton(LARGE, MyLocation, "Locate me")`.
  `contentPadding.bottom` = `navigationBars.bottom + 52 + 8 + 8` = nav + 68 dp. That is the
  padding that **scrolling content** reserves to clear the bottom row. Here it is used as a
  control position, so the Locate is 68 − 8 = 60 dp higher than the hamburger (measured
  158 px = 60.2 dp).
- Two more problems with the current code:
  - The right edge ignores the horizontal safe area. The scaffold content box is
    full-screen, and `end = 16.dp` is measured from the window edge. The hamburger uses
    `safeDrawing`. In landscape with a side navigation bar or a display cutout, the two are
    not mirrored.
  - The `Column` uses the default `horizontalAlignment = Start`. When the wider
    "Location access is turned off." status is shown above the Locate, the Locate moves left
    and is no longer 16 dp from the edge.
- Attribution: `CopyrightOverlay(context).apply { setAlignRight(true); setOffset(8, 12) }`
  (pixels). After the Locate moves down to the hamburger's row, it covers the attribution
  (Locate x 1069–1206, y 1704–1840; text x ≈ 820–1240, baseline ≈ 1850). So the attribution
  must move (§4.3).

### 2.3 iOS: period gutter

- `Core/Interface/FloatingGlass.swift`, `floatingGlassGroup(size:)`:
  `padding(.horizontal, FloatingGlass.groupPadding)` (4) → `.glassEffect(in: .capsule)` at
  `minHeight 48`.
- `Feature/Library/TimelineView.swift`, the period `HStack(spacing: 0)`: each `Button` has
  `frame(minWidth: 48, minHeight: 48)` and `.background(FloatingGlass.selected, in: .capsule)`
  when it is selected. Then `.floatingGlassGroup(size: .large)`.
- Math: capsule = 4 + 4 × 48 + 4 = 200 pt, end radius 24. The Day highlight cap is centered at
  x = 28 and the capsule's cap at x = 24. This is the same 4 pt crescent as on Android.

### 2.4 iOS: Locate placement

- Hamburger (map is a non-timeline destination): `App/MainShell.swift`,
  `.overlayPreferenceValue(SelectionActionsKey.self)` →
  `HStack { Library button (FloatingGlassButtonStyle(size: .large)); TrailingSelectionActions | Spacer() }`
  `.padding(.horizontal, FloatingGlass.edgeInset).padding(.bottom, 8)
  .frame(maxHeight: .infinity, alignment: .bottom)`. This overlay is attached **after**
  `.safeAreaInset(edge: .bottom) { Color.clear.frame(height: 68) }`, so it uses the device
  safe area. Bottom = device safe bottom + 8.
- Locate: `Feature/Map/LibraryMapView.swift`, `.overlay(alignment: .bottomLeading)` →
  `VStack(alignment: .leading)` → `Button("Locate me", systemImage: "location")` with
  `FloatingGlassButtonStyle(size: .large)`, `.padding(.horizontal, 16).padding(.bottom, 8)`.
  This overlay is **inside** the content, so the content's 68 pt `safeAreaInset` applies.
  - Bottom = device safe bottom + 68 + 8. That is 68 pt above the hamburger.
  - Side: leading. The Locate is directly above the hamburger, not at its mirror.
- Size and inset already match (48 pt, `FloatingGlass.edgeInset` 16).

### 2.5 Web: verified unaffected

- Period: `pages/Timeline.tsx` uses an in-header dropdown `Button variant="tinted"` and a
  `GlassSurface material="thick"` menu with `menuitemradio`. t49u §10.2 excludes this from
  floating glass. The only web `FloatingGroup` user is `components/ui/SelectionBar.tsx`. It
  has no selected slot, so the 4 px `px-1` padding never shows a highlight gutter.
- Locate: `components/map/MapView.tsx` puts the Locate inside the inset map card
  (`m-6 rounded-md`), at `bottom-[max(16px,env(safe-area-inset-bottom))] left-[calc(16px+env(safe-area-inset-left))]`.
  The web hamburger (`Header.tsx`) is a top-edge `regular` control outside the map card, and
  desktop has no hamburger. There is no bottom hamburger to mirror. Leaflet's attribution is at
  the bottom right of the card.
- **No web code changes.** Moving the web Locate to the right for cross-client parity is not a
  bug fix. It would also collide with the Leaflet attribution. See open question §10.1.

---

## 3. Token added

| Token | Web | Android | iOS | Use |
|---|---|---|---|---|
| `floating-segment-padding-x` (new) | – (no user; see §2.5) | `momentoFloatingSegmentPadding = 0.dp` in `MomentoTokens.kt` | `FloatingGlass.segmentPadding: CGFloat = 0` | horizontal padding of a **segmented** floating group (single-choice slots with a `floating-selected` highlight) |
| `floating-group-padding-x` (existing, 4) | `px-1` | add `momentoFloatingGroupPadding = 4.dp` (it is a literal `4.dp` today) | `FloatingGlass.groupPadding` | **action** groups only (selection bars, viewer cluster, album docks, video bar). Unchanged |
| `floating-bottom-side-clearance` (named, existing value) | – | `momentoFloatingBottomSideClearance = momentoFloatingEdgeInset + MomentoFloatingSize.LARGE.height + momentoFloatingControlGap` (= 76 dp) | – | today a local `sideClearance` in `ShellOverlay`. It is moved to `MomentoTokens.kt` so the attribution offset (§4.3) can use it |

No color, size, radius, blur, or motion token changes.

---

## 4. Target layout

### 4.1 Segmented group: flush highlight

Rules (the same on Android and iOS; H = the size token: Android `LARGE` 52 dp, iOS `.large`
48 pt):

1. The group padding is `floating-segment-padding-x` = 0. The first slot's leading edge is
   the capsule's leading edge, and the last slot's trailing edge is the capsule's trailing
   edge.
2. The vertical padding is 0, as today. Slot height = capsule height = H.
3. Slot width = `max(H, label intrinsic width)`. Slots have no horizontal padding, as today.
   With the English labels at default text size, every slot is exactly H, so every
   highlight (Day, Week, Month, Year) is the same H × H circle. Do not equalize widths at
   large text sizes; today's per-slot growth stays.
4. The highlight (`floating-selected`, white 0.22) and the pressed overlay (`floating-pressed`)
   fill the whole slot in a capsule shape. The radius is H / 2.
5. The capsule end radius is H / 2. For the first or last slot, the highlight end cap and the
   capsule end cap have the same center and radius, so the highlight fills the end with no
   rim. The surface clip (`CircleShape` / `.capsule`) clips the highlight to the capsule
   outline.
6. Middle slots: their highlight is the same H × H capsule. Glass is visible above and below
   it only in the corners of the circle, as today. Nothing changes for them.

Resulting widths: Android 4 × 52 = **208 dp** (was 216); iOS 4 × 48 = **192 pt** (was 200).
On a 360 dp Android phone the dock spans 76–284, so the gap to the hamburger and to search is
now exactly `floating-control-gap` 8 dp (was 4).

Action groups (selection docks, the viewer cluster, album docks, the video bar) keep the 4 px/dp/pt
padding. They have no persistent selected state, and their capsule ends need the padding
around icon slots. Do not change them.

### 4.2 Locate me: mirror of the hamburger

Let `S` be the safe-area insets: Android `WindowInsets.safeDrawing`; iOS the device safe area
(not the 68 pt content inset); web not applicable.

| Property | Hamburger | Locate me (target) |
|---|---|---|
| Size | `floating-large`: 52 dp / 48 pt circle | the same component and size |
| Bottom edge | `S.bottom + floating-bottom-inset (8)` | the same |
| Horizontal edge | leading: `S.start + floating-edge-inset (16)` | trailing: `S.end + 16` |
| Shape and material | `floating-glass` circle | the same, no new style |
| Icon | Android `Icons.Outlined.Menu` / iOS `line.3.horizontal` | unchanged: Android `Icons.Outlined.MyLocation`, iOS `location` |

Rules:
- Both controls must get their bottom and side offsets from the **same** safe-area source and
  the same tokens. Neither may use the scrolling-content reserve
  (`MomentoPageScaffold` `contentPadding.bottom`, iOS's 68 pt `safeAreaInset`).
- RTL: start/end follow the layout direction. The hamburger is at the start and the Locate is
  at the end, so they stay mirrored.
- Android IME: `ShellOverlay` applies `imePadding()` to the hamburger. The map has no text
  input, so the keyboard is never open on the map, and the Locate does not apply
  `imePadding`.
- "Location access is turned off." status: it stays above the Locate. Android uses
  `floating-control-gap` (8 dp); iOS uses 12 pt (§5.2). It is aligned to the **trailing**
  edge, so the Locate does not move when the status appears. The status may be wider than
  the Locate. It must not move the Locate's trailing edge.
- Selected-cluster thumbnail and other markers are map content. They pan under the floating
  controls, the same as tiles do under the timeline shell. Do not move markers and do not add
  map padding for them. The floating controls draw above all map overlays. This is the z-order
  on all clients today: Android `ShellOverlay` and the scaffold overlay draw after the
  `AndroidView`, and iOS overlays draw after the `Map`.
- No other map control moves, except the Android OSM attribution (§4.3), which the Locate
  would cover otherwise. The iOS `MapCompass`, `MapScaleView`, and the MapKit legal label
  stay where MapKit places them. The 68 pt content inset keeps the legal label above the
  bottom row.

### 4.3 Android OSM attribution

After the move, the Locate sits on the bottom row and covers the current attribution
position. The attribution moves to the space **between** the two bottom-row controls. It is
right-aligned and vertically centered on the row:

- `setAlignRight(true)` and `setAlignBottom(true)` (unchanged; osmdroid draws on the
  unmirrored `MapView` canvas in physical coordinates).
- `xOffset_px = S.right_px + dp(momentoFloatingBottomSideClearance)` = right inset + 76 dp.
  This is the hamburger's side clearance mirrored on the right: edge inset 16 + control 52 +
  gap 8.
- `yOffset_px = S.bottom_px + dp(momentoFloatingInset + LARGE.height / 2 − 4.dp)` = bottom inset
  + 30 dp. osmdroid 6.1.20 draws the text with its baseline at `canvasHeight − yOffset`. The
  text size is 12 dp, so its cap height is ≈ 8 dp. A baseline 4 dp below the row center
  centers the caps on the 52 dp row.
- Use the physical right inset (`getRight(density, LayoutDirection.Ltr)`), because the canvas
  is not mirrored. In RTL the hamburger is on the right. The 76 dp clearance also clears it,
  and the Locate is on the left, so the right-aligned text still has no collision.
- Fit check: the text is ≈ 160 dp wide. The free span between the controls is
  `width − 2 × 76`, which is 208 dp on a 360 dp phone and 168 dp on a 320 dp phone. Both fit.
- Update the offsets whenever the insets or density change: read the insets in composition
  and apply them in a `SideEffect`, then call `mapView.invalidate()`.
- The text style, color, and copy do not change. This is library chrome (t49u §10.2). Only its
  position changes.

---

## 5. Per-client mapping

### 5.1 Android

| File | Current | Target |
|---|---|---|
| `app/designsystem/MomentoTokens.kt` | `momentoFloatingEdgeInset`, `momentoFloatingInset`, `momentoFloatingControlGap` | add `momentoFloatingGroupPadding = 4.dp`, `momentoFloatingSegmentPadding = 0.dp`, `momentoFloatingBottomSideClearance` (§3) |
| `app/designsystem/MomentoFloatingGlass.kt` | `MomentoFloatingGroup(size, modifier, content)` with a literal `padding(horizontal = 4.dp)` | add a private `FloatingGroupRow(size, padding, modifier, content)` that both public groups use. `MomentoFloatingGroup` passes `momentoFloatingGroupPadding`. Add `MomentoFloatingSegmentedGroup(size, modifier, content)`: it passes `momentoFloatingSegmentPadding` and adds `selectableGroup()` (moved here from `TimelinePeriodDock`). The callers of `MomentoFloatingGroup` (`ViewerChrome.kt` ×2, `AlbumsScreen.kt` ×2, `TrashScreen.kt`, `MomentoSelectionDock.kt`) do not change |
| `app/designsystem/MomentoFloatingGlass.kt` | – | add `@Composable fun BoxScope.MomentoFloatingBottomCorner(alignment: Alignment, modifier: Modifier, content: @Composable ColumnScope.() -> Unit)`. Its modifier is `Modifier.align(alignment).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = momentoFloatingEdgeInset, vertical = momentoFloatingInset)`, with `verticalArrangement = spacedBy(momentoFloatingControlGap, Alignment.Bottom)` and `horizontalAlignment` = `Start` for `BottomStart` or `End` for `BottomEnd`; reject other alignments with `require`. Nested `safeDrawing` padding inside `ShellOverlay`'s already-padded box adds 0, because the inset is consumed by the parent |
| `app/navigation/ShellOverlay.kt` | hamburger and search: `align(...).padding(horizontal = momentoFloatingEdgeInset, vertical = momentoFloatingInset)`; local `sideClearance` | hamburger in `MomentoFloatingBottomCorner(Alignment.BottomStart)`, search in `MomentoFloatingBottomCorner(Alignment.BottomEnd)`; the test tags move with the buttons. Replace the local `sideClearance` with `momentoFloatingBottomSideClearance`. Keep the parent `safeDrawing` + `imePadding` box |
| `app/navigation/ShellOverlay.kt` | `TimelinePeriodDock`: `MomentoFloatingGroup(LARGE, modifier.selectableGroup().testTag("timeline-period-dock"))` | `MomentoFloatingSegmentedGroup(LARGE, modifier.testTag("timeline-period-dock"))`. Slots unchanged: `MomentoFloatingGroupTextSlot(..., selected = ...)`, `Role.RadioButton` |
| `feature/map/CurrentLocation.kt` | `CurrentLocation` emits the status and the button directly into the caller's `Column` | split out `@Composable internal fun LocateControls(hint: Boolean, onLocate: () -> Unit)`, which emits `MomentoFloatingStatus` (if `hint`) and then `MomentoFloatingIconButton(LARGE, MyLocation, "Locate me", onLocate, Modifier.testTag("map-locate-button"))`. `CurrentLocation` keeps the permission and fix logic and calls `LocateControls` |
| `feature/map/NativeMapScreen.kt` | `Column(align(BottomEnd).padding(end = momentoFloatingEdgeInset, bottom = contentPadding.calculateBottomPadding()), spacedBy(8.dp))` | `MomentoFloatingBottomCorner(Alignment.BottomEnd, Modifier)` inside the existing `CompositionLocalProvider(LocalMomentoBackdrop provides mapBackdrop)`. Do not use `contentPadding` for the controls. Keep `reserveBottomControls = true`, because the top error banner and the scaffold contract still use it |
| `feature/map/NativeMapScreen.kt` | `CopyrightOverlay(...).apply { setAlignRight(true); setOffset(8, 12) }` created inline | keep the overlay instance in `OwnedMapView` (new field `attribution: CopyrightOverlay`). Add a pure `internal fun mapAttributionOffsetPx(density: Float, safeRightPx: Int, safeBottomPx: Int): IntOffset`, which returns (right + 76 dp, bottom + 30 dp) rounded to px. Apply it in a `SideEffect` that reads `WindowInsets.safeDrawing` and `LocalDensity`, then call `mapView.invalidate()` |

`MomentoFloatingGroupTextSlot`, `floatingAction`, `MomentoFloatingGlassSurface`, and every
glass color stay unchanged.

### 5.2 iOS

| File | Current | Target |
|---|---|---|
| `Core/Interface/FloatingGlass.swift` | `floatingGlassGroup(size:)` = `padding(.horizontal, groupPadding)` + slot style + material | add `static let segmentPadding: CGFloat = 0`. Move the body to a `fileprivate func floatingGroup(size:padding:)`. `floatingGlassGroup(size:)` calls it with `groupPadding`. Add `floatingGlassSegmentedGroup(size:)`, which calls it with `segmentPadding`. The existing `floatingGlassGroup` callers (`MediaViewer.swift`, `VideoPlaybackView.swift`, `CollectionDetail.swift`, `CollectionsView.swift`, the `TimelineView` selection capsule) do not change |
| `Feature/Library/TimelineView.swift` | period `HStack(spacing: 0) { … }.floatingGlassGroup(size: .large)` | `.floatingGlassSegmentedGroup(size: .large)`. Add `.accessibilityElement(children: .contain).accessibilityIdentifier("timelinePeriodGroup")` for the UI test, and `.accessibilityIdentifier("timelinePeriod.\(period)")` on each button. The highlight background and `.isSelected` trait are unchanged |
| `Core/Interface/SelectionMark.swift` | `SelectionActionsKey: PreferenceKey` of `[Destination: AnyView]`, consumed by `MainShell` | rename it to `ShellTrailingKey` with the value `[Destination: ShellTrailing]`, where `enum ShellTrailing { case selectionActions(AnyView), control(AnyView) }`. Move the key and the enum to a new `Core/Interface/ShellTrailing.swift`. Explicit callers: `CollectionsView.swift` (`.selectionActions(AnyView(selectionBar))`) and `MainShell.swift` |
| `App/MainShell.swift` | `if let content = actions[destination] { TrailingSelectionActions { content } } else { Spacer() }` | `switch trailing[destination] { case .selectionActions(let c): TrailingSelectionActions { c }; case .control(let c): Spacer(); c; case nil: Spacer() }`. The row's `.padding(.horizontal, FloatingGlass.edgeInset).padding(.bottom, 8)` then places the Locate exactly mirrored to the hamburger, and the shared `HStack` gives the same bottom edge. Give the Library button `.accessibilityIdentifier("shellLibrary")` |
| `Feature/Map/LibraryMapView.swift` | `.overlay(alignment: .bottomLeading) { VStack(alignment: .leading) { status; Locate } .padding(.horizontal, 16).padding(.bottom, 8) }` | publish the Locate: `.preference(key: ShellTrailingKey.self, value: active ? [.map: .control(AnyView(locateButton))] : [:])`. `locateButton` is the existing `Button("Locate me", systemImage: "location") { moved = false; locate += 1 }.labelStyle(.iconOnly).buttonStyle(FloatingGlassButtonStyle(size: .large)).accessibilityIdentifier("mapLocate")`. Keep the status in the map's own `.overlay(alignment: .bottomTrailing) { if provider.deniedHint { Text(...).floatingGlassStatus() } }.padding(.trailing, FloatingGlass.edgeInset)` with no bottom padding. It then sits directly above the 68 pt content inset, which is 12 pt above the Locate's top (68 − 48 − 8) |

Keep `.mapControls { MapCompass(); MapScaleView() }` and the 68 pt `safeAreaInset`.

### 5.3 Web

No code changes (§2.5). The token table records that web has no segmented floating group. If
one is added later, it must use `floating-segment-padding-x` = 0, not `px-1`.

---

## 6. Must not regress

- **t48u/t49u glass**: `floating-glass` fill, alpha, blur, highlight, no outline, no shadow,
  white content, the `BLUR`/`TINT`/`SOLID` modes, and named sizes (52/48 dp, 48/44 pt). The
  period group keeps `floating-selected` 0.22 and `floating-pressed` 0.14. Action groups keep
  4 dp/pt padding.
- **t50u**: square mobile media tiles and the 2 dp/pt grid gap are not touched.
- **t43u/t44u/t47u viewer**: Part A does not edit viewer files. Part B edits only the filmstrip
  and image-loading parts listed in §15. `ViewerChrome.kt`, `MediaViewer.swift`, and
  `VideoPlaybackView.swift` keep calling `MomentoFloatingGroup` / `floatingGlassGroup` without
  changes, and their padding stays 4.
- **Period behavior**: same four periods, labels, order, selection logic, reload, and
  `timeline-period-dock` tag. Android `selectableGroup` + `Role.RadioButton`; iOS `.isSelected`.
- **Bottom row**: hamburger, period/search/selection placement, and `imePadding` on Android
  search. The Android selection row still starts at 76 dp.
- **Safe areas**: gesture and 3-button navigation, landscape side insets, display cutouts, RTL.
- **Map**: the Locate behavior (`moved` reset, permission request, denied hint once),
  `LocalMomentoBackdrop` blur over the map, marker taps under and near the controls, the
  attribution text and its visibility, and the iOS compass, scale, and legal label.
- **Accessibility**: labels "Open navigation menu"/"Library", "Locate me", the period radio
  semantics, 48 dp / 44 pt targets, and focus order. On iOS the Locate moves into the shell
  overlay. VoiceOver order becomes: map content, Library, Locate. Before it was map content,
  Locate, Library. Library before Locate matches reading order.
- **Reduce motion / reduced transparency**: no new animation. The highlight change is
  instant, as today. `SOLID` mode and iOS reduce-transparency still apply.

---

## 7. Screenshot plan (implementation pass)

Save every image to both directories:
- `/workspace/momento_shots/period_locate/`. Create it if permitted. If `/workspace` does not
  exist or cannot be created, record that and continue.
- `/home/zyin/momento_refactor/period_locate/`

`before_` shots come from `1063878`; `after_` shots come from the implementation revision. Use
a disposable playground with enough timeline media to fill the grid and media with GPS
spread so that one cluster sits near the bottom-left corner (to reproduce the thumbnail next
to the hamburger). Do not use user media from `playground/` unless the user allows it. Android
runs only through `./build_android_client.sh` (`assemble-debug`, `shell` / `instrumented-test`,
API 35 `pixel_6` emulator, the existing `/home/zyin/momento_refactor/capture_android_shots.sh`).
Record the glass mode for each Android shot. If the container has no network for OSM tiles,
use the tile cache or record that the base map is blank.

| File (`before_` and `after_`) | Client | Setup |
|---|---|---|
| `android_dark_period_day.png` | Android | dark theme, Timeline, Day selected |
| `android_dark_period_year.png` | Android | dark theme, Year selected |
| `android_light_period_day.png` | Android | light theme, Day selected |
| `android_light_period_year.png` | Android | light theme, Year selected |
| `android_period_day_crop.png` | Android | 4× crop of the dock's left end, Day selected (shows the rim before and none after) |
| `android_period_year_crop.png` | Android | 4× crop of the right end, Year selected |
| `android_dark_map_locate.png` | Android | Map, portrait, gesture navigation: hamburger, Locate, attribution, a cluster near the hamburger |
| `android_light_map_locate.png` | Android | same, light theme |
| `android_map_locate_3button.png` | Android | 3-button navigation |
| `android_map_locate_landscape.png` | Android | landscape, navigation bar on the side |
| `android_map_locate_denied.png` | Android | denied status visible above the Locate |
| `android_period_day_360dp.png` | Android | 360 dp wide emulator profile (`adb shell wm size` inside the container), Day selected: shows the 8 dp gaps |
| `web_mobile_timeline_period.png` | Web mobile (390 × 844, DPR 3) | `before_` only plus `after_` identical: header period menu open; proves no bottom selector |
| `web_mobile_map_locate.png` | Web mobile | `before_`/`after_` identical (no change) |
| `web_desktop_map_locate.png` | Web desktop (1440 × 900) | `before_`/`after_` identical (no change) |
| `ios_period_day.png`, `ios_period_year.png`, `ios_map_locate.png` | iOS simulator | macOS only. On this Linux host, write `ios_NOT_CAPTURED.txt` with the reason and the source references from §2.3/§2.4 |

Acceptance from the shots: with Day or Year selected, no plain-glass crescent at that end of
the capsule; the Locate's and the hamburger's bottom edges are at the same y within 1 px, and
`left inset of hamburger == right inset of Locate` within 1 px; the attribution does not touch
either control.

---

## 8. Tests

### 8.1 Android

`./build_android_client.sh verify` and `./build_android_client.sh instrumented-test`.

- `tests/android/instrumented/io/github/yzard/momento/feature/timeline/FloatingControlsInstrumentedTest.kt`, new
  `periodHighlightIsFlushWithDockEnds`: render `ShellOverlay(Destination.TIMELINE, period, …)`
  for `DAY` and then `YEAR`. Take the selected slot node
  (`hasText(label) and isSelected()`) and the `timeline-period-dock` node. Assert that the
  slot `left == dock.left` (Day) or `right == dock.right` (Year), and that the slot height ==
  dock height == `LARGE.height`. Assert that the dock width == 4 × `LARGE.height`.
- Same file, `periodHighlightPixelsReachTheEnd`: set `LocalMomentoGlassState` to `SOLID`
  (deterministic fill). `captureToImage()` the dock. With Day selected, the pixel at
  (`2.dp`, vertical center) equals the pixel at the slot center (selected composite ≈
  `#525252`), not the base `#212121`. Repeat for Year at (`width − 2.dp`).
- New `tests/android/instrumented/io/github/yzard/momento/feature/map/MapFloatingControlsInstrumentedTest.kt`
  (mirrors `feature/map/`): in a full-screen `Box`, render
  `ShellOverlay(Destination.MAP, …)` and `MomentoFloatingBottomCorner(Alignment.BottomEnd) { LocateControls(hint, {}) }`.
  Assert for `timeline-menu-button` and `map-locate-button`: equal width and height
  (`LARGE.height`), equal `bottom`, and `menu.left == root.width − locate.right`. Run this for
  `hint = false` and `hint = true` (the status must not move the Locate), and in RTL (the
  mirror reverses).
- `tests/android/io/github/yzard/momento/feature/map/NativeMapScreenTest.kt`, new
  `attributionSitsBetweenTheBottomControls`: `mapAttributionOffsetPx(2.625f, 0, 63)` ==
  `IntOffset(round(76 × 2.625), 63 + round(30 × 2.625))`, and a case with a 126 px side inset.
- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoFloatingGlassInstrumentedTest.kt`:
  add `actionGroupKeepsItsPadding`. A `MomentoFloatingGroup` with one 52 dp slot is
  52 + 2 × 4 dp wide. This guards the action groups against the segmented change.

### 8.2 iOS (`./build_ios.sh verify` on macOS; on Linux report it as not run)

- `tests/ios/UI/App/FloatingLayoutTests.swift` (new, beside `LaunchTests.swift`, the same
  fixture server):
  - Period: for `timelinePeriod.day`, assert `frame.minX == timelinePeriodGroup.frame.minX`
    (±0.5). For `timelinePeriod.year`, assert `maxX == group.maxX`. Assert that the button
    height equals the group height.
  - Map: open Map. For `shellLibrary` and `mapLocate`: equal size, `maxY` equal (±0.5), and
    `library.minX == window.width − locate.maxX` (±0.5).
- `tests/ios/Core/Interface/FloatingGlassTests.swift`: no structural test is added. The UI
  test covers the geometry.

### 8.3 Web

No changes, so no new tests. `pnpm test` must still pass (the
`tests/frontend/components/ui/FloatingGlass.test.tsx` group padding is unchanged).

---

## 9. Out of scope

- Period labels, their font, order, count, localization, and slot widths at large text sizes.
- Period behavior (grouping, anchors, reload, the date picker).
- Non-floating chrome: page headers, the web header period dropdown, drawers, sheets, dialogs.
- Other map controls: the web Leaflet zoom and attribution, the iOS compass, scale, and legal
  label, markers and the selected-cluster thumbnail, the error banner. Only the Android OSM
  attribution moves, because the Locate would cover it (§4.3).
- Action-group padding, tile radius, and any other t48u–t50u decision. For Part A the filmstrip
  and the viewer are out of scope. Part B (t52u) covers them.
- Version bumps and release; they belong to the implementation pass.

## 10. Open questions for the user

1. Web Locate stays at the bottom left of the map card (no web bug; §2.5). Should the web
   Locate also move to the bottom right for cross-client parity? That would also require
   moving the Leaflet attribution. This design does not do it.
2. Part B (§13.1) keeps the selected filmstrip item **centered**, and the strip glides by one
   item per page. Do you want the alternative, where the strip stays still and only the
   highlight moves until it reaches an edge? That would change the t48u settle-to-center
   navigation contract.

---

# Part B: t52u, a stable viewer filmstrip

## 11. Request and scope

User request (verbatim):
"还有就是我在进入查看器左右滑动的时候那个媒体slider会闪烁，一并改好"

When the user swipes left or right in the media viewer, the bottom media slider flickers. The
"media slider" is the thumbnail **filmstrip** (viewer_chrome_design.md §1): web `ThumbnailStrip`,
Android `ViewerFilmstrip`, iOS `MediaViewer.footer` → `viewerFilmstrip`. All three clients are
in scope. The full investigation with the candidate checklist is in
`/home/zyin/momento_refactor/INVESTIGATION_T52U_reviewer.md`. The Codex and Gemini reports in the
same directory were read and checked against the source.

Paths: `A/` = `src/android/app/src/main/java/io/github/yzard/momento/`, `W/` = `src/frontend/`,
`I/` = `src/ios/`. Line numbers are at `1063878`.

## 12. Root cause per client

The filmstrip is **never** a child of the pager and is never keyed per item. On every client it
is a sibling overlay owned by the viewer. The causes are below. **Primary** marks the per-swipe
flash.

### 12.1 Shared mechanism

Every page change starts a new media-load **generation**:
- web: `scheduler.beginGeneration`
- Android: `MediaLoadSession.begin`
- iOS: `MediaLoadSession.begin` → `MediaLoadDisplay.advance`

The generation exists to cancel obsolete downloads. Each client's strip image code also treats
it as "reload everything visible". The viewer load plans list only preview and normal-thumbnail
keys, so in-flight `tiny` strip loads are cancelled at every page change as well.

### 12.2 Web

| Cause | Evidence | Visible result |
|---|---|---|
| **Primary.** Ready URLs are dropped on each generation | `W/hooks/useScheduledAsset.ts:19,59,60–66`. The return value requires `loaded.generation === generation`, and `generation` is an effect dependency. The bump comes from `W/components/viewer/Lightbox.tsx:152` | Every visible strip `<img>` renders `src={undefined}` in the same commit. The cleanup releases the handle. The URL comes back only after the **async** `loadMediaAsset` resolves (`W/lib/mediaLoading/cache/loadMediaAsset.ts:50`) and a second commit, and `decoding="async"` can delay it further. The whole strip goes blank for ≥ 1 frame on every navigation, even on a memory hit |
| Selected-cell guard drops shown pixels | `W/components/viewer/ThumbnailStrip.tsx:115–117`, with `Lightbox.tsx:146` `setResult(null)`, which makes `currentVersion` `undefined` until `getBatch` resolves | When the caller gives no `versions` (restored collections), the newly selected cell unmounts its image, even though it showed it as a neighbor one frame earlier |
| Instant re-center | `ThumbnailStrip.tsx:71–80` assigns `scrollLeft` instantly, while the cells transition `left`/`width` over `duration-quick` (200 ms) | The strip jumps one stride, then the cells slide. It is visibly off-center for 200 ms |
| First paint at offset 0 | The same code is a `useEffect` | On open, one frame at the start of the list, then a jump |

Web has no touch-swipe paging (`Lightbox.tsx:392–420` has mouse handlers only). The same flash
happens on every navigation: arrow keys, ‹ ›, and strip taps.

### 12.3 Android

| Cause | Evidence | Visible result |
|---|---|---|
| **Primary.** Each settle reloads every strip cell and repaints it through Coil | `A/feature/viewer/ViewerScreen.kt:330` `MediaLoadSession.begin` at each `settledPage`. `A/core/ui/MomentoAsyncImage.kt:197–205`: the thumbnail `LaunchedEffect` is keyed on `generation` and has no "already loaded" guard (`ScheduledThumbnail` at `:117` has one). `A/core/media/loading/MediaPrefetcher.kt:149,212,222`: priority 2 is never kept in memory for versioned media, so each reload is a disk read + decode that produces a **new `Bitmap`**. `MomentoAsyncImage.kt:221` passes that `Bitmap` as the model of `SubcomposeAsyncImage`. The loader has `.memoryCache(null)` (`A/core/network/NetworkClient.kt:47`), Coil 2.7.0 | A new model is a new Coil request. The painter goes through `Loading` with no placeholder painter, so it draws nothing until fetch/decode on Coil's IO dispatcher returns. **Every visible cell is transparent for ≥ 1 frame at each settle.** The reload is certain from the code. The empty frame follows from Coil 2.x behavior and is to be confirmed by the §17 recording |
| Fresh cells start as placeholders | `MomentoAsyncImage.kt:163,219`. `thumbnail` starts `null`, and there is no synchronous memory lookup | Gray `surfaceVariant` box + spinner on every newly composed cell, even on a disk hit |
| Entry sweep | `A/feature/viewer/ViewerChrome.kt:223` `rememberLazyListState()` starts at index 0, then `:227` `animateScrollToItem(currentIndex)` | On open at index N, the strip animates across N items of placeholders ("进入查看器") |
| Programmatic scroll is treated as a user drag | `ViewerChrome.kt:229–245`. Every `isScrollInProgress` → false transition calls `interactionChanged` and may call `navigate(centered)` | An interrupted automatic scroll can end on a neighbor and animate the pager back. The strip and the pager bounce |
| Two curves | `:227` spring scroll vs `:283` `animateDpAsState(momentoQuickTween())` width | The selected cell drifts off-center, then settles |
| State lost on auto-hide | `ViewerScreen.kt:519–543` `AnimatedVisibility` disposes the strip after the 3.5 s hide | On the next tap: entry sweep + placeholders again |

### 12.4 iOS (source only; not buildable on this host)

| Cause | Evidence | Visible result |
|---|---|---|
| **Primary.** A swipe after the auto-hide re-inserts the whole footer | `I/Feature/Viewer/MediaViewer.swift:74` `.safeAreaBar(edge: .bottom) { if controls { footer } }`. `:88` `onChange(of: selected) { controls = true }`. Photos hide the controls after 4 s | The strip is created fresh during the swipe. Every cell starts as `.quaternary` + the `photo` symbol (`I/Feature/Library/MediaGrid.swift:14–16`), `onAppear` re-centers it (`:188`), and then the cells fill in asynchronously. The whole strip pops in gray |
| Fresh cells start as placeholders | `I/Core/Storage/MediaCache.swift:5–20,108`. The decoded memory cache holds `.preview` only, and `RemoteImage` reads bytes asynchronously | Placeholders on newly visible `LazyHStack` cells, even on a disk hit |
| Every visible cell reloads at each selection | `MediaGrid.swift:17`. `RemoteImage.task(id:)` includes `MediaLoadDisplay.shared.revision` and has no `image == nil` guard (`ProgressiveRemoteImage` at `:62` has one). Revision bump: `I/Core/Network/MediaLoadSession.swift:55` | Not blank (the old image stays until replaced), but 10–20 `UIImage(data:)` decodes on the main actor at each settle. This can hitch the strip |
| Two curves | `MediaViewer.swift:191` `withAnimation` (default spring) `scrollTo` vs `:170` `.smooth(duration: 0.2)` width | Off-center drift, as on Android |

### 12.5 1.0.22 involvement

`1063878` added none of these paths: the Android generation reload dates from `7f3cc9c`, and the
web generation gate from `12cb122`. The release did remove the glass panel behind the strip.
Before, a blank cell showed a uniform panel. Now it shows the black canvas or the photo, with
narrower cells and 2-unit gaps. This amplifies the defect. It is not the cause. The
panel-less design stays.

## 13. Target behavior

### 13.1 Contract (all clients)

1. **One strip per viewer session.** The strip's scroll position and each visible cell's image
   persist across page changes. This includes video pages and a hide/reveal of the controls. On
   web the strip stays mounted. On Android and iOS the controls may still dispose their views
   when hidden (§15), but the strip comes back on its first frame at the same offset and with
   the same pixels.
2. **A ready thumbnail is never cleared or re-requested for the same identity.** Identity is
   account namespace + media id + asset version + rep (`tiny`). A generation change only
   cancels **pending** work and re-tries work that was cancelled. A thumbnail is released only
   when its identity changes, when it leaves the virtual window, or when the session ends.
3. **Paint cached thumbnails on the first frame.** A cell that is newly composed or re-created
   reads the decoded memory cache synchronously. It shows a placeholder only on a real miss
   (not in memory, not on disk, and no same-version normal thumbnail cached; see §14.3). A disk
   hit for a window cell is decoded into memory **before** the cell scrolls into view (§14.2).
4. **The selected item stays centered, and the strip moves exactly once per selection change.**
   This keeps the t48u layout and Android's settle-to-center navigation. When the selection
   moves from `i` to `j`:
   - the content offset glides by exactly `(j − i) × (thumb + gap)`, with **the same duration
     and curve** as the width change: web `--motion-quick` 200 ms + `--ease-standard`, Android
     `momentoQuickTween()`, iOS `.smooth(duration: 0.2)`;
   - the old selected cell shrinks and the new one grows at the same time. The new selected
     cell's center stays on the strip center within 1 px for the whole glide.
   - A new selection during a glide restarts the glide from the current offset toward the new
     target. It never jumps.
   - If the distance is more than one viewport width (a far tap), or Reduce Motion is on, the
     change is instant.
   - Opening the viewer positions the strip at the opening item **before** the first paint.
     There is no sweep.
5. **Only the user drives navigation from the strip.** A thumbnail tap, or (Android) a user drag
   that settles, may change the page. Automatic scrolling never calls `navigate` and never
   counts as user interaction for the auto-hide timer.
6. The pager/stage is unchanged: t43u placeholder geometry, t44u cache-first preview, t47u fit,
   zoom/pan, and video.

### 13.2 What the user sees

During a swipe, the photo pages as before. When the page changes, the strip glides one
thumbnail sideways, and the wider "selected" slot moves to the new item at the center over
200 ms. No thumbnail blinks, turns gray, shows a spinner, or reloads. Nothing jumps.

## 14. Shared rules for the fix

### 14.1 Generation semantics

Each client keeps its generation and cancellation as they are. Image holders change how they
react to it:

| Holder state for the current identity | On a generation change |
|---|---|
| Ready (image/URL held) | Nothing. Keep showing it. No request |
| Loading | Keep the request unless the scheduler cancels it. If cancelled, re-try **once** in the new generation, but only while the cell is still in the window |
| Failed (non-cancel error) | Unchanged (existing retry rules) |

### 14.2 Strip warm window

Each client's viewer load plan gets a **strip** list: `tiny` entries for indices
`[focus − 12, focus + 12]`, clamped. The default viewport shows ≤ 17 compact cells (360 dp / 22).
±12 covers the visible half plus a margin for the next swipes. On every page change:
1. The strip keys are added to the **keep** set passed to begin, so warm tiny loads are not
   cancelled.
2. Each strip entry that is not already in the decoded memory cache is loaded (disk first, then
   network) at the client's existing strip priority (web 3, Android 2, iOS 2). Load these after
   the focused preview job, as the neighbor thumbnails are loaded now.
3. Do not add strip tinies to the server `media-load` hints beyond what the existing request
   headers already do.

### 14.3 Same-version normal-thumbnail fallback

The grid caches normal `thumbnail` reps, not `tiny`. So on the first entry from the grid, the
tinies are usually missing. When a `tiny` is not in memory or on disk, but the **same unit
(same version)** has a normal `thumbnail` in memory or on disk:
- decode the thumbnail at strip size and display it (first paint without network);
- do **not** download the tiny for that cell in this session;
- do not write the thumbnail bytes under the tiny rep on disk. The decoded strip-size bitmap may
  be stored in the decoded **tiny memory** cache under the tiny key, because it is the same
  version at the same display size.
- Unversioned media (no `assetVersion`) never use this fallback. They keep the URL-keyed path.

## 15. Per-client fix

### 15.1 Web

| File | Change |
|---|---|
| `W/lib/mediaLoading/objectUrlCache.ts` | Add `peek(key): string \| undefined`. It returns the URL of a live entry without changing refs or LRU order. It has no side effects, so it is safe to call during render |
| `W/lib/mediaLoading/cache/loadMediaAsset.ts` | Extract the key computation (`namespace`, `unitIdentity`, `unitKey#rep` or URL) into a private `assetKey(request)`. `resolveMediaAsset` uses it. Add `peekMediaAsset({ ref, rep, url, priority }): string \| undefined`, which returns `scheduler.tier(priority).peek(key)` |
| `W/hooks/useScheduledAsset.ts` | Rewrite the state machine per §14.1. Compute `identity` = path + id + version + face + rep + retry. **Not** the generation. (a) In render, `peeked = useMemo(() => peekMediaAsset(...), [identity])`. (b) A `useLayoutEffect` keyed on `[identity, priority, attempt]` calls `resolveMediaAsset` and holds the returned `Asset` (sync on a memory hit, async otherwise). Its cleanup aborts and releases. It records `cancelled = true` only when the rejection is an `AbortError` it did not cause itself. (c) A `useEffect` on `generation` bumps `attempt` only when `cancelled` is set and there is no ready URL. (d) Return `loaded.url` when `loaded.identity === identity`, otherwise `peeked`. Never return `undefined` for an identity that has a ready URL. Shared by `ClusterMarker`, `FaceCropImage`, `MediaTile` (GIF preview), and `pages/Places.tsx`. They get the same no-flash behavior. Do not fork a strip-only copy |
| `W/components/viewer/ThumbnailStrip.tsx` | (1) Measure `width` and set the opening `scrollLeft` in a `useLayoutEffect`, so the first paint is centered. (2) On a `currentIndex` change, glide with FLIP: in a `useLayoutEffect`, `prev = scrollLeft`, set `scrollLeft = target`. Then set the inner content `transform: translateX(target − prev px)` with `transition: none`, force a reflow, and set `transition: transform var(--motion-quick) var(--ease-standard)` with `transform: none`. This is the same CSS timing as the cells' `transition-[left,width]`, so the two motions stay in step on the compositor. Instant when `\|target − prev\| > width` or `prefers-reduced-motion`. (3) While a glide runs, the virtual window is the **union** of the previous and the new `[start, end)`, so no cell inside the gliding area unmounts. (4) A `pointerdown`/`wheel`/`touchstart` on the viewport ends the glide (`transition: none; transform: none`) and hands control to native scrolling. (5) The selected-cell guard: keep `StripImage` mounted when the cell already shows a URL and only the focused version is unknown. Pass `allowLoad = index !== currentIndex \|\| version known` to `StripImage`. When `allowLoad` is false, `useScheduledAsset` keeps any held asset and starts no request. This preserves the t44u rule: no speculative unversioned download for the focused item |
| `W/components/viewer/Lightbox.tsx` | Keep a per-viewer `Map<number, string \| null>` of known versions, filled from the `versions` prop and from every `getBatch` result. Pass `versions` from it, so a version learned once is never forgotten while the viewer is open. Add the strip warm window (§14.2) to the `keep` set before `scheduler.beginGeneration(keep)`. Warm the strip entries via `loadMediaAsset` at priority 3 after the focus entry, as `viewerLoadPlan` neighbors are warmed now. Apply §14.3 through `resolveMediaAsset` with `rep: 'tiny'` when the unit has only `thumbnail` in IndexedDB (`mediaCache.read(unitKey, 'thumbnail')`) |
| `W/lib/mediaLoading/viewerLoadPlan.ts` | Add `viewerStripPlan(ids, versions, focus, radius = 12)`, which returns tiny entries. It is shared by `Lightbox.tsx` and the tests |

Not changed: stage keying, `LightboxNavigation`, keyboard handling, chrome opacity, the mask
gradient, cell sizes and radii, `aria-current`, labels.

### 15.2 Android

| File | Change |
|---|---|
| `A/core/media/loading/MediaPrefetcher.kt` | Add a decoded `tinies` `LruCache<String, Bitmap>` limited to 8 MiB by `allocationByteCount`. Store **every** successful `MediaRep.tiny` decode in it, from a local read or the network, at any priority. Store the §14.3 fallback there too. Add `fun thumbnailInMemory(ref: MediaAssetRef, namespace: String?): Bitmap?`, which returns `tinies[loadKey]` for `tiny` and `neighbors[loadKey]` otherwise. Do not touch the disk on the read path; `touch` stays async. `loadBitmap` checks `tinies` before the disk for `tiny`. `reset()` also evicts `tinies`. §14.3: for a `tiny` ref whose `unitKey` has no tiny on disk but has `MediaRep.thumbnail`, decode that file at `pixels` and return it without the network. Normal-thumbnail priority-2 caching stays as it is (grid behavior is unchanged) |
| `A/core/ui/MomentoAsyncImage.kt` (`ProgressiveMomentoImage`, tile branch) | (1) Build the thumbnail ref **synchronously** from `LocalMediaOrigin`, the same way `previewRef` is built: `$origin/api/v1/media/$id/thumbnail/tiny` or `/thumbnail`, and trash `/api/v1/trash/$id/thumbnail`. It must equal `thumbnailUrl()` / `trashThumbnailUrl()`. (2) Seed `thumbnail` with `MediaPrefetcher.thumbnailInMemory(ref, namespace)` in the `remember` initializer, and add a `thumbnailPixels` state. (3) In the thumbnail `LaunchedEffect`, return early when `thumbnail != null && thumbnailPixels >= pixels`. A generation change then re-runs only cells with no bitmap, which are the cancelled loads. (4) Draw the held bitmap with `Image(bitmap = remember(it) { it.asImageBitmap() }, contentDescription = media.originalFilename, contentScale = contentScale, modifier = fillMaxSize())` **instead of** `SubcomposeAsyncImage(model = bitmap)`. `ViewerImageLayers` already does this. Replacing a bitmap then never shows an empty frame. This is the shared tile branch, so grid tiles get the same change; t50u shots must not change (§18). The `preview` `AsyncImage` overlay for grid upgrades stays as it is |
| `A/feature/viewer/ViewerScreen.kt` | (1) Hoist `val filmstripState = rememberLazyListState(initialFirstVisibleItemIndex = viewerIndex(initialIndex, 0, media.size))` next to `pagerState`, and pass it through `ViewerBottomControls` → `ViewerFilmstrip`. It then survives the `AnimatedVisibility` disposal. The chrome show/hide policy is unchanged. (2) In the `settledPage` effect, add the strip warm window (`ViewerLoadPlan.strip`) tiny `loadKey`s to the `keep` set passed to `MediaLoadSession.begin`. After `focus.forEach { it.join() }`, launch `MediaPrefetcher.load(tinyRef, 2, stripPixels)` for each strip entry where `thumbnailInMemory` is null. `stripPixels` = the strip height in px (`viewerThumbnailWidth(compact, true)`) |
| `A/core/media/loading/ViewerLoadPlan.kt` | Add `fun strip(items: List<Media>, focus: Int, radius: Int = 12): List<StripLoad>`, which returns `(id, assetVersion)` for the clamped range |
| `A/feature/viewer/ViewerChrome.kt` (`ViewerFilmstrip`) | (1) New required parameter `listState: LazyListState`. Update the callers: `ViewerBottomControls`, `ViewerScreen`, and the instrumented tests. (2) **User-scroll tracking:** collect `listState.interactionSource.interactions`. On `DragInteraction.Start`, set `userScrolling = true` and call `interactionChanged(true)`. In the `isScrollInProgress` snapshotFlow, act only when `userScrolling` is set: on stop, clear it, call `interactionChanged(false)`, and `navigate(centered)` if it differs. Programmatic scrolls do neither. (3) **Auto-centering:** `LaunchedEffect(currentIndex) { if (userScrolling) return; val delta = filmstripScrollDelta(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset, currentIndex, stridePx); if (abs(delta) > viewportWidthPx) listState.scrollToItem(currentIndex) else listState.animateScrollBy(delta, momentoQuickTween()) }`. The pure function `internal fun filmstripScrollDelta(firstIndex: Int, firstOffsetPx: Int, target: Int, stridePx: Float): Float = target * stridePx − (firstIndex * stridePx + firstOffsetPx)`. It is exact because every item before the centered one is unselected (`thumb + 2.dp`), and the centering `contentPadding` already offsets the selected width. A new index cancels the running `LaunchedEffect`, so the next glide starts from the current offset. Animator duration scale 0 (reduced motion) makes it instant. (4) Keep the `animateDpAsState(momentoQuickTween())` width. (5) Add test tags `viewer-filmstrip` (the `LazyRow`) and `viewer-filmstrip-item-<id>` (each cell) |

Not changed: `HorizontalPager` key and paging, `currentIndex = pagerState.currentPage` (the
selection may follow a drag past half-way and back; that is feedback, not flicker), chrome
timers, the `LocalMomentoBackdrop` photo/video switch, the `DstIn` edge fade, cell sizes and
radii, `selectable(role = Button)`.

### 15.3 iOS

| File | Change |
|---|---|
| `I/Core/Storage/MediaCache.swift` | Generalize `DecodedPreviews` into `private final class DecodedImages` with `init(budget:)`. Keep one instance for previews (32 MiB) and add one for tinies (8 MiB). Both are per login, as today. Add `nonisolated func tinyInMemory(_ ref: MediaAssetRef) -> UIImage?`. Add `func tinyImage(ref:api:priority:) async throws -> UIImage`. It reads the bytes (existing `data` path), decodes with `preparingForDisplay()` inside the actor (off the main thread), stores the result, and returns it. §14.3: if the unit has no `.tiny` but has `.thumbnail`, it decodes `UIImage(data:).preparingThumbnail(of: strip size)` without the network |
| `I/Feature/Library/MediaGrid.swift` (`RemoteImage`) | For `rep == .tiny`: (1) In `body`, `let shown = image ?? model.cache?.tinyInMemory(ref)`, so a memory hit draws on the first frame. (2) In the `.task`, return early when `image != nil`. On a memory hit, assign it and return. Otherwise `image = try await cache.tinyImage(...)`. The revision then only re-tries cells with no image. Other reps keep today's path |
| `I/Feature/Viewer/ViewerFilmstrip.swift` (new; extracted from `MediaViewer.footer`) | `struct ViewerFilmstrip: View` takes `items`, `selected: Binding<Int64>`, and `position: Binding<Int64?>`. It owns `filmstripEdges`, so edge changes no longer invalidate the whole `MediaViewer`. Use `ScrollView(.horizontal) { LazyHStack { … }.scrollTargetLayout() }.scrollPosition(id: position, anchor: .center)` instead of `ScrollViewReader`/`onAppear`/`onChange` `scrollTo`. Keep cell sizes, the radius, `.animation(reduceMotion ? nil : .smooth(duration: 0.2), value: selected)`, the mask, and the accessibility identifiers/labels/traits |
| `I/Feature/Viewer/MediaViewer.swift` | Add `@State private var stripPosition: Int64?`, initialized to `initial`. In the existing `.onChange(of: selected)`, also run `withAnimation(reduceMotion ? nil : .smooth(duration: 0.2)) { stripPosition = id }`. That is the same curve as the width animation, and it replaces the default-spring `withAnimation`. When the footer is re-inserted after the auto-hide, the scroll view starts at `stripPosition` and cells paint from `tinyInMemory`. Keep `if controls { footer }` and the 4 s hide policy |
| `I/Feature/Viewer/ViewerLoadPlan.swift`, `ViewerPrefetcher.swift` | Add `ViewerLoadPlan.strip(items:focus:radius: 12)` (tiny refs). `focus(...)` adds their keys to `wanted` before `api.loads.begin(keeping:)`, and then starts `cache.tinyImage` at priority 2 for entries where `tinyInMemory` is nil |

Not changed: `TabView` paging, `MediaPage` `.id`, `.safeAreaBar` placement (t47u viewport),
`.scrollEdgeEffectHidden`, the header, the glass action group.

## 16. Tests

Run as appropriate per client: `pnpm test` (frontend), `./build_android_client.sh verify` and
`./build_android_client.sh instrumented-test`, and `./build_ios.sh verify` on macOS (on Linux,
report it as not run). All fixtures are disposable and live under `build/tmp/`.

### 16.1 Web (Vitest)

- `tests/frontend/hooks/useScheduledAsset.test.tsx` (new; mirrors `W/hooks/useScheduledAsset.ts`):
  - A ready URL survives `scheduler.beginGeneration()`. Record every rendered return value
    across three generations: never `undefined`, always the same string, and no `release`
    call.
  - A memory hit (pre-published in the tier) is returned on the **first** render.
  - A load cancelled by `beginGeneration` re-tries once after the next generation and then
    resolves.
  - An identity change (different version) releases the old handle, and the new URL replaces
    the old one. A known → different known version never shows the old URL.
  - `allowLoad = false` keeps a held URL and starts no request.
- `tests/frontend/components/viewer/ThumbnailStrip.test.tsx`:
  - Use a `MutationObserver` on every `img` during next/prev while `getBatch` is held: zero
    `src` removals or changes on cells that stay in the window.
  - The selected cell keeps its `<img>` when the focused version is unknown.
  - `scrollLeft` equals the centered target right after the initial render, before any timer
    runs (layout effect).
  - Glide: after an index change, the inner content has `translateX(stride px)` and then
    `transform: none` with the transition. Reduced motion (mocked `matchMedia`) sets no
    transform.
  - The virtual window during a glide contains both the old and the new ranges.
  - Replace the old "eventual URL" and "final centered offset" expectations as needed. Do not
    weaken the version tests.
- `tests/frontend/components/viewer/Lightbox.test.tsx`: with the real scheduler, navigate
  forward ×3 and back ×1 with seeded tiny blobs. Assert no strip `src` is ever empty, and zero
  `/thumbnail/tiny` fetches for warmed ids. Add a strip-warm-window keep test (a tiny is not
  aborted by `beginGeneration`). Add a §14.3 fallback test: only a `thumbnail` in IndexedDB →
  no tiny fetch.
- The existing tests for `ClusterMarker`, `FaceCropImage`, `MediaTile`, and `Places` must pass
  unchanged. They are the other `useScheduledAsset` consumers.

### 16.2 Android

- `tests/android/io/github/yzard/momento/feature/viewer/ViewerChromeTest.kt`:
  `filmstripScrollDelta` cases: steady +1, −1, an interrupted glide (non-zero first offset), and
  a far target.
- `tests/android/io/github/yzard/momento/core/media/loading/ViewerLoadPlanTest.kt`: `strip`
  clamps at both ends, with radius 12.
- `tests/android/io/github/yzard/momento/core/media/loading/MediaPrefetcherTest.kt`:
  - A priority-2 tiny decode is stored in `tinies`, and `thumbnailInMemory` returns the same
    instance.
  - A namespace change isolates entries.
  - `reset()` clears them.
  - The §14.3 fallback returns a bitmap without the network.
  - `cancelExcept(keep with strip keys)` keeps the strip loads.
- `tests/android/instrumented/io/github/yzard/momento/core/ui/MomentoAsyncImageInstrumentedTest.kt`:
  - A held tile bitmap is not reloaded after `MediaLoadSession.begin()`: the fake loader call
    count stays the same, and `captureToImage()` before and after are pixel-equal.
  - A cell seeded from memory draws its image on the first composed frame, with no
    placeholder node.
- `tests/android/instrumented/io/github/yzard/momento/feature/viewer/ViewerChromeInstrumentedTest.kt`,
  new **frame-sequence** test `filmstripStaysPaintedDuringSwipe`:
  - Render `ViewerScreen` with 60 items, using a fake repository whose tinies are distinct
    solid colors pre-seeded in memory, opening at index 30.
  - Set `composeTestRule.mainClock.autoAdvance = false`. Swipe the pager left, then step
    `advanceTimeBy(16)` ×40. On every frame, capture `viewer-filmstrip`, and for each visible
    `viewer-filmstrip-item-<id>` sample the cell center.
  - Assert: the cell's own color in every frame (never black, never `surfaceVariant`, never
    transparent); the same node per id for the whole sequence; the selected center within 1 px
    of the strip center at the last frame; zero loader calls for seeded ids; and `navigate`
    never invoked by the automatic scroll.
  - Repeat with: a right swipe; a reversal before settle; the first frame after open
    (`firstVisibleItemIndex` = 30, no sweep); and hide → reveal of the chrome (first frame after
    reveal painted, same offset).
  - Keep the existing gap/sizing tests.

### 16.3 iOS (macOS only)

- `tests/ios/Core/Storage/MediaCacheTests.swift`: `tinyImage` stores a decoded image, and
  `tinyInMemory` hits afterwards. The §14.3 thumbnail fallback makes no network request.
  Login/version isolation.
- `tests/ios/Feature/Viewer/ViewerLoadPlanTests.swift`: `strip` range and clamping.
- `tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift`: `begin(keeping:)` includes the strip
  keys.
- `tests/ios/Feature/Viewer/ViewerFilmstripTests.swift` (new; mirrors `ViewerFilmstrip.swift`):
  a cell with a memory hit renders the image on the first pass (ViewInspector-free: test the
  `RemoteImage` source selection helper as a pure function).
- `tests/ios/UI/App/LaunchTests.swift` (fixture server): open the viewer at a far index. Swipe
  left ×3 and right ×1. Wait > 4 s so the controls hide, then swipe again. After each swipe,
  assert one `.isSelected` `viewerThumbnail.*`, that it is hittable and centered (±1 pt), and
  that no `photo` placeholder symbol is present in `viewerFilmstrip`.

## 17. Evidence plan (t52u)

Output directories stay the same as Part A §7: `/workspace/momento_shots/period_locate/`
(`/workspace` does not exist on this host. Create it if permitted, otherwise record that) and
`/home/zyin/momento_refactor/period_locate/`. Use the same disposable playground, plus **≥ 60
photos with distinct solid colors**, so a blank or wrong cell is obvious, and at least one video
in the middle (a photo↔video swipe). Each recording needs a **before** from `1063878` and an
**after** from the implementation revision. Capture each run twice, once with a warm cache and
once on a **fresh entry from the grid**, where tinies are not cached yet and §14.3 applies.

| File (`before_` / `after_`) | Client | How |
|---|---|---|
| `android_viewer_swipe.mp4` | Android | `./build_android_client.sh shell`, the API 35 `pixel_6` emulator. **Leave the animator and transition scales at 1** for this capture (`capture_android_shots.sh` sets them to 0 for stills. Use a variant or reset them). Open the viewer at index 30. `adb shell screenrecord --bit-rate 12000000` while doing `input swipe` left ×3, right ×2, then a quick left-right reversal, then a tap to hide → tap to reveal |
| `android_viewer_swipe_frames/` | Android | Extract on the host with `ffmpeg -i … -vf "crop=iw:ih*0.2:0:ih*0.8" frames/%04d.png` (the strip band only). This is a file conversion; no Android tool runs on the host. If swiftshader records < 30 fps, say so in `android_viewer_swipe_NOTE.txt`, and rely on the §16.2 frame-sequence test as the per-frame proof |
| `android_viewer_strip_framelog.json` | Android | The §16.2 instrumented test writes the per-frame samples (frame, id, sampled ARGB, mounted node id) to the test output. Copy it from `build/android/` |
| `web_mobile_viewer_nav.webm` + `web_mobile_viewer_nav_frames/` | Web mobile 390 × 844, DPR 3 | Playwright with the cached Chromium. `recordVideo`, plus a CDP `Page.startScreencast` frame dump of the strip region. Navigation: tap ›, the arrow keys, and a strip tap (web has no swipe) |
| `web_desktop_viewer_nav.webm` + `…_frames/` | Web desktop 1440 × 900 | Same steps |
| `web_viewer_strip_framelog.json` | Web | An in-page `requestAnimationFrame` sampler, injected by the script, logs for every strip `img` per frame: `src` present, `complete`, `naturalWidth > 0`, and the cell rect. A `MutationObserver` logs `src` changes. After: zero frames with a missing/incomplete `src` for a cell that was ready before |
| `ios_viewer_swipe.mov` | iOS simulator | macOS only: `xcrun simctl io booted recordVideo`. Includes the "wait 4 s, then swipe" case. **This Linux host cannot build or capture iOS.** Write `ios_NOT_CAPTURED.txt` with the reason and the §12.4 source references |
| `android_viewer_still.png`, `web_mobile_viewer_still.png` | Android, Web | One settled still each, after only: proves the t48u strip look is unchanged |

Pass criteria from the evidence:
- after: in every frame, every visible strip cell shows its own color (no black, gray, spinner,
  transparent, or `photo` symbol);
- the strip moves smoothly by one stride per page change, with no jump;
- the selected cell is centered at rest;
- no strip sweep on open;
- the before recordings should show the flash (they document the bug).

## 18. Must not regress (t52u)

- **t43u** placeholder geometry on the **stage** (`viewerPlaceholder`). Only strip cells lose
  their per-swipe placeholder; a genuine strip miss still shows the existing placeholder.
- **t44u** cache-first preview: the stage shows the cached preview before any thumbnail
  request. Downloads keep their writer. The focused strip cell still never starts a speculative
  unversioned download. The `useScheduledAsset` change must not alter preview tiers, preview
  priorities, or `resolveMediaAsset` semantics for the stage.
- **t47u** upright aspect-fit and the iOS `.safeAreaBar` viewport.
- **t48u/t49u** glass and the panel-less strip: no panel, no border, no dimming; the 20×30 /
  30×44 cells (selected 30×30 / 44×44), the 2-unit gap, the 3/4 radius, the 24-unit edge fade
  only where more items exist, `viewer-filmstrip-gap` 16, `viewer-video-bar-gap` 12; floating
  glass values, video `TINT` backdrop.
- **t50u** square mobile grid tiles: the Android tile branch now draws with `Image` instead of
  Coil. Compare the t50u grid shots before and after (crop and color must be identical). Web
  `MediaTile` keeps its look.
- **Viewer behavior:**
  - zoom/pan (web double-click/drag, Android pinch/`boundedViewerPan`, iOS scroll zoom); the
    strip still never captures gestures outside its own bounds;
  - pager swipe, the arrow keys, ‹ ›, a strip tap, and the Android strip drag-and-settle
    navigation;
  - the video bar and playback;
  - chrome auto-hide timings (Android 3.5 s, iOS 4 s, web timer);
  - trash/remove updates of the list.
- **Caches:** account/namespace isolation; no cross-version reuse; the existing budgets
  (`ObjectUrlCache` 48/160 MiB, Android preview 32 MiB, iOS preview 32 MiB) unchanged. The new
  tiny memory caches are 8 MiB each and are cleared on reset/logout. Cancellation of obsolete
  requests is kept.
- **Accessibility:**
  - "Media thumbnails", "View media N", `aria-current`;
  - Android `selectable(role = Button)` and content descriptions;
  - iOS `viewerFilmstrip`, `viewerThumbnail.<id>`, `.isSelected`;
  - Reduce Motion / animator scale 0 makes the strip glide instant;
  - hidden chrome is not focusable or hittable (unchanged policy).
- **Safe areas:** the strip spans between the horizontal safe insets, with
  `floating-bottom-inset` above the bottom safe area, in portrait, landscape, 3-button and
  gesture navigation, and display cutouts.
- **Part A** (t51u) is independent of Part B. Neither part edits a file the other one changes
  in a way that conflicts. `MomentoFloatingGlass.kt`/`FloatingGlass.swift` are Part A only;
  viewer and loader files are Part B only.

Out of scope for t52u: the web stage spinner while `getBatch` resolves (`Lightbox.tsx:146`);
adding web touch-swipe paging; changing when the chrome hides; strip sizes, look, or count.
