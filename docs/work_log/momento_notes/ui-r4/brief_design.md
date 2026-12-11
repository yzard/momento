# Momento UI R4 — design only (Claude Code)

Repo: ~/dev/momento at b2f220b57173655b8c3c4d91141e48a880a50597 (= origin/main, clean). Read AGENTS.md.
Do NOT edit source. Do NOT commit or push. Do NOT deploy. Do NOT touch iOS sources or tests. Do not contact any other machine.
Write findings to ~/momento_notes/ui-r4/design.md and one-line status to ~/momento_notes/ui-r4/design_status.txt (OK/FAIL + sentence).

## Installed skills — USE THESE
Your skills live in ~/.claude/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow these that apply:
- general-coding
- project-structure
apple-design is optional and only if it genuinely helps contrast/readability judgment; this task follows a Google Photos / Material look, not an Apple redesign. Do not force iOS or Apple styling.
There is no dedicated Android/Compose or React skill installed. Do not invent skills.
Do NOT load add-modify-codebase (this is investigation/design only).
Do not load write-swift, animation, wiki, grilling, sql, docker, or REST skills.
In design.md, list the exact skill files you opened.

## User request
The Android sidebar/rail background should blend into the main content as one continuous color, not a separate panel.

Reference (no image file was left on this machine; use this description exactly): a Google Photos screenshot in tablet landscape, dark mode. The left rail of icons (photos, albums, videos, favorites, recent, screenshots, locked, trash, editor) sits directly on the same pure black background as the photo grid and header, with no distinct sidebar surface, no tonal elevation, and no divider line. The selected item gets only a subtle rounded highlight behind its icon.

Do not invent extra chrome. Keep the selected-item highlight and readable contrast in both light and dark themes.

## What to locate (file:line)
1. Android permanent collapsed 80dp rail and expanded 280dp pane backgrounds: container/surface/tonal elevation, scrims, vertical divider or border between rail/pane and content, header vs content vs rail color tokens. Likely MainNavigationDrawer / NavigationPane / Adaptive navigation / drawer scaffold around src/android.
2. The theme tokens used for the main content/library/grid/header background vs the rail/pane/drawer.
3. The selected-item highlight (shape, color, contrast) in rail and pane, light and dark.
4. The phone/modal drawer: does it use the same distinct surface? A modal drawer may reasonably keep a surface so it reads as a sheet over content — judge and say whether it should change or stay. Report the reason either way.
5. Web sidebar (expanded and collapsed) in src/frontend (Sidebar / Layout and related CSS/tokens): does it have a separate background, elevation, or divider from the content area? If yes, propose the same continuous-background fix. If it already matches, say so clearly and leave web unchanged.
6. Existing tests that would break or should be extended: AdaptiveNavigationInstrumentedTest and any screenshot helpers; frontend layout/sidebar tests.

Existing captures from earlier rounds (current styling, not necessarily both themes) live under ~/momento_notes/ui-r1/shots and ~/momento_notes/ui-r2/shots (landscape-rail.png, landscape-pane.png, phone-drawer.png, and web sidebar shots in ui-r3). You may look at them. Do not capture new emulator screenshots in this design pass (no host adb; instrumented captures belong to the implement step).

## Design
Minimal change. Android/web client UI only. Do not touch iOS. Do not change backend. Do not change navigation destinations, toggle placement, persistence keys, or widths (80dp / 280dp).

Sidebar/rail background must equal the content-area background (same theme token), with no divider and no tonal elevation. Selected highlight stays, with readable contrast in light and dark.

Write a Codex file list (exact files to edit, tokens to use, what not to touch) and a screenshot/test plan into design.md.

Recommended screenshot names under ~/momento_notes/ui-r4/shots/:
- android-before-rail-light.png / android-before-rail-dark.png
- android-before-pane-light.png / android-before-pane-dark.png
- android-before-phone-drawer-light.png / android-before-phone-drawer-dark.png
- matching android-after-* names
- web-before-* and web-after-* (expanded and collapsed, light and dark) only if web needs a change; otherwise state that web already matches and no web shots are required beyond a brief confirmation note.

## Implement constraints Codex must follow (state them in design.md)
- Local commit(s) on main only, fast-forward-able from b2f220b. Do NOT push. Do NOT deploy. Do not build/retag Docker images.
- If an Android client product change is made, bump Android to versionName 1.0.30 / versionCode 1000030 in the same work (one commit or a follow-up bump commit, matching the 1.0.29 pattern; look at commit 179b7de). Do not bump if Android UI does not change.
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java. TMPDIR/TEMP/TMP = absolute $PWD/build/tmp.
- Capture BEFORE screenshots at b2f220b before changing product code, then AFTER shots after the fix, both themes, rail and pane, plus phone drawer. Viewport as used before: 1024x713 landscape for rail/pane.
- Run ./build_android_client.sh verify (JVM tests + lint). Run relevant instrumented tests if practical (at least AdaptiveNavigation and any new contrast/background assertions). If web changes, also run the web lint/test/tsc/build set. Do not assemble a release APK or deploy.
- Do not touch iOS. Do not contact MacBook Pro.
