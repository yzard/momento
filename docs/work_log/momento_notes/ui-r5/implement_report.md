# Dark page header tint

The dark header blends into the black page on Android and web. At rest, all 101 sampled rows of exposed header measured `#000000` in both navigation widths. Both light header bands matched the R4 screenshots pixel for pixel.

## Local commit

| Revision | SHA |
| --- | --- |
| Local `origin/main` reference | `b2f220b57173655b8c3c4d91141e48a880a50597` |
| Starting `main` and before captures | `8321f9b2c95f20ce708b3abec9f3a68c7b6318f1` |
| Final `main` | `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` |

The final commit is a direct child of the starting SHA. The local branch is four commits ahead of `origin/main`. Android remains at 1.0.30 (1000030). No push, deployment, Docker image build or retag, or release APK build took place.

## Rendering and readability

Android previously faded from the panel gray `#1C1C1E` to transparent. The header now takes its RGB color from the page background and its opacity from the existing chrome material. This applies to blur, the first frame before blur is ready, tint, and solid fallback. The existing gradient and blur mask still fade out at the bottom.

Web previously faded from `#1C1C1C` in dark mode. The normal and reduced-transparency header rules now use the page background with their existing opacity. The fallback gradient, blur, mask, and forced-colors canvas retain their behavior.

The shade disappears on an empty black page. Photos that scroll behind the title still receive a soft black fade. Removing that fade would leave the white title directly over bright photos. At the top of the web gradient, the calculated title contrast over pure white increases from 6.01:1 to 8.16:1. This calculation describes the strongest part of the fade. The scrolled capture shows the actual title over fixture photos.

iOS has no comparable dark header shade. The navigation bar background and the top scroll-edge effect are hidden. Timeline controls have their own glass capsules. The iOS finding comes from source inspection. This change involved no iOS edits, builds, or UI tests.

## Captures

Android used the Android 15 Docker emulator at 1024 × 713 dp, one pixel per dp. Playwright used Chrome at 1440 × 900 with device scale 1. Both web builds used local fixture responses. Theme selection went through Account Settings. The at-rest shots used the empty Timeline. The scrolled shot used local landscape thumbnails and a 360 px scroll.

| Surface | Before dark | After dark | Labeled comparison |
| --- | --- | --- | --- |
| Android rail | [Before](shots/android-before-rail-dark.png) | [After](shots/android-after-rail-dark.png) | [Compare](cmp/android-rail-dark-cmp.png) |
| Android pane | [Before](shots/android-before-pane-dark.png) | [After](shots/android-after-pane-dark.png) | [Compare](cmp/android-pane-dark-cmp.png) |
| Web expanded | [Before](shots/web-before-expanded-dark.png) | [After](shots/web-after-expanded-dark.png) | [Compare](cmp/web-expanded-dark-cmp.png) |
| Web collapsed | [Before](shots/web-before-collapsed-dark.png) | [After](shots/web-after-collapsed-dark.png) | [Compare](cmp/web-collapsed-dark-cmp.png) |

Additional Android and web captures show the light theme and photos behind the web header. [Android pane, light](shots/android-after-pane-light.png) · [Web expanded, light](shots/web-after-expanded-light.png) · [Web expanded, dark and scrolled](shots/web-after-scrolled-dark.png)

ImageMagick added a 44 px gray label strip and an 8 px divider. Each image region in the four composites matches its source screenshot pixel for pixel. An exit trap removed the temporary label files.

## Pixel measurements

The rail and pane agreed on Android. The expanded and collapsed sidebars agreed on web. All values below are screenshot RGB values at rest.

| Platform and sample | y=0 | y=20 | y=40 | y=60 | y=80 | y=100 |
| --- | --- | --- | --- | --- | --- | --- |
| Android before, x=700 | `#141415` | `#0E0E0E` | `#070708` | `#010101` | `#000000` | `#000000` |
| Android after, x=700 | `#000000` | `#000000` | `#000000` | `#000000` | `#000000` | `#000000` |
| Web before, x=900 | `#131313` | `#0F0F0F` | `#262626` | `#262626` | `#020202` | `#000000` |
| Web after, x=900 | `#000000` | `#000000` | `#262626` | `#262626` | `#000000` | `#000000` |
| Web before, x=700 | `#131313` | `#0F0F0F` | `#0B0B0B` | `#060606` | `#020202` | `#000000` |
| Web after, x=700 | `#000000` | `#000000` | `#000000` | `#000000` | `#000000` | `#000000` |

At x=900 on web, the Search input occupies rows 24 through 67. Every exposed pixel at that column was black after the change. Rows 0 through 100 at x=700 were all black, on Android and web. The Search field explains the exception to the design’s proposed all-black web column.

The Android tests also sampled (panel width + 2, 2), (900, 2), and (900, 40). All three matched the exact background color in both themes and widths. No tolerance was necessary. The full-width light bands from y=0 through 100 had zero differing pixels against their R4 references.

## Tests

| Command | Result |
| --- | --- |
| `./build_android_client.sh instrumented-test`, before | All 97 passed on the starting commit before source or assertion changes. [Log](android-before-test.log) |
| `./build_android_client.sh instrumented-test`, after | All 97 passed with zero skips. The run included the adaptive navigation pixel test and the glass stripe test in both themes across all glass modes. [Log](android-after-test.log) |
| `./build_android_client.sh verify` | Debug and instrumented compilation, all 315 JVM tests, and Android lint passed. The new header test covered six theme and mode combinations. [Log](android-verify.log) |
| `pnpm lint` | Passed with one existing Fast Refresh warning at `GlassSurface.tsx:7`. [Log](web-lint.log) |
| `pnpm test` | All 391 tests passed in 94 files. The palette tests resolved both header tint declarations against each theme and tested compositing and contrast. [Log](web-test.log) |
| `pnpm --filter @momento/web exec tsc -b` | Passed from the repository root. |
| `pnpm format:check` | Passed. [Log](web-format.log) |
| `pnpm build` | Passed. The initial build reused matching frontend assets. The final build used an offline copy of the local package store. [Before log](web-before-build.log) · [After log](web-build.log) |

## Changed files

- `docs/date_header_icon_design.md`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoGlass.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoTheme.kt`
- `src/frontend/styles/index.css`
- `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt`
- `tests/frontend/styles/palette.test.ts`

## Skills opened

- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/references/client-navigation.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/code-formatting/SKILL.md`

The client navigation and editing contract does not apply to this header restyle. It changes no tabs, editor overlays, retained view state, or scroll restoration. All changed files use the repository layout. The formatting skill covers Python source. The changed web files passed the repository’s Prettier check.

## Validation limits

Android visual evidence comes from an emulator. Browser visual evidence comes from Chrome with local fixtures. Other browsers and physical devices were untested. The first read-only inspection preceded the temporary-directory setup. All builds, tests, captures, and composite work used the repository temporary directories.
