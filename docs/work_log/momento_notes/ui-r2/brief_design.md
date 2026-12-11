# Momento UI R2 — design only (Claude Code)

Repo: ~/dev/momento at 7553fca (= origin/main, clean). Read AGENTS.md.
Do NOT edit source. Do NOT commit or push. Write findings to ~/momento_notes/ui-r2/design.md and one-line status to ~/momento_notes/ui-r2/design_status.txt (OK/FAIL + sentence).

## Installed skills — USE THESE
Your skills live in ~/.claude/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow these that apply:
- general-coding
- project-structure
- apple-design
- write-swift (for iOS source review only; do not compile)
There is no dedicated Android/Compose or React skill installed. Do not invent skills.
Do NOT load add-modify-codebase (this is investigation/design only).
Do not load animation, wiki, grilling, sql, docker, or REST skills.

## User request (verbatim intent)
Remove the Sign out button at the bottom of the sidebar, because Settings already has it. In wide/permanent sidebar (unfolded fold or large landscape), the collapse/expand toggle is currently at the top — move it to the same bottom slot where Sign out was. It must work in both the expanded pane and the collapsed icon rail. Saved collapsed state stays. Apply consistently on Android, iOS, and web if web has the same layout.

## What to locate (file:line)
1. Sign out in Android MainNavigationDrawer / NavigationPane / rail, and in the modal drawer.
2. The collapse/expand chevron currently at the top of the permanent pane/rail.
3. Settings Sign out on Android (confirm it exists and how tests cover it).
4. Same for iOS: NavigationDrawer.swift, MainShell.swift; Settings Sign out.
5. Web: src/frontend/components/layout/Sidebar.tsx and Layout.tsx — does it have Sign out at the bottom AND a collapse toggle at the top? If yes, propose the same move. If not, say exactly why web should stay unchanged.

Also note existing tests that mention Sign out / logout / Collapse / Expand / rail toggle, including AdaptiveNavigationInstrumentedTest.kt, Layout.test.tsx, PhysicalBrowsingTests.swift, Settings tests.

## Design
Minimal change. Keep glass, insets, persistence keys (navigation_rail_collapsed / navigation.railCollapsed / momento.sidebarCollapsed). Default collapsed stays. Phone modal drawer: just remove Sign out; no toggle belongs there.

Write a Codex file list and a screenshot/test plan into design.md.
