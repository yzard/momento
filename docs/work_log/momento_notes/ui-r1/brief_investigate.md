# Momento UI R1 — investigation brief (reviewer)

Repo: ~/dev/momento (clean at ec9cd8fd = origin/main). Read AGENTS.md first.
Frontend: src/frontend (@momento/web). Android is native (no WebView embed found); prefer fixing shared web UI; only touch src/android if the bug is native-only.

User screenshot (Z Fold 8 class foldable landscape ~1024×713): photo grid Day view 2026-11-27, dark "Select date" dialog open. Header shows "2026年11月27日" with pencil. Month switcher "2026年10月 ▲". Below: October 2026 calendar (weekday headers 日一二三四五六 + days) OVERLAID on a faded 3-column year grid (2029…2049). Both visible at once. Cancel / Jump at bottom. Page also has Day/Week/Month/Year period control.

## Bugs to root-cause (do NOT implement yet — investigate + design only)

### Bug 1 — Date selector overlap
Only the active view may show: month calendar OR year picker, never both. Likely failed view-mode transition after tapping month/year header, CSS absolute/opacity/z-index, or visibility bug. Year list should scroll to and highlight the current year (not start at 2029). Also check whether bottom Day/Week/Month/Year is related.

Likely files (confirm): TimelineScrubber.tsx, TimelineDateCapsule.tsx, DateHeader.tsx, timelineDate.ts, useTimelineNavigation.ts, related CSS under styles/.

### Bug 2 — Drawer not edge-to-edge
When sidebar/drawer is opened (modal/temporary), it has rounded top+bottom corners and does not reach top/bottom screen edges. Make it edge-to-edge full height: flush top and bottom, no floating vertical inset, no corner radius that makes it a detached card.

Likely: Sidebar.tsx, Layout.tsx, styles/index.css, tailwind.

### Bug 3 — Large-screen leading rail
On foldable large-screen landscape (and similar widths ~1024+), sidebar should sit on the LEFT like desktop web: permanent leading nav, not a modal drawer from bottom/trailing. Must collapse to icon-only rail (persist collapsed state if cheap, e.g. localStorage). Phone portrait keeps a sensible modal drawer that is also full-height per Bug 2.

## Deliverable
Write to ~/momento_notes/ui-r1/investigation.md:
1. Exact root cause of each bug (file:line, component, CSS class/state).
2. Proposed fix design (minimal, no backend unless truly required).
3. Breakpoints / media queries currently used for layout.
4. File list Codex should edit.
5. Test/verification plan (vitest, lint, typecheck, Playwright or manual vite screenshots at desktop, fold landscape ~1024x713, phone portrait).
6. Whether Android native code needs changes (and why/why not).

Also copy any relevant before-state notes. Do NOT edit source files. Do NOT commit. Do NOT push.

## SCOPE UPDATE (supersedes the "Android is native/prefer web" hint)
Android (src/android, Jetpack Compose) and iOS (src/ios, SwiftUI) are NATIVE apps. The user's screenshot is very likely the NATIVE ANDROID app (Material3 DatePicker/year picker, ModalNavigationDrawer). Investigate native code FIRST:
- Android: date picker / "Select date" dialog / Jump (feature/timeline/TimelineScreen.kt etc., search DatePicker, DisplayMode, YearPicker, AnimatedVisibility, Crossfade), navigation drawer (designsystem/MomentoChrome.kt, MomentoPageScaffold.kt, navigation/Routes.kt, ModalNavigationDrawer / ModalDrawerSheet shape/windowInsets), window-size handling.
- iOS: src/ios/App/NavigationDrawer.swift, MainShell.swift, Core/Interface/ShellTrailing.swift, Feature/Library/TimelineView.swift (date jump), size-class handling.
- Web (src/frontend components/layout/Sidebar.tsx, Layout.tsx) only for reference/parity; also fix if it has the same issues.
Sidebar fixes must land on BOTH Android and iOS (and web if affected): drawer edge-to-edge/full height, no top/bottom rounded corners; on large-screen landscape (Android WindowSizeClass width >= Medium/Expanded ~ >=840dp, or >=600dp landscape; iOS regular horizontal size class / iPad) permanent leading nav on the left that collapses to an icon-only rail (persist collapsed state). Phone portrait keeps a modal drawer, full-height.
Android builds/tests ONLY via ./build_android_client.sh (Docker). Never host gradle/adb. iOS cannot be built on Linux: review code + swift syntax check if a toolchain exists; state limits plainly.
Investigation only: do not edit source, do not commit, do not push.
