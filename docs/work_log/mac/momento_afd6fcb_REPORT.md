# Momento afd6fcb retest

HEAD: `afd6fcbc58836cf6e8c95c68876c00bc0b940def`. Initial tree clean; stash `ios-7553fca-local-fixes` preserved.

## Check 1 — FAIL on clean checkout
`./build_ios.sh verify`: Python 3 passed; Swift compile failed at MainShell.swift:113 (failed to produce diagnostic for expression). No XCTest executed. Log: `../momento_verify_afd6fcb_work/verify.log`. Result: `/Users/zyin/.local/state/momento/ios/verification-20261206-144353.xcresult`.

The stashed explicit openLibrary closure type fix was already present. Applied analogous minimal explicit closure type to new toggleRail expression, retaining Transaction/disablesAnimations and `.id(collapsed)`. All subsequent results use this temporary compiler workaround; it will be restored before completion. NOT COMMITTED / NOT PUSHED.

```diff
diff --git a/src/ios/App/MainShell.swift b/src/ios/App/MainShell.swift
index c624a58..a5d1506 100644
--- a/src/ios/App/MainShell.swift
+++ b/src/ios/App/MainShell.swift
@@ -102,10 +102,11 @@ struct MainShell: View {
         .onChange(of: selected) { previous, destination in visited.formUnion([previous, destination]); navigationOpen = false }
     }
     private func drawer(width: CGFloat, permanent: Bool) -> some View {
-        NavigationDrawer(
+        let toggleRail: (() -> Void)? = permanent ? { toggleRailCollapsed() } : nil
+        return NavigationDrawer(
             selected: selected,
             collapsed: permanent && railCollapsed,
-            toggleRail: permanent ? toggleRailCollapsed : nil,
+            toggleRail: toggleRail,
             select: { selected = $0; navigationOpen = false }
         )
         .frame(width: width)

```

Verification completed; final results below.

## Step A rerun with temporary compiler workaround
- Xcode 27.2 (27B52), simulator runtime iOS 26.4.1 (23E254a).
- Python: **3 passed**, 0 failed/skipped.
- XCTest distinct tests: **103 total = 97 passed, 1 failed, 5 skipped**. Parameterized execution counts: 111 passed + 1 failed + 5 skipped; do not confuse these with distinct tests.
- Sole XCTest failure: `LaunchTests/testBLibraryKeepsDataAcrossNavigationAndAlbumEditing`, known `mapCluster.fixture` timeout. No other XCTest failures.
- xcresult: `/Users/zyin/.local/state/momento/ios/verification-20261206-144425.xcresult`.
- Log: `../momento_verify_afd6fcb_work/verify-workaround.log`; summary: `../momento_verify_afd6fcb_work/verify-summary.json`.
- Check 1 remains **FAIL** because untouched HEAD did not compile.

## Check 6 — NOT CHECKED (login required)
Per supervisor's SPA-shell/authentication finding; no credentials entered and no authenticated web access attempted.

## Capture method and limits
Temporary helper: `../momento_verify_afd6fcb_work/VerificationAFDTests.swift`; driver: `../momento_verify_afd6fcb_work/capture.sh`. Fixture credentials only (`ios-test` / `fixture-only`), loopback server. Source toggle transaction and `.id(collapsed)` preserved.

Five full cycles per phase, fixed touch coordinate **(40, 1320)** in iPad portrait. No pointer movement between taps. Each `point.tap()` is immediately followed by `XCUIScreen.main.screenshot()`, then the immediate label read, attachment creation, and assertions. No explicit sleep or wait intervenes between tap and screenshot. XCTest itself synchronizes taps with app idleness; this does not sample every display frame, sustain a physical finger contact, or reproduce mouse hover. Original PNGs are unmodified screenshots; contact sheets are labelled footer crops for visual inspection.

## Check 2 — FAIL under requested visible Expand-label criterion
10 immediate captures: `ipad-toggle-cycle01-{collapse,expand}-immediate.png` through cycle05. Contact sheet: `preview-ipad-toggle-contact.jpg`.
- **PASS stale-pixel subcheck:** all five expanded screenshots show the complete “Collapse navigation” label. All five collapsed screenshots show a clean right chevron, no clipped “Co…” remnant.
- **FAIL literal collapsed-label criterion:** all collapsed screenshots show icon-only navigation, with **no visible “Expand navigation” text**. The accessibility label is correct. This matches current `NavigationDrawer.label` hiding text when collapsed, but does not satisfy the requested visible-label condition.
- All 10 accessibility/width assertions passed; toggle widths 56 collapsed / 256 expanded; pane widths 80 / 280 points.

## Check 4 — PASS for feasible accessibility checks; VoiceOver focus NOT VERIFIED
After all 30 remounts, requerying `app.buttons["navigationRailToggle"]` returns an existing, hittable button with the expected immediate label. Queried `hasFocus`, `isSelected`, and `debugDescription` before/after each tap. Both focus and selection are false before and after; **no positive focus retention can be concluded**, and no transition from true to false was observed. Raw `FOCUS_BEFORE` / `IMMEDIATE` lines and per-toggle debug attachments are retained in capture logs/xcresults.

VoiceOver was not enabled: ordinary simulator XCUITest touch and `hasFocus` do not prove VoiceOver's accessibility cursor survives SwiftUI identity remounts. No desktop Accessibility Inspector or human VoiceOver interaction was used. The feasible automation portion passes; full VoiceOver focus behavior remains unverified.

## Check 3 — FAIL under requested visible Expand-label criterion; motion-state subchecks PASS
Both ON and restored-OFF phases completed five full cycles (10 immediate captures each). All 20 images visually inspected via original previews and labelled footer contact sheets. No “Co…” remnant and no missing expanded “Collapse navigation” text in any capture. Every collapsed capture remains icon-only with no visible Expand label, so the same literal criterion fails as Check 2.

Evidence: `ipad-reducemotion-on-cycle01-{collapse,expand}-immediate.png` through cycle05, and corresponding `ipad-reducemotion-off-*` files. Contact sheets: `preview-ipad-reducemotion-on-contact.jpg`, `preview-ipad-reducemotion-off-contact.jpg`.

Exact commands (executed false → true → false, reboot after each write):
```bash
ipad=96C7F8F9-7F72-416D-93C8-BAC5E864D9F9
xcrun simctl spawn "$ipad" defaults write com.apple.Accessibility ReduceMotionEnabled -bool false
xcrun simctl spawn "$ipad" defaults read com.apple.Accessibility ReduceMotionEnabled
xcrun simctl shutdown "$ipad"
xcrun simctl boot "$ipad"
xcrun simctl bootstatus "$ipad" -b
# Run testBToggle, which launches/relaunches the app.
xcrun simctl spawn "$ipad" defaults write com.apple.Accessibility ReduceMotionEnabled -bool true
xcrun simctl spawn "$ipad" defaults read com.apple.Accessibility ReduceMotionEnabled
xcrun simctl shutdown "$ipad"
xcrun simctl boot "$ipad"
xcrun simctl bootstatus "$ipad" -b
# Run testCReduceMotionOn.
xcrun simctl spawn "$ipad" defaults write com.apple.Accessibility ReduceMotionEnabled -bool false
xcrun simctl spawn "$ipad" defaults read com.apple.Accessibility ReduceMotionEnabled
xcrun simctl shutdown "$ipad"
xcrun simctl boot "$ipad"
xcrun simctl bootstatus "$ipad" -b
# Run testDReduceMotionOff.
```
Readbacks: **0 → 1 → 0**. UIKit runtime assertions in the test runner: **false → true → false**, all passed. Exact xcodebuild invocations in `capture.sh` and each capture log. Reduce Motion restored OFF before cleanup. All 30 toggle checks passed existence, hittability, labels, and width assertions; all 30 report focus=false/selected=false. Collapse → terminate → relaunch persistence also passed at the end of every phase (`ipad-*-collapsed-relaunch.png`).

## Check 5 — PASS (with temporary compile workaround)
- Collapsed persistence passed after terminate/relaunch in each motion phase and in navigation test. Evidence: `ipad-collapsed-relaunch.png`, `ipad-toggle-collapsed-relaunch.png`, `ipad-reducemotion-on-collapsed-relaunch.png`, `ipad-reducemotion-off-collapsed-relaunch.png`.
- Photos, Videos, Screenshots, Documents: compact child button heights **36 points**, rail **80 points**, correct destination navigation, still collapsed. Evidence: `ipad-collapsed-{photos,videos,screenshots,documents}.png`; accessibility trees in work directory record frames. Icons visually smaller than top-level Timeline icon.
- Expanded rail **280 points**. Toggle itself **56 points collapsed / 256 expanded**, satisfying new PhysicalBrowsingTests thresholds (≤80 / >80) across all 30 taps. PhysicalBrowsingTests itself was skipped in normal verification because it requires a signed-in physical device; equivalent assertions ran in temporary fixture tests.
- iPhone drawer and iPad expanded leaf items Albums/Map/Places/Faces/Trash all navigated to expected navigation bars. Right chevrons preserved visually. Evidence: `{iphone,ipad}-leaf-{albums,map,places,faces,trash}.png` and destination counterparts.
- Timeline/Utility/Admin arrow values toggled Collapsed → Expanded; screenshots show right → down chevrons. Group row taps separately navigated to Timeline / Deduplicate / Import. Evidence: `{iphone,ipad}-{timeline,utility,admin}-{folded,opened}.png` and `{iphone,ipad}-group-row-{timeline,utility,admin}.png`.
- Additional landscape rail/pane screenshots and Settings Sign out captures retained. Native app Sign out is in Settings; this is not evidence for the optional website check.
- All five capture invocations passed (one selected test each, zero failures/skips): `capture-phone.xcresult`, `capture-toggle.xcresult`, `capture-reducemotion-on.xcresult`, `capture-reducemotion-off.xcresult`, `capture-ipad.xcresult` in the work directory.

## Final outcome
| Check | Result |
| --- | --- |
| 1. Clean compile + verify | **FAIL**: compiler diagnostic on untouched HEAD. Temporary workaround enables tests; sole XCTest failure is known map fixture timeout. |
| 2. Immediate toggle, OFF | **FAIL literal visible Expand-label condition**; stale-remnant and expanded-label subchecks PASS across 10 screenshots. |
| 3. ON then OFF | **FAIL same visible Expand-label condition**; motion setting and stale-pixel subchecks PASS across 20 screenshots. |
| 4. Remount accessibility/focus | **PASS feasible exists/hittable/label checks**; VoiceOver focus retention **NOT VERIFIED**. |
| 5. Persistence/navigation/width | **PASS** with compiler workaround. |
| 6. Website Settings Sign out | **NOT CHECKED (login required)**. |

## Cleanup and provenance
- Full HEAD: `afd6fcbc58836cf6e8c95c68876c00bc0b940def`. Branch main. Final `git status --short`: empty. Final source diff: empty.
- Stash retained, never applied/dropped: `stash@{0}: On main: ios-7553fca-local-fixes`; object `3cca0984b219202c22206e1df668276580f92430`.
- Temporary compiler workaround fully shown above and in `compiler-fix.diff`, then restored. No commit, push, deployment, Arch contact, or Claude Code use.
- Temporary UITest removed; reproducible helper retained only in work directory. Both disposable simulators shut down/deleted; no Booted simulators, no fixture_server process. Structured evidence: `../momento_verify_afd6fcb_work/cleanup.json`. Reduce Motion OFF before deletion.
- 93 original PNG screenshots, 96 JPEG previews/contact sheets. Every `preview-*.jpg` <1.5 MB; maximum 312,029 bytes.
- All host tools used repository `build/tmp` temporary storage; fixture process and its temporary port directory removed by exit traps.
- Generated `build/ios` project and DerivedData removed after exporting evidence; failed-build xcresults and capture xcresults retained outside build.
