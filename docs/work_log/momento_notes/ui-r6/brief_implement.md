# Momento UI R6 — implement (Codex astra, model gpt-6.2-astra)

Repo: ~/dev/momento @ 06a4d1bf3647f62f16cc20b240e46f4ffd8dd233 (= origin/main, clean). Read AGENTS.md.
Follow the design exactly: ~/momento_notes/ui-r6/design.md

## Installed skills — USE THESE
Skills live in ~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins).
Load and follow:
- add-modify-codebase (also read references/client-navigation.md; the design says it does not apply as a behavior change — confirm in the report; keep MapView/page mounted, no remount keys)
- project-structure
- general-coding
- code-formatting
- docker-build only if you must touch Docker tooling (you should not)
Do not invent skills. Do not load write-swift, apple-design, animation, wiki, grilling, sql, REST, fastapi.
In implement_report.md, list the exact skill files you opened.

## Standing rules — MUST FOLLOW
- Local commit(s) on main only, fast-forward-able from 06a4d1b. **Do NOT push. Do NOT deploy. Do not build or retag Docker images.**
- Do NOT touch NAS/Caddy/docker registry/signing keys/DB snapshots. Never print credentials.
- Android product change ships → bump to versionName 1.0.31 / versionCode 1000031 in a separate follow-up commit touching only `src/android/version.txt` (179b7de / e047afe pattern).
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java/SDK/emulator.
- Before any host tool: `mkdir -p "$PWD/build/tmp"` and set TMPDIR, TEMP, TMP to that absolute path.
- No iOS edits. Do not contact MacBook Pro. Do not assemble a release APK. `playground/` is not disposable.
- After verify: write ~/momento_notes/ui-r6/implement_report.md and ~/momento_notes/ui-r6/implement_status.txt (OK/FAIL + sentence). Shots under ~/momento_notes/ui-r6/shots/. Composites under ~/momento_notes/ui-r6/cmp/.

## Bug 1 — Map header shade (MUST ship)
Follow design §1.5 exactly:
- Add required `headerStyle: MomentoPageHeaderStyle` (`BACKDROP` | `FLOATING`) to `MomentoPageScaffold` with no default. Update all callers explicitly.
- BACKDROP = today's MomentoGlassBar path unchanged.
- FLOATING = no MomentoHeaderBackdrop; title in MomentoFloatingGlassSurface capsule (`testTag("page-title-capsule")`) as specified; require no subtitle/titleAction/onBack/trailingContent.
- NativeMapScreen passes FLOATING; add `testTag("map-view")` on the AndroidView.
- All other screens + MomentoPageScaffoldInstrumentedTest callers pass BACKDROP.
- Do not touch MomentoGlassBar, MomentoHeaderBackdrop, momentoHeaderFill, MomentoDetailPageHeader, glass modes, R4/R5 rail work, ShellOverlay, locate control, mapBackdrop, MapView setup/lifecycle.
- Web: no change (design §1.6 — web Map has no shade). Restate in the report.

## Bug 2 — zoom flash / disappearing rail (VERIFY FIRST)
Follow design §2.5 decision rule EXACTLY. Do not guess.
1. Add instrumented test `mapPinchKeepsPermanentRail` (map fixtures, mid-gesture captures, rail bounds/pixels assertions, light+dark, rail+pane). Add H1 analogue documenting that switching 832×750 ↔ 750×832 flips permanent under today's contract (assert current behavior only; do NOT change the breakpoint).
2. BEFORE run at 06a4d1b product code (+ test-side hooks that compile without FLOATING if needed): try to reproduce mid-pinch rail change.
3. Decision:
   - If BEFORE shows rail pixels/bounds change mid-pinch (H2 overdraw) → ship only `clipToBounds()` on the permanent page Box at MomentoApplication.kt:727; AFTER test must pass.
   - If BEFORE passes (not reproduced) → keep the regression test, ship **no** Bug 2 product change (no permanentNavigation change, no configChanges, no drawer-key changes, no MapView ownership changes). STOP on Bug 2 and report H1/H3 plus what was tried (Pixel 6 AVD API 35, forced sizes, gesture steps, frame results). Ask the user (via the report) to lock auto-rotate on the Fold and retest.
4. Web: checked, no change expected; say so.

## Screenshots and composites (design §4)
BEFORE at 06a4d1b product code, AFTER after product change:
- android-before/after-map-rail-{light,dark}.png
- android-before/after-map-pane-{light,dark}.png
- zoom frames android-before-zoom-step{N}.png; android-before-zoom-flash.png only if a changed rail frame occurs; android-after-zoom-stable.png
- No web Map shots (no shade).
Composites with ImageMagick + trap cleanup into ~/momento_notes/ui-r6/cmp/: android-map-rail-light-cmp.png, android-map-rail-dark-cmp.png, android-map-pane-light-cmp.png, android-map-pane-dark-cmp.png, and android-zoom-cmp.png if zoom frames exist.
Pixel sanity: AFTER header row outside the title capsule equals map pixels below (no tint).

## Tests
- ./build_android_client.sh verify
- ./build_android_client.sh instrumented-test (must include MomentoPageScaffoldInstrumentedTest with floating test, MomentoGlassInstrumentedTest, AdaptiveNavigationInstrumentedTest with map pinch test)
- No web change → no web suite required; if you somehow touch web, run the full R5 web set.

## Commits
1. UI + tests (e.g. `Use a floating Map title and keep the rail during map zoom`)
2. If Android product code changed: `Bump Android client to 1.0.31` touching only version.txt
Do not push.

## Report contents
Diagnosis of both bugs (cite design), what was shipped for each, Bug 2 reproduce attempt details and decision outcome, local SHA(s), files changed, web unaffected, Android version, screenshot/composite paths, test results, skills opened, confirmation nothing pushed/deployed, leftover risks (Fold physical retest for H1; iOS unbuilt).
