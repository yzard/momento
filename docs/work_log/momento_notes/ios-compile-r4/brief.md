# iOS Xcode 27.2 compile fix (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento at afd6fcbc58836cf6e8c95c68876c00bc0b940def (= origin/main, clean).
Read AGENTS.md. iOS source only.

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins). Load:
- write-swift
- add-modify-codebase
- general-coding
- code-formatting
- project-structure
- apple-design (only if a tiny UI-adjacent choice comes up; this is a type-check workaround)
List exact skill files opened in the report.

## Bug
Mac retested afd6fcb: iPad rail toggle stale render is FIXED. But afd6fcb does not compile on Xcode 27.2.
MainShell.swift:113 (drawer at ~108 on current tree) fails with "failed to produce diagnostic for expression" on:
  toggleRail: permanent ? toggleRailCollapsed : nil
Same class of error as the earlier openLibrary typed-closure fix (already hoisted correctly at pages()).

## Required change — apply exactly in spirit
In drawer(width:permanent:), hoist a typed local, then return NavigationDrawer:

```
let toggleRail: (() -> Void)? = permanent ? { toggleRailCollapsed() } : nil
return NavigationDrawer(
    selected: selected,
    collapsed: permanent && railCollapsed,
    toggleRail: toggleRail,
    select: { selected = $0; navigationOpen = false }
)
```
Keep the existing .frame and .background modifiers on that returned view. Do not change toggleRailCollapsed() itself. Keep persistence, .id(collapsed), disablesAnimations, identifier, etc.

With this change the Mac already got 97 passed, 1 failed (known mapCluster LaunchTests issue). Do NOT try to fix that test.

## Scan
Scan src/ios and tests/ios for any other `cond ? funcRef : nil` (or similar untyped function-reference-or-nil) closure arguments and type them the same way.
A pre-scan found:
- MainShell.swift:108 — THIS is the bug. Fix it.
- MainShell.swift:126 — already typed: `let openLibrary: (@MainActor () -> Void)? = permanent ? nil : { @MainActor in navigationOpen = true }`. Leave as-is unless you find it still untyped.
- PhotoOriginalIdentityTests.swift:55 `count == 1 ? first : nil` — Collection first element, not a function ref. Leave unless you confirm it is a func ref.
- MediaGrid.swift:27 `? image : nil` — value, not func ref. Leave.
Document every candidate you considered and whether you changed it.

## Rules
- Minimal, SwiftUI-safe. iOS source only (tests/ios only if a scan hit requires it).
- No Android/web/backend changes. Do not bump src/android/version.txt (stays 1.0.29).
- Do NOT try to build or UI-test iOS on Arch. Do not message MacBook Pro.
- Do NOT deploy, retag, or touch NAS/Docker/Hub. This is an iOS-only compile fix; 幕僚长 said no deploy unless the process would retag because HEAD moved — it should not. Just commit and push.
- Never print credentials.

## Commit + push
Commit on local main, e.g. `Fix iOS rail toggle closure for Xcode 27.2`.
Then `git push origin main` as a normal fast-forward over SSH (no force). gh yzard token may be expired; use git SSH.
Confirm after: origin/main == HEAD, not a force, log shows afd6fcb..NEW.

## Report
Write ~/momento_notes/ios-compile-r4/report.md and status.txt (OK/FAIL + sentence):
- new SHA and what changed
- every file touched
- every other cond ? funcRef : nil site found and whether changed
- confirmation of fast-forward push, no force
- clearly state no deploy / no retag
- skills opened
