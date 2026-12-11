# Momento UI R6 — design/investigate only (Claude Code)

Repo: ~/dev/momento at 06a4d1bf3647f62f16cc20b240e46f4ffd8dd233 (= origin/main, clean). Read AGENTS.md.
Do NOT edit source. Do NOT commit or push. Do NOT deploy. Do NOT build or UI-test iOS. Do not contact MacBook Pro or any other machine. Do not start any iOS work.
Write findings to ~/momento_notes/ui-r6/design.md and one-line status to ~/momento_notes/ui-r6/design_status.txt (OK/FAIL + sentence).

## Installed skills — USE THESE
Your skills live in ~/.claude/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow these that apply:
- general-coding
- project-structure
- add-modify-codebase is NOT for editing (this is design only), but you MAY skim add-modify-codebase/references/client-navigation.md if the zoom/sidebar flash implicates tab/nav contracts; if it does not apply, say so.
There is no dedicated Android/Compose or React skill. Do not invent skills.
Do not load write-swift, apple-design (no iOS), animation, wiki, grilling, sql, docker, or REST skills unless truly needed for a non-iOS reason — prefer not.
In design.md, list the exact skill files you opened.

## Context
Physical Samsung Z Fold 8, live prod Android 1.0.30 at 06a4d1b. User Map screenshot (light theme, OSM of Changsha): the word "Map" is at the top left on a frosted/translucent band. A light fade/blur covers the top of the map tiles and the title. Photo clusters with counts; location/compass at bottom right; © OpenStreetMap contributors.

R5 (06a4d1b) retinted the dark header with the page background so dark-at-rest chrome is #000000, but kept the fade/blur because sticky titles sit over scrolling photos. On Map the content under the header is map tiles, not a black page, so the band is still visible and unwanted.

## Bug 1 — Map top shade/gradient
User wants the shade gone on Map so the Map title sits cleanly on the map with no frosted/gradient band from the top. Keep header-control readability (title, search, etc.). If Timeline still needs the fade over photos, keep it there and only drop or restyle it on Map (and any similar full-bleed views such as a full-screen map). Check light and dark. If web Map has the same top shade, fix it in the same batch.

Locate (file:line):
1. How NativeMapScreen.kt (and web Map.tsx / MapView / PageLayout) uses MomentoPageScaffold / PageTitleBar / glass-header / MomentoHeaderBackdrop.
2. Whether Map can opt out of the header backdrop while keeping the title row (and floating controls).
3. Whether other full-bleed screens share the same path.
4. Readability: Map title is likely bare text — if the backdrop is removed, does the title still read on bright map tiles? Propose a minimal solution (e.g. no backdrop on Map + title with a subtle text shadow / own surface / keep floating search capsules). State the trade-off.
5. Tests that would need extension.

## Bug 2 — Pinch-zoom flashes then hides the sidebar
New on physical Fold; R4/R5 did not retest Fold. When pinch-zooming the map, the sidebar flashes and then disappears. Reproduce on a Fold/wide layout or the closest emulator (previous shots used 1024×713 dp landscape). Find the cause (possible width/window-size change, density, inset, or configuration change during the gesture; or a gesture being stolen / a layout collapse). Fix it so the permanent rail/pane stays put the whole time while zooming. Don't break collapsing the rail via the intended toggle. If web has a similar flash, fix it too and say so; if not, say you checked.

Locate (file:line):
1. Permanent-rail decision: width breakpoints, WindowSizeClass / LocalConfiguration / DeviceConfigurationOverride, railCollapsed AppStorage/SettingsStore, and how Map interacts with them.
2. Whether map pinch changes configuration (screenWidthDp), triggers recomposition that flips `permanent` false, remounts ModalNavigationDrawer, or clears rail state.
3. Whether the map consumes/steals gestures that affect the drawer, or whether a parent Modifier.onSizeChanged / WindowInsets / fold posture API fires during pinch.
4. AdaptiveNavigationInstrumentedTest and any map instrumented tests — how to lock "rail stays visible during zoom".
5. Web Map + sidebar: does Leaflet/react-leaflet resize or CSS cause a similar flash? Check and say.

Important: if you cannot see a clear code cause for the zoom flash, say exactly what hypotheses remain. Do not invent a risky speculative fix in the design. Prefer a diagnosis that Codex can verify with an instrumented test (e.g. force a width/density change mid-composition, or pinch via UiAutomator if available in the Docker emulator).

## Design output
Minimal change. Android (+ web if needed). No iOS. Do not touch Caddy/NAS/deploy.

Write a Codex file list (exact files, exact API changes, what not to touch) and a screenshot/test plan into design.md.

Recommended shots under ~/momento_notes/ui-r6/shots/:
- android-before-map-rail-light.png / android-before-map-rail-dark.png
- android-before-map-pane-light.png / android-before-map-pane-dark.png
- matching android-after-*
- web-before/after-map-{light,dark}.png if web has the shade; otherwise state web already clean or web checked with no shade
- zoom flash: android-before-zoom-flash.* or frame grabs if reproducible; android-after-zoom-stable.*

Composites under ~/momento_notes/ui-r6/cmp/ (labeled BEFORE|AFTER with ImageMagick, same pattern as ui-r5).

## Implement constraints for Codex (restate in design.md)
- Local commit(s) on main only, fast-forward-able from 06a4d1b. Do NOT push. Do NOT deploy.
- If an Android client product change ships, bump to versionName 1.0.31 / versionCode 1000031 (follow 179b7de / e047afe pattern: separate bump commit touching only version.txt is fine).
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java. TMPDIR/TEMP/TMP = absolute $PWD/build/tmp.
- Capture BEFORE at 06a4d1b product code, then AFTER. Viewport 1024×713 dp landscape for rail/pane as before; Map destination selected.
- For zoom flash: try to reproduce in instrumented-test / emulator (document device profile, sizes, gesture). If unreproducible on emulator, say exactly what was tried; still ship a defensive fix only if the cause is visible in code; otherwise STOP and report rather than guessing a risky change.
- Run ./build_android_client.sh verify and relevant instrumented tests. Web lint/test/tsc/format/build if web changed.
- Do not assemble a release APK. Do not contact the Mac. No iOS edits.
