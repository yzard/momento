# Momento UI R7 — Codex implement (Android only, local commits only)

Repo ~/dev/momento, base 89157cea516a699588b52841a76787c3af22b237 (origin/main, Android 1.0.31, clean).
Design: ~/momento_notes/ui-r7/design.md — implement it EXCEPT the overrides below.
Hard rules: NO push, NO force-push, NO deploy, NO iOS/web/backend edits, never print signing keys/credentials,
no release APK. Android build/test ONLY via ./build_android_client.sh (Docker), never host gradle/adb/java.
Before any build: `mkdir -p "$PWD/build/tmp"; export TMPDIR="$PWD/build/tmp" TEMP="$PWD/build/tmp" TMP="$PWD/build/tmp"`.
If iOS/web turns out to need a change, or something is blocked, STOP, write it in report.md, do not improvise.

Skills (~/.codex/skills; canonical ~/dev/skills; AGENTS.md wins): general-coding, project-structure,
add-modify-codebase + references/client-navigation.md. List files opened in report.md.

## OVERRIDES to design.md
A) Item 3 predicate: do NOT use the width-only `widthDp >= 600`. The user explicitly prefers a signal that identifies
   the unfolded inner display, and normal phones/cover screen must not gain the sidebar. Use:
   `permanentNavigation(widthDp, smallestWidthDp) = widthDp >= 840 || (widthDp >= 600 && smallestWidthDp >= 600)`
   with smallestWidthDp = LocalConfiguration.current.smallestScreenWidthDp (no androidx.window).
   This keeps every existing behaviour (phone landscape >=840 still rail, unchanged) and adds Fold inner portrait
   (750×832, sw 750). Phone portrait / cover portrait (sw < 600) → modal. Split-screen windows below 600 wide → modal.
   Update MainShellStateTest with a truth table (Fold7 inner 750×832 & 832×750 sw750 → true; cover 344×882 sw344 → false;
   phone 411×914 sw411 → false; phone landscape 914×411 sw411 → true (unchanged); 600×900 sw600 tablet portrait → true;
   700×400 sw400 → false). Instrumented tests forcing windows must make smallestScreenWidthDp consistent with the forced
   size (e.g. override Configuration incl. smallestScreenWidthDp in the test harness); document how.
B) Dark cover drawer: no edge line (exact parity with pane).
C) Animation constant: verify the Material ModalNavigationDrawer animation spec from the actual library source/jar
   inside the Docker build (don't trust memory); use the verified value for the shared pane width tween. Report it.

## Steps
1. BEFORE shots on 89157ce product code (use a git worktree at 89157ce, e.g. ~/dev/momento-r7-before, or run before
   editing). Add/use a screenshot-only instrumented test (it may live only in the worktree) via the existing
   saveScreenshot mechanism, density 1, forced windows:
   - unfolded inner landscape 832×750 (and 1024×713 if cheap): expanded pane + collapsed rail, light & dark, on Timeline
   - unfolded inner portrait 750×832: light & dark (shows modal/hamburger today)
   - Map page title in unfolded landscape: light & dark
   - folded cover 344×882: hamburger drawer OPEN, light & dark; plus mid-animation frame(s) of open
   - unfolded expanded pane mid-animation equivalent (if any) for parity evidence
   Save under ~/momento_notes/ui-r7/shots/before_<name>_<light|dark>.png.
2. Implement on main in ~/dev/momento per design.md + overrides. Commit A (clear message describing the 4 fixes).
3. Commit B: only src/android/version.txt → 1.0.32 (versionCode 1000032 derived), message "Bump Android client to 1.0.32".
4. Run `./build_android_client.sh verify` and `./build_android_client.sh instrumented-test`; record JVM/lint/instrumented
   counts and failures; identify pre-existing failures by comparing with 89157ce if anything fails.
5. AFTER shots with identical names prefixed after_ (Fold portrait must now show sidebar).
6. Composites in ~/momento_notes/ui-r7/cmp/ (ImageMagick, label strips "BEFORE 1.0.31"/"AFTER 1.0.32", +append, trap cleanup):
   rail_collapsed_{light,dark}, pane_expanded_{light,dark}, map_title_{light,dark}, fold_portrait_{light,dark},
   cover_drawer_vs_pane_{before,after}_{light,dark} (cover drawer open | unfolded expanded pane side by side),
   animation parity strip (mid-frames of both, after).
7. Write ~/momento_notes/ui-r7/shots_manifest.txt (every file in shots/ and cmp/ with one-line description, size) and
   ~/momento_notes/ui-r7/report.md: per-item diagnosis, changes + files, Map title typography/shadow exact values,
   modal behaviours kept, full SHAs + messages, versionCode/versionName, test & verify counts, pre-existing failures,
   predicate truth table, confirmation nothing pushed (`git status -sb` showing ahead 2).
8. Remove the before worktree when done (`git worktree remove`), leaving shots in notes. Ensure no emulator/docker
   containers you started remain running. Finally write ~/momento_notes/ui-r7/status.txt: OK/FAIL + one sentence.
