# UI R2.2: First-level nav arrows in the expanded sidebar (design only)

Repo: `~/dev/momento` at `70a748c` (= `origin/main`, includes `4603e8f`). I read source and tests only. I did not edit source, build, run tests, commit, or push.

## 0. Skill files opened

- `/home/zyin/dev/skills/general-coding/SKILL.md`
- `/home/zyin/dev/skills/project-structure/SKILL.md`
- `/home/zyin/dev/skills/apple-design/SKILL.md`
- `/home/zyin/dev/skills/write-swift/SKILL.md`
- `/home/zyin/dev/skills/add-modify-codebase/references/client-navigation.md` — all four skills link to this contract for navigation work. I opened this one reference file only. I did **not** open `add-modify-codebase/SKILL.md`.

I used the canonical `~/dev/skills` copies (AGENTS.md rule). The `~/.reviewer/skills/<name>/SKILL.md` copies exist for all four skills; I checked that they exist but did not open them. I loaded no other skills.

How each skill applies:
- **general-coding:** new parameters get no default values; every caller passes them explicitly. Extract one shared arrow element per platform instead of copying glyph code into each row type. Remove the now-unused `ExpandLess`/`ExpandMore` (Android) and `chevron.up` (iOS) usage completely.
- **project-structure:** no new files are needed in source. Tests stay in the existing mirrored files (§6).
- **apple-design:** familiarity and consistency ("things that look the same must behave the same"): same glyph, same slot, same column on every row. Grouping and mapping: the toggle arrow sits next to the row it controls. Target size ≥ 44. Reduced motion: keep the existing `motion-reduce:transition-none` on web; add no new motion on mobile.
- **write-swift:** keep `NavigationDrawer` a value-type `View` on the main actor. Model the arrow direction as a small `enum`. No concurrency, no new state types, no new `@State`.
- **client-navigation contract:** a row tap changes only the selected destination; visited pages stay mounted; an arrow tap starts no navigation and no request.

---

## 1. Current behavior at HEAD

### 1.1 Web — `src/frontend/components/layout/Sidebar.tsx`

First-level items: Timeline (group), Albums, Map, Places, Faces, Utility (group), Trash, and Admin (group, admins only, bottom-anchored).

| Item | Arrow today | Click on label/row | Click on arrow |
|---|---|---|---|
| Timeline, Utility, Admin | Yes. Separate `<button>` (`:217-236`), `ChevronRight` `h-4 w-4`, rotates 90° (points down) when expanded. Pane size `mr-1 h-11 w-11`; rail size `h-11 w-8`. `aria-label="Expand X"/"Collapse X"`, `aria-expanded`. | `NavLink` navigates (`/timeline`, `/utility`→`/utility/deduplicate`, `/admin`→`/admin/import`). Never toggles. | Toggles `expandedOverride` only. Never navigates. |
| Albums, Map, Places, Faces, Trash | **None.** | `NavLink` navigates. | — |

- Default open state: `isExpanded = hasChildren && (expandedOverride ?? isFocused)` (`:194`). A group is open when the route is inside it, until the user clicks its arrow; then the override wins for the component's lifetime (in-memory, not stored).
- Admin children render **above** the Admin row (`childPlacement="before"`, `:368`). Timeline and Utility children render below.
- The web already has exactly the requested right/down semantics on groups, and the arrow is already the only toggle. **The only web gap is the missing right arrow on leaf items.**
- Phone web: `Layout.tsx:41` passes `isCollapsed={isMobileOpen ? false : isSidebarCollapsed}`, so the mobile sheet renders the same expanded rows and gets the change automatically.
- Footer: account avatar link (Settings), Logout, version, rail toggle. These are not first-level nav items.

### 1.2 Android — `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`

`NavigationDestinations` (`:777-908`) serves the permanent pane (`collapsed=false`), the collapsed rail (`collapsed=true`), and the phone `ModalNavigationDrawer` (always `collapsed=false`).

| Item | Arrow today (pane / phone drawer) | Row tap (pane) | Arrow tap |
|---|---|---|---|
| Timeline (`:841-854`) | `IconButton` in `NavigationDrawerItem` badge (`:924-931`). Glyph `ExpandMore` (folded) / `ExpandLess` (expanded), i.e. **down/up**, not right/down. | If already on `TIMELINE`: **toggles**. Otherwise `select(TIMELINE)`. | Toggles `timelineExpanded`. |
| Utility (`:859-871`) | Same badge. | **Toggles only; never navigates** (`:866`). | Toggles. |
| Admin (`:875-893`) | Same badge. | If on an admin page: **toggles**. Otherwise sets expanded and `select(ADMIN_IMPORT)`. | Toggles. |
| Albums, Map, Places, Faces (`:856-858`), Trash (`:872-874`) | **None** (`DrawerDestinationItem` passes no badge). | `select(item)`. | — |
| Footer Settings (`:897`) | None. | `select(SETTINGS)`. | — |
| Children (Photos… / Deduplicate / Import…) | None. Indented 20dp. | `select(item)`. | — |

- Defaults: `timelineExpanded = true`, `utilityExpanded = false`, `adminExpanded = false` (`rememberSaveable`, `:786-788`), shared by pane, rail, and phone drawer.
- Collapsed rail: `DrawerItem` ignores `badge` when collapsed (`:962-969`), so the rail shows no arrows. A rail group tap expands the rail (`:846-850`, `:865-867`, `:881-884`). That rail behavior is owned by the R2.1 submenu design and is out of scope here.

### 1.3 iOS — `src/ios/App/NavigationDrawer.swift`

| Item | Arrow today (pane / phone drawer) | Row tap (pane) | Arrow tap |
|---|---|---|---|
| Timeline (`:21-24`) | Separate `Button`, `chevron.down` (folded) / `chevron.up` (expanded), frame 44×48 (`:84-88`). | On `.timeline`: **toggles**. Otherwise `select(.timeline)`. | Toggles. |
| Utility (`:30-31`) | Same. | **Toggles only; never navigates.** | Toggles. |
| Admin (`:36-40`) | Same. | On an admin page: **toggles**. Otherwise expands and `select(.imports)`. | Toggles. |
| Albums, Map, Places, Faces (`:28`), Trash (`:34`) | **None** (`row()`). | `select(destination)`. | — |
| Footer Settings (`:47`) | None. | `select(.settings)`. | — |

- Defaults: `@SceneStorage` `drawerTimelineExpanded = true`, `drawerUtilityExpanded = false`, `drawerAdminExpanded = false` (`:5-7`).
- Collapsed rail: chevron hidden (`:84`); group tap expands the rail (`:75-79`). Out of scope (R2.1).

### 1.4 Summary of gaps

1. Leaf first-level items have no arrow on any platform.
2. Mobile group arrows use down/up instead of right/down.
3. Mobile group rows toggle in some states (Timeline/Admin when already inside; Utility always). Web rows always navigate. This is the inconsistency the brief asks to remove.

---

## 2. Design decisions

**A1. Scope.** Applies wherever first-level rows render with labels: web expanded sidebar and web phone sheet; Android permanent pane and phone modal drawer; iOS pane and phone drawer. These all already share one render path per platform with `collapsed == false`, so matching the phone drawers costs nothing extra and is recommended. The collapsed icon rail is unchanged by this design (see A8).

**A2. Which rows are "first level".** The rows in the main nav list: Timeline, Albums, Map, Places, Faces, Utility, Trash, Admin (admin only). Capability filtering stays as is. **Not** first level, so no arrow: submenu children (Photos, Videos, Screenshots, Documents, Deduplicate, Import, Metadata, AI, User Management), the footer Settings row on mobile, the web account/avatar link, Logout, and the "Collapse/Expand navigation" toggle. Web has no Settings row in the nav list; omitting the arrow on mobile footer Settings keeps parity. *Open question for the user:* if they consider mobile footer Settings "first level", add a right arrow there as a leaf (same rule as Trash); no other change.

**A3. Arrow state machine.**

| Row kind | Arrow | Changes? | Row tap | Arrow tap |
|---|---|---|---|---|
| Leaf (no submenu) | **Right**, always | Never. No down state exists for leaves. | Navigate | Same as row tap: navigate. The arrow is decorative inside the row's hit target. Not a separate button, not focusable, not in the accessibility tree. No "Expand/Collapse" name. |
| Group (has submenu) | **Right** when folded, **Down** when expanded | Only via its own arrow | Navigate (A4). Never toggles. | Toggle expanded only. Never navigates. Separate button with `"Expand X"` / `"Collapse X"` name and expanded state. |

No fake submenus: a leaf has no expanded state in any model.

**A4. Group row tap = navigate, on all three platforms (web unchanged).**

| Group | Web (unchanged) | Android/iOS pane + phone drawer (new) |
|---|---|---|
| Timeline | `/timeline` | `select(TIMELINE)` / `select(.timeline)`. If the current destination is not a Timeline page, also set `timelineExpanded = true`. Re-tapping while on Timeline does nothing extra (no toggle). |
| Utility | `/utility` → `/utility/deduplicate` | `select(DEDUPLICATE)` / `select(.duplicates)`. Set `utilityExpanded = true` if entering from outside Utility. |
| Admin | `/admin` → `/admin/import` | `select(ADMIN_IMPORT)` / `select(.imports)`. Set `adminExpanded = true` if entering from outside Admin (current behavior for the outside case). Re-tapping on an admin page does nothing extra. |

The "set expanded when entering" rule mirrors the web's route-focus default (entering a group reveals its children) and matches R2.1 D2/D3 for the rail. It never collapses a group. The arrow is the only way to fold.

**A5. Glyph.**
- Web: keep `lucide-react` `ChevronRight`, `h-4 w-4`, default stroke, `text-muted-foreground`; down = existing `rotate-90` with `transition-transform duration-200 motion-reduce:transition-none`. Leaves use the same component with no rotation.
- Android: `Icons.AutoMirrored.Filled.KeyboardArrowRight` (right, mirrors in RTL; already imported at `:39`) and `Icons.Filled.KeyboardArrowDown` (down). 24dp, `tint` = panel content color (same as row icon). Swap glyphs; no new animation (`AnimatedVisibility` of the children already gives motion).
- iOS: `Image(systemName: "chevron.forward")` (right, mirrors in RTL) and `"chevron.down"` (down). Default image scale, `.foregroundStyle(.secondary)`. Swap symbols; no new animation.
- Do not use down/up anywhere for this control. Remove `ExpandMore`/`ExpandLess` imports and the `chevron.up` usage.

**A6. Placement and hit target.** One trailing arrow column, vertically aligned on every first-level row.
- Web: group arrow stays a sibling `<button>` `mr-1 h-11 w-11` (44×44); glyph center is 4 + 22 = **26px** from the row's right edge. Leaf arrow goes **inside** the `NavLink` as the last child: `<span aria-hidden="true" className="ml-auto flex h-5 w-6 shrink-0 items-center justify-center">`. The link has `px-3.5` (14px) right padding, so glyph center = 14 + 12 = **26px**. Columns align. Whole leaf row (including arrow) is the link's hit target.
- Android: group arrow stays the `IconButton` (48dp) in the `NavigationDrawerItem` badge slot. Leaf arrow goes in the same badge slot as a non-clickable `Box(Modifier.size(48.dp), contentAlignment = Center) { Icon(..., contentDescription = null) }`, so it aligns with the group `IconButton` and taps fall through to the item's `onClick` (navigate).
- iOS: group arrow stays a separate `Button` with frame 44×48. Leaf arrow goes inside the row's `label(...)` after the `Spacer`, as `Image(systemName: "chevron.forward").frame(width: 44, height: 48).accessibilityHidden(true)`, with the label's trailing padding set to 0 for that case so the glyph center (22pt from the edge) matches the group button column. The whole leaf `Button` remains the hit target.
- Selected background: web leaf highlight covers the arrow; web group highlight stops before the arrow button (existing). Android/iOS highlight covers both (existing). Accept; do not restyle in this change.

**A7. Default open/closed state — unchanged.**
- Web: open when the route is inside the group; the arrow sets an in-memory override (unchanged, `Sidebar.test.tsx:149-176` proves it survives rail collapse).
- Android/iOS: Timeline open (down) by default, Utility and Admin folded (right), persisted by `rememberSaveable` / `@SceneStorage` under the existing keys. No key, type, or default changes.

**A8. Coexistence with the collapsed icon rail (R2.1).**
- Web collapsed rail: leaf items get **no** arrow (the leaf arrow renders only when `!isCollapsed`). Group items keep the existing `h-11 w-8` arrow button in the rail, which already uses the right/down `ChevronRight` glyph. No rail change.
- Android/iOS collapsed rail at HEAD: no arrows at all. This design does not add any. R2.1 D4 proposes a rail chevron on groups using `ExpandMore/ExpandLess` and `chevron.down/up`. **Amend R2.1 D4 to use this design's right/down glyphs** (call the same shared arrow helper from §3) so the rail, pane, and web agree. Rail leaves never get an arrow (no room in the 56–64 column, and the rail uses child icons instead).
- Only the `collapsed == false` branches of the group `open` lambdas change here. The `collapsed == true` branches stay as they are until R2.1 lands. If R2.1 lands first, keep its rail branch and apply A4 only to the non-collapsed branch.

**A9. Admin placement oddity (web).** Web Admin children render above the Admin row while the arrow points down when expanded. The user's rule says expanded = down, so keep down. Flag only; no change without a user decision.

**A10. Accessibility.**
- Leaf arrow: hidden from assistive tech on all platforms; the row's name stays the destination label (existing tests use `getByRole('link', { name: 'Albums' })`, `nav.Albums`, `contentDescription`/text "Albums").
- Group arrow: names stay `"Expand X"` / `"Collapse X"` on every platform (existing tests and helpers in `LaunchTests.swift`, `PhysicalBrowsingTests.swift`, `Sidebar.test.tsx` keep working). Web keeps `aria-expanded`. iOS adds `.accessibilityValue(expanded ? "Expanded" : "Collapsed")` only if Codex finds it needed; not required.

---

## 3. Implementation for Codex

### 3.1 Web — `src/frontend/components/layout/Sidebar.tsx` (do this first)
1. Add a shared arrow element:
   ```tsx
   type NavArrowDirection = 'right' | 'down'
   function NavArrow({ direction }: { direction: NavArrowDirection }) {
     return (
       <ChevronRight
         aria-hidden="true"
         data-nav-arrow={direction}
         className={cn(
           'h-4 w-4 transition-transform duration-200 motion-reduce:transition-none',
           direction === 'down' && 'rotate-90'
         )}
       />
     )
   }
   ```
   `data-nav-arrow` is the test hook (the rendered direction), not a style hook.
2. Group button (`:228-234`): replace the inline `ChevronRight` with `<NavArrow direction={isExpanded ? 'down' : 'right'} />`. Button, sizes, labels, `aria-expanded`, and `onClick` unchanged.
3. `PrimaryNavLink`: add an explicit required prop `showLeafArrow: boolean` (no default). Inside the link, after the label span: `{showLeafArrow && <span aria-hidden="true" className="ml-auto flex h-5 w-6 shrink-0 items-center justify-center"><NavArrow direction="right" /></span>}`.
4. `NavSection` passes `showLeafArrow={!hasChildren && !isCollapsed}`. That is the only caller.
5. Do not change `ChildNavLinks`, the footer, `Layout.tsx`, routes, or the collapsed rail.

### 3.2 Android — `MomentoApplication.kt`
1. Add `private enum class NavArrowDirection { RIGHT, DOWN }` and one helper:
   ```kotlin
   @Composable
   private fun NavArrowIcon(direction: NavArrowDirection, title: String) {
       Icon(
           if (direction == NavArrowDirection.DOWN) Icons.Filled.KeyboardArrowDown
           else Icons.AutoMirrored.Filled.KeyboardArrowRight,
           contentDescription = null,
           modifier = Modifier.testTag("nav-arrow-$title-${direction.name.lowercase()}"),
       )
   }
   ```
2. `DrawerGroup` (`:924-931`): badge = `IconButton(onClick = toggle, Modifier.semantics { contentDescription = if (expanded) "Collapse $title" else "Expand $title" }) { NavArrowIcon(if (expanded) DOWN else RIGHT, title) }`. Keep the same accessible names (move the description from the `Icon` to the button or keep it on the `Icon` — either way the node with `"Expand $title"` must stay clickable). Remove `ExpandLess`/`ExpandMore` imports; add `Icons.Filled.KeyboardArrowDown` import.
3. `DrawerDestinationItem` (`:942-950`): add a required `leafArrow: Boolean` parameter. When true and not collapsed, pass `badge = { Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { NavArrowIcon(NavArrowDirection.RIGHT, item.label) } }`. Callers: collection items (`:857`) → `true`; Trash (`:873`) → `true`; `DrawerGroup` children (`:935`) → `false`; footer Settings (`:897`) → `false` (A2).
4. `DrawerItem` (`:953-961`): remove the `badge` default value; pass `badge` explicitly at every caller (`null` for the footer rail toggle at `:899-903`). The collapsed branch keeps ignoring `badge`.
5. Group `open` lambdas, **non-collapsed branch only** (A4):
   - Timeline (`:850-851`): `if (!destination.isTimelinePage()) timelineExpanded = true; select(Destination.TIMELINE)`. Remove the toggle.
   - Utility (`:866`): `if (destination !in visibleUtilityDestinations) utilityExpanded = true; select(Destination.DEDUPLICATE)`. Keep the `collapsed` branch (`toggleRail`) as is.
   - Admin (`:885-889`): `if (!destination.isAdminPage()) adminExpanded = true; select(Destination.ADMIN_IMPORT)`. Remove the toggle.
6. No changes to `rememberSaveable` defaults, `active` formulas, `AnimatedVisibility`, rail width, or `toggleRail`.

### 3.3 iOS — `src/ios/App/NavigationDrawer.swift`
1. Add `enum NavArrowDirection { case right, down; var systemImage: String { switch self { case .right: "chevron.forward"; case .down: "chevron.down" } } }` (file-private; value type; `switch` expression).
2. `group(...)` chevron button (`:85-87`): `Image(systemName: (expanded.wrappedValue ? NavArrowDirection.down : .right).systemImage).frame(width: 44, height: 48)`. Keep `accessibilityLabel("Expand/Collapse \(title)")`. Add `.accessibilityIdentifier("nav.arrow.\(title)")`.
3. `label(_:icon:)` → `label(_:icon:leafArrow:)` with a required `leafArrow: Bool`. When `leafArrow && !collapsed`, append after the `Spacer` `Image(systemName: NavArrowDirection.right.systemImage).foregroundStyle(.secondary).frame(width: 44, height: 48).accessibilityHidden(true)` and use trailing padding 0 (leading stays 16). Callers: `group` label → `false`; rail toggle label (`:51`) → `false`.
4. `row(_:indented:)` → `row(_:indented:leafArrow:)`, all explicit (remove the `indented` default too, per general-coding): Albums/Map/Places/Faces (`:28`) and Trash (`:34`) → `leafArrow: true`; children (`:26`, `:32`, `:41`) → `false`; footer Settings (`:47`) → `false`.
5. Group row actions, non-collapsed branch only (A4):
   - Timeline (`:23`): `if !selected.timeline { timelineExpanded = true }; select(.timeline)`.
   - Utility (`:31`): `if selected != .duplicates { utilityExpanded = true }; select(.duplicates)`.
   - Admin (`:38-39`): `if !selected.admin { adminExpanded = true }; select(.imports)`.
   - Keep the `if collapsed { … toggleRail?() }` branch in `group` (`:76-78`) unchanged (R2.1 owns it).
6. No `@SceneStorage` key/default changes. No concurrency, no new `@State`.

### 3.4 Docs
No architecture doc covers sidebar visuals. Do not add one. If `docs/development.md` lists UI screenshot steps, no change needed.

---

## 4. Tests (mirrored, existing files)

Required contract on every platform: **a no-submenu item never shows a down arrow and never toggles; tapping it (or its arrow) navigates.** A group arrow toggles right↔down and never navigates; a group row navigates and never folds.

### 4.1 Web — `tests/frontend/components/layout/Sidebar.test.tsx`
Add a location probe (`<Routes><Route path="*" element={<><Sidebar …/><LocationProbe/></>} /></Routes>` where `LocationProbe` renders `useLocation().pathname` in a `data-testid="location"` element).

New test "every first-level item shows an arrow; only submenu items toggle" (admin user, expanded, start at `/albums`):
1. For each of Albums, Map, Places, Faces, Trash: `link = getByRole('link', { name })`; `link.querySelector('[data-nav-arrow]')` has `data-nav-arrow="right"`; `link.querySelector('[data-nav-arrow="down"]')` is null; `queryByRole('button', { name: \`Expand ${name}\` })` and `Collapse ${name}` are null.
2. Click the leaf arrow element (`user.click(arrow)`) for Map: location becomes `/map`; the Map arrow is still `right`; no `[data-nav-arrow="down"]` appears inside any leaf link; the set of `aria-expanded` buttons is unchanged.
3. For Timeline, Utility, Admin: `getByRole('button', { name: 'Expand X' })` contains `[data-nav-arrow="right"]`, `aria-expanded="false"`.
4. Click "Expand Timeline": button becomes "Collapse Timeline" with `data-nav-arrow="down"`, Photos link visible, location still `/map` (arrow does not navigate). Click again: back to `right`, Photos gone.
5. Click the Timeline link: location `/timeline`; arrow is `down` (route focus) and Timeline did not fold.

Extend the existing collapsed test (`:62-90`): in the rail, no leaf link contains `[data-nav-arrow]`. Group buttons still exist (unchanged rail behavior).

`tests/frontend/components/layout/Layout.test.tsx`: no change required; optionally assert the mobile sheet (`isMobileOpen`) shows the Albums right arrow.

### 4.2 Android — `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
Use `useUnmergedTree = true` for `nav-arrow-*` tags (the drawer item merges descendants).
1. In the expanded pane (after `expand.performClick()`), for each visible leaf (Albums, Map, Places, Faces, Trash): tag `nav-arrow-<label>-right` exists; `nav-arrow-<label>-down` does not; no node with content description `Expand <label>` / `Collapse <label>`.
2. Click the Albums row at its arrow (`onNodeWithTag("nav-arrow-Albums-right", useUnmergedTree = true).performClick()`): the Albums page is shown (selected state on the Albums item via `isSelected()`), the arrow is still `-right`, and no `-down` tag exists for any leaf.
3. Groups: `nav-arrow-Utility-right` exists; click "Expand Utility" → `nav-arrow-Utility-down` and "Deduplicate" visible, current destination unchanged (Albums still selected); click "Collapse Utility" → `-right`, Deduplicate gone.
4. Click the Utility row text: Deduplicate destination selected, Utility arrow `-down`; click it again: still `-down` (row never folds).
5. Phone drawer screenshot path (`phone-drawer`): assert `nav-arrow-Albums-right` exists there too.
6. Leave the rail assertions at `:161-164` to R2.1. If R2.1 has not landed, they still pass because the collapsed branch is unchanged.
Run via `./build_android_client.sh instrumented-test` only.

### 4.3 iOS — `tests/ios/UI/App/LaunchTests.swift`
XCUITest flattens images inside a `Button`, so a leaf arrow is not queryable. Assert behavior:
1. For Albums, Map, Places, Faces, Trash: `app.buttons["Expand \(name)"]` and `["Collapse \(name)"]` do not exist; tapping `nav.<name>` navigates (existing page assertions) and still no Expand/Collapse button appears for it.
2. Group: `nav.arrow.Utility` exists with label "Expand Utility"; tap → label "Collapse Utility", `nav.Deduplicate` exists, current page unchanged; tap again → folded.
3. Tap `nav.Utility` (row): Deduplicate page opens; `Collapse Utility` exists (expanded on entry); tap `nav.Utility` again → still `Collapse Utility` (no toggle).
4. Attach drawer screenshots (existing `XCTAttachment` pattern) for visual confirmation of right arrows on leaves.
Update helpers that relied on a row tap toggling: `PhysicalBrowsingTests.swift:21-25,79` and `LaunchTests.swift:97-126,203-204` already use the arrow buttons, so they keep working; verify any `navigate(app, to: "Timeline")` call does not assume the old toggle.
iOS needs macOS/Xcode; it cannot be built or run on this Linux host. Report as unverified.

---

## 5. File list

- `src/frontend/components/layout/Sidebar.tsx`
- `tests/frontend/components/layout/Sidebar.test.tsx` (+ optional `Layout.test.tsx`)
- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
- `src/ios/App/NavigationDrawer.swift`
- `tests/ios/UI/App/LaunchTests.swift` (check `tests/ios/UI/App/PhysicalBrowsingTests.swift`)
- `~/momento_notes/ui-r2/submenu/design.md` — amend D4 glyphs to right/down (notes only, not source).

## 6. Screenshot plan

Each platform, expanded pane, with: every first-level item showing an arrow; **Timeline open (down)**; **Utility closed (right)**; leaves (Albums, Map, Places, Faces, Trash) right; Admin visible for an admin user.

1. `pane-default`: start on Albums. Timeline down (mobile default; on web click "Expand Timeline" first), Utility right, leaves right.
2. `pane-utility-open`: tap Utility's arrow → Utility down, children visible, page unchanged.
3. `pane-leaf-after-tap`: tap the Map arrow → Map page shown, Map arrow still right.
4. `rail-unchanged`: collapsed rail, no leaf arrows (web groups keep their existing small arrow button).
5. Phone drawer/sheet: same as 1.

- Web: `pnpm --filter frontend dev` against the playground backend (`./run_playground.sh`), 1440×900 and 390×844. Playwright is not a repo dependency; if Codex uses it, run it from `build/tmp/` with `TMPDIR`/`TEMP`/`TMP` set there and do not add it to `package.json`. Store images under `build/tmp/screens/` and copy finals to `~/momento_notes/ui-r2/arrows/screens/`. Do not modify `playground/` media.
- Android: `AdaptiveNavigationInstrumentedTest.saveScreenshot` (`landscape-pane`, `phone-drawer`) via `./build_android_client.sh instrumented-test`; add `landscape-pane-utility-open`.
- iOS: `XCTAttachment` screenshots in `LaunchTests`; macOS only.

## 7. Open questions for the user

1. Mobile footer Settings: no arrow (A2, matches web). Confirm.
2. Web Admin children render above the Admin row while the arrow points down (A9). Keep.
3. Mobile group row no longer folds when re-tapped (A4); the arrow is the only fold control. This matches web and the brief's "prefer one consistent behavior".
