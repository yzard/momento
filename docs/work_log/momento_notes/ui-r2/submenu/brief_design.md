# Momento UI R2.1 — collapsed-rail Timeline submenu design only (Claude Code)

Repo: ~/dev/momento. Do NOT edit source. Do NOT commit or push. A 1.0.28 deploy may be in progress on this repo; only read files.

Write ~/momento_notes/ui-r2/submenu/design.md and ~/momento_notes/ui-r2/submenu/design_status.txt (OK/FAIL + sentence).
In the report, list which skill files you actually opened.

## Installed skills — USE THESE
Your skills live in ~/.claude/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow:
- general-coding
- project-structure
- apple-design
- write-swift (iOS source review only; do not compile)
There is no dedicated Android/Compose or React skill. Do not invent skills.
Do NOT load add-modify-codebase (investigation/design only).
Do not load animation, wiki, grilling, sql, docker, or REST skills.

## User request
In wide-screen collapsed icon rail, Timeline's submenu items should also show on the rail as slightly smaller icons under Timeline. Tapping a small submenu icon goes straight to that item, without needing to expand the sidebar. "这个逻辑是跟那个webgui是一样的。" Use the web GUI's collapsed-sidebar submenu behavior as the EXACT spec.

## What to extract from web (exact spec)
Read src/frontend/components/layout/Sidebar.tsx, Layout.tsx, and related tests (tests/frontend/components/layout/Sidebar.test.tsx etc.).
Document precisely:
1. Which items are the Timeline submenu (Photos, Videos, Screenshots, Documents, or whatever the web actually shows).
2. When they show in the collapsed rail: always, or only when Timeline (or a child) is the active route? What happens when another top-level item is selected?
3. Icon size vs parent Timeline icon (exact Tailwind/CSS classes or pixel sizes).
4. Active highlighting (which icon is highlighted when on Timeline vs on a child, parent vs child).
5. Tooltips / aria-labels / titles.
6. Click behavior: navigate directly; does the rail stay collapsed; does anything expand.
7. Expanded pane behavior (leave it; this request is about the collapsed rail). Note if web also shows submenu differently when expanded.
8. Any other groups (Utility, Admin) that show children in the collapsed web rail — mention them, but the user asked about Timeline; recommend matching web for ALL groups that web already shows, unless web only does Timeline.

Also document current Android and iOS collapsed-rail behavior (from 4603e8f / HEAD): group headers expand the rail instead of showing child icons. File:line.

## Design for Codex
Minimal Android (Compose NavigationDestinations / DrawerGroup in MomentoApplication.kt) and iOS (NavigationDrawer.swift) changes to copy the web spec in the collapsed permanent rail only. Phone modal drawer unchanged. Persistence keys unchanged. Toggle stays at the bottom (R2). No Sign out in the sidebar.

File list, instrumented test plan (submenu icons present in collapsed rail at 1024x713; tapping one navigates; screenshot landscape-rail-submenu.png), iOS source-only test updates. No web code change unless you find a bug; say so.
