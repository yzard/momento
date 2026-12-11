# iOS rail toggle stale visual — design

Repo: `~/dev/momento` @ `5d25238` (origin/main, clean). Design only — no source edited.
Scope: `src/ios/App/MainShell.swift`, `src/ios/App/NavigationDrawer.swift`,
`tests/ios/UI/App/PhysicalBrowsingTests.swift`. No Android/web changes.

## 1. What the code does today

- `MainShell.swift:67` — `@AppStorage("navigation.railCollapsed") private var railCollapsed = true`.
- `MainShell.swift:77` — `drawer(width: railCollapsed ? 80 : 280, permanent: true)`.
- `MainShell.swift:99` — the only ambient animation is `.animation(reduceMotion ? nil : .snappy(duration: 0.25), value: navigationOpen)`; it is keyed to `navigationOpen`, not `railCollapsed`.
- `MainShell.swift:108` — `toggleRail: permanent ? { railCollapsed.toggle() } : nil` (plain mutation, no explicit transaction).
- `NavigationDrawer.swift:65-75` — footer toggle: `Button(action: toggleRail) { label(title, icon: collapsed ? "chevron.forward" : "chevron.backward", compact: false, leafArrow: false) }` + `.buttonStyle(.plain)`, `.accessibilityLabel(title)`, `.help(title)`, `.accessibilityIdentifier("navigationRailToggle")`, `.transaction { $0.animation = nil }`.
- `NavigationDrawer.swift:120-136` — `label()` already drops `Text`/`Spacer`/leaf arrow when `collapsed`, and drops leading/trailing padding.

## 2. Diagnosis

Facts:
- The accessibility label is correct at once, so the SwiftUI view graph already holds the new state.
- `railCollapsed` is not animated by any `.animation(_:value:)` in the shell, and the toggle already removes its animation. The previous "kill the toggle animation" change did not fix the symptom.
- The stale pixels are exactly the *previous* content of the toggle: the 280 pt "Collapse navigation" row clipped to the 80 pt rail ("Co…"), and the icon-only `chevron.forward` after expansion. No other row in the drawer is reported stale — only the control that was just clicked.
- Report comes from a Mac retest (pointer input).

Most likely cause (unverified, needs Mac): the button that was just clicked is still under the pointer. iPadOS/Mac pointer hover effects (the automatic `.highlight`/`.lift` on buttons) render from a targeted preview — a snapshot of the button at hover start. The snapshot stays on screen until the hover effect finishes or the pointer moves (~1 s), so the old label is drawn over the new layout. Width animation is a secondary suspect: if some outer transaction animates the `.frame(width:)` change, the old/new label would be drawn at an intermediate width. The fix below covers both.

## 3. Fix (minimal, discrete state swap — no animation fighting)

Decisions:
1. **Snap** — the rail width and the toggle swap together in one non-animated transaction at the call site (option 4 from the brief). This removes any chance of an ambient animation interpolating width with mismatched content (option 1 is then implied; no extra `.transaction` on the drawer is needed).
2. **Remount** — give the toggle Button a state-dependent identity, `.id(collapsed)` (option 2). A new identity is a new view (and new UIKit hover/pointer interaction), so any snapshot of the old content is discarded rather than reused. Inside a non-animated transaction an identity change has no insertion/removal transition, so nothing cross-fades.
3. **Do not pass `compact: collapsed`** (option 3 rejected). `compact` only switches to `.small` image scale and a 36 pt minimum height (`NavigationDrawer.swift:122,134`); the toggle must keep its 48 pt target. The collapsed visual is already icon-only with label only for accessibility (`label()` hides the `Text` when `collapsed`).
4. **Reduce Motion** — no motion is added; the change is an instant swap in both settings, which is already the reduced-motion-correct presentation. No `reduceMotion` branch is needed for this control. The existing `navigationOpen` animation (`MainShell.swift:99`) and its reduce-motion handling are untouched.

Preserved: identifier `navigationRailToggle`, footer placement below Settings, `@AppStorage` key `navigation.railCollapsed`, titles "Expand navigation"/"Collapse navigation", `.help`, `.accessibilityLabel`.

### Exact edits for Codex

**A. `src/ios/App/MainShell.swift:108`** — replace

```swift
            toggleRail: permanent ? { railCollapsed.toggle() } : nil,
```

with

```swift
            toggleRail: permanent ? toggleRailCollapsed : nil,
```

**B. `src/ios/App/MainShell.swift`** — insert a new private method directly after `drawer(width:permanent:)` (i.e. after the closing `}` at line 117, before the blank line at 118):

```swift

    private func toggleRailCollapsed() {
        var transaction = Transaction(animation: nil)
        transaction.disablesAnimations = true
        withTransaction(transaction) { railCollapsed.toggle() }
    }
```

(`MainShell` is a `View`, so this is main-actor isolated; the method reference matches `(() -> Void)?` in `NavigationDrawer.toggleRail`. If the compiler rejects the unapplied method reference because of isolation, use `{ toggleRailCollapsed() }` instead — same behavior.)

**C. `src/ios/App/NavigationDrawer.swift:73-74`** — replace

```swift
                    .accessibilityIdentifier("navigationRailToggle")
                    .transaction { $0.animation = nil }
```

with

```swift
                    .accessibilityIdentifier("navigationRailToggle")
                    .transaction { $0.animation = nil }
                    .id(collapsed)
```

Keep the existing `.transaction` as a local guard so the identity swap is never animated even if a future caller toggles inside `withAnimation`; `.id` must be the last modifier so the whole Button (style, hover interaction, help) is remounted.

No other lines change. Line 68 (`compact: false`) stays as is.

## 4. Regression test

`tests/ios/UI/App/PhysicalBrowsingTests.swift` already toggles the rail (lines 49-66) and calls `verifyNavigationFooter` (line 108) after the tap. Extend `verifyNavigationFooter` with a layout assertion that runs before and immediately after the tap, with no wait:

```swift
        if toggle.label == "Expand navigation" {
            XCTAssertLessThanOrEqual(toggle.frame.width, 80)
        } else {
            XCTAssertGreaterThan(toggle.frame.width, 80)
        }
```

Insert it after line 111 (`XCTAssertGreaterThanOrEqual(toggle.frame.minY, settings.frame.maxY)`). This proves the toggle frame matches the rail state at once. The existing `capture(...)` at line 113 then records a screenshot right after the tap for review.

Limit: XCUITest reads the accessibility tree, not the hover-effect snapshot layer, so it cannot prove the stale pixels are gone. That part is a manual Mac check.

## 5. Verification (Arch cannot build iOS)

On Mac/Xcode, after Codex applies A–C:
1. Build the iOS app and run the `PhysicalBrowsingTests` UI test on an iPad simulator in landscape; confirm it passes with the new assertion.
2. Manual, iPad simulator **and** "Designed for iPad" on Mac (pointer input): click the toggle and keep the pointer still on it.
   - Collapse: the 80 pt rail shows only the `chevron.forward` icon on the first frame; no "Co…" remnant.
   - Expand: the 280 pt pane shows `chevron.backward` + "Collapse navigation" on the first frame.
   - Repeat with Settings → Accessibility → Reduce Motion on; same instant result.
   - Move the pointer off and back on: hover highlight still appears, matches the current content.
3. Relaunch: rail state persists (`navigation.railCollapsed`).
4. VoiceOver: label still "Expand navigation"/"Collapse navigation"; focus stays on the toggle after activation (remount via `.id` may move VoiceOver focus — if it does, report it; fallback is to drop `.id` and add `.hoverEffectDisabled()` + a custom non-snapshot hover background instead).

If the stale visual persists after A–C, the cause is not the hover snapshot; capture a slow-motion screen recording (Simulator → Debug → Slow Animations) and report which frames show the old content.

## 6. Skill notes applied

- apple-design: instant response on input; no lag between state and visual (§1); reduced motion = no added motion (§14); craft — no stale frames (§16.7).
- write-swift: stay synchronous on the main actor; time-sensitive UI change in the synchronous action callback (§6); no new tasks.
- general-coding: no new default arguments; single toggle path at the one caller.
- project-structure: no file moves; tests stay mirrored under `tests/ios/UI/App/`.
- code-formatting: not applicable (Python isort/black only).
