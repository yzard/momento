# Momento UI R4 — implement (Codex astra, model gpt-6.2-astra)

Repo: ~/dev/momento @ b2f220b57173655b8c3c4d91141e48a880a50597 (= origin/main, clean). Read AGENTS.md.
Follow the design exactly: ~/momento_notes/ui-r4/design.md

## Installed skills — USE THESE
Skills live in ~/.codex/skills (canonical copies also at ~/dev/skills/<name>/SKILL.md; repo AGENTS.md still wins).
Load and follow these that apply:
- add-modify-codebase (also read references/client-navigation.md; if it does not apply because this is a restyle only, say so in the report)
- project-structure
- general-coding
- code-formatting
apple-design is optional and only if it genuinely helps; this task follows a Google Photos / Material look, not an Apple redesign. Do not force iOS or Apple styling.
There is no dedicated Android/Compose or React skill installed. Do not invent skills.
Do not load write-swift, animation, wiki, grilling, sql, REST, fastapi, or docker-build (you must not touch Dockerfiles or deploy).
In implement_report.md, list the exact skill files you opened.

## Standing rules — MUST FOLLOW
- Local commit(s) on main only, fast-forward-able from b2f220b. **Do NOT push. Do NOT deploy. Do not build or retag Docker images.**
- Do NOT touch NAS/Caddy/docker registry/signing keys/DB snapshots. Never print credentials.
- Android build/test ONLY via ./build_android_client.sh (Docker). Never host gradle/adb/java/SDK/emulator, and never invoke Android Dockerfiles directly.
- Before any host tool, `mkdir -p "$PWD/build/tmp"` and set TMPDIR, TEMP, and TMP to that absolute path.
- Do NOT touch iOS sources or tests. Do not contact MacBook Pro or any other machine.
- Do not assemble a release APK. `playground/` is not disposable.
- After verify: write ~/momento_notes/ui-r4/implement_report.md and ~/momento_notes/ui-r4/implement_status.txt (OK/FAIL + sentence). Screenshots under ~/momento_notes/ui-r4/shots/ (not dist/build).

## Changes (from design.md — follow it)
Android and web desktop sidebar backgrounds must equal the content-area background (same theme token), with no divider and no tonal elevation/glass panel. Keep the selected-item highlight tokens and readable contrast. Phone/modal drawer and web mobile sheet stay as sheets.

### Android — MomentoApplication.kt + tests, then version bump
Follow design §7 exactly:
- Replace NavigationDestinations `backdrop` with an explicit `NavigationContainer` (`Continuous` vs `Sheet`). Permanent rail/pane use Continuous: `Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("navigation-panel"), propagateMinConstraints = true)` plus `LocalContentColor` for `colors.content`. No border, glass, highlight line, or elevation.
- Sheet branch keeps the existing MomentoGlassSurface. Caller: `if (permanent) Continuous else Sheet(...)`.
- Keep PermanentDrawerSheet transparent and 80dp/280dp widths. Do not change RailItem, DrawerItem, drawerItemColors, HorizontalDivider, destinations, toggle placement, persistence, ModalDrawerSheet/scrim, MomentoTheme tokens, MomentoGlassSurface itself, or the page-header gradient.
- Tests per design §6: extract the AdaptiveNavigation fixture helper; add `permanentNavigationSharesTheContentBackground` (pixel assertions) and `navigationSelectionStaysVisibleOnTheContentBackground` in MomentoThemeTest.kt. Keep the `navigation-panel` tag on both containers.

### Web
- Sidebar.tsx: desktop aside `'hairline-r bg-sidebar'` → `'bg-background'`. Mobile sheet keeps glass+shadow; change only `md:bg-sidebar` fallback to `md:bg-background`.
- Remove obsolete `--sidebar` from index.css (light and dark) and `sidebar` from tailwind.config.js.
- Tests: add Sidebar.test.tsx case (aside has bg-background, not bg-sidebar or hairline-r). Drop `'sidebar'` from palette.test.ts. Keep footer border-t assertion. Do not change highlight classes, widths, persistence, scrim, footer hairline-t, GlassSurface, or hairline utilities generally.

### Do not touch
iOS, backend, Docker, MomentoGlass.kt / MomentoTheme.kt tokens, header gradient, SettingsStore, Room, navigation destinations.

## Screenshots — BEFORE first, then AFTER
Names and plan: design §9, under ~/momento_notes/ui-r4/shots/.

Order (design §8):
1. BEFORE any product change, at b2f220b product code: add only test-side capture support (fixture extraction and themed capture calls, WITHOUT the new background/highlight assertions that would fail on b2f220b). Run `./build_android_client.sh instrumented-test`. Copy `navigation/{rail,pane,phone-drawer}-{light,dark}.png` from the reports directory to android-before-*.png. Capture web-before-* with Playwright against the built app and a local fixture account (same approach as r3; 1440×900 desktop; set theme via the app theme setting).
2. Then make the product change and add the assertions. Rerun instrumented-test and copy to android-after-*.png. Capture web-after-*. Optional: web-after-mobile-sheet-{light,dark}.png at 390×844 to confirm the sheet is unchanged.
3. Confirm AFTER: no vertical line at the rail/pane edge; rail/pane pixels equal content background (#FFFFFF light, #000000 dark); selected highlight still visible; phone drawer and web mobile sheet visually unchanged. Check the dark header seam (design §2) and report it. Do not widen the change to “fix” the header.

## Tests
- ./build_android_client.sh verify (JVM tests + lint)
- ./build_android_client.sh instrumented-test (must include AdaptiveNavigation with the new assertions). If the full suite is impractical, say so in the report.
- Web (repo root / src/frontend as in r2/r3, TMPDIR set): pnpm lint, pnpm test, pnpm --filter @momento/web exec tsc -b (from repo root), pnpm format:check, and pnpm build.

## Commits
Two local commits on main, fast-forward-able from b2f220b:
1. The UI + test change, e.g. `Make Android and web navigation share the content background`
2. Follow-up bump, matching 179b7de: `Bump Android client to 1.0.30` touching only `src/android/version.txt` (versionName 1.0.30; versionCode is derived as 1000030).

Do not push. Do not change signing.

## Report contents
starting SHA, new local SHA(s), files changed per platform, whether web changed (yes; summarize), Android version 1.0.30 / 1000030, before/after screenshot paths, test results, dark header seam observation, skills actually opened, confirmation nothing was pushed or deployed, leftover risks (iOS unbuilt, Fold untested, highlight contrast already below 3:1 as in design §10).
