# Momento iOS retest @ 179b7de (MacBook Pro)

Do ALL build/test/simulator work yourself. No confirmation questions.
NEVER commit, NEVER push, NEVER deploy, NEVER contact Arch or any other machine. No Claude Code.
Prefer installed skills in ~/.codex/skills (write-swift, apple-design, general-coding).
Authoritative report: `/Users/zyin/dev/momento_verify_179b7de_shots/REPORT.md` (write incrementally).
Final CLI message = short summary only. Work dir for logs: `/Users/zyin/dev/momento_verify_179b7de_work/`.

## State (supervisor already did this)
- Checkout `/Users/zyin/dev/momento`, main, HEAD = 179b7de39f53168c8170c87146ba463983c20348 (origin/main), working tree CLEAN.
- My earlier 6 local fixes are in `git stash@{0}` ("ios-7553fca-local-fixes") and /Users/zyin/dev/momento_verify_7553fca_shots/fixes.diff. They were upstreamed in 8132e1d. DO NOT apply the stash and DO NOT drop it.
- Xcode 27.2, xcodegen present. Sims: iPhone 17 Pro, iPad Pro 13-inch (M5), iOS 26.4 runtime. Create DISPOSABLE simulators of those models for screenshot runs (as the previous round did) and delete them at the end.
- Earlier round's helper (reference only, adapt freely): /Users/zyin/dev/momento_verify_work/Verification7553Tests.swift and capture.sh. It was a temporary UITest copied into tests/ios/UI/App/ and removed afterwards; do the same, and leave the repo with NO diff when done (git status clean, stash intact).
- Fixture server: tests/ios/UI/fixture_server.py (user ios-test / password fixture-only). Never use real credentials/servers.
- Follow AGENTS.md: TMPDIR/TEMP/TMP under repo build/tmp.

## Step A: run `./build_ios.sh verify` WITHOUT any local fixes (tee to work dir verify.log)
Expected failures only (known): LaunchTests/testBLibraryKeepsDataAcrossNavigationAndAlbumEditing (mapCluster.fixture timeout, map shows Asia vs NY marker) and LaunchTests/testCSettingsRowsAndChoicesPreserveAccount (Settings jumps to Timeline after Photos permission denied). Report ANY other failure, plus exact counts (python tests, distinct tests passed/failed/skipped, unit counts) and xcresult path. If the build does NOT compile, re-apply ONLY the minimal still-needed fixes (from `git stash show -p stash@{0}` / fixes.diff by hand), report exactly which and the diff, then continue. Do not drop the stash.

## Step B: simulator screenshots (PNG under /Users/zyin/dev/momento_verify_179b7de_shots/, plus preview-*.jpg <1.5MB each). Mark each check PASS/FAIL in REPORT.md with evidence.
Source facts (src/ios/App/NavigationDrawer.swift, MainShell.swift): leaf rows Albums/Map/Places/Faces/Trash have a trailing right chevron (leafArrow) and navigate on tap; groups Timeline/Utility/Admin have a separate arrow button (id `nav.arrow.<Title>`, value Expanded/Collapsed) that toggles; tapping the group row (`nav.<Title>`) navigates. Rail toggle id `navigationRailToggle` (label "Collapse navigation"/"Expand navigation"), placed below Settings at bottom. Logout row removed from drawer; Sign out is `signOut` button in Settings, confirm via `confirmSignOut`. Admin group only for role admin (fixture user is admin; Utility needs deduplicate capability, fixture provides it).

Checks:
1. Compiles with NO local fixes (from Step A).
2. iPhone (compact) drawer: full height edge to edge incl. safe areas, square corners, not floating card; NO Sign out/Logout in the drawer (`nav.Logout` absent); Sign out exists in Settings and works against the fixture (tap signOut -> confirmSignOut -> login screen; screenshot login screen). Leaf items (Albums, Map, Places, Faces, Trash) always show a RIGHT arrow, never toggle/change arrow; tapping navigates. Groups (Timeline, Utility, Admin): tapping the arrow toggles; arrow is right when folded and down when open (check both states, via accessibilityValue + screenshots; screenshot a folded and an open state for each group, e.g. Utility and Admin start folded, Timeline starts open); tapping the row itself navigates. Take screenshots of: drawer initial, Utility opened, Admin opened, Timeline folded.
3. iPad collapsed rail (80pt): Timeline children (Photos, Videos, Screenshots, Documents) show as smaller icons (compact); tapping one navigates AND rail stays collapsed; toggle is at the bottom (where Sign out used to be; below Settings); NO stale label immediately after tapping the toggle — take the screenshot IMMEDIATELY after the tap (no sleep; use XCUIScreen.main.screenshot() right after tap and/or `xcrun simctl io <udid> screenshot` right after, and also record toggle.label immediately after the tap); collapsed state persists after terminate+relaunch (screenshot). Also check collapsed group arrows behavior, record what you see.
4. iPad expanded pane (280pt): same arrow rules (leaf right arrows, group arrows right/down, row navigates), toggle at bottom. Screenshots in portrait and landscape.
5. DatePicker (Timeline date button -> Jump to date -> Date popup -> month/year wheel) looks fine on phone and iPad: screenshots incl. year wheel.

Previews: JPEG <1.5MB each named preview-*.jpg in the shots dir. Also write a stable file list in REPORT.md.

## Wrap-up
- Verify `git status --short` is empty and `git stash list` still shows ios-7553fca-local-fixes; record `git rev-parse HEAD`.
- Delete disposable simulators (and shut down any booted sims you used), kill fixture server(s); confirm none left (`xcrun simctl list devices | grep Booted`, `pgrep -lf fixture_server`).
- REPORT.md: SHA, stash status, build/test results+counts, screenshot paths, PASS/FAIL per check (1-5) with evidence, any local fixes needed (full diff, NOT PUSHED), anything unexpected.
