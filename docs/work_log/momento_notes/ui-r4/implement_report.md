# Continuous navigation background

Android permanent navigation and the web desktop sidebar now use the page background. The former vertical divider is gone in both themes. The working tree is clean. The two commits are local to `main`. Nothing was pushed or deployed.

## Commits

| Revision | SHA | Change |
| --- | --- | --- |
| Starting point | `b2f220b57173655b8c3c4d91141e48a880a50597` | Original product code for all before captures |
| Implementation | `b62ad8f878612ec71bf80408a0c51fcf3bbff36d` | Shared navigation background and regression tests |
| Version | `e047afe452816f1e70223296f9d4cb6d9f908548` | Only `src/android/version.txt` changed. Android version 1.0.30 gives version code 1000030. |

## Visual results

| Surface | Light | Dark |
| --- | --- | --- |
| Android rail and pane | Former border and page both measure `#FFFFFF`. | Former border and page both measure `#000000` below the header. |
| Web expanded and collapsed sidebar | Fill changed from `#F7F7F7` to `#FFFFFF`. | Fill changed from `#0F0F0F` to `#000000`. |
| Selected Timeline item on Android | Highlight measures `#E0E0E0` on white. | Highlight measures `#383838` on black. |
| Selected Timeline item on web | Highlight measures `#ECECEC` on white. | Highlight measures `#232323` on black. |

The Android test sampled the old border at x = 79 and 279. It also sampled x = 0 and 2 at y = 360 and 680. Each sample matched the content pixel at (900, 500). The web sidebar measured 80 or 288 pixels wide. Its right border went from one pixel to zero.

A faint seam is visible beside the dark header in both Android widths. At the top, the header measures `#141415` beside black navigation. By y = 80, both sides measure black. The web header also fades to black by y = 100. The page retains its gradient.

The Android phone drawer retains its glass surface, outline, and dimmed backdrop. The captures look alike. Small pixel differences near the top reach 6 of 255 per channel in light mode and 5 in dark mode. Both web mobile sheet pairs match pixel for pixel.

## Tests

| Command | Result |
| --- | --- |
| `./build_android_client.sh instrumented-test` before | All 97 emulator tests passed on Android 15. Only the test fixture and capture code differed from the starting revision. |
| `./build_android_client.sh instrumented-test` after | All 97 passed, including the background, selected item, and drawer edge assertions. |
| `./build_android_client.sh verify` | Debug and instrumented builds passed. All 314 JVM tests and Android lint passed. |
| `pnpm lint` | Passed with one existing Fast Refresh warning in `GlassSurface.tsx` at line 7. |
| `pnpm test` | All 389 tests in 94 files passed. |
| `pnpm --filter @momento/web exec tsc -b` | Passed from the repository root. |
| `pnpm format:check` | Passed. |
| `pnpm build` | Vite exported the production frontend. Playwright used this build for the after captures. |

The first Android baseline compilation found a context reference that moved with the fixture. The corrected fixture passed the full suite before product edits. Both Android commands reused cached Docker images. No image build, retag, or release APK build took place.

## Screenshots

All 24 original PNGs are under `~/momento_notes/ui-r4/shots/`. The Android landscape viewport measured 1024 × 713 dp at one pixel per dp. The phone viewport measured 411 × 914 dp and produced 1079 × 2399 pixels. Playwright opened the built app in Chrome with a local fixture account and selected each theme in Account Settings. Desktop captures measure 1440 × 900 pixels. Mobile web captures measure 390 × 844 pixels.

| Surface | Before light | After light | Before dark | After dark |
| --- | --- | --- | --- | --- |
| Android rail | [Before light](shots/android-before-rail-light.png) | [After light](shots/android-after-rail-light.png) | [Before dark](shots/android-before-rail-dark.png) | [After dark](shots/android-after-rail-dark.png) |
| Android pane | [Before light](shots/android-before-pane-light.png) | [After light](shots/android-after-pane-light.png) | [Before dark](shots/android-before-pane-dark.png) | [After dark](shots/android-after-pane-dark.png) |
| Android phone drawer | [Before light](shots/android-before-phone-drawer-light.png) | [After light](shots/android-after-phone-drawer-light.png) | [Before dark](shots/android-before-phone-drawer-dark.png) | [After dark](shots/android-after-phone-drawer-dark.png) |
| Web expanded | [Before light](shots/web-before-expanded-light.png) | [After light](shots/web-after-expanded-light.png) | [Before dark](shots/web-before-expanded-dark.png) | [After dark](shots/web-after-expanded-dark.png) |
| Web collapsed | [Before light](shots/web-before-collapsed-light.png) | [After light](shots/web-after-collapsed-light.png) | [Before dark](shots/web-before-collapsed-dark.png) | [After dark](shots/web-after-collapsed-dark.png) |
| Web mobile sheet | [Before light](shots/web-before-mobile-sheet-light.png) | [After light](shots/web-after-mobile-sheet-light.png) | [Before dark](shots/web-before-mobile-sheet-dark.png) | [After dark](shots/web-after-mobile-sheet-dark.png) |

## Changed files

### Android

- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `src/android/version.txt`
- `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt`

### Web

- `src/frontend/components/layout/Sidebar.tsx`
- `src/frontend/styles/index.css`
- `src/frontend/tailwind.config.js`
- `tests/frontend/components/layout/Sidebar.test.tsx`
- `tests/frontend/styles/palette.test.ts`

## Skills

- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/references/client-navigation.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/code-formatting/SKILL.md`

The client navigation reference covers tab state and editor flows. This restyle changes neither flow. The formatting skill targets Python. The repository uses Prettier for the changed web files.

## Limits

The Android highlight differs from its surroundings by 1.32:1 in light mode and 1.79:1 in dark mode. Both values remain below the 3:1 guidance for state indicators. Text and icons on the Android highlight retain at least 11.7:1 contrast. Android validation used an emulator. The physical Fold was untested, and iOS was unbuilt.
