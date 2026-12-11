# Momento iOS sidebar verification — 06a4d1b

Date: 2026-12-06 (Asia/Shanghai). HEAD: `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233`, main; includes 8321f9b. Xcode 27.2, build 27B52.

## Results

| Check | Result |
| --- | --- |
| 1. Compile + verify | Compilation PASS without local fixes. Test command exits 65 solely for the known mapCluster LaunchTests failure. Distinct counts: **97 passed / 1 failed / 5 skipped**. Python: **3 passed / 0 failed**. No additional test failure. |
| 2. iPad sidebar blend | **PASS**, collapsed and expanded, light and dark. Exact matching backgrounds; no distinct glass column or vertical 2px hairline. |
| 3. Physical iPhone drawer + Settings | **BLOCKED** by passcode requirement at initial and final lock checks. No physical install, launch, UI interaction, or settings change performed. |

## Check 1 evidence

Command: `./build_ios.sh verify` on the unchanged checkout. No typing workaround or production source edit was needed.

Failure: `LaunchTests/testBLibraryKeepsDataAcrossNavigationAndAlbumEditing()` at `tests/ios/UI/App/LaunchTests.swift:184`: `XCTAssertTrue(cluster.waitForExistence(timeout: 15))` for `mapCluster.fixture`.

- Authoritative xcresult: `/Users/zyin/.local/state/momento/ios/verification-20261206-163535.xcresult`
- Log: `/Users/zyin/dev/momento_verify_06a4d1b_work/verify.log`
- Parsed summary: `/Users/zyin/dev/momento_verify_06a4d1b_work/verify-summary.json`
- Distinct total: 103. The per-device summary reports 111 passing executions due to parameterized tests; the top-level distinct count is 97, not 111.
- LaunchTests A, C (Settings/account controls and fixture sign-out), and D passed; B failed only at the map assertion. PhysicalBrowsing tests were skipped, not evidence of physical-device coverage.
- Runtime selected by the default project command: iPhone 17 Pro simulator, iOS 26.4.1 (23E254a).

## Check 2 evidence

Disposable iPad Pro 13-inch (M5), iPad17,4, UDID `F3839BBD-8336-4F29-87CB-175A44CC2C2E`, iOS 26.4.1. The installed iOS 27.2 runtime (`iOS-27-2-iPhone19-4`) rejected this iPad as incompatible; the installed compatible iOS 26.4 runtime was used. Compilation still used Xcode 27.2.

Temporary `SidebarBlendTests` logged in with `ios-test` / `fixture-only` against the local fixture server, selected empty Trash, and captured both sidebar states. Each light/dark test passed. System appearance was changed with `xcrun simctl ui <udid> appearance light|dark`; the app retained its default system appearance. Both dark captures were visually inspected and their black RGB values independently confirm dark mode actually applied for each pair.

All coordinates below are native PNG pixels, origin top-left, image size 2064 × 2752. RGB values came from ffmpeg-decoded `rgb24` raw pixels, not the lossy previews. Sidebar point `(40,1800)`, content point `(1000,1800)`.

| PNG | Sidebar RGB | Content RGB | Boundary strip result |
| --- | --- | --- | --- |
| [ipad-collapsed-light.png](ipad-collapsed-light.png) | 255,255,255 | 255,255,255 | All 10,400 pixels white |
| [ipad-collapsed-dark.png](ipad-collapsed-dark.png) | 0,0,0 | 0,0,0 | All 10,400 pixels black |
| [ipad-expanded-light.png](ipad-expanded-light.png) | 255,255,255 | 255,255,255 | All 10,400 pixels white |
| [ipad-expanded-dark.png](ipad-expanded-dark.png) | 0,0,0 | 0,0,0 | All 10,400 pixels black |

Collapsed boundary strip: x=154…166 around x=160 (80 points). Expanded: x=554…566 around x=560 (280 points). Both use y=1500…2299. The 13-pixel strips span both sides of the boundary with no differing pixels, ruling out a vertical dark hairline in those empty regions. Visual review of all four full screenshots found a continuous background. The horizontal divider above Settings remains visible and is unrelated to the sidebar/content boundary.

PNG files are 142,903–197,652 bytes; matching `.jpg` previews are 44,224–64,214 bytes. All are below 1.5 MB and ready for Box transfer; no transfer was performed.

Additional evidence in `/Users/zyin/dev/momento_verify_06a4d1b_work/`:

- `ipad-light.xcresult`, `ipad-dark.xcresult`, corresponding `.log` files and exported attachment manifests.
- `rgb-samples.json` and reproducible `sample_pixels.py`.
- `ipad-light-appearance.txt`, `ipad-dark-appearance.txt`, `ipad-restored-appearance.txt`.
- `SidebarBlendTests.swift` and `capture.sh` preserve the temporary test procedure outside the checkout.

Incidental visual observation outside the requested blend criterion: the light Trash screenshots show nearly invisible labels on the two top-right pill controls; dark labels are legible. No fix was applied.

## Check 3 block and device identity

`devicectl list devices` identifies **Zhuo’s iPhone**, **iPhone 16 Pro Max (iPhone17,2)**, physical, UDID `00008140-001A29841490801C`. It is not a Duo or simulator. OS 27.3 and Developer Mode were supplied in the supervisor state; no additional device UI verification was attempted.

Initial and final `xcrun devicectl device info lockState --device 00008140-001A29841490801C` returned:

```text
deviceIdentifier: 97C7CB91-FAD9-5D9D-9B1F-94A0DB141970
passcodeRequired: true
unlockedSinceBoot: true
```

**The user must unlock the iPhone themselves.** No PIN was entered, guessed, or bypassed. Device work stopped at the lock gate. Appearance, idle/auto-lock, and stay-awake settings were never changed, so no device restoration was necessary. Physical drawer translucency/scrim, Settings Sign out, absence of nav.Logout, and fixture sign-out remain unverified on this physical device. No requested iPhone screenshots were fabricated or substituted with simulator shots.

Read-only source inspection confirms MainShell retains `Color.clear.glassEffect(.regular, in: .rect)` for the compact/modal drawer and a black 0.3-opacity scrim; permanent navigation uses `Color(uiColor: .systemBackground)`. This is source evidence only, not a physical visual pass.

Lock and identity logs: `device-lock.txt`, `device-lock-final.txt`, `devices.txt` in the work directory.

## Cleanup and preservation

- Temporary checkout UITest removed. No tracked source changes; final `git status --porcelain=v1` empty.
- Stash `ios-7553fca-local-fixes` untouched; before/after stash object IDs and subjects match exactly (`stash-before.txt`, `stash-after.txt`).
- Disposable iPad restored to light, shut down, and deleted. Verification iPhone simulator restored to light and shut down.
- Both task fixture servers stopped; no fixture_server.py process remains. Task-specific temporary fixture directories cleaned. Existing build evidence retained.
- HEAD remains `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233`.
- **NOT PUSHED.** No commit, deployment, contact with Arch, Claude Code, stash apply, or stash drop.
