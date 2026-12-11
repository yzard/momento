# Momento iOS retest @ afd6fcb (MacBook Pro)

Do ALL build/test/simulator work yourself. No confirmation questions.
NEVER commit, NEVER push, NEVER deploy, NEVER contact Arch. No Claude Code.
Prefer ~/.codex/skills (write-swift, apple-design, general-coding) when relevant.
Authoritative report: `/Users/zyin/dev/momento_verify_afd6fcb_shots/REPORT.md` (incremental).
Work logs: `/Users/zyin/dev/momento_verify_afd6fcb_work/`. CLI last message = short summary.

## State (supervisor already done)
- Checkout `/Users/zyin/dev/momento`, main, HEAD = `afd6fcbc58836cf6e8c95c68876c00bc0b940def` (“Fix iOS rail toggle stale collapse label”), tree CLEAN, on origin/main.
- Stash `stash@{0}: On main: ios-7553fca-local-fixes` MUST remain; DO NOT apply or drop.
- Fix content: MainShell.toggleRailCollapsed uses Transaction(animation:nil)+disablesAnimations; NavigationDrawer rail toggle has `.id(collapsed)`; PhysicalBrowsingTests asserts collapsed width ≤80 / expanded >80.
- Xcode 27.2 / xcodegen present. Use disposable iPhone 17 Pro + iPad Pro 13" (M5) sims for captures; delete at end.
- Prior helper reference (adapt): `/Users/zyin/dev/momento_verify_179b7de_work/Verification179Tests.swift` + capture.sh. Temporary UITest under tests/ios/UI/App/ is OK if REMOVED before finish so `git status --short` is empty and stash intact.
- Fixture: tests/ios/UI/fixture_server.py (ios-test / fixture-only). No real credentials. TMPDIR under build/tmp per AGENTS.md.

## Step A — compile + verify (NO local fixes, do NOT apply stash)
Run `./build_ios.sh verify`, tee to work dir. Known expected failure: LaunchTests mapCluster.fixture (Asia vs NY). Report python counts, distinct passed/failed/skipped, any OTHER failures, xcresult path. If it does not compile, re-apply only the minimal still-needed fix from the stash/diff, report exact diff, then continue — but do not drop the stash.

## Step B — screenshots → `/Users/zyin/dev/momento_verify_afd6fcb_shots/` + preview-*.jpg <1.5MB. PASS/FAIL each check with evidence. Supervisor will visually inspect key immediate shots.

### Check 1
Compile + verify results from Step A (no local fixes).

### Check 2 — iPad immediate toggle (Reduce Motion OFF)
On iPad permanent rail: keep the pointer/finger STILL over the bottom `navigationRailToggle`. Perform ≥5 full collapse↔expand cycles (10 taps). After EACH tap, take a screenshot IMMEDIATELY (no sleep between tap and XCUIScreen.main.screenshot / simctl screenshot). Also record `toggle.label` immediately after each tap. Name files like `ipad-toggle-cycleNN-{collapse,expand}-immediate.png`.
PASS only if NONE of the immediate shots show: (a) clipped “Co…” remnant of “Collapse navigation”, or (b) a chevron without its label text when the pane is expanded (or missing Expand label when collapsed). Accessibility-only correctness is NOT enough if pixels are stale.

### Check 3 — same as check 2 with Reduce Motion ON, then OFF again
simctl ui does NOT expose Reduce Motion. Enable it on the disposable iPad by writing the Accessibility preference, e.g.:
  `xcrun simctl spawn <UDID> defaults write com.apple.Accessibility ReduceMotionEnabled -bool true`
(and/or edit that device’s `…/Library/Preferences/com.apple.Accessibility.plist`), then relaunch the app (or reboot the sim if needed so the setting takes effect). Confirm Reduce Motion is on (read back the default / plutil). Repeat ≥5 collapse↔expand cycles with immediate screenshots (`ipad-reducemotion-on-cycleNN-…`). Then set Reduce Motion OFF (`-bool false`), confirm readback, relaunch, and repeat ≥5 cycles (`ipad-reducemotion-off-cycleNN-…`). Leave Reduce Motion OFF at the end. Document the exact commands used.

### Check 4 — VoiceOver / focus after remount
After `.id(collapsed)` remounts the toggle, focus should behave sensibly. Do whatever is feasible WITHOUT a desktop Accessibility Inspector GUI if unavailable:
- XCUITest: after each toggle, assert `navigationRailToggle` still exists, isHittable, has the correct label, and remains the focused/selected control if you can query focus (e.g. `app.buttons["navigationRailToggle"].hasFocus` if available on this XCTest / iOS 26, or record accessibilityElement / debugDescription around the toggle before/after).
- Optionally enable VoiceOver via Accessibility prefs (`VoiceOverTouchEnabled` / similar) only if you can drive and restore it cleanly; if not, say so.
In REPORT.md: exact method used, what you observed (does the toggle remain findable/hittable with correct label after remount? any focus loss?), and hard limits of simulator automation.

### Check 5 — persistence + nav rules unchanged
- iPad: collapse, terminate+relaunch → still collapsed (screenshot). Expand similarly if useful.
- Collapsed rail: Photos/Videos/Screenshots/Documents appear as smaller/compact icons; tapping one navigates and rail stays collapsed (screenshots).
- iPhone drawer + iPad expanded: leaf items (Albums/Map/Places/Faces/Trash) keep right arrows and navigate; groups Timeline/Utility/Admin: arrow toggles (right folded / down open), row tap navigates. Spot-check with a few screenshots (need not re-prove every leaf if prior round’s method is reused, but show enough evidence).
- Width assertions from the new PhysicalBrowsingTests (collapsed ≤80, expanded >80) should hold; record measured widths if easy.

### Check 6 — optional web
https://photos.zhuoyin.info Settings Sign out: ONLY if readable without login. Do NOT enter credentials. Supervisor probe: the site is an SPA shell; Settings needs auth → mark **NOT CHECKED (login required)** unless you find a public page proving Sign out moved to Settings.

## Wrap-up
- `git status --short` empty; stash list still shows ios-7553fca-local-fixes; record full HEAD SHA.
- Delete disposable sims; shut down booted sims you used; kill fixture servers. Confirm no Booted / no fixture_server.
- REPORT.md: SHA, tree/stash, build/test counts, PASS/FAIL for checks 1–6 with evidence paths, any local fixes (full diff, NOT PUSHED).
