# Momento iOS verify @ 7553fca (MacBook Pro)

Do ALL coding/build/test/sim work yourself. No confirmation questions.
NEVER push, NEVER commit to remote, NEVER deploy, NEVER contact Arch or any other machine.
Local minimal fixes only if build/tests fail; capture full `git diff` and leave uncommitted.
Prefer installed Codex skills when relevant: `write-swift`, `apple-design`, `add-modify-codebase`, `general-coding` (under ~/.codex/skills → /Users/zyin/dev/skills).
Authoritative report: `/Users/zyin/dev/momento_verify_7553fca_shots/REPORT.md` (write incrementally).
CLI `-o` last message = short summary only; put detail in REPORT.md.

## Context (already done by supervisor)
- Checkout: `/Users/zyin/dev/momento` on branch `main`
- HEAD already at `7553fca570d9e2bef96812b04fc1f91ceb5da06d` (“Bump Android client to 1.0.27”)
- Parent of iOS nav/date-picker fix: `8258a07` (“Fix date picker year overlay and adaptive edge-to-edge navigation”)
- Changed iOS files: `src/ios/App/MainShell.swift`, `src/ios/App/NavigationDrawer.swift`, `src/ios/Feature/Library/TimelineView.swift`, `tests/ios/UI/App/PhysicalBrowsingTests.swift`
- Working tree was clean before this task; do not discard unrelated local work if any appears
- iOS entrypoints: `./build_ios.sh`, `AGENTS.md`, `docs/ios-client.md`, `src/ios/project.yml`
- Fixture UI server: `tests/ios/UI/fixture_server.py` (credentials ios-test / fixture-only; server URL from fixture port)
- Available sims: iPhone 17 Pro `FA03F6F9-C911-43EE-BA58-D67E15408FC2`; iPad Pro 13-inch (M5) `9D53AB60-0C6A-47FA-8AD7-78BAC1FC7634` (use these or equivalents)
- Xcode 27.2, xcodegen 2.46.0 present

## Goals
1. Build + run unit/UI tests via `./build_ios.sh verify` (or equivalent documented flow). Report exact commands and pass/fail counts.
2. Phone-size simulator: modal navigation drawer reaches top and bottom edges past safe areas; square corners; NOT a rounded floating card.
3. Regular width (iPad landscape AND portrait): permanent left rail; can collapse to icons-only; collapsed state persists after app relaunch (`@AppStorage("navigation.railCollapsed")`).
4. With permanent rail: report what TimelineView “Library” button does now (code already sets `openLibrary` to nil when permanent — confirm in UI: hidden vs navigates somewhere).
5. System DatePicker (Timeline filters / Jump to date, including year overlay) still looks fine.
6. Screenshots for each case under `/Users/zyin/dev/momento_verify_7553fca_shots/` via `xcrun simctl io <udid> screenshot` (and/or UITest PNG writes). Also write JPEG previews <1.5MB each into that same shots dir (named `preview-*.jpg`).
7. Write REPORT.md covering: checkout path + HEAD SHA, worktree/dirty status, build/test results, screenshot paths, Library button behavior, drawer/rail/DatePicker findings, any local fixes (full diff, not pushed).
8. Restore sims sensibly afterward (shutdown fine). Do not leave fixture servers orphaned.

## Important implementation notes
- `build_ios.sh verify` clears `build/ios` on exit — for interactive screenshots, either (a) run a dedicated build that keeps DerivedData, or (b) regenerate + build again after verify, or (c) embed screenshot capture inside a temporary local UITest that writes PNGs to the shots directory before cleanup. Prefer not permanently changing tracked sources; a temporary local-only UITest under `tests/ios/UI/` is OK if you revert/delete it before finishing OR leave it uncommitted and document the diff.
- Use fixture server for login; never create real accounts or use real credentials.
- Keep TMPDIR under repo `build/tmp` as AGENTS.md requires when running host tools.
- Default verify destination is `platform=iOS Simulator,name=iPhone 17 Pro`.
- For iPad regular-width: use iPad Pro 13-inch; test both landscape and portrait orientations.
- Accessibility ids useful for automation: `libraryNavigation`, `navigationRailToggle`, `shellLibrary`, `timelineDate`, `Library` button, `nav.*`.

## Suggested steps
1. Confirm `git status` / `git rev-parse HEAD` / note any dirtiness. If unexpected dirty/unpushed work appears that is NOT yours, STOP and report — do not reset/stash-drop.
2. Read `build_ios.sh`, relevant parts of MainShell/NavigationDrawer/TimelineView, and LaunchTests/PhysicalBrowsingTests.
3. Run `./build_ios.sh verify` (tee log to `/Users/zyin/dev/momento_verify_work/verify.log`). Record pass/fail counts from xcodebuild output / xcresult.
4. Visual verification on sims with fixture:
   - Start fixture_server, build+install Momento to iPhone 17 Pro and iPad Pro 13".
   - Sign in (server=fixture origin, user=ios-test, password=fixture-only).
   - iPhone: open Library drawer; screenshot open drawer (edge-to-edge check); note corner radius vs floating card.
   - iPhone: open timeline date / filters → DatePicker with Jump to date; screenshot year overlay if visible.
   - iPad portrait: confirm permanent rail, Library button absent on Timeline; screenshot.
   - iPad: collapse rail to icons; screenshot; terminate+relaunch; confirm collapsed persisted; screenshot.
   - iPad landscape: same rail present; screenshot.
5. Compress JPEG previews (<1.5MB) beside the PNGs: `preview-iphone-drawer.jpg`, `preview-iphone-datepicker.jpg`, `preview-ipad-rail-expanded.jpg`, `preview-ipad-rail-collapsed.jpg`, `preview-ipad-landscape.jpg`, etc.
6. Finalize REPORT.md. Put any fix diff in REPORT.md and `/Users/zyin/dev/momento_verify_work/fixes.diff`.
7. Shutdown simulators; kill fixture server; leave repo without pushed commits (local fix diffs OK uncommitted — prefer revert temporary test helpers if possible, but document either way).

## Deliverable checklist for REPORT.md
- Checkout path + full HEAD SHA + whether worktree used + any pre-existing local work
- Build command(s) + test command(s) + pass/fail counts
- Findings for drawer / rail / Library button / DatePicker
- Mac screenshot paths + preview JPEG paths
- Any fixes (full diff) and explicit “NOT PUSHED”
