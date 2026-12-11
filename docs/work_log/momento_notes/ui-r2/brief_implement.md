# Momento UI R2 — implement (Codex astra, model gpt-6.2-astra)

Repo: ~/dev/momento @ 7553fca (= origin/main, clean). Read AGENTS.md.
Follow the design exactly: ~/momento_notes/ui-r2/design.md

## Installed skills — USE THESE
Skills live in ~/.codex/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow these that apply:
- add-modify-codebase
- project-structure
- general-coding
- code-formatting
- apple-design
- write-swift (edit Swift source only; do NOT compile or test iOS)
- docker-build (only if you touch Docker; you should not)
There is no dedicated Android/Compose or React skill installed. Do not invent skills.
Do not load animation, wiki, grilling, sql, REST, or fastapi skills.
In implement_report.md, list the exact skill files you opened.

## Standing rules
- Do NOT push. Do NOT deploy. Do NOT bump src/android/version.txt (stays 1.0.27 until a later deploy step).
- Do NOT touch NAS/Caddy/docker registry/signing keys/DB snapshots. Never print credentials.
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java.
- iOS: make the Swift source + test source changes; do NOT try to build/test iOS.
- Do not change the backend. Do not change web source (see design §3).
- After verify: commit to local main with a clear message. Write ~/momento_notes/ui-r2/implement_report.md and ~/momento_notes/ui-r2/implement_status.txt (OK/FAIL + sentence). Screenshots under ~/momento_notes/ui-r2/shots/ (not dist/build).

## Changes (from design.md — follow it)
### Android — MomentoApplication.kt only (plus tests)
- Remove sidebar Logout from NavigationDestinations (all modes: pane, rail, modal drawer). Drop logout param and unused Logout icon import. Keep performLogout for Settings. Optional: remove the now-useless drawerState.close() in performLogout.
- Move collapse/expand toggle from the header to the bottom slot after Settings, using DrawerItem, only when toggleRail != null (permanent pane and rail). Modal has no toggle.
- Collapsed rail header shows the brand mark alone, centered. Expanded/modal header shows brand + "Momento" with 24dp padding. Persistence key and default unchanged.
- Settings Sign out (AccountSettingsSection) stays, with confirmation dialog.

### iOS — NavigationDrawer.swift and MainShell.swift only (plus test source)
- Remove logout param and the Logout button. Move the toggle block unchanged into the bottom VStack after Settings (keep identifier navigationRailToggle and a11y labels). Header already shows brand when collapsed.

### Web — NO CODE CHANGE
Reasons (must restated in the report):
1. The collapse toggle is already at the bottom (Sidebar.tsx SidebarCollapseButton).
2. Web Settings has no Sign out. Removing the sidebar Logout icon would leave web with no sign-out path. The user's reason was "Settings already has it", which is true only on Android/iOS.
3. Web Logout is an icon next to the account avatar, hidden when collapsed; not a stand-alone bottom row.
If you find this wrong, STOP and report; do not silently change web.

## Tests
- Extend AdaptiveNavigationInstrumentedTest.kt per design §6: no Logout/Sign out in phone drawer, rail, or pane; no toggle in phone drawer; toggle below Settings in rail and pane; persistence still works. Keep/update screenshots.
- Add or extend an Android instrumented test that Settings Sign out still exists and opens the confirmation dialog (tap Sign out, assert "Sign out?" dialog, then Cancel so the session stays). AccountSettingsInstrumentedTest currently only checks layout — extend it or add a focused test.
- Update iOS UI test source (LaunchTests.swift / PhysicalBrowsingTests.swift) so they expect no nav.Logout and the toggle at the bottom. Do not run them.
- Do not change tests/frontend. Still run frontend lint/test/tsc/build as a sanity check (must pass unchanged).
- Set TMPDIR/TEMP/TMP to absolute build/tmp. Run:
  ./build_android_client.sh verify
  ./build_android_client.sh instrumented-test
  ./build_android_client.sh assemble-debug (record path + sha256 of the debug APK; do not bump version)
  pnpm --filter @momento/web lint, test, format:check if used, tsc -b, and build.

## Screenshots (copy/rename into ~/momento_notes/ui-r2/shots/)
Required:
- phone-drawer.png — last row is Settings, no Logout, no toggle
- landscape-rail.png — 1024x713, toggle at the BOTTOM, no Sign out
- landscape-pane.png — 1024x713 expanded, toggle at the BOTTOM below Settings
- settings-sign-out.png — Settings showing the Sign out control (and optionally the confirmation dialog)

Optional before shots from 7553fca if cheap; not required.

## Commit
One clear commit on local main, e.g. `Move navigation rail toggle below Settings and remove sidebar logout`.
Do not bump version. Do not change signing.

## Report contents
starting SHA, new commit, files changed per platform, what was done for web and why, how verified, screenshot paths, debug APK path+sha256, leftover risks (iOS unbuilt, Fold untested), skills actually opened, confirmation nothing pushed.
