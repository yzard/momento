# Momento iOS quick retest

- HEAD: `b2f220b57173655b8c3c4d91141e48a880a50597`
- Initial tree: clean. Stash preserved: `stash@{0}: On main: ios-7553fca-local-fixes`.
- `afd6fcb..HEAD`: only `src/ios/App/MainShell.swift`, 3 insertions, 2 deletions.
- No local fixes, stash not applied. No commit, push, deployment, or external contact.
- Step A running on untouched HEAD.

## Step A — untouched HEAD

Xcode 27.2 (27B52), iPhone 17 Pro simulator, iOS 26.4.1. Compilation succeeded without fixes. `./build_ios.sh verify` exited 65 solely for the known `LaunchTests.testBLibraryKeepsDataAcrossNavigationAndAlbumEditing` failure at line 184: `mapCluster.fixture` did not appear (the previously reported Asia vs NY fixture issue). No other test failed.

- Python: 3 passed.
- Distinct Xcode tests: **97 passed, 1 failed, 5 skipped** (103 total).
- Expanded parameterized results: **111 passed, 1 failed, 5 skipped**; 6 parameterized tests produced 20 runs.
- xcresult: `/Users/zyin/.local/state/momento/ios/verification-20261206-150809.xcresult`.
- Log: `/Users/zyin/dev/momento_verify_b2f220b_work/verify.log`.
- Machine-readable summaries: `verify-summary.json` and `verify-tests.json` in the work directory.

## Step B — in progress

Disposable iPad Pro 13-inch (M5), iOS 26.4.1, fixture-only credentials. Temporary XCTest uses one fixed touch coordinate over the toggle for both transitions; no movement between taps. Each tap is immediately followed by `XCUIScreen.main.screenshot()`, then the label query (no inserted delay). This is XCTest touch automation, not a hardware mouse-hover test.

### Step B result: PASS (immediate touch captures)

One collapse and one expand, following setup to the expanded state. Both PNG screenshots were visually inspected via their JPEG previews. Collapsed has only the correct right chevron `>` and no clipped “Co…” remnant. Expanded has the correct left chevron `<` and the complete **Collapse navigation** label. No stale chevron in either capture.

| Capture | Immediate accessibility label | Toggle width | Rail width |
|---|---|---:|---:|
| Collapse | Expand navigation | 56 pt | 80 pt |
| Expand | Collapse navigation | 256 pt | 280 pt |

Fixed touch coordinate: x=40, y=1320 pt for both taps. XCTest synchronizes its tap internally; there was no explicit wait, sleep, or query between tap return and screenshot. A physical pointer/hover state was not exercised; fixed-position touch was used. Label was read directly after screenshot acquisition.

- `/Users/zyin/dev/momento_verify_b2f220b_shots/ipad-collapse-immediate.png`
- `/Users/zyin/dev/momento_verify_b2f220b_shots/ipad-expand-immediate.png`
- `/Users/zyin/dev/momento_verify_b2f220b_shots/preview-ipad-collapse-immediate.jpg` — 69,441 bytes
- `/Users/zyin/dev/momento_verify_b2f220b_shots/preview-ipad-expand-immediate.jpg` — 88,584 bytes
- Capture xcresult: `/Users/zyin/dev/momento_verify_b2f220b_work/capture.xcresult` (1 passed, 0 failed).
- Capture source, driver, log and attachment manifest retained in the work directory.

## Final cleanup

- Full HEAD remains `b2f220b57173655b8c3c4d91141e48a880a50597`.
- `git status --short`: empty. No local fixes or remaining temporary test.
- Stash remains `stash@{0}: On main: ios-7553fca-local-fixes`; never applied or dropped.
- Disposable iPad `95A5FA12-470A-47EB-91CA-BC3944F45561` shut down and deleted.
- No Booted simulators and no running Python fixture servers, verified in `cleanup.json`.
- No commit, push, deploy, or contact with Arch. **NOT PUSHED**.
