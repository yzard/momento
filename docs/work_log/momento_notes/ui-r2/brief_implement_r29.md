# Momento UI R2.1+R2.2 + iOS Xcode 27.2 compile fixes — implement (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento at 70a748c (= origin/main, clean). Production already runs 1.0.28. This work becomes the NEXT local commits, then later 1.0.29 deploy (NOT this job).

Read AGENTS.md. Follow these designs exactly:
- ~/momento_notes/ui-r2/submenu/design.md  (collapsed-rail child icons, web is the spec)
- ~/momento_notes/ui-r2/arrows/design.md   (first-level arrows on web + expanded pane/phone drawer)

If the two designs conflict on the collapsed rail: use submenu/design.md for rail child icons and tap/navigation, but use arrows/design.md A5/A8 for any rail group chevron glyphs (right/down, not up/down). Pane/web arrows follow arrows/design.md. Implement web arrows first, then Android, then iOS.

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins).
Load and follow:
- add-modify-codebase
- project-structure
- general-coding
- code-formatting
- apple-design
- write-swift (edit Swift + iOS test source only; do NOT compile or run Xcode/iOS UI tests)
List exact skill files opened in the report. No dedicated Android/Compose or React skill exists. Do not invent skills. Do not load animation, wiki, grilling, sql, REST, or fastapi.

## Standing rules
- Do NOT push. Do NOT deploy. Do NOT bump src/android/version.txt (stays 1.0.28 until a later deploy job).
- Do NOT touch NAS/Caddy/docker registry/signing keys/DB snapshots. Never print credentials.
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java.
- iOS: source changes only, except the new Python fixture test which you MUST run on Arch.
- Backend: no changes unless one of the listed iOS/Python compile fixes requires it (they should not).
- After verify: commit to local main (one or two clear commits is fine). Write ~/momento_notes/ui-r2/r29/implement_report.md and ~/momento_notes/ui-r2/r29/implement_status.txt (OK/FAIL + sentence). Screenshots under ~/momento_notes/ui-r2/shots/ (not dist/build). mkdir -p those dirs.

## Part A — Collapsed-rail Timeline submenu icons
Follow submenu/design.md. In the wide-screen collapsed icon rail, Timeline's submenu items show as slightly smaller icons under Timeline (copy web: which items, when they show, size, highlight, tooltips/labels, tap navigates without expanding the rail). If the web also shows Utility/Admin children in the collapsed rail, match that too as the design says. Phone modal drawer unchanged in this part. Persistence keys unchanged. Bottom collapse toggle stays at the bottom. No Sign out in the sidebar.

## Part B — First-level arrows (web + expanded wide sidebar + phone drawers)
Follow arrows/design.md, including the user's final rule:
- Every first-level nav item shows an arrow (Timeline, Albums, Map, Places, Faces, Utility, Trash, Admin; not footer Settings, not children, not the collapse toggle).
- No-submenu (leaf) items ALWAYS show a RIGHT arrow. They never toggle and never show a down arrow. Tapping the item or its arrow just navigates.
- Only items WITH a submenu toggle, and ONLY by tapping the arrow: right = folded, down = expanded. Row tap navigates (A4) and never toggles.
- Default open state unchanged (Timeline open, Utility/Admin folded on mobile; web route-focus default).
- Do web Sidebar.tsx first, then Android, then iOS. Tests must assert leaves never show a down arrow and don't toggle.

## Part C — iOS Xcode 27.2 compile fixes (minimal, exact)
The Mac built 7553fca on Xcode 27.2; 8258a07 does not compile as-is. Apply these source changes so the NEXT SHA builds on Xcode 27.2. Do NOT build iOS yourself. Make the source match this exactly, adapted if needed so it still compiles with this round's MainShell (permanent rail, logout already removed, etc.).

1. src/ios/App/MainShell.swift, pages(permanent:modalOpen:): hoist into a typed local
   `let openLibrary: (@MainActor () -> Void)? = permanent ? nil : { @MainActor in navigationOpen = true }`
   then `return ZStack {...}` with `.environment(\.openLibrary, openLibrary)`.
   The inline expression fails type-checking. Keep this compatible with this round's other MainShell changes.

2. src/ios/Core/Network/APIClient.swift: `func updateUser(_ user: User) throws` becomes `async throws`, because callers already use try await.

3. src/ios/Feature/Map/MapTileGrid.swift: `let ranges: [(Double, Double)] = ...` (it was inferred as [Any]).

4. tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift: `let session = await api.loads` (actor-isolated).

5. tests/ios/UI/fixture_server.py: add `class LoopbackHTTPServer(ThreadingHTTPServer)` with server_bind overridden to call `TCPServer.server_bind(self)`, then set `self.server_name = "localhost"` and `self.server_port = self.server_address[1]`, which skips the getfqdn DNS lookup that hung the fixture. Import TCPServer from socketserver, and use LoopbackHTTPServer in __main__.

6. New tests/ios/Build/test_fixture_server.py: a regression test that patches socket.getfqdn to raise and asserts LoopbackHTTPServer binds on 127.0.0.1 with server_name localhost. This is Python, so DO run it on Arch (pytest or unittest). It must pass.

Two iOS UI tests still fail and look unrelated. Fix them ONLY if cheap and safe in source; otherwise leave them and report clearly:
(a) LaunchTests/testBLibraryKeepsDataAcrossNavigationAndAlbumEditing times out on mapCluster.fixture, because the map opens over Asia while the fixture marker is in New York. A likely fix is the fixture or initial map region.
(b) LaunchTests/testCSettingsRowsAndChoicesPreserveAccount: after the Photos permission is denied, the app jumps to Timeline instead of staying on Settings.

## Part D — Bottom toggle label freshness
Right after tapping the rail toggle (now at the bottom, on Android and iOS), its label must not briefly show the old text. The new bottom toggle must update its label or icon state immediately (no stale "Expand"/"Collapse" text). Fix if you can see a stale-state cause; mention what you did.

## Tests and screenshots
Set TMPDIR/TEMP/TMP to absolute build/tmp.
- ./build_android_client.sh verify
- ./build_android_client.sh instrumented-test  (include rail submenu present + tap navigates; leaf arrows always right and don't toggle; group arrow toggles; toggle at bottom; no Sign out)
- ./build_android_client.sh assemble-debug — record debug APK path + sha256 (do not bump version)
- pnpm --filter @momento/web lint, test, format:check, tsc -b, build
- python tests for tests/ios/Build/test_fixture_server.py must pass

Screenshots into ~/momento_notes/ui-r2/shots/ (new names ok; keep previous R2 shots if still valid):
- landscape-rail-submenu.png — 1024x713 collapsed rail with Timeline submenu child icons, toggle at bottom, no Sign out
- landscape-pane-arrows.png — 1024x713 expanded pane, every first-level item has an arrow; Timeline down (open) or show both open and closed if you take two shots (e.g. landscape-pane-utility-open.png)
- landscape-pane-leaf-right.png — a no-submenu item (e.g. Map) with a right arrow after tapping it; still right, never down
- phone-drawer-arrows.png — phone drawer with first-level arrows, Settings last, no Sign out, no rail toggle
- settings-sign-out.png if you recapture; optional
- web screenshots if practical (vite/playwright) of expanded sidebar with leaf right arrows and a group open/closed

## Commits
Clear messages on local main, e.g.:
- `Show collapsed-rail submenu icons and first-level nav arrows`
- plus iOS compile fixes can be the same commit or `Fix iOS compile errors for Xcode 27.2`
Do not bump Android version. Do not change signing. Do not push.

## Report
starting SHA, new commit hash(es), files changed per platform, the web spec you copied for rail submenu and any intentional differences, the arrow behavior including leaf=always-right, iOS compile files changed and whether LaunchTests (a) and (b) were fixed, toggle label freshness, verification commands/results, screenshot paths, debug APK path+sha256, leftover risks (iOS unbuilt except the Python test, Fold untested), skills opened, confirmation nothing pushed.
