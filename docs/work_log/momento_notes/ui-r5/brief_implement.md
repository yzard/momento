# Momento UI R5 — implement (Codex astra, model gpt-6.2-astra)

Repo: ~/dev/momento @ 8321f9b2c95f20ce708b3abec9f3a68c7b6318f1 (local main, clean, 3 ahead of origin/main b2f220b). Read AGENTS.md.
Follow the design exactly: ~/momento_notes/ui-r5/design.md

## Installed skills — USE THESE
Skills live in ~/.codex/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow these that apply:
- add-modify-codebase (also read references/client-navigation.md; the design says it does not apply because this is a header-tint restyle only — confirm in the report)
- project-structure
- general-coding
- code-formatting
apple-design and write-swift are not needed: the design recommends no iOS code change. Do not invent skills.
Do not load animation, wiki, grilling, sql, REST, fastapi, or docker-build (you must not touch Dockerfiles or deploy).
In implement_report.md, list the exact skill files you opened.

## Standing rules — MUST FOLLOW
- Local commit(s) on main only, on top of 8321f9b, fast-forward-able from b2f220b. **Do NOT push. Do NOT deploy. Do not build or retag Docker images.**
- Do NOT touch NAS/Caddy/docker registry/signing keys/DB snapshots. Never print credentials.
- **Do NOT bump Android version** (stays 1.0.30 / 1000030). Do not edit src/android/version.txt.
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java/SDK/emulator, and never invoke Android Dockerfiles directly.
- Before any host tool, `mkdir -p "$PWD/build/tmp"` and set TMPDIR, TEMP, and TMP to that absolute path.
- iOS: no source change. Do not build or UI-test iOS. Do not contact MacBook Pro or any other machine.
- Do not assemble a release APK. `playground/` is not disposable.
- After verify: write ~/momento_notes/ui-r5/implement_report.md and ~/momento_notes/ui-r5/implement_status.txt (OK/FAIL + sentence). Shots under ~/momento_notes/ui-r5/shots/. Composites under ~/momento_notes/ui-r5/cmp/.

## Changes (from design.md §1 and §6 — follow them)
Tint the page header with the page background color at the existing chrome glass alpha, instead of the glass panel gray (`#1C1C1E` / `#1C1C1C`). Keep alpha, gradient, blur, and mask. At rest in dark the band becomes pure black and blends with the rail/sidebar and content. Over scrolled photos the scrim darkens toward black (readability same or better). Light is visually identical because light background already equals the white glass fill.

### Android
- Add `momentoHeaderFill(colors, mode, background)` next to `momentoGlassFill` in MomentoTheme.kt (no default arguments). Do not modify GlassPanelColors, momentoGlassPanelColors, or momentoGlassFill.
- In MomentoHeaderBackdrop, use momentoHeaderFill with `MaterialTheme.colorScheme.background` for fill and firstFrameFill. Keep chrome material, BLUR mask, TINT/SOLID gradient, momentoHeaderGradient, and MomentoGlassBar. Keep MomentoHeaderBackdrop outside ProvideMomentoGlassContent.
- Do not touch MomentoPageScaffold, MomentoChrome, MomentoFloatingGlass, R4 rail/pane code, glass tokens, version, or screen files.

### Web
- index.css: `--header-tint` uses `hsl(var(--background) / var(--glass-fill-alpha))` and the reduced-transparency rule uses `--glass-solid-alpha`. Leave fallback gradient, blur/mask, forced-colors Canvas, `--glass-fill` and its other users, and `.glass-header { color }` unchanged.
- Update docs/date_header_icon_design.md:34 as specified. Do not touch PageLayout.tsx, GlassSurface.tsx, Sidebar/Layout, or page components.

### iOS
No change. Restate in the report that iOS has no comparable dark header shade (toolbar background and top scroll-edge effect already hidden; Timeline controls use their own glass capsules).

## Screenshots and composites (design §8)
Order:
1. BEFORE any product change, at 8321f9b product code (no new header assertions yet): instrumented-test; copy navigation/rail-dark.png and pane-dark.png to ~/momento_notes/ui-r5/shots/android-before-rail-dark.png and android-before-pane-dark.png (1024×713 dp). Capture web-before-expanded-dark.png and web-before-collapsed-dark.png at 1440×900 (Playwright + built app + local fixture, theme via app setting; same approach as R4).
2. Product change + tests from design §7.
3. AFTER: rerun instrumented-test; copy android-after-rail-dark.png, android-after-pane-dark.png, android-after-pane-light.png. Capture web-after-expanded-dark.png, web-after-collapsed-dark.png, web-after-expanded-light.png.
4. Optional recommended: web-after-scrolled-dark.png if practical. Do not claim scrolled readability from a shot you did not take.
5. Sample dark AFTER pixels (Android x=700, web x=900, y=0..100 should be #000000). Light AFTER header band should match R4 light after shots.
6. Build labeled BEFORE|AFTER composites with ImageMagick into ~/momento_notes/ui-r5/cmp/ exactly as in design §8: android-rail-dark-cmp.png, android-pane-dark-cmp.png, web-expanded-dark-cmp.png, web-collapsed-dark-cmp.png. Use a trap to delete temp files. Do not hand-draw.

## Tests
- ./build_android_client.sh verify (JVM tests including new MomentoThemeTest cases, plus lint)
- ./build_android_client.sh instrumented-test (must include AdaptiveNavigation with the new header assertions and MomentoGlassInstrumentedTest)
- Web (TMPDIR set, same as R4): pnpm lint, pnpm test, pnpm --filter @momento/web exec tsc -b (repo root), pnpm format:check, pnpm build
- Tests to add: MomentoThemeTest header-fill cases; AdaptiveNavigation header pixel assertions (after before-captures); palette.test.ts header-tint color math. See design §7.

## Commit
One clear local commit on main, e.g. `Tint the dark page header with the content background`. Do not bump version. Do not push.

## Report contents
starting SHA, new local SHA(s), files changed, what the gradient was and how it was removed per platform, the readability trade-off from design §1, iOS finding (no change and why), screenshot and composite paths, sampled header pixels, test results, skills opened, confirmation nothing was pushed or deployed, leftover risks.
