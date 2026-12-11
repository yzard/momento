# Momento iOS retest — 179b7de

- SHA: `179b7de39f53168c8170c87146ba463983c20348`
- Initial working tree: clean.
- Initial stash: `stash@{0}: On main: ios-7553fca-local-fixes`; will not apply or drop.
- Scope: local fixture only; no commit, push, deployment, or remote machine access.
- Step A: running untouched `./build_ios.sh verify`; log: `/Users/zyin/dev/momento_verify_179b7de_work/verify.log`.

## Incremental results
- Check 1 **PASS**: untouched application and test targets compiled; XCTest began. No local source fixes applied.
- Python build tests: **3 passed, 0 failed**.
- Screenshot harness prepared outside the repository, pending completion of Step A.

## Step A — untouched verification completed
- Result: `TEST FAILED` solely for known `LaunchTests/testBLibraryKeepsDataAcrossNavigationAndAlbumEditing`, `LaunchTests.swift:184`, waiting for `mapCluster.fixture`.
- Known Settings failure **did not reproduce**: `testCSettingsRowsAndChoicesPreserveAccount` passed (62.751 seconds).
- xcresult distinct totals: **103 tests: 97 passed, 1 failed, 5 skipped**. Parameterized executions add 14 passing runs: device totals **111 passed, 1 failed, 5 skipped** (117 executions).
- Python: **3 passed**, separate from xcresult totals.
- xcresult: `/Users/zyin/.local/state/momento/ios/verification-20261206-141353.xcresult`.
- Machine-readable evidence: `../momento_verify_179b7de_work/verify-summary.json` and `verify-tests.json`.
- Unexpected diagnostic: Xcode logged “Restarting after unexpected exit, crash, or test timeout” after the library test failure; final xcresult reports only the one known failing test. No compiler fixes needed or applied.
- Step B started with temporary `Verification179Tests.swift` and disposable simulators; original app source unchanged.
- Unit target breakdown: **97 distinct unit tests: 94 passed, 0 failed, 3 skipped**. XCTest units: 20/20 passed. Swift Testing: 77 distinct tests, 74 passed and 3 skipped; 6 parameterized tests produced 20 argument runs (14 additional passes).
- UI target breakdown: **6 distinct UI tests: 3 passed, 1 failed, 2 skipped** (physical-device-only tests skipped).
- Unit skips: PhotoKit fixture export, explicitly selected device original read, and selected backup failure device audit; these require opt-in fixture/device modes.

## Step B — phone results
- Phone screenshot harness: **2 tests passed, 0 failures**, `../momento_verify_179b7de_work/capture-phone.xcresult` and `capture-phone.log`.
- Check 2 **PASS**: full-height 280pt drawer meets top/bottom/leading screen edges with square corners, including safe-area background; visually inspected `iphone-drawer-initial.png`. No `nav.Logout` or drawer `signOut`; Settings signOut → confirmSignOut → login passed (`iphone-settings-signout.png`, `iphone-signed-out.png`).
- All leaf taps Albums/Map/Places/Faces/Trash reached their matching navigation bars. Initial and post-selection `iphone-leaf-*.png` show right chevrons; no leaf toggle buttons exist. Source `leafArrow` always selects `.right`.
- Timeline/Utility/Admin arrow buttons each asserted `Collapsed` then `Expanded`, with matching right/down chevrons in `iphone-{timeline,utility,admin}-{folded,opened}.png`. Group row taps independently reached Timeline/Deduplicate/Import, evidenced by `iphone-group-row-*.png` and log assertions.
- Admin opened screenshot shows its down arrow near the scroll viewport bottom; children extend below the viewport (ordinary scrollable drawer content).
- Check 5 phone portion **PASS**: date filter, calendar popup, and month/year wheel captured (`iphone-date-*.png`); visually inspected year wheel is legible and contained within screen.

## Step B — iPad results and visual failure
- iPad screenshot harness: **2 tests passed, 0 assertion failures**, `../momento_verify_179b7de_work/capture-ipad.xcresult` and `capture-ipad.log`. Visual inspection found the failure below that accessibility assertions do not detect.
- Check 3 **FAIL — immediate visual toggle state is stale**. `ipad-collapsed-immediate.png` shows a clipped “Co…” remnant of **Collapse navigation** to the right of the bottom toggle, with overlapping/transitional chevrons. `ipad-expanded-immediate.png` shows the old right-facing toggle arrow with its text still absent immediately after expansion. No sleep or intervening assertion occurs between `toggle.tap()` and `XCUIScreen.main.screenshot()` in the saved harness. Immediately following screenshot acquisition, accessibility labels are correct: expand → `Collapse navigation`, collapse → `Expand navigation`. Thus accessibility passes while rendered content transiently lags.
- Check 3 other subchecks **PASS**: rail width asserted **80pt**; Photos/Videos/Screenshots/Documents buttons each **36pt high**, visibly smaller icons, each navigates to its matching title and retains collapsed width/state. See `ipad-collapsed-{initial,photos,videos,screenshots,documents}.png`.
- Collapsed state persists after terminate/relaunch: `ipad-collapsed-relaunch.png`, asserted `Expand navigation`. Toggle is below Settings at bottom, asserted frame ordering. No drawer logout.
- Collapsed group arrows remain visible beside their group icons; all three independently toggle right/down (`Collapsed`/`Expanded`) while rail stays narrow. Children appear as compact icons on opening. See `ipad-collapsed-{timeline,utility,admin}-{folded,opened}.png`. Leaf chevrons are intentionally hidden in the icon-only rail (source places leafArrow under `if !collapsed`).
- Check 4 **PASS**: expanded pane width asserted **280pt**; right-facing leaf arrows persist after each of the five leaf selections, all five navigate; each group arrow toggles and each group row navigates to Timeline/Deduplicate/Import. Bottom toggle is below Settings. `ipad-expanded-portrait.png` and `ipad-expanded-landscape.png` show both orientations; group and leaf evidence appears in the stable file list below. Immediate transition artifact belongs to check 3 above.
- Check 5 **PASS** on both phone and iPad: Timeline date → Jump to date → Date popup → month/year wheel exercised. `ipad-date-filters.png`, `ipad-date-popup.png`, `ipad-date-year-wheel.png` and phone counterparts show readable controls and contained calendar/wheel layouts.
- Unexpected environment behavior: fresh iPad first boot/automation preparation took about 160 seconds before tests; it recovered without retry or source modification.
- Screenshot suite totals are separate from Step A: **4 passed, 0 failed**, plus the manual visual failure in check 3.

## Stable screenshot file list

All paths below are relative to `/Users/zyin/dev/momento_verify_179b7de_shots/`. Original PNGs are full simulator captures; previews are JPEGs with longest edge at most 1600px, each under 1,500,000 bytes. 66 PNGs and 66 corresponding previews. Accessibility trees are retained with matching `*-tree.txt` names in the work directory.

| PNG | JPEG preview | Preview bytes |
|---|---|---:|
| [ipad-admin-folded.png](ipad-admin-folded.png) | [preview-ipad-admin-folded.jpg](preview-ipad-admin-folded.jpg) | 88699 |
| [ipad-admin-opened.png](ipad-admin-opened.png) | [preview-ipad-admin-opened.jpg](preview-ipad-admin-opened.jpg) | 94535 |
| [ipad-collapsed-admin-folded.png](ipad-collapsed-admin-folded.png) | [preview-ipad-collapsed-admin-folded.jpg](preview-ipad-collapsed-admin-folded.jpg) | 70883 |
| [ipad-collapsed-admin-opened.png](ipad-collapsed-admin-opened.png) | [preview-ipad-collapsed-admin-opened.jpg](preview-ipad-collapsed-admin-opened.jpg) | 72304 |
| [ipad-collapsed-documents.png](ipad-collapsed-documents.png) | [preview-ipad-collapsed-documents.jpg](preview-ipad-collapsed-documents.jpg) | 70883 |
| [ipad-collapsed-immediate.png](ipad-collapsed-immediate.png) | [preview-ipad-collapsed-immediate.jpg](preview-ipad-collapsed-immediate.jpg) | 72653 |
| [ipad-collapsed-initial.png](ipad-collapsed-initial.png) | [preview-ipad-collapsed-initial.jpg](preview-ipad-collapsed-initial.jpg) | 69537 |
| [ipad-collapsed-landscape.png](ipad-collapsed-landscape.png) | [preview-ipad-collapsed-landscape.jpg](preview-ipad-collapsed-landscape.jpg) | 72502 |
| [ipad-collapsed-photos.png](ipad-collapsed-photos.png) | [preview-ipad-collapsed-photos.jpg](preview-ipad-collapsed-photos.jpg) | 69587 |
| [ipad-collapsed-relaunch.png](ipad-collapsed-relaunch.png) | [preview-ipad-collapsed-relaunch.jpg](preview-ipad-collapsed-relaunch.jpg) | 69537 |
| [ipad-collapsed-screenshots.png](ipad-collapsed-screenshots.png) | [preview-ipad-collapsed-screenshots.jpg](preview-ipad-collapsed-screenshots.jpg) | 71581 |
| [ipad-collapsed-timeline-folded.png](ipad-collapsed-timeline-folded.png) | [preview-ipad-collapsed-timeline-folded.jpg](preview-ipad-collapsed-timeline-folded.jpg) | 69247 |
| [ipad-collapsed-timeline-opened.png](ipad-collapsed-timeline-opened.png) | [preview-ipad-collapsed-timeline-opened.jpg](preview-ipad-collapsed-timeline-opened.jpg) | 70869 |
| [ipad-collapsed-utility-folded.png](ipad-collapsed-utility-folded.png) | [preview-ipad-collapsed-utility-folded.jpg](preview-ipad-collapsed-utility-folded.jpg) | 70883 |
| [ipad-collapsed-utility-opened.png](ipad-collapsed-utility-opened.png) | [preview-ipad-collapsed-utility-opened.jpg](preview-ipad-collapsed-utility-opened.jpg) | 71388 |
| [ipad-collapsed-videos.png](ipad-collapsed-videos.png) | [preview-ipad-collapsed-videos.jpg](preview-ipad-collapsed-videos.jpg) | 52843 |
| [ipad-date-filters.png](ipad-date-filters.png) | [preview-ipad-date-filters.jpg](preview-ipad-date-filters.jpg) | 109380 |
| [ipad-date-popup.png](ipad-date-popup.png) | [preview-ipad-date-popup.jpg](preview-ipad-date-popup.jpg) | 127849 |
| [ipad-date-year-wheel.png](ipad-date-year-wheel.png) | [preview-ipad-date-year-wheel.jpg](preview-ipad-date-year-wheel.jpg) | 122037 |
| [ipad-destination-albums.png](ipad-destination-albums.png) | [preview-ipad-destination-albums.jpg](preview-ipad-destination-albums.jpg) | 72081 |
| [ipad-destination-faces.png](ipad-destination-faces.png) | [preview-ipad-destination-faces.jpg](preview-ipad-destination-faces.jpg) | 74264 |
| [ipad-destination-map.png](ipad-destination-map.png) | [preview-ipad-destination-map.jpg](preview-ipad-destination-map.jpg) | 307902 |
| [ipad-destination-places.png](ipad-destination-places.png) | [preview-ipad-destination-places.jpg](preview-ipad-destination-places.jpg) | 71359 |
| [ipad-destination-trash.png](ipad-destination-trash.png) | [preview-ipad-destination-trash.jpg](preview-ipad-destination-trash.jpg) | 77494 |
| [ipad-expanded-immediate.png](ipad-expanded-immediate.png) | [preview-ipad-expanded-immediate.jpg](preview-ipad-expanded-immediate.jpg) | 86490 |
| [ipad-expanded-landscape.png](ipad-expanded-landscape.png) | [preview-ipad-expanded-landscape.jpg](preview-ipad-expanded-landscape.jpg) | 96061 |
| [ipad-expanded-portrait.png](ipad-expanded-portrait.png) | [preview-ipad-expanded-portrait.jpg](preview-ipad-expanded-portrait.jpg) | 88459 |
| [ipad-group-row-admin.png](ipad-group-row-admin.png) | [preview-ipad-group-row-admin.jpg](preview-ipad-group-row-admin.jpg) | 128424 |
| [ipad-group-row-timeline.png](ipad-group-row-timeline.png) | [preview-ipad-group-row-timeline.jpg](preview-ipad-group-row-timeline.jpg) | 88699 |
| [ipad-group-row-utility.png](ipad-group-row-utility.png) | [preview-ipad-group-row-utility.jpg](preview-ipad-group-row-utility.jpg) | 118020 |
| [ipad-leaf-albums.png](ipad-leaf-albums.png) | [preview-ipad-leaf-albums.jpg](preview-ipad-leaf-albums.jpg) | 72081 |
| [ipad-leaf-faces.png](ipad-leaf-faces.png) | [preview-ipad-leaf-faces.jpg](preview-ipad-leaf-faces.jpg) | 74264 |
| [ipad-leaf-map.png](ipad-leaf-map.png) | [preview-ipad-leaf-map.jpg](preview-ipad-leaf-map.jpg) | 312025 |
| [ipad-leaf-places.png](ipad-leaf-places.png) | [preview-ipad-leaf-places.jpg](preview-ipad-leaf-places.jpg) | 71359 |
| [ipad-leaf-trash.png](ipad-leaf-trash.png) | [preview-ipad-leaf-trash.jpg](preview-ipad-leaf-trash.jpg) | 77494 |
| [ipad-settings-signout.png](ipad-settings-signout.png) | [preview-ipad-settings-signout.jpg](preview-ipad-settings-signout.jpg) | 142123 |
| [ipad-signed-out.png](ipad-signed-out.png) | [preview-ipad-signed-out.jpg](preview-ipad-signed-out.jpg) | 75527 |
| [ipad-timeline-folded.png](ipad-timeline-folded.png) | [preview-ipad-timeline-folded.jpg](preview-ipad-timeline-folded.jpg) | 82771 |
| [ipad-timeline-opened.png](ipad-timeline-opened.png) | [preview-ipad-timeline-opened.jpg](preview-ipad-timeline-opened.jpg) | 88699 |
| [ipad-utility-folded.png](ipad-utility-folded.png) | [preview-ipad-utility-folded.jpg](preview-ipad-utility-folded.jpg) | 88699 |
| [ipad-utility-opened.png](ipad-utility-opened.png) | [preview-ipad-utility-opened.jpg](preview-ipad-utility-opened.jpg) | 90404 |
| [iphone-admin-folded.png](iphone-admin-folded.png) | [preview-iphone-admin-folded.jpg](preview-iphone-admin-folded.jpg) | 88930 |
| [iphone-admin-opened.png](iphone-admin-opened.png) | [preview-iphone-admin-opened.jpg](preview-iphone-admin-opened.jpg) | 88897 |
| [iphone-date-filters.png](iphone-date-filters.png) | [preview-iphone-date-filters.jpg](preview-iphone-date-filters.jpg) | 85143 |
| [iphone-date-popup.png](iphone-date-popup.png) | [preview-iphone-date-popup.jpg](preview-iphone-date-popup.jpg) | 104106 |
| [iphone-date-year-wheel.png](iphone-date-year-wheel.png) | [preview-iphone-date-year-wheel.jpg](preview-iphone-date-year-wheel.jpg) | 94535 |
| [iphone-destination-albums.png](iphone-destination-albums.png) | [preview-iphone-destination-albums.jpg](preview-iphone-destination-albums.jpg) | 38886 |
| [iphone-destination-faces.png](iphone-destination-faces.png) | [preview-iphone-destination-faces.jpg](preview-iphone-destination-faces.jpg) | 41948 |
| [iphone-destination-map.png](iphone-destination-map.png) | [preview-iphone-destination-map.jpg](preview-iphone-destination-map.jpg) | 198971 |
| [iphone-destination-places.png](iphone-destination-places.png) | [preview-iphone-destination-places.jpg](preview-iphone-destination-places.jpg) | 37751 |
| [iphone-destination-trash.png](iphone-destination-trash.png) | [preview-iphone-destination-trash.jpg](preview-iphone-destination-trash.jpg) | 49834 |
| [iphone-drawer-initial.png](iphone-drawer-initial.png) | [preview-iphone-drawer-initial.jpg](preview-iphone-drawer-initial.jpg) | 88906 |
| [iphone-group-row-admin.png](iphone-group-row-admin.png) | [preview-iphone-group-row-admin.jpg](preview-iphone-group-row-admin.jpg) | 111239 |
| [iphone-group-row-timeline.png](iphone-group-row-timeline.png) | [preview-iphone-group-row-timeline.jpg](preview-iphone-group-row-timeline.jpg) | 58160 |
| [iphone-group-row-utility.png](iphone-group-row-utility.png) | [preview-iphone-group-row-utility.jpg](preview-iphone-group-row-utility.jpg) | 101782 |
| [iphone-leaf-albums.png](iphone-leaf-albums.png) | [preview-iphone-leaf-albums.jpg](preview-iphone-leaf-albums.jpg) | 75518 |
| [iphone-leaf-faces.png](iphone-leaf-faces.png) | [preview-iphone-leaf-faces.jpg](preview-iphone-leaf-faces.jpg) | 79802 |
| [iphone-leaf-map.png](iphone-leaf-map.png) | [preview-iphone-leaf-map.jpg](preview-iphone-leaf-map.jpg) | 147315 |
| [iphone-leaf-places.png](iphone-leaf-places.png) | [preview-iphone-leaf-places.jpg](preview-iphone-leaf-places.jpg) | 75567 |
| [iphone-leaf-trash.png](iphone-leaf-trash.png) | [preview-iphone-leaf-trash.jpg](preview-iphone-leaf-trash.jpg) | 77514 |
| [iphone-settings-signout.png](iphone-settings-signout.png) | [preview-iphone-settings-signout.jpg](preview-iphone-settings-signout.jpg) | 140378 |
| [iphone-signed-out.png](iphone-signed-out.png) | [preview-iphone-signed-out.jpg](preview-iphone-signed-out.jpg) | 83550 |
| [iphone-timeline-folded.png](iphone-timeline-folded.png) | [preview-iphone-timeline-folded.jpg](preview-iphone-timeline-folded.jpg) | 77626 |
| [iphone-timeline-opened.png](iphone-timeline-opened.png) | [preview-iphone-timeline-opened.jpg](preview-iphone-timeline-opened.jpg) | 88929 |
| [iphone-utility-folded.png](iphone-utility-folded.png) | [preview-iphone-utility-folded.jpg](preview-iphone-utility-folded.jpg) | 88930 |
| [iphone-utility-opened.png](iphone-utility-opened.png) | [preview-iphone-utility-opened.jpg](preview-iphone-utility-opened.jpg) | 90007 |

## Other observations and scope limits
- Map destination captures also show the known Asia viewport instead of the New York fixture marker. Fresh simulator screenshots include the native location permission alert; navigation and leaf-chevron state remain visible. Step A independently reproduces the marker timeout.
- Timeline floating controls appear very low contrast (white content on pale glass) against the white fixture screen, especially on iPad (`ipad-expanded-portrait.png`). This is a visual observation outside the specified drawer/date checks, not an additional XCTest failure. The requested navigation labels and date picker content are readable.
- Screenshots prove sampled rendered states; the immediate toggle artifact is captured directly, but its total duration was not measured.

## Final check summary

| Check | Result |
|---|---|
| 1. Compile without local fixes | PASS |
| 2. Phone drawer, arrows, navigation, Settings sign-out | PASS |
| 3. iPad collapsed rail and immediate toggle | FAIL: stale visual toggle content; other subchecks pass |
| 4. iPad expanded pane, arrows and navigation, portrait/landscape | PASS |
| 5. Phone and iPad date popup and month/year wheel | PASS |

## Wrap-up
- Final SHA: `179b7de39f53168c8170c87146ba463983c20348`.
- `git status --short`: empty; no tracked or untracked repository diff.
- `git stash list`: `stash@{0}: On main: ios-7553fca-local-fixes`; untouched.
- Local application/compiler fixes: **none**. Full final source diff: empty. Temporary screenshot test removed; reproducible copy retained in `../momento_verify_179b7de_work/Verification179Tests.swift`.
- **NOT PUSHED**. No commit, deployment, remote machine access, or Claude Code used.
- Disposable simulators deleted: phone `8305E970-84FD-438D-A547-B0B15F59D55A`, iPad `6DA5FD82-53F3-402C-BDB8-44C87A3DFE7C`. The original Step A simulator is shut down.
- `xcrun simctl list devices | grep Booted`: empty. `pgrep -lf fixture_server`: empty. Structured cleanup evidence: `../momento_verify_179b7de_work/cleanup.json`.
- Temporary fixture directory `build/tmp/verify179` removed by capture script exit trap. Build entrypoint temporary directories cleaned by their exit traps.
- Optional removal of ignored `build/ios` was rejected by automatic approval review: “rm -f style commands are not permitted. Use a safer approach.” Those generated build intermediates were retained; required simulator/server/test-file cleanup is complete.
- 66 original PNGs + 66 previews delivered. Largest preview: **312,025 bytes**, below 1.5MB.
