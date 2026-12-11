# Momento UI R4 — iOS design only (Claude Code), added to the same batch

Repo: ~/dev/momento. Read AGENTS.md.
HEAD may still be b2f220b with Android/web work uncommitted or already committed locally by a concurrent Codex job. Read iOS sources as they are; do not wait, and do not touch Android/web files or any source.
Do NOT edit source. Do NOT commit or push. Do NOT deploy. Do NOT build or UI-test iOS on Arch. Do not contact MacBook Pro or any other machine.

Write findings to ~/momento_notes/ui-r4/ios_design.md and one-line status to ~/momento_notes/ui-r4/ios_design_status.txt (OK/FAIL + sentence).

## Installed skills — USE THESE
Your skills live in ~/.claude/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow:
- apple-design
- write-swift
- add-modify-codebase (also skim references/client-navigation.md; if it does not apply because this is a restyle only, say so)
- general-coding
- code-formatting
- project-structure
Do not invent skills. Do not load animation, wiki, grilling, sql, docker, or REST skills.
In ios_design.md, list the exact skill files you opened.

## User decision (do this)
Make the iPad / regular-size-class permanent sidebar one continuous background with the content. Keep the iPhone compact drawer as a floating glass overlay.

Mac measurements of the current iPad rail/pane at b2f220b: it uses `Color.clear.glassEffect(.regular, in: .rect)`, so it renders as a distinct column.
- Light: rail ~RGB(251,252,251) or pane ~RGB(250,250,250) on white, hard edge.
- Dark: rail ~RGB(27,27,27) or pane ~RGB(15,15,15) on black, plus a 2px lighter hairline.
To match Google Photos: drop the glass fill on the permanent rail/pane, use the same background color as the content, and in dark mode also remove that edge hairline. Do not change the iPhone drawer (translucent glass + dimming scrim is intended).

This is the iOS counterpart of the Android/web design in ~/momento_notes/ui-r4/design.md (permanent continuous; modal/compact stays a sheet). Align in spirit, but implement with SwiftUI-safe, minimal iOS code. Do not copy Android types or rewrite NavigationDrawer structure unnecessarily.

## What to locate (file:line)
1. Where the permanent rail (collapsed) and pane (expanded) apply `glassEffect`, a background, a separator/hairline, or a clip/overlay that would produce the 2px lighter dark-mode edge. Likely MainShell.swift `drawer(width:permanent:)` and/or NavigationDrawer.swift.
2. The content-area background token/color so the permanent sidebar can use the same one (not a guessed hardcoded RGB).
3. The compact/iPhone modal drawer path: glass + scrim. Confirm how `permanent` is chosen (`horizontalSizeClass == .regular && width >= 600` or equivalent) so the change is gated on permanent only.
4. Existing tests that mention the drawer/rail background or glass (source-only review; do not run). Say whether any test source should be updated.

## Design
Minimal, SwiftUI-safe. iOS source only (plus test source if needed). Keep widths, toggle, persistence, selected highlight, and the earlier typed `toggleRail` hoist.
Permanent: no glass fill; background equals content; no dark-mode edge hairline.
Compact drawer: unchanged glass + scrim.
Write a Codex file list (exact files, exact modifier changes, what not to touch) into ios_design.md. Note that Codex must not build or test iOS on Arch.

## Implement constraints to restate for Codex
- Additional local commit(s) on main, fast-forward-able from b2f220b (Android/web commits may already be on main). Do NOT push. Do NOT deploy.
- Do not bump Android version for this iOS-only commit. (The Android work in this batch already bumps to 1.0.30 if an Android client change ships.)
- Do not build or UI-test iOS. Do not contact the Mac.
