# Momento iOS sidebar verification — 06a4d1b

Date: 2026-12-06 (Asia/Shanghai). HEAD: `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233`, main; includes 8321f9b. Xcode 27.2, build 27B52.

## Results

| Check | Result |
| --- | --- |
| 1. Compile + verify | Compilation PASS without local fixes. Test command exits 65 solely for the known mapCluster LaunchTests failure. Distinct counts: **97 passed / 1 failed / 5 skipped**. Python: **3 passed / 0 failed**. No additional test failure. |
| 2. iPad sidebar blend | **PASS**, collapsed and expanded, light and dark. Exact matching backgrounds; no distinct glass column or vertical 2px hairline. |
| 3. Physical iPhone drawer + Settings | **PASS** in the existing session: dark/light glass + scrim, no drawer Sign out, Settings Sign out visible. App Follow system restored; system remains dark. No sign-out performed. |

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

## Check 3 — physical device, existing signed-in session (2026-12-06, 17:07–17:09 CST)

**PASS for all four requested UI criteria.** This replaces the earlier fixture-only blocked attempt. Viewing the existing session was explicitly authorized for this run; no fixture login or sign-out was attempted.

Device: Zhuo’s iPhone, iPhone 16 Pro Max (iPhone17,2), UDID `00008140-001A29841490801C`. Tested checkout: `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233`. Physical XCUITest `ExistingSessionCheckTests/testViewExistingSession` passed: **1 test, 0 failures**, 42.980 seconds. Screenshots are native, uncropped 1320 × 2868 XCUIScreen captures exported from the physical-device xcresult; no simulator substitution or image alteration.

| Item | Result and evidence |
| --- | --- |
| Dark drawer glass + scrim | **PASS.** App Follow system, system dark. Visible blurred underlying UI through the glass drawer; dimmed content remains exposed to its right. [PNG](iphone-device-drawer-dark.png), [JPEG](iphone-device-drawer-dark.jpg). |
| Light drawer glass + scrim | **PASS.** Only app Settings `appearanceSettings` changed to Light. Pale translucent drawer contrasts with dimmed gray content. [PNG](iphone-device-drawer-light.png), [JPEG](iphone-device-drawer-light.jpg). |
| No Sign out in drawer | **PASS.** Both themes assert `nav.Logout` absent and `signOut` absent from the modal drawer accessibility hierarchy. Screenshots show Settings at the drawer bottom. |
| Sign out visible in app Settings | **PASS.** `signOut.isHittable` asserted and screenshot visually inspected after restoring Follow system. **Never tapped.** [PNG](iphone-device-settings-signout.png), [JPEG](iphone-device-settings-signout.jpg). |

The drawer visibly blurs underlying text/controls. Read-only implementation evidence in `src/ios/App/MainShell.swift:82` and `:119` confirms `Color.black.opacity(0.3)` and `Color.clear.glassEffect(.regular, in: .rect)`. Pixel measurements support the visual distinction; a screenshot alone does not identify the compositing implementation.

### RGB samples

Decoded original PNGs with ffmpeg `-f rawvideo -pix_fmt rgb24`; coordinates are native pixels, origin top-left. Each boundary entry is a **single pixel**, not an averaged strip. Drawer width is 280 points / 840 pixels.

| Sample | Coordinate | Dark RGB | Light RGB |
| --- | --- | --- | --- |
| Drawer glass, away from labels | (400,1500) | 32,32,32 | 227,227,227 |
| Scrim over visible content background | (1100,1500) | 0,0,0 | 179,179,179 |
| Last inside boundary pixel | (839,1500) | 32,32,32 | 224,224,224 |
| First outside boundary pixel | (840,1500) | 0,0,0 | 83,83,83 |
| Next outside pixel | (841,1500) | 0,0,0 | 126,126,126 |

Dark exposed text sample (872,467): **171,171,171**, visibly dimmed against black. Black background cannot itself demonstrate darkening; the exposed text and glass blur supply dark-mode visual evidence. Light background **179/255 ≈ 0.70** is consistent with the 0.3 black scrim. The light edge has a narrow dark glass boundary/shadow, as recorded above; this is a modal drawer, not the seamless permanent iPad sidebar criterion.

Requested JPEG previews: dark drawer **117,070 bytes**, light drawer **119,287 bytes**, Settings **426,869 bytes**; each below 1.5 MB. Full frames are preserved. Additional `iphone-device-content-dark.png/.jpg` and `iphone-device-content-light.png/.jpg` capture the unobscured Timeline for context.

**Evidence limitation / incidental observation:** The existing session's Timeline displayed “Could not load — Unauthorized,” so the visible content is the error state rather than loaded personal photos. Settings still displays the existing account and Sign out. This run verifies the requested presentation and control placement, not server authentication health. No Retry, credential entry, sign-out, backup, cache, password, account, or server URL control was used to repair it. Settings also displays pre-existing Photos backup errors; no backup action was taken.

### Restoration and retained evidence

- Initial appearance probe succeeded and keep-awake PID 55868 was running. No error 10003 or currently-locked failure occurred. No PIN interaction.
- App theme was explicitly checked as **Follow system** before testing; changed through app Settings to **Light**, then restored and asserted as **Follow system** before the final Settings capture.
- System appearance was never changed. Final `device info appearance` confirms **dark**, Liquid Glass 50%, Large text, original accessibility flags.
- Existing account session retained; neither `signOut` nor `confirmSignOut` tapped. No credentials entered. iOS Settings, other apps, and home-screen layout were untouched. Auto-Lock unchanged; no profiles or screen-record command.
- `keep-awake.stop` created; log records exit at **17:09:12 CST**, and `ps` confirms PID 55868 is gone.
- Temporary checkout test deleted. Final git status empty; HEAD unchanged. Stash `ios-7553fca-local-fixes` remains `3cca0984b219202c22206e1df668276580f92430`.
- No commit, push, deployment, contact with Arch, Claude Code, stash apply, or stash drop.

Work evidence in `/Users/zyin/dev/momento_verify_06a4d1b_work/`: `ExistingSessionCheckTests.swift`, `iphone-existing-session.log`, `iphone-existing-session.xcresult`, `existing-session-attachments/manifest.json`, `check3-rgb.json`, `iphone-existing-final-appearance.txt`, and `keep-awake.log`. The log includes the original/restored theme markers and captured accessibility hierarchies. All requested screenshots and previews are in `/Users/zyin/dev/momento_verify_06a4d1b_shots/`.

## Cleanup and preservation

- Temporary checkout UITest removed. No tracked source changes; final `git status --porcelain=v1` empty.
- Stash `ios-7553fca-local-fixes` untouched; before/after stash object IDs and subjects match exactly (`stash-before.txt`, `stash-after.txt`).
- Disposable iPad restored to light, shut down, and deleted. Verification iPhone simulator restored to light and shut down.
- Both task fixture servers stopped; no fixture_server.py process remains. Task-specific temporary fixture directories cleaned. Existing build evidence retained.
- HEAD remains `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233`.
- **NOT PUSHED.** No commit, deployment, contact with Arch, Claude Code, stash apply, or stash drop.
