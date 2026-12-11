# Momento UI R1 — implement (Codex astra)

Repo: ~/dev/momento @ ec9cd8fd (clean = origin/main). Read AGENTS.md.
Read investigation: ~/momento_notes/ui-r1/investigation.md — follow its proposed fix design.

## Standing rules
- Do NOT push. Do NOT deploy. Do NOT touch NAS/Caddy/docker/registry/signing keys/DB snapshots.
- Never print credentials or keystore passwords.
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java.
- iOS: make the Swift code changes; do NOT try to build/test iOS (no toolchain; MacBook Pro owns that).
- Backend: no changes unless truly required (should not be).
- After done: commit to local main with a clear message. Write report to ~/momento_notes/ui-r1/implement_report.md and one-line status to ~/momento_notes/ui-r1/implement_status.txt (OK/FAIL + sentence). Save any screenshots under ~/momento_notes/ui-r1/shots/ (not in dist/build).

## Fix exactly these

### Bug 1 — Android DatePicker year overlay (native)
File: src/android/.../feature/timeline/TimelinePeriodPicker.kt DayPickerDialog
Root cause: DatePicker(containerColor = Transparent) so M3 YearPicker's LazyVerticalGrid background is transparent and the month calendar shows through.
Fix: opaquePickerContainer(fill, base) = fill.compositeOver(base); use that opaque color for BOTH DatePickerDialog and DatePicker containerColor. Keep MomentoDialogWindowBlur. Add unit test asserting alpha==1f across glass modes/themes.

### Bug 2 — Drawer edge-to-edge
**Android** MomentoApplication.kt MainNavigationDrawer:
- drawerShape = RectangleShape (no top/bottom rounding)
- ModalDrawerSheet(windowInsets = WindowInsets(0,0,0,0))
- Inside glass: Column with windowInsetsPadding(safeDrawing.only(Vertical+Start))

**iOS** MainShell.swift NavigationDrawer overlay:
- square corners (.rect without cornerRadius)
- glass background ignoresSafeArea vertical+leading; content keeps safe-area padding

**Web:** already OK; no layout change required.

### Bug 3 — Large-screen permanent leading nav + icon rail
**Android:**
- Add pure permanentNavigation(widthDp, heightDp) = widthDp >= 840 || (widthDp >= 600 && widthDp > heightDp); unit-test it.
- When permanent: Row { NavigationPane; content } instead of ModalNavigationDrawer. Pane = PermanentDrawerSheet 280dp or ~80dp icon rail. Extract shared destination list. Collapse toggle. Persist navigation_rail_collapsed in SettingsStore (DataStore). Hide ShellOverlay menu FAB when permanent. Disable drawer gestures/BackHandler when permanent. Viewer stays fullscreen outside the Row.
- When not permanent: keep ModalNavigationDrawer with Bug 2 fixes.

**iOS:**
- horizontalSizeClass == .regular && width >= 600 (optionally also width > height to match Android)
- Permanent HStack rail; collapsed via @AppStorage("navigation.railCollapsed"); no scrim/swipe when permanent; hide or retarget Library buttons; NavigationDrawer(collapsed:)

**Web (parity):** Layout.tsx persist isSidebarCollapsed to localStorage key momento.sidebarCollapsed (try/catch). Add/update Layout.test.tsx if present.

## Verification (must pass before commit)
1. Set TMPDIR/TEMP/TMP to absolute path of build/tmp (create it).
2. Android: `./build_android_client.sh verify` (unit + lint). Fix failures from your changes.
3. Android: `./build_android_client.sh assemble-debug` — record APK path under dist/android/ and SHA-256.
4. Frontend (if Layout changed): from repo with TMPDIR set, `pnpm --filter @momento/web lint`, `pnpm --filter @momento/web test`, and typecheck/build as appropriate. Fix failures from your changes.
5. Optional: instrumented-test if feasible and not too long; otherwise note as leftover risk.
6. Screenshots: if you can run Compose screenshot/instrumented or a simple preview capture for date picker year mode and drawer/rail at phone + 1024x713, save under ~/momento_notes/ui-r1/shots/. If not practical without Fold, document what was unit-tested and leave device shots as leftover for user.

## Commit
One or more clear commits on local main. Example subject:
`Fix date picker year overlay and adaptive edge-to-edge navigation`
Do not bump Android version.txt unless the verify/release scripts require it for debug; prefer leave 1.0.26 for now (release bump is a later deploy step). Do not change signing config.

## Report contents (implement_report.md)
- starting SHA, new commit hash(es)
- files changed
- root cause restated per bug
- how verified (commands + results)
- APK path + SHA-256 if built
- screenshot paths
- leftover risks (esp. iOS unbuilt, instrumented not run, Fold not retested)
- confirmation nothing pushed
