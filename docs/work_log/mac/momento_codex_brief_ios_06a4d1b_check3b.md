# Momento iOS Check 3 finish — view existing session, DO NOT sign out

Do ALL remaining device/UI/screenshot work yourself. No confirmation questions.
NEVER commit, NEVER push, NEVER deploy, NEVER contact Arch. No Claude Code.
NEVER apply or drop stash `ios-7553fca-local-fixes`. NEVER enter, guess, or bypass a PIN.
**DO NOT sign out. DO NOT tap Sign out / confirmSignOut. DO NOT enter credentials. DO NOT change account data, password, cache, or server URL.** Viewing the already signed-in UI is explicitly allowed.
If the phone re-locks (appearance fails with error 10003 / “device was still locked”), STOP, report that the user must unlock it, and restore anything already changed.
Prefer ~/.codex/skills if useful.
Update `/Users/zyin/dev/momento_verify_06a4d1b_shots/REPORT.md` (keep Checks 1–2; replace/extend Check 3). Work dir `/Users/zyin/dev/momento_verify_06a4d1b_work/`. CLI last = short summary.

## State
- HEAD `06a4d1bf3647f62f16cc20b240e46f4ffd8dd233`, tree clean. Device: Zhuo’s iPhone, iPhone 16 Pro Max (iPhone17,2), UDID `00008140-001A29841490801C`. Debug build of this SHA is already installed. Session is already signed in.
- Unlock probe: appearance command succeeds = unlocked. `passcodeRequired` alone is not “currently locked.”
- **System appearance is DARK and must stay dark** (do not use `devicectl device settings appearance` to change the system theme). App theme original is **Follow system** (seen earlier on Settings).
- Keep-awake ALREADY RESTARTED: `/Users/zyin/dev/momento_verify_06a4d1b_work/keep-awake.sh` (pid in keep-awake.pid). It activates Momento when backlight is not fully “on and active.” Leave it running until the end, then `touch .../keep-awake.stop` and confirm exit. Do not use screen-record. Do not open iOS Settings.app or install profiles.
- Fixture server is not required. Do not log in again.
- Temporary UITest OK if deleted before finish so git status is empty.

## Work
1. Reconfirm unlocked + keep-awake running. If locked, poll every ~15s up to 3 minutes, then stop.
2. In current system appearance (dark), with app theme Follow system: open the compact Library drawer. Confirm it is a translucent glass overlay over the dimming 0.3 black scrim, and that the drawer has **no** Sign out (`nav.Logout` absent). Screenshot with drawer open AND dimmed content visible:
   `/Users/zyin/dev/momento_verify_06a4d1b_shots/iphone-device-drawer-dark.png`
   Sample RGB (ffmpeg rgb24): drawer glass, scrim on visible content, 1px boundary. JPEG preview `<1.5MB`.
3. Light mode via **app** Settings only: Appearance picker id `appearanceSettings`, set to Light (do not change system appearance). Repeat the drawer check; save `iphone-device-drawer-light.png` + preview + RGB samples. Then set the app theme **back to Follow system**. If you cannot reach the app theme control, report light mode as not verified. Do not open iOS Settings.
4. Open the app’s Settings (not iOS Settings). Confirm Sign out is visible (`signOut`). **Do not tap it.** Screenshot: `iphone-device-settings-signout.png` (after restoring Follow system, this will be dark, which is fine).
5. Use `devicectl device capture screenshot` and/or XCUITest. Personal photos on screen are acceptable; do not crop or alter shots. Do not substitute simulator images.

## Wrap-up
- App theme restored to **Follow system**. System appearance still **dark**. Keep-awake stopped. App left signed in. Other apps / home screen untouched. git status empty; stash intact.
- REPORT.md: pass/fail per item (drawer glass+scrim dark, drawer glass+scrim light, no Sign out in drawer, Sign out visible in Settings), RGB samples, paths, what was restored.
