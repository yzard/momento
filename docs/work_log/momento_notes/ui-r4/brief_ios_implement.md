# Momento UI R4 — iOS implement (Codex astra, model gpt-6.2-astra)

Repo: ~/dev/momento. Local main should be at e047afe452816f1e70223296f9d4cb6d9f908548 (ahead of origin/main b2f220b by two Android/web commits). Confirm the tree is clean before you edit. Read AGENTS.md.
Follow the iOS design exactly: ~/momento_notes/ui-r4/ios_design.md

This is an additional local commit in the same sidebar-background batch. Do not redo the Android/web work.

## Installed skills — USE THESE
Skills live in ~/.codex/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow:
- apple-design
- write-swift
- add-modify-codebase (also read references/client-navigation.md; the design says it does not apply because this is a restyle only — confirm in the report)
- general-coding
- code-formatting
- project-structure
Do not invent skills. Do not load animation, wiki, grilling, sql, REST, fastapi, or docker-build.
In the report, list the exact skill files you opened.

## Standing rules — MUST FOLLOW
- One additional local commit on main, on top of e047afe, fast-forward-able from b2f220b. Suggested subject: "Make the iPad navigation rail share the content background".
- **Do NOT push. Do NOT deploy. Do not build or retag Docker images.**
- **Do NOT build, compile, or UI-test iOS on Arch.** Do not contact MacBook Pro or any other machine. No Swift toolchain run. Verify by source review and git diff.
- Do not bump Android version (this commit is iOS-only; 1.0.30 is already in e047afe).
- Do not edit Android, web, tests/ios, docs, NavigationDrawer.swift, or anything except the one specified hunk.
- After the commit: write ~/momento_notes/ui-r4/ios_implement_report.md and ~/momento_notes/ui-r4/ios_implement_status.txt (OK/FAIL + sentence).

## Change (design §6 — apply exactly)
Only `src/ios/App/MainShell.swift`. Replace the background at drawer(width:permanent:) (around lines 114-117) with:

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

Keep the typed toggleRail hoist, frames, widths, toggle, persistence, selected highlight, footer Divider, compact drawer glass+scrim, and all other MainShell behavior.

## Report contents
parent SHA (e047afe), new local SHA, exact diff summary (why glass and the dark hairline are gone on the permanent sidebar only; compact drawer unchanged), files changed, confirmation no tests/ios edits and no iOS build, confirmation nothing pushed or deployed, skills opened.
