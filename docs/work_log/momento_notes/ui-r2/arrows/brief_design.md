# Momento UI R2.2 — first-level nav arrows, design only (Claude Code)

Repo: ~/dev/momento at 70a748c (= origin/main). A 1.0.28 production deploy may run in parallel. Do NOT edit source, commit, or push. Read only.

Also read ~/momento_notes/ui-r2/submenu/design.md (collapsed-rail child icons). This arrow work is for the EXPANDED sidebar and web, not the collapsed icon rail.

Write ~/momento_notes/ui-r2/arrows/design.md and ~/momento_notes/ui-r2/arrows/design_status.txt (OK/FAIL + sentence). List which skill files you actually opened.

## Installed skills — USE THESE
Skills in ~/.claude/skills (canonical also ~/dev/skills/<name>/SKILL.md; AGENTS.md wins).
Load and follow: general-coding, project-structure, apple-design, write-swift (iOS review only, no compile).
No dedicated Android/Compose or React skill exists. Do not invent skills.
Do NOT load add-modify-codebase SKILL.md. Do not load animation, wiki, grilling, sql, docker, or REST skills.

## User request (final rule, 12:26 AM clarification)
「对于Web GUI和那个，所有的折叠屏、宽屏的展开的侧边栏来说，所有的第一级目录全都应该有一个箭头…向下就是展开submenu，箭头向右就是fold submenu」
Then clarified: 「如果一级按钮没有submenu的话，那么我们就不需要展开，也就是说那个箭头就不需要向下，就只有可能是向右的，只有有子目录的那些箭头，按向那个箭头，它向下的话才可以展开。」

Final rule:
- Every first-level nav item shows an arrow.
- An item with NO submenu ALWAYS shows a RIGHT arrow. It never toggles and never shows a down arrow. Tapping the item or its arrow just navigates.
- ONLY items WITH a submenu toggle: tapping the ARROW switches between right (folded) and down (expanded) and expands or collapses the submenu.
- Scope: the web GUI and the EXPANDED wide/fold sidebar on Android and iOS. Not the collapsed icon rail (that uses smaller submenu icons from the other design).
- Items with a submenu: tapping the row/label should still navigate as web does today unless web already uses the arrow-only as the toggle. If you change web, change it first and then match Android and iOS. Prefer one consistent behavior across all three.
- Don't invent a fake submenu for items that have none.
- Phone modal drawers: keep them consistent if they also show first-level items, but the request is specifically about Web and the expanded wide/fold sidebar. Recommend matching the phone drawer too if it already shows the same first-level rows (it currently shows chevrons on groups).
- Tests must assert: no-submenu items never show a down arrow and don't toggle.

## What to inspect
Web: src/frontend/components/layout/Sidebar.tsx and tests (Sidebar.test.tsx, Layout.test.tsx).
Android: NavigationDestinations / DrawerGroup in MomentoApplication.kt (70a748c / 4603e8f).
iOS: NavigationDrawer.swift.
Document current arrow behavior (which items already have arrows, which don't; click target for toggle vs navigate).

## Design for Codex (minimal)
Specify exact icon, placement, hit target (arrow vs whole row), default open/closed state, and how this coexists with the collapsed-rail child icons (rail has no first-level arrows, or if web collapsed rail has any arrow, say so).
File list (web + Android + iOS + tests). Screenshot plan: expanded pane with arrows on every first-level item, one with a submenu open (down) and one closed (right), plus a no-submenu item that stays right. Web screenshots if practical (Playwright/vite).
