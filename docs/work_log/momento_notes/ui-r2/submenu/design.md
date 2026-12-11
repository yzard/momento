# UI R2.1: Timeline submenu in the collapsed rail (design only)

Repo: `~/dev/momento` at `70a748c` (HEAD, includes `4603e8f`). I read source only. I did not edit, build, or commit anything.

## 0. Skill files opened

- `/home/zyin/dev/skills/general-coding/SKILL.md`
- `/home/zyin/dev/skills/project-structure/SKILL.md`
- `/home/zyin/dev/skills/apple-design/SKILL.md`
- `/home/zyin/dev/skills/write-swift/SKILL.md`
- `/home/zyin/dev/skills/add-modify-codebase/references/client-navigation.md`. Each of the four skills links to this contract for navigation designs. I read this one reference file only. I did not load the `add-modify-codebase` SKILL.md.

I used the canonical `~/dev/skills` copies, as AGENTS.md says. `~/.reviewer/skills/<name>/SKILL.md` exists for all four skills. I did not open those copies.

How each skill applies:
- **general-coding:** add explicit parameters with no defaults, and update every caller. Extract shared behavior instead of copying it.
- **project-structure:** keep tests in the existing mirrored test files. See §5.4.
- **apple-design:** wayfinding, spatial consistency, restraint, and target size. See §4.4.
- **write-swift:** keep the drawer a value-type `View` on the main actor. Do not add concurrency or new state types.
- **client-navigation contract:** a rail tap changes only the selected destination. Visited pages stay mounted. A rail tap starts no reload.

---

## 1. Web spec (the source of truth)

Files: `src/frontend/components/layout/Sidebar.tsx`, `src/frontend/components/layout/Layout.tsx`, `src/frontend/App.tsx`, `tests/frontend/components/layout/Sidebar.test.tsx`.

### 1.1 Timeline submenu items
`Sidebar.tsx:38-49`. Children of `/timeline` (Camera icon), in this order:

| Route | Label (title) | Lucide icon |
|---|---|---|
| `/timeline/photos` | Photos | Image |
| `/timeline/videos` | Videos | Video |
| `/timeline/screenshots` | **Screenshot** (singular) | ScanSearch |
| `/timeline/documents` | **Document** (singular) | ScanText |

The web does not filter these by server capability. Mobile filters Screenshots and Documents by capability. Keep the mobile filter. The mobile labels are plural ("Screenshots", "Documents"). That label difference already existed and is out of scope.

### 1.2 When the children show in the collapsed rail
`NavSection`, `Sidebar.tsx:189-241`:
```ts
const isFocused = pathname === item.to || pathname.startsWith(`${item.to}/`)
const isExpanded = hasChildren && (expandedOverride ?? isFocused)
```
- The parent and the children use the same rule in the collapsed rail and in the expanded pane. `ChildNavLinks` (`:146`) returns null only when `!expanded`. It never checks `isCollapsed`.
- **Default:** the children show only when the current route is in the group (`/timeline` or `/timeline/*`). On another top-level route, such as `/albums`, they are hidden.
- **Override:** the chevron button stays visible in the collapsed rail (`:217-236`, size `h-11 w-8`). Clicking it sets `expandedOverride`. After that, the override wins over route focus until the component remounts. It is in-memory React state and is not stored in localStorage. The state survives a collapse or expand of the rail. The test `Sidebar.test.tsx:149-176` proves this: it expands Timeline in the pane, collapses the rail, and "Collapse Timeline" is still present.
- Placement: for Timeline and Utility, the children render **below** the parent (`childPlacement="after"`). For Admin, the children render **above** the Admin row (`"before"`, `:364-371`), because Admin is anchored to the bottom of the nav.

### 1.3 Sizes (collapsed)
- Rail: `md:w-20` = 80px (`:386`). Nav padding `px-2` (`:350`), so the content column is 64px.
- Parent link: `px-1 py-3`, icon `h-5 w-5` (20px), `strokeWidth 1.75` (`:104-122`). The row is about 44px tall. The link is `flex-1`, so the 32px chevron next to it leaves about 32px of width.
- Chevron button: `h-11 w-8` (44×32px), glyph `h-4 w-4` (`:225-231`).
- Child link: `justify-center p-2`, icon `h-4 w-4` (16px), default stroke width (`:165, :176`). The row is 32px tall and uses the full 64px width. Children have no indent when collapsed (`ml-4` applies only when expanded, `:153`).
- Child stack: `space-y-0.5` (2px gap). The stack has `mt-1` (4px) under the parent, or `mb-1` above Admin.
- **Ratio:** child icon to parent icon is 16/20 = 0.8. Child row to parent row is about 32/44.

### 1.4 Active highlighting
Both levels are `NavLink` without `end`. A parent is active for its own route and for every child route. On `/timeline` only the Timeline icon is highlighted. On `/timeline/photos` **both** Timeline and Photos are highlighted with the same `bg-[hsl(var(--foreground)/var(--glass-pressed-alpha))]` and `text-foreground`. Inactive items use `text-muted-foreground`.

### 1.5 Labels
- Parent, collapsed: `aria-label={label}` and `title={label}` (`:99-100`). Expanded: neither attribute.
- Child: `title={label}` only (`:161`). When collapsed, the accessible name comes from the title. The child icon has no `aria-hidden`.
- Chevron: `aria-label="Expand Timeline"` or `"Collapse Timeline"` and `aria-expanded` (`:220-221`).

### 1.6 Click behavior
- A child is a plain `NavLink`. It navigates directly to the child route and keeps `location.search` for Timeline links (`:195, :159`). `onNavigate` only closes the *mobile* sheet (`Layout.tsx:44`). `isCollapsed` does not change. Nothing expands.
- The parent icon navigates to the parent route and does not toggle the children. `/utility` redirects to `/utility/deduplicate` (`App.tsx:126`). `/admin` redirects to `/admin/import` (`App.tsx:137`).
- The chevron only toggles the children. It does not navigate and does not change rail width.

### 1.7 Expanded pane
Same logic, with labels and `ml-4` indent. In the pane, the parent stays highlighted on child routes. This request does not change the pane.

### 1.8 Other groups
Utility (one child, Deduplicate, ScanSearch) and Admin (Import, Metadata, AI, User Management; admin only) use the same `NavSection` code. They show child icons in the collapsed rail by the same rules. **Recommendation: on mobile, apply the rail submenu to all three groups (Timeline, Utility, Admin), as the web does.**

### 1.9 Web bugs
None found. I recommend no web change.

---

## 2. Current mobile collapsed-rail behavior (HEAD)

### Android: `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `:637-640`: `collapsed = permanent && settings.navigationRailCollapsed`. `toggleRail` is non-null only when `permanent`. The phone modal drawer always gets `collapsed=false` and `toggleRail=null`.
- `:706`: `PermanentDrawerSheet` width is 80dp collapsed and 280dp expanded.
- `:786-788`: `timelineExpanded` (default true), `utilityExpanded` (false), `adminExpanded` (false), all `rememberSaveable`. One set of flags serves the pane, the rail, and the phone drawer.
- `:839`: `LazyColumn` with `contentPadding horizontal = 12.dp`, so the rail content column is 56dp.
- `:843`: Timeline is active when `destination == TIMELINE || ((collapsed || !timelineExpanded) && destination.isTimelinePage())`. Collapsed, the parent is highlighted on every Timeline page, as on the web.
- **`:846-850`: tapping Timeline in the collapsed rail sets `timelineExpanded = true` and calls `toggleRail()`. The rail expands into the 280dp pane and nothing navigates.** This is the behavior to replace.
- `:865-867`: tapping Utility in the collapsed rail sets `utilityExpanded = true` and calls `toggleRail()`.
- `:881-884`: tapping Admin in the collapsed rail sets `adminExpanded = true` and calls `toggleRail()`.
- `:924-931`: `DrawerGroup` passes the chevron as `badge`. `DrawerItem` ignores `badge` when collapsed (`:962-969`), so the rail has no chevron.
- `:932`: `if (!collapsed) AnimatedVisibility(...)` means the children never render in the rail.
- `:962-969`: a collapsed `DrawerItem` is a `Box`, `fillMaxWidth`, 48dp tall, `selectable(role = Tab)`, with an `Icon(contentDescription = title)` at the default size of 24dp.
- `:896-904`: footer: Settings, then the rail toggle (R2). There is no Sign out item.
- Test: `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt:162-164` asserts the old behavior. It taps Timeline in the rail, then expects the text "Photos" in the pane.

### iOS: `src/ios/App/NavigationDrawer.swift`
- `:5-7`: `@SceneStorage("drawerTimelineExpanded") = true`, `"drawerUtilityExpanded" = false`, `"drawerAdminExpanded" = false`.
- `:21-27`: Timeline group. The children render only when `!collapsed && timelineExpanded`.
- `:29-33`: Utility, and `:35-42`: Admin, use the same `!collapsed` gate.
- **`:75-79`: tapping any group header in the collapsed rail sets its expanded flag to true and calls `toggleRail?()`. The rail expands into the pane.**
- `:84-88`: the chevron renders only when `!collapsed`.
- `:94-101`: `label()` uses a 24pt-wide `Image` and a 48pt minimum height. Collapsed, it has no horizontal padding.
- `:43`: `.padding(.horizontal, 12)`. Rail width 80 (`MainShell.swift:77`), so the content column is 56pt.
- `MainShell.swift:67`: `@AppStorage("navigation.railCollapsed")`. `:105-109` passes `collapsed: permanent && railCollapsed`, and `toggleRail` only when `permanent`.

---

## 3. Design decisions

**D1. Scope.** The change applies only when `collapsed == true`. That state exists only in the permanent wide layout. The phone modal drawer always has `collapsed=false`, so it does not change. The expanded pane does not change. Persistence keys do not change: Android `navigationRailCollapsed`, iOS `navigation.railCollapsed`, and `drawer{Timeline,Utility,Admin}Expanded` stay as they are, with the same types and defaults.

**D2. Child visibility in the rail = the existing per-group expanded flag.** This is the one documented divergence from the web. The web derives the default from route focus and adds a component-lifetime override. The mobile flags are shared with the unchanged phone drawer and pane, and they are already persisted under fixed keys. Replacing them with `override ?: focused` would change the phone drawer, the pane, and the SceneStorage types. The flags already give the web's two visible effects:
- When the app opens on Timeline, the Timeline children are visible, because the default is true.
- The rail chevron toggles the flag, as the web override does, and the state survives rail collapse and expand, as in `Sidebar.test.tsx:149-176`.

To get the web's "entering a group reveals its children" behavior, a rail header tap that moves from **outside** the group to inside it also sets that group's flag to true. This is the same thing the pane does today for Admin (`MomentoApplication.kt:887`, `NavigationDrawer.swift:39`). The rest of the difference stays: on Albums, Timeline children remain visible if the user left Timeline expanded.

**D3. Rail header tap navigates and the rail stays collapsed (web §1.6):**
| Group | Rail header tap |
|---|---|
| Timeline | `select(TIMELINE)`. If not already on a Timeline page, also set `timelineExpanded = true`. |
| Utility | `select(DEDUPLICATE)`. This matches the web `/utility` → `/utility/deduplicate` redirect. Set `utilityExpanded = true` if entering. |
| Admin | `select(ADMIN_IMPORT)`. This matches `/admin` → `/admin/import`. Set `adminExpanded = true` if entering. |
The rail header never calls `toggleRail`. The bottom toggle is the only control that expands the rail.

**D4. Rail chevron.** Show it in the rail next to the group icon, as the web does. It toggles only the group flag. Accessible name: "Expand Timeline" or "Collapse Timeline" (the same strings as the pane, so the existing tests and helpers still work). Keep each platform's existing glyph: Android `ExpandMore`/`ExpandLess`, iOS `chevron.down`/`chevron.up`. Layout: in the rail only, reduce horizontal list padding from 12 to **8**. This gives the web's 64-unit column. Split the header row into a **32 × 48** icon target and a **32 × 48** chevron target. The web uses 32×44 for each.

**D5. Child rail item.** Full column width, centered icon, no label, no indent.
- Android: icon **18dp**. The parent is 24dp. 0.75 is the standard small Material icon size, closest to the web's 0.8. Row height **36dp**. Vertical gap 2dp. 4dp under the parent.
- iOS: `Image(systemName:)` with `.imageScale(.small)`. The parent uses the default scale. Row `minHeight: 36`. Same spacing as Android.
- Same selected background and shape as the parent rail item. Selected when `item == destination`.
- Accessible name = destination label. Keep the existing identifiers: Android `contentDescription`, iOS `nav.<rawValue>` with `.help(label)`, which gives the tooltip like the web `title`.

**D6. Highlighting.** Keep the existing collapsed parent-active formulas (`MomentoApplication.kt:843,862,878` and `NavigationDrawer.swift:22,31,37`). Collapsed, they already reduce to "destination is in the group", which equals the web's non-`end` NavLink. The child is highlighted when it is the destination. On Photos, both Timeline and Photos are highlighted, as on the web.

**D7. Placement.** Children render below the header for all groups, Admin included. The web puts Admin children above the Admin row. That is a pane and rail layout choice tied to the web's bottom-anchored Admin. Mobile Admin is not bottom-anchored, and the mobile pane already lists the children below. Keeping the rail the same as the pane follows apple-design §7: toggling the rail must not move the children to the other side of the header. This is the second documented divergence. Codex must not change it without a user decision.

**D8. Motion.** Use the existing `AnimatedVisibility` (Android) and the existing implicit animation (iOS) for showing and hiding children in the rail. Do not add new motion. On iOS, respect `accessibilityReduceMotion` as `MainShell` already does.

---

## 4. Implementation for Codex

### 4.1 Android: `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
1. `NavigationDestinations` (`:777-908`):
   - `LazyColumn` content padding: `PaddingValues(horizontal = if (collapsed) 8.dp else 12.dp)` (`:839`). Add `Modifier.testTag("navigation-destinations")` so tests can scroll the list.
   - Timeline `open` (`:846-852`): replace it with an explicit split:
     ```kotlin
     open = {
         if (collapsed) {
             if (!destination.isTimelinePage()) timelineExpanded = true
             select(Destination.TIMELINE)
         } else if (destination == Destination.TIMELINE) timelineExpanded = !timelineExpanded
         else select(Destination.TIMELINE)
     },
     ```
     `isTimelinePage()` includes `TIMELINE` (`navigation/Routes.kt:60-63`), so this condition is complete.
   - Utility `open` (`:865-868`): collapsed → `if (destination !in visibleUtilityDestinations) utilityExpanded = true; select(Destination.DEDUPLICATE)`. Expanded → keep `utilityExpanded = !utilityExpanded`.
   - Admin `open` (`:881-890`): collapsed → `if (!destination.isAdminPage()) adminExpanded = true; select(Destination.ADMIN_IMPORT)`. The expanded branches stay unchanged.
   - After this change, `toggleRail` is used only by the footer toggle (`:898-904`).
2. `DrawerGroup` (`:911-939`):
   - When `collapsed`, render a rail header `Row(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(48.dp))` with two parts:
     - a `Box(Modifier.weight(1f).fillMaxHeight().background(if (active) panel.selected else Transparent, shapes.large).selectable(active, role = Role.Tab, onClick = open))` that holds `Icon(icon, contentDescription = title)`;
     - a `Box(Modifier.width(32.dp).fillMaxHeight().clickable(role = Role.Button, onClickLabel = null, onClick = toggle))` that holds `Icon(if (expanded) ExpandLess else ExpandMore, if (expanded) "Collapse $title" else "Expand $title", Modifier.size(16.dp))`.
   - Do not add a second public variant of `DrawerItem`. Extract the collapsed `Box` styling from `DrawerItem` (`:962-969`) into one private `RailItem(title, icon, iconSize, height, selected, onClick, modifier)`. Use it for plain rail items (24dp/48dp), the group header icon target, and the rail children (18dp/36dp). Update `DrawerItem`'s collapsed branch to call it. No default arguments: every caller passes `iconSize` and `height`.
   - Replace `if (!collapsed) AnimatedVisibility(visible = expanded)` with `AnimatedVisibility(visible = expanded)` that branches on `collapsed`:
     - collapsed: `Column(Modifier.padding(top = 4.dp), verticalArrangement = spacedBy(2.dp)) { children.forEach { RailItem(it.label, drawerIcon(it), 18.dp, 36.dp, it == destination, { select(it) }, Modifier) } }`
     - expanded: keep the existing indented `DrawerDestinationItem` column exactly as it is.
3. Make no change to `PermanentDrawerSheet` width (`:706`), the modal drawer (`:717-732`), `select` (`:642-648`), the footer, or `SettingsStore`.

### 4.2 iOS: `src/ios/App/NavigationDrawer.swift`
1. Child gates: `:25` `if timelineExpanded`, `:32` `if utilityExpanded`, `:41` `if adminExpanded`. Remove `!collapsed &&`.
2. `row(_:indented:)` (`:62-71`): give it explicit parameters `indented: Bool, compact: Bool`, with no defaults. Update every caller (`:26,28,32,34,41,47`). `compact == true` is used only for collapsed children. It passes `.imageScale(.small)` and `minHeight: 36` into `label`. Indentation is ignored when `collapsed`.
3. `label(_:icon:)` → `label(_:icon:compact:)`, an explicit parameter at every call site (`:51,63,82`).
4. `group(...)` (`:73-92`):
   - Header action: `collapsed ? railAction() : action()`. The rail action is a new explicit closure parameter `railSelect: () -> Void`. It must not call `toggleRail`. Callers pass it:
     - Timeline: `{ if !selected.timeline { timelineExpanded = true }; select(.timeline) }`
     - Utility: `{ if selected != .duplicates { utilityExpanded = true }; select(.duplicates) }`
     - Admin: `{ if !selected.admin { adminExpanded = true }; select(.imports) }`
   - Chevron: render it in both modes. Collapsed: `frame(width: 32, height: 48)` with a 16pt glyph. Expanded: keep `44×48`. Same accessibility label as today.
   - Collapsed: the header highlight capsule is on the icon `Button` only, not on the chevron, to match the web, where only the link is highlighted.
5. `:43` `.padding(.horizontal, collapsed ? 8 : 12)`.
6. Make no change to `MainShell.swift`, the storage keys, or the `select` closure. The rail stays collapsed because `select` only sets `selected` and `navigationOpen = false`.

### 4.3 Web
No change.

### 4.4 Design notes (apple-design)
- Wayfinding: a parent and child highlighted together answer "Where am I?" without labels. The 18dp/small child glyph under a 24dp parent shows the hierarchy through grouping and mapping.
- Target size: a 36-unit child row is below the 44pt and 48dp guidance, and so is the 32-unit chevron width. This size follows the web spec, which the user asked for. The rows span the full column, and the chevron spans the full row height. Record this as an accepted trade-off. Do not shrink further.
- Feedback starts on touch-down: keep Compose `selectable` ripple and SwiftUI `.plain` press state. Do not add a delay.

---

## 5. Tests

### 5.1 Android instrumented: extend `phoneDrawerBecomesAPersistentLandscapeRail`
File: `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`. Run it only with `./build_android_client.sh instrumented-test`. The fixture already has capabilities with deduplicate, screenshot, and document detection, and the admin role.

Replace `:161-164` (tap Timeline in the rail, then expect the pane). After `collapse.performClick()` and the wait for "Expand navigation":
1. Window 1024×713 and the panel is 80 wide (reuse the existing asserts).
2. Destination is Timeline and `timelineExpanded` defaults to true. For `Photos, Videos, Screenshots, Documents`: `onNodeWithContentDescription(it).assertIsDisplayed()`. `onNode(hasText(it)).assertDoesNotExist()` confirms the icon has no label.
3. Geometry: the top of each child is at or below the bottom of the Timeline node. Each child's height is less than the Timeline node's height (36 vs 48). Each child is inside the 80-unit panel.
4. `onNodeWithContentDescription("Timeline").assertIsSelected()`. Then `saveScreenshot(window, "landscape-rail-submenu")`.
5. `onNodeWithContentDescription("Photos").performClick()`. Then:
   - the panel is still 80 wide;
   - `SettingsStore(context).settings.first().navigationRailCollapsed == true`;
   - "Photos" `assertIsSelected()` and "Timeline" `assertIsSelected()` (both highlighted, as on the web);
   - "Expand navigation" still exists;
   - no "Collapse navigation" text.
6. `onNodeWithContentDescription("Collapse Timeline").performClick()`: "Photos" does not exist and the panel is still 80. Then `"Expand Timeline"` click: "Photos" is displayed again.
7. `onNodeWithContentDescription("Timeline").performClick()`: Timeline is selected, Photos is not selected, and the panel is still 80. No rail expansion.
8. Utility: `onNodeWithTag("navigation-destinations").performScrollToNode(hasContentDescription("Expand Utility"))`, then click it. "Deduplicate" is displayed. Click it: the panel is still 80 and Deduplicate is selected.
9. Admin (fixture is admin): scroll to "Admin", tap it. Import is selected, the panel is still 80, and the Import, Metadata, AI, and User Management icons are present.
10. Keep `assertNoSignOut()` and `assertToggleBelowSettings` at the end in the rail state.
11. Then continue the existing Settings/Sign out flow. It currently reaches Settings by text from the expanded pane at `:166`. In the rail, use `onNodeWithContentDescription("Settings")`, or expand the rail with the toggle first. Keep the `finally` restore unchanged.

Artifacts: `navigation/landscape-rail-submenu.png` in the instrumented output under `build/android/`, collected by the script. Do not copy files by hand.

The phone-drawer part of the same test (`:124-138`) already covers the unchanged modal drawer. Add one assert there: `onNodeWithText("Photos").assertIsDisplayed()` with text labels. This proves the phone drawer still shows labeled, indented children.

### 5.2 iOS (source-only updates; not compiled: Linux host, no Xcode)
- `tests/ios/UI/App/PhysicalBrowsingTests.swift`, landscape block `:49-65`. When `toggle.label == "Expand navigation"` (rail state):
  - assert `app.buttons["nav.Photos"].isHittable`;
  - assert its `frame.height` < `app.buttons["nav.Timeline"].frame.height`;
  - capture "Timeline landscape rail submenu";
  - tap `nav.Photos`;
  - assert `toggle.label == "Expand navigation"` (the rail did not expand) and `app.buttons["nav.Photos"].isSelected`;
  - tap "Collapse Timeline" and assert `nav.Photos` is gone;
  - tap "Expand Timeline" to restore.
  This is inside the existing env-guarded physical test. Keep the guard.
- Existing helpers that tap "Expand Timeline" or "Expand Utility" before `nav.<child>` (`PhysicalBrowsingTests.swift:22-25`, `LaunchTests.swift:107-110`) keep working, because the label strings do not change. Do not change them.
- Do not add a new test file. The rail behavior is UI-only and the existing UI tests already cover the rail.

### 5.3 Web
No change. `Sidebar.test.tsx:149-176` already covers the reference behavior.

### 5.4 Placement (project-structure)
`NavigationDestinations` is in `app/MomentoApplication.kt`, but its instrumented coverage is in `tests/.../app/navigation/AdaptiveNavigationInstrumentedTest.kt`. That is a pre-existing package mismatch. Extend the existing test rather than adding a second rail test elsewhere. A migration of this test tree would be a separate change. Codex should state that it did not do one.

---

## 6. Acceptance checklist
- [ ] Wide collapsed rail (Android 1024×713, iPad or landscape rail): the Timeline child icons are smaller and appear below Timeline. Tapping one navigates. The rail stays 80 wide and the stored collapsed state stays true.
- [ ] The rail chevron hides and shows the children. Utility and Admin work the same way.
- [ ] A rail header tap navigates to the group's own page (Timeline, Deduplicate, Import) and never expands the rail.
- [ ] On a child page, the parent and the child are both highlighted.
- [ ] The phone modal drawer and the expanded pane are unchanged.
- [ ] The toggle stays below Settings. There is no Sign out in the sidebar. The persistence keys are unchanged.
- [ ] The instrumented test passes through `./build_android_client.sh instrumented-test`, and `landscape-rail-submenu.png` is produced.
- [ ] Report that the iOS changes are not compiled or run.

Divergences from the web, kept on purpose: D2 (expanded state is a stored flag, not route focus), D7 (Admin children below the header), and mobile capability filtering and plural labels.
