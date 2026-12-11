# Momento iOS sidebar background screenshots @ b2f220b

Do ALL simulator work yourself. No confirmation questions.
NEVER change application source in /Users/zyin/dev/momento. NEVER commit, push, deploy, or contact Arch. No Claude Code.
A temporary screenshot XCTest under tests/ios/UI/App/ is allowed ONLY if you delete it before finish so `git status --short` is empty and the stash is untouched.
Prefer ~/.codex/skills (write-swift, apple-design) if useful.
Authoritative report: `/Users/zyin/dev/momento_ios_sidebar_bg_shots/REPORT.md`.
Work logs: `/Users/zyin/dev/momento_ios_sidebar_bg_work/`. CLI last message = short summary.

## State (supervisor already confirmed)
- Checkout `/Users/zyin/dev/momento`, main, HEAD = `b2f220b57173655b8c3c4d91141e48a880a50597`, tree CLEAN.
- Stash `stash@{0}: On main: ios-7553fca-local-fixes` MUST remain; do not apply or drop.
- App theme: AppModel.theme UserDefaults key `appearance`, default `"system"`. MomentoApp applies `.preferredColorScheme` when theme is light/dark; `"system"` follows the simulator appearance. Settings has Appearance picker id `appearanceSettings`. Prefer `xcrun simctl ui <udid> appearance light|dark` with default system theme. If the app ignores it, say so and capture light only. Restore appearance to **light** at the end.
- Drawer background in MainShell: `Color.clear.glassEffect(.regular, in: .rect).ignoresSafeArea(...)`.
- Fixture: tests/ios/UI/fixture_server.py, user `ios-test` / password `fixture-only`. No real credentials. TMPDIR under repo `build/tmp`.
- Use disposable iPad Pro 13-inch (M5) and iPhone 17 Pro sims (iOS 26.4). Delete them afterwards.
- Prior helpers (reference only, adapt): `/Users/zyin/dev/momento_verify_b2f220b_work/` and earlier Verification* tests. Do not leave any of those files in the repo.

## Goal
Capture screenshots to judge whether the sidebar/rail/drawer **background blends with the main content as one continuous color** (Google Photos style) or sits as a **distinct panel**. Every shot MUST frame BOTH the sidebar and part of the populated content area (fixture teal photo tiles). Sign in with the fixture so the Timeline grid is visible.

## Captures (full-resolution PNGs in `/Users/zyin/dev/momento_ios_sidebar_bg_shots/`)
Light mode (required):
1. `ipad-collapsed-light.png` — iPad permanent rail, icons only (~80pt)
2. `ipad-expanded-light.png` — iPad expanded pane (~280pt)
3. `iphone-drawer-light.png` — iPhone modal drawer open

Dark mode (if supported / system appearance is honored):
4. `ipad-collapsed-dark.png`
5. `ipad-expanded-dark.png`
6. `iphone-drawer-dark.png`

Also write JPEG previews `<1.5MB` named `preview-*.jpg` in the same directory (useful even if PNGs are small).

Method:
- Confirm light: `xcrun simctl ui <udid> appearance light`, launch, capture the three layouts.
- Then `xcrun simctl ui <udid> appearance dark`, relaunch or wait for the change, confirm the UI actually went dark (if it stays light, document that and skip remaining dark shots). Capture the three dark layouts.
- Restore `appearance light` on every sim you used before deleting them.
- For iPad: start expanded or collapsed via `navigationRailToggle` as needed. Keep Timeline visible with fixture photos.
- For iPhone: tap Library to open the drawer; leave Timeline content visible to the right of the drawer.
- Full-screen `xcrun simctl io <udid> screenshot` or `XCUIScreen.main.screenshot()` is fine (status bar may be included). Do not crop away the content area.

## Wrap-up
- `git status --short` empty; stash intact; HEAD still b2f220b.
- Delete disposable sims; no Booted devices; no fixture_server; appearance restored to light before deletion.
- REPORT.md: HEAD SHA, tree/stash, whether dark mode is supported, file list, how appearance was set, any issues. Do not invent RGB analysis — the supervisor will sample pixels and describe blend vs distinct.
- No source changes, **NOT PUSHED**.
