# Momento iOS Check 3 only — physical iPhone, HEAD 06a4d1b

Do ALL remaining device/build/install/UI/screenshot work yourself. No confirmation questions.
NEVER commit, NEVER push, NEVER deploy, NEVER contact Arch. No Claude Code.
NEVER apply or drop stash `ios-7553fca-local-fixes`. NEVER enter, guess, or bypass a PIN.
If the phone re-locks mid-test, STOP immediately, write that the user must unlock it themselves, and do not continue device UI. Report what was completed and restore anything you already changed.
Prefer ~/.codex/skills (write-swift, apple-design) if useful.
Authoritative report: UPDATE `/Users/zyin/dev/momento_verify_06a4d1b_shots/REPORT.md` (keep Checks 1–2 results; add Check 3).
Work logs: `/Users/zyin/dev/momento_verify_06a4d1b_work/`. CLI last = short summary.

## State (supervisor already confirmed, device is unlocked NOW)
- Checkout `/Users/zyin/dev/momento`, main, HEAD = `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233` (includes 8321f9b). Tree CLEAN.
- Stash `stash@{0}: On main: ios-7553fca-local-fixes` must stay untouched.
- Device: **Zhuo’s iPhone**, iPhone 16 Pro Max (iPhone17,2), UDID `00008140-001A29841490801C`, OS 27.3, Developer Mode on. Physical, not Duo, not simulator.
- Team ID for device build/install: `VD5S2ZPJ92` (Apple Development: zhuoyin.us@gmail.com).
- Unlock probe: `lockState` `passcodeRequired` is NOT a reliable “currently locked” flag (it can be true while the device is usable). Treat the device as unlocked only if `xcrun devicectl device info appearance --device 00008140-001A29841490801C` succeeds. Locked if that command says “device was still locked” / error 10003.
- **Original appearance (MUST restore at end):** userInterfaceStyle=**dark**, lookAndFeel=Liquid Glass, textSize=Large, liquidGlassOpacity=0.5, increaseContrast=false, reduceMotion=false, reduceTransparency=false, showBorders=false, colorFilter enabled=true type=none, largerAccessibilitySizes=off. JSON: `/Users/zyin/dev/momento_verify_06a4d1b_work/orig-appearance.json`. Restore with `xcrun devicectl device settings appearance --device 00008140-001A29841490801C --mode dark` (do not change the other appearance flags unless you changed them).
- Fixture: tests/ios/UI/fixture_server.py, ios-test / fixture-only. No real credentials. TMPDIR under build/tmp.
- Temporary UITest OK if removed before finish so git status is empty.

## Stay-awake (already started — keep it going from the first second)
Supervisor already started `/Users/zyin/dev/momento_verify_06a4d1b_work/keep-awake.sh` (pid in keep-awake.pid). It loops every 12s: appearance probe + `device info displays` (logs backlight). If it prints RELOCKED, the phone locked; stop device work.

devicectl has NO auto-lock get/set subcommand. Do NOT install a configuration profile and do NOT open the iOS Settings app just to change Auto-Lock (leave other apps and the home screen untouched). XCUITest sessions usually disable the idle timer; rely on that plus the keep-awake loop. Record in REPORT.md that original Auto-Lock could not be read via devicectl, so it was not changed, and the keep-awake loop + test session were used instead. At the end: `touch /Users/zyin/dev/momento_verify_06a4d1b_work/keep-awake.stop` and confirm the loop exits. Do not use `screen-record` as a keep-awake (red recording indicator would contaminate shots).

If you find a *read-only* way to record the current Auto-Lock value without changing Settings, log it. Only change Auto-Lock if you can set it and reliably restore the exact original.

## Work
1. Reconfirm unlocked (appearance succeeds) and keep-awake is running. If locked: poll every ~15s for up to 3 minutes, then stop and report.
2. Build+install WITHOUT uninstalling: prefer `./build_ios.sh device --team VD5S2ZPJ92 --device 00008140-001A29841490801C --server <fixture-origin>` (or equivalent xcodegen + xcodebuild -allowProvisioningUpdates + `devicectl device install app`). Don’t change other apps or home-screen layout.
3. Reach the compact drawer via the fixture/demo path only (fixture server + MOMENTO_DEFAULT_SERVER_ORIGIN / UI test origin / launch args). No real accounts.
4. Verify compact drawer is still a translucent glass overlay over the 0.3 black scrim, in **light and dark**. Prefer the app Appearance picker (`appearanceSettings`, Follow system / Light / Dark) so you can switch without changing system appearance if possible; otherwise `devicectl device settings appearance --mode light|dark`. Capture with BOTH the open drawer and dimmed content visible:
   - `/Users/zyin/dev/momento_verify_06a4d1b_shots/iphone-device-drawer-light.png`
   - `/Users/zyin/dev/momento_verify_06a4d1b_shots/iphone-device-drawer-dark.png`
   Plus JPEG previews `<1.5MB` (`preview-iphone-device-*.jpg`).
   Sample RGB (ffmpeg rgb24) of: drawer glass (over tiles and/or empty), scrim on visible content, and a 1px boundary. PASS only if it is clearly a glass overlay + dimming scrim, not a continuous blended background.
5. Confirm Sign out is NOT in the drawer (`nav.Logout` absent). Confirm Sign out exists only in Settings (`signOut`). Capture:
   - `/Users/zyin/dev/momento_verify_06a4d1b_shots/iphone-device-settings-signout.png` (light or the theme you have; a second dark shot is optional)
   If feasible against the fixture, Sign out → confirmSignOut → login screen (optional extra evidence).
6. Restore: system appearance **dark** (original), keep-awake stopped, any Auto-Lock change reverted, fixture server killed. Leave other apps and home screen as they were. git status empty; stash intact.

Use `xcrun devicectl device capture screenshot` and/or XCUIScreen for device shots.

Update REPORT.md Check 3 with pass/fail, RGB samples, device identity, paths, what was restored, and the stay-awake method.
