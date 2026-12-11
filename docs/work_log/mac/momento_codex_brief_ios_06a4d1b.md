# Momento iOS verify sidebar blend @ 06a4d1b (includes 8321f9b)

Do ALL build/test/simulator/device work yourself. No confirmation questions.
NEVER commit, NEVER push, NEVER deploy, NEVER contact Arch. No Claude Code.
NEVER apply or drop stash `ios-7553fca-local-fixes`.
Prefer ~/.codex/skills (write-swift, apple-design, general-coding) when useful.
Authoritative report: `/Users/zyin/dev/momento_verify_06a4d1b_shots/REPORT.md`.
Work logs: `/Users/zyin/dev/momento_verify_06a4d1b_work/`. CLI last = short summary.

## State (supervisor already done)
- Checkout `/Users/zyin/dev/momento`, main, HEAD = `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` (includes 8321f9b). Tree CLEAN.
- `git log --oneline b2f220b..HEAD`: 06a4d1b, 8321f9b, e047afe, b62ad8f.
- 8321f9b change in MainShell: permanent rail/pane uses `Color(uiColor: .systemBackground)`; compact/modal drawer STILL uses `Color.clear.glassEffect(.regular, in: .rect)`.
- Stash must remain untouched.
- Xcode 27.2. Team ID for device installs: `VD5S2ZPJ92` (Apple Development: zhuoyin.us@gmail.com (822RSP4JNU)).
- Physical device: **Zhuo’s iPhone**, model **iPhone 16 Pro Max** (`iPhone17,2`), UDID `00008140-001A29841490801C`, OS 27.3, Developer Mode enabled. NOT a Duo. NOT a simulator.
- Fixture: tests/ios/UI/fixture_server.py, ios-test / fixture-only. No real credentials. TMPDIR under build/tmp.
- Temporary UITest OK if deleted before finish so git status empty.

## CRITICAL — passcode / stay awake
- Before ANY device install/UI: `xcrun devicectl device info lockState --device 00008140-001A29841490801C`.
- If locked / passcode / keyguard: **STOP device work immediately**. Write exactly that the user must unlock the iPhone themselves. NEVER enter, guess, or bypass a PIN.
- Standing rule: keep screen awake for the whole device test; record original idle/auto-lock if changed; restore after. Prefer `xcrun devicectl device settings` / any documented stay-awake; do not change unrelated settings.
- Restore device appearance (light/dark) and auto-lock after device work. Restore sim appearance to light.

## Check 1 — compile + verify (NO local fixes)
`./build_ios.sh verify` on Xcode 27.2. Must compile cleanly. Expected: only known mapCluster LaunchTests failure. Report python counts, distinct 97/1/5 ideal, ANY other failure, xcresult path. If compile fails with a one-line typing issue like before, apply minimal workaround, document full diff, revert before finish (or leave uncommitted and report), do not drop stash.

## Check 2 — iPad simulator blend (light + dark)
Disposable iPad Pro 13" (M5). Fixture login. Capture with BOTH sidebar and content visible:
- `ipad-collapsed-light.png`, `ipad-collapsed-dark.png`
- `ipad-expanded-light.png`, `ipad-expanded-dark.png`
Use `xcrun simctl ui <udid> appearance light|dark` (app follows system). After each pair, confirm dark actually applied.
PASS only if sidebar and empty content are ONE continuous background (same RGB ±1–2), no distinct glass column, no dark 2px hairline. Sample RGB with ffmpeg/raw pixels (empty sidebar vs empty content). JPEG previews <1.5MB too. Restore appearance light; delete disposable sim.

## Check 3 — REAL iPhone compact drawer still glass + Sign out in Settings
Only after unlock confirmed.
1. Re-list devices; confirm same physical iPhone UDID.
2. Keep awake; record originals.
3. Install without uninstall: `./build_ios.sh device --team VD5S2ZPJ92 --device 00008140-001A29841490801C --server <fixture-origin>` OR equivalent xcodegen+xcodebuild+devicectl install (allowProvisioningUpdates). Prefer project's device path. Launch with fixture if possible (`MOMENTO_DEFAULT_SERVER_ORIGIN` / UI test origin). Don't use real accounts.
4. Light then dark (app Settings Appearance picker id `appearanceSettings`, or `devicectl device settings appearance` if safe without passcode wall). Capture:
   - `iphone-device-drawer-light.png`, `iphone-device-drawer-dark.png` (drawer open + dimmed content visible)
   - `iphone-device-settings-signout-light.png` (and dark if easy) showing Sign out in Settings
5. Confirm: drawer still translucent glass + scrim; `nav.Logout` absent; Sign out only in Settings; if feasible, sign out against fixture to login screen.
6. Restore appearance + auto-lock/stay-awake; don't leave fixture server running.

If device stays locked the entire time: complete Checks 1–2, leave Check 3 as BLOCKED with lock evidence, and stop.

## Wrap-up
git status empty; stash intact; HEAD SHA; REPORT.md with pass/fail, RGB samples, device identity, paths. Copy PNGs (<1.5MB) or JPEG previews to be ready for box transfer. NOT PUSHED.
