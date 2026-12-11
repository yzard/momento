# Momento UI R5 — design only (Claude Code)

Repo: ~/dev/momento at 8321f9b2c95f20ce708b3abec9f3a68c7b6318f1 (local main, clean, 3 commits ahead of origin/main b2f220b). Read AGENTS.md.
Do NOT edit source. Do NOT commit or push. Do NOT deploy. Do NOT build or UI-test iOS on Arch. Do not contact MacBook Pro or any other machine.
Write findings to ~/momento_notes/ui-r5/design.md and one-line status to ~/momento_notes/ui-r5/design_status.txt (OK/FAIL + sentence).

## Installed skills — USE THESE
Your skills live in ~/.claude/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow these that apply:
- general-coding
- project-structure
- apple-design (relevant for the iOS header/material read)
- write-swift (iOS source review only; do not compile)
There is no dedicated Android/Compose or React skill installed. Do not invent skills.
Do NOT load add-modify-codebase (this is investigation/design only). You may still skim add-modify-codebase/references/client-navigation.md if a header/scroll change would affect tab/nav contracts; if it does not apply, say so.
Do not load animation, wiki, grilling, sql, docker, or REST skills.
In design.md, list the exact skill files you opened.

## User request
After reviewing the UI R4 screenshots: in DARK theme, remove the top header shade/gradient — the faint #141415 band at the top of the content that fades to black by y=80 on Android and y=100 on web — so the header area blends with the sidebar and content as one black surface.

Do it on Android and web. If iOS has a similar dark top gradient/shade over the Timeline (or main) header, remove it the same way (source only; minimal and SwiftUI-safe). Keep light theme unchanged unless it is the same shared code path and unaffected visually, and keep header controls (title, search, toggles, etc.) readable in both themes.

If the gradient exists to keep header controls readable over scrolled photos, say so and choose a solution that keeps readability (e.g. solid background only when scrolled, or none if controls already have their own surface) — report the trade-off clearly.

Background from R4 (do not treat as gospel; verify in current sources at 8321f9b):
- Android: `MomentoGlassBar` → `MomentoHeaderBackdrop` (`designsystem/MomentoGlass.kt` around 404-442, used by `MomentoPageScaffold.kt` around 97). Dark: `#1C1C1E`@0.70 gradient → transparent over black, measured ~`#141415` at the top. Light: White@0.72 gradient → transparent. It was left unchanged in R4 because it existed for legibility when photos scroll under the header.
- Web: a similar fade to black by y≈100 was observed in the R4 dark after shots.
- iOS R4 design noted `.toolbarBackground(.hidden, for: .navigationBar)` and `.scrollEdgeEffectHidden(true, for: .top)` in MainShell; still confirm whether Timeline or the main header has a comparable dark shade.

Existing R4 dark after shots (current look at 8321f9b product UI, before this change) are under ~/momento_notes/ui-r4/shots/ (android-after-rail-dark.png, android-after-pane-dark.png, web-after-expanded-dark.png, web-after-collapsed-dark.png). You may look at them. Do not capture new emulator screenshots in this design pass.

## What to locate (file:line)
1. Android header backdrop/gradient: tokens, where it is applied, which screens (all MomentoPageScaffold pages vs only Timeline), light vs dark branches, and whether photos/content actually scroll under the header.
2. How header controls get their contrast today (text/icon color, their own surface/pill, or reliance on the gradient).
3. Web header equivalent: CSS/classes/components (likely a layout header, glass bar, or gradient overlay). Same questions as Android.
4. iOS: any comparable dark header gradient, material, or scroll-edge effect on Timeline / main navigation bar / custom header. If none, say so clearly and recommend no iOS code change. If yes, propose a minimal SwiftUI-safe fix gated the same way (dark only, compact/permanent if relevant).
5. Tests that would break or should be extended (pixel/color assertions, glass/header instrumented tests, frontend style/layout tests).

## Design
Minimal change. Do not bump Android version (already 1.0.30 in this unpushed batch). Do not change the R4 continuous sidebar/rail work except as needed if a header modifier lives next to it. Do not change selected-item highlights, rail widths, or persistence.

Prefer a theme-gated change: dark has no shade (header area is the same background token as content / `#000000`), light keeps its current gradient unless the implementation is a single shared path that stays visually identical in light.

If scrolled-photo readability is a real issue, prefer a solution that keeps controls readable (for example a solid `background`/`systemBackground` only when content is scrolled under the bar, or leave controls on their own surface and drop the idle gradient). Do not invent a new heavy chrome. State the trade-off.

Write a Codex file list (exact files, tokens, conditions, what not to touch) and a screenshot/test plan into design.md.

Recommended screenshot names under ~/momento_notes/ui-r5/shots/:
- android-before-rail-dark.png, android-before-pane-dark.png
- android-after-rail-dark.png, android-after-pane-dark.png
- web-before-expanded-dark.png, web-before-collapsed-dark.png
- web-after-expanded-dark.png, web-after-collapsed-dark.png
- android-after-pane-light.png, web-after-expanded-light.png (light intact)

Also specify labeled side-by-side BEFORE|AFTER composite PNGs for each dark pair under ~/momento_notes/ui-r5/cmp/ (android-rail-dark-cmp.png, android-pane-dark-cmp.png, web-expanded-dark-cmp.png, web-collapsed-dark-cmp.png). Composites must be built from the captured shots (e.g. ImageMagick `convert`/`magick` with a BEFORE|AFTER label), not hand-drawn.

## Implement constraints Codex must follow (state them in design.md)
- Local commit(s) on main only, on top of 8321f9b, fast-forward-able from b2f220b. Do NOT push. Do NOT deploy. Do not build/retag Docker images.
- Do NOT bump Android version (stays 1.0.30 / 1000030).
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java. TMPDIR/TEMP/TMP = absolute $PWD/build/tmp.
- Capture BEFORE screenshots at 8321f9b product code before changing it (Android rail/pane dark at 1024×713 dp; web expanded/collapsed dark at 1440×900). Then AFTER the same plus light AFTER for Android pane and web expanded.
- Build the four labeled dark composites into ~/momento_notes/ui-r5/cmp/.
- Run ./build_android_client.sh verify and relevant instrumented tests. Web: lint, test, tsc -b, format:check, and build (same commands as R4).
- iOS: source change only if a similar dark gradient exists. Do not build or UI-test iOS. Do not contact the Mac.
- Do not assemble a release APK.
