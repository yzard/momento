# Momento UI R4 — iOS permanent sidebar shares the content background (design)

Repo: `~/dev/momento`. HEAD at the time of reading is `e047afe` (local main: `b2f220b` → `b62ad8f`
"Make Android and web navigation share the content background" → `e047afe` "Bump Android client
to 1.0.30"; not pushed). Neither local commit touches `src/ios/` or `tests/ios/`, so the iOS
sources I read are the same as at `b2f220b`.

This pass was design only. I did not edit source, commit, push, deploy, or build or test iOS.
I did not contact the Mac or any other machine. The pixel values below are the Mac measurements
quoted in the brief. I did not measure anything myself.

## Skill files opened

- `/home/zyin/.reviewer/skills/apple-design/SKILL.md` (resolves to `/home/zyin/dev/skills/apple-design/SKILL.md`)
- `/home/zyin/.reviewer/skills/write-swift/SKILL.md`
- `/home/zyin/.reviewer/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.reviewer/skills/add-modify-codebase/references/client-navigation.md`
- `/home/zyin/.reviewer/skills/general-coding/SKILL.md`
- `/home/zyin/.reviewer/skills/code-formatting/SKILL.md`
- `/home/zyin/.reviewer/skills/project-structure/SKILL.md`

Each `~/.reviewer/skills/<name>` is a directory whose `SKILL.md` resolves to `~/dev/skills/<name>/SKILL.md`.

How each one applies:

- **client-navigation.md does not apply.** This is a restyle only. Tab mounting (`visited` +
  `ForEach` + `opacity`), per-tab `NavigationStack`s, editors, and requests do not change. The
  `.task(id: selected)` load gate also stays as it is.
- **code-formatting does not apply.** It covers only Python (isort/black), and this change has no
  Python. The repo has no Swift formatter config, so match the existing style of the file.
- **project-structure:** `src/ios/App/` ↔ `tests/ios/App/` and `tests/ios/UI/App/` already mirror
  each other. No migration is needed and no new file is created.
- **apple-design §12 (materials):** use a heavier, darker material to separate structural regions,
  and dim to focus for a modal task. That supports the split below: the permanent column is part
  of the page, not a floating layer, so it needs no material. The compact drawer is a modal task
  with a scrim, so it keeps glass. §14 (Reduce Transparency) is satisfied by default: the new
  permanent surface is opaque, and native `.glassEffect` already handles the compact drawer.
- **write-swift §6:** the change is a synchronous view-modifier change on the main actor. It adds
  no concurrency, state, or types.
- **general-coding / add-modify-codebase:** there is no new argument and no new API.
  `drawer(width:permanent:)` already receives `permanent` explicitly from both call sites. Keep
  one implementation and do not add a second drawer function.

## 1. Where the permanent rail/pane gets its look (file:line)

There is one code path for both permanent states and the compact drawer:

- `src/ios/App/MainShell.swift:72`: `let permanent = sizeClass == .regular && geometry.size.width >= 600`.
- `MainShell.swift:76-78`: permanent: `drawer(width: railCollapsed ? 80 : 280, permanent: true)` as
  the first child of an `HStack(spacing: 0)` next to `pages(...)`.
- `MainShell.swift:104-118`: `drawer(width:permanent:)`:
  - `:105`: the typed `toggleRail: (() -> Void)?` hoist. **Keep it.**
  - `:106-111`: `NavigationDrawer(selected:collapsed:toggleRail:select:)`.
  - `:112-113`: `.frame(width:)` and `.frame(maxHeight: .infinity)`.
  - **`:114-117`: the only background:**
    ```swift
    .background {
        Color.clear.glassEffect(.regular, in: .rect)
            .ignoresSafeArea(edges: [.vertical, .leading])
    }
    ```
    This line causes both measured symptoms:
    - Fill: Liquid Glass `.regular` over the white or black window gives ~RGB(251,252,251) or
      ~(250,250,250) in light mode and ~(27,27,27) or ~(15,15,15) in dark mode. The result is a
      separate column.
    - **The 2px lighter edge in dark mode is the glass rim highlight.** Liquid Glass draws a
      specular edge along its shape. `ignoresSafeArea(edges: [.vertical, .leading])` pushes the
      top, bottom, and leading edges of the `.rect` off screen. Only the **trailing** edge stays
      visible: 1pt, which is 2px at @2x, right at the rail/content boundary.
- I found no other separator, clip, overlay, stroke, or shadow at that boundary:
  - `NavigationDrawer.swift:24-78` has no background, `clipShape`, `overlay`, or `border` on its root.
  - `NavigationDrawer.swift:62`: `Divider()` is the **horizontal** footer separator above
    Settings/toggle. It is internal, like the kept Android `HorizontalDivider` and web `border-t`.
    **Keep it.**
  - `NavigationDrawer.swift:92,104,118`: selected highlight `Color.primary.opacity(0.12)` in
    `.capsule`. **Keep it.**
  - The page side has `.toolbarBackground(.hidden, for: .navigationBar)` (`MainShell.swift:137`)
    and `.scrollEdgeEffectHidden(true, for: .top)` (`:138`). These leave no header strip or edge
    effect next to the rail edge.

## 2. Content-area background (the token to match)

The app defines **no explicit content color**. `Assets.xcassets` has only `InterfaceAccent` and
`InterfaceOnAccent`. `InterfaceMetrics` has no surface color, and `MomentoApp.swift:10-25` sets no
root background. The pages in `MainShell.pages` (`:126-166`) are plain `NavigationStack`s that use
the system default. Timeline, Photos, Albums, and the other main destinations draw no background of
their own (`TimelineView`, `MediaGrid`, `CollectionsView`). The content is therefore the UIKit
default **`systemBackground`**: white in light mode, black in dark mode. This matches the measured
"on white / on black".

Target token: **`Color(uiColor: .systemBackground)`**. This is the system semantic color the
content resolves to, not a hardcoded RGB. It names the token, like Android's
`colorScheme.background`. It also adapts to the same trait environment as the content (light/dark,
and `userInterfaceLevel` if the window is ever elevated), because the drawer and the pages share
one environment.

I chose an explicit color over "no background at all". Both look the same today. The explicit color
keeps the column opaque and states the intent at the call site. Most importantly, it makes the
permanent/compact split a visible `if` and not a side effect.

Known residual (do not widen this change): some destinations paint a **grouped** canvas:

- Settings: `Form` (`SettingsView.swift:234`).
- Admin: `.background(Color(uiColor: .systemGroupedBackground))` (`AdminView.swift:36`).

In **light** mode, `systemGroupedBackground` is ~RGB(242,242,247), so those pages will still show
an edge next to a white sidebar. In dark mode both colors are black, so there is no edge. This
matches the Android/web scope, which keys the navigation to the primary content background.
Report it as a possible follow-up only if the Mac AFTER shots of Settings or Admin show it as
objectionable.

## 3. Compact / iPhone drawer: unchanged

- Gate: `MainShell.swift:72`, `permanent = sizeClass == .regular && geometry.size.width >= 600`.
  `modalOpen = !permanent && navigationOpen` (`:73`).
- Scrim: `Color.black.opacity(0.3).ignoresSafeArea()` with tap-to-close and an accessibility label
  (`:82-85`).
- Drawer: `drawer(width: min(280, max(0, geometry.size.width - 48)), permanent: false)` (`:86`),
  with `.isModal`, escape, `.move(edge: .leading)` + opacity transition, and swipe-to-close
  (`:87-92`). Edge-swipe open applies only when `!permanent` (`:95-97`).
- It reaches the same `.background` at `:114-117` with `permanent == false`. The change must keep
  `Color.clear.glassEffect(.regular, in: .rect).ignoresSafeArea(edges: [.vertical, .leading])` for
  this branch **exactly**. That keeps the translucent glass, the rim that defines the sheet edge
  over dimmed content, and the scrim.
- This also covers an iPad in a narrow Split View or Slide Over (compact, or width < 600). It stays
  a floating drawer, which is correct and matches Android/web, where the modal stays a sheet.

## 4. Tests (source review only; I ran nothing)

- `tests/ios/UI/App/LaunchTests.swift:86-114,483-499` (`libraryNavigation`, `nav.*`,
  `navigationRailToggle` absent on the phone) and `tests/ios/UI/App/PhysicalBrowsingTests.swift:18,
  49-70,76,99` (rail toggle, label persistence across relaunch, rail submenu) use identifiers,
  labels, frames, and hit-testing only. **None of them reference the glass, background, or edge.**
  The change does not touch identifiers, widths, the toggle, or `@AppStorage("navigation.railCollapsed")`,
  so these tests need no edit.
- `tests/ios/Core/Interface/FloatingGlassTests.swift` covers `FloatingGlass` metrics only.
  `PaletteTests.swift` covers asset colors only. `MainShell` and `NavigationDrawer` have no unit
  tests. None need updating.
- **Should test source be added?** My recommendation is **not in this Codex commit.** The only
  meaningful regression check is a pixel check: sample the screenshot at the rail's trailing
  columns, compare it with a content pixel, and repeat in light and dark at regular width. That
  needs an iPad simulator or device and Xcode. No iOS test has screenshot-pixel infrastructure
  today: every capture is an `XCTAttachment` only. The iPad rail path is exercised only by
  `PhysicalBrowsingTests`, which is gated on `MOMENTO_PHYSICAL_READONLY`. Codex cannot compile
  Swift on Arch, so new XCUITest code written blind risks breaking the UI-test target for no
  verified benefit. The behavior change is a two-branch modifier with no logic. The existing UI
  tests continue to cover everything else in the navigation shell.
  - Mac follow-up, when the iOS build is next run there (not part of this batch): in
    `PhysicalBrowsingTests` where `toggle.exists` (permanent), take `XCUIScreen.main.screenshot()`.
    For the collapsed (80pt) and expanded (280pt) states, assert that the pixels at x = 2pt and at
    `width − 1pt` and `width + 1pt` (the old rim), at a y outside any nav row, are within ±1 per
    channel of a content pixel. Do this in light and dark. Also save attachments matching the
    brief's BEFORE measurements.

## 5. Design

Permanent (iPad / regular width ≥ 600, both the collapsed 80pt rail and the expanded 280pt pane):

- No glass fill.
- Background = `Color(uiColor: .systemBackground)`, the same token as the content.
- Keep `.ignoresSafeArea(edges: [.vertical, .leading])` so the opaque column still fills under the
  status bar, the home indicator, and the leading safe area, with no gaps.
- Because there is no glass, there is no rim, so the dark-mode 2px trailing hairline goes away.
  Add **no** replacement divider. This matches the Google Photos look and the Android/web change
  (`b62ad8f`), which removed the border/`hairline-r`.

Compact (iPhone, or iPad compact/narrow): unchanged glass + scrim.

Unchanged: widths 80/280, the `min(280, width − 48)` compact width, the toggle button and its
`.transaction { $0.animation = nil }` / `.id(collapsed)` (`NavigationDrawer.swift:65-76`), the
no-animation `toggleRailCollapsed()` (`MainShell.swift:120-124`), `@AppStorage` persistence, the
typed `toggleRail` hoist (`:105`), `@SceneStorage` group expansion, selection highlight, the footer
`Divider()`, all accessibility identifiers, the edge-swipe gesture, and the reduce-motion animation.

Selected highlight after the change (`Color.primary.opacity(0.12)`, unchanged; WCAG luminance
math, approximate):

- Light: ≈ `#E0E0E0` on white, 1.32:1. This is effectively the same as before, because the glass
  was ~white.
- Dark: ≈ `#1F1F1F` on black, ~1.27:1. Before, it was ≈ `#363636` on ~`#1B1B1B`, ~1.43:1.

The dark highlight becomes slightly subtler, which is the same direction as Android's accepted
change. Text and icons on the highlight stay at the system `.primary` (≥ 15:1), and the selected
row also carries `.isSelected`. Keep it as is, per the brief. If the user later wants a stronger
dark highlight, that is a one-token follow-up.

Motion: rotating between compact and permanent swaps branches, but the drawer is already a
different view instance in each layout: an `HStack` child versus a `ZStack` overlay, and
`.onChange(of: permanent)` closes the modal. The conditional background therefore adds no identity
churn or new animation.

## 6. Codex implementation spec

**Exact file to change: `src/ios/App/MainShell.swift` only.** Change nothing else.

Replace `MainShell.swift:114-117`:

```swift
        .background {
            Color.clear.glassEffect(.regular, in: .rect)
                .ignoresSafeArea(edges: [.vertical, .leading])
        }
```

with:

```swift
        .background {
            Group {
                if permanent {
                    Color(uiColor: .systemBackground)
                } else {
                    Color.clear.glassEffect(.regular, in: .rect)
                }
            }
            .ignoresSafeArea(edges: [.vertical, .leading])
        }
```

The closure is the `@ViewBuilder` `background(alignment:content:)`, so the `if` is valid. The
`Group` lets one `ignoresSafeArea` apply to both branches, so the modifier is not duplicated. This
is iOS 26 API only (deployment target `26.0`, `src/ios/project.yml:4-5`). Do not add any
availability checks.

Do not touch:

- `NavigationDrawer.swift`, including its `Divider()`, the highlight opacity, the toggle, and the
  identifiers.
- `FloatingGlass.swift`, `InterfaceMetrics.swift`, `Assets.xcassets`, and `project.yml`.
- The rest of `MainShell.swift`: the gate at `:72`, the scrim at `:82-85`, the compact drawer
  modifiers at `:86-92`, the gestures, `toggleRailCollapsed`, `pages`, and the `toggleRail` hoist
  at `:105`.
- No new types, tokens, functions, parameters, environment keys, or asset colors.
- Do not edit any `tests/ios/` file (§4).
- Do not edit `docs/`. `docs/branding.md:47-50` already reserves glass for floating chrome and
  *mobile* navigation drawers, so this change brings iOS into line with it. `docs/apple_glass_design.md`
  is a historical design note that `b62ad8f` also left alone.
- No Android or web files. No `src/android/version.txt` bump: this commit is iOS-only, and the
  Android 1.0.30 bump is already in `e047afe`.

Commit constraints:

- Add one local commit on `main`, on top of whatever is there now (expected `e047afe`). It must stay
  fast-forwardable from `b2f220b`/`origin/main`. Suggested subject: "Make the iPad navigation rail
  share the content background".
- **Do NOT push. Do NOT deploy.**
- **Do NOT build, compile, or UI-test iOS on Arch,** and do not contact the MacBook Pro or any
  other machine. No Swift toolchain run of any kind is expected. Verify by source review and
  `git diff`. Report that the iOS build and the visual check are unverified until the next Mac run.
- Expected diff: one hunk in `src/ios/App/MainShell.swift` (+8/−1 or similar).

Mac acceptance for later (not this batch): take iPad landscape screenshots of the collapsed rail
and the expanded pane, in light and dark. The rail pixels must equal the content pixels (white or
black), with no 2px trailing line in dark mode. Take an iPhone screenshot with the drawer open: it
must still show translucent glass over the 0.3 black scrim. Settings and Admin in light mode will
show the known grouped-background edge (§2).
