# iOS rail toggle stale visual — design only (Claude Code LEADS)

Repo: ~/dev/momento at 5d25238 (= origin/main, clean). Do NOT edit source. Write ~/momento_notes/ui-r3/ios-toggle/design.md and design_status.txt (OK/FAIL + sentence). List skill files opened.

## Installed skills — USE THESE
~/.claude/skills or ~/dev/skills/<name>/SKILL.md (AGENTS.md wins). Load:
- apple-design
- write-swift
- general-coding
- project-structure
- code-formatting (if relevant to the design notes)
Do NOT load add-modify-codebase SKILL.md (design only). You may read references/client-navigation.md if linked. Do not invent skills.

## Bug (Mac retest of 179b7de / still relevant on HEAD)
iPad rail collapse/expand toggle has a stale visual for ~1s after tap:
- After collapsing: clipped "Co…" remnant of "Collapse navigation" visible in the 80pt rail.
- After expanding: old right chevron with no label.
Accessibility label is already correct immediately → visual/layout/transition only.

Current code:
- MainShell.swift: `drawer(width: railCollapsed ? 80 : 280)`, `collapsed: permanent && railCollapsed`, toggle `railCollapsed.toggle()`. Width likely animates via ambient animation while content updates.
- NavigationDrawer.swift footer toggle: `label(title, icon: collapsed ? "chevron.forward" : "chevron.backward", compact: false, ...)`. label() already hides Text when `collapsed`, but has `.transaction { $0.animation = nil }` only on the Button — not enough; parent width still animates with the old/new content mismatched during the layout transition. We previously killed toggle animation; still broken.

## Design a minimal SwiftUI-safe fix
Prefer discrete state swap over fighting animations. Likely combination:
1. Snap drawer width (no animation on railCollapsed width change), and/or
2. Remount toggle with `.id(collapsed)`, and/or  
3. Pass `compact: collapsed` and ensure collapsed visual is icon-only with accessibilityLabel only, and/or
4. Toggle via `withTransaction { $0.disablesAnimations = true } { railCollapsed.toggle() }`

Respect accessibilityReduceMotion. Keep identifier `navigationRailToggle`, bottom placement, persistence key. No Android/web changes.

Write exact file:line edits for Codex. Note Arch cannot build iOS — verification = Mac Xcode later.
