# Momento iOS sidebar background screenshots

Captured 2026-12-06 from main at HEAD `b2f220b57173655b8c3c4d91141e48a880a50597`.

## Repository and cleanup

- `git status --short` is empty after capture; application source was never changed.
- Stash remains `stash@{0}: On main: ios-7553fca-local-fixes`, with unchanged object `3cca0984b219202c22206e1df668276580f92430`.
- Temporary `tests/ios/UI/App/SidebarBackgroundTests.swift` was deleted.
- Both disposable simulators were restored to light; querying appearance returned `light` for each before shutdown and deletion. Both device IDs are absent from the final simulator inventory. No devices remain Booted.
- Local fixture server was stopped; no fixture_server.py process remains.
- No commits, deployment, Arch contact, or Claude Code. **NOT PUSHED**.

## Method and appearance

Used disposable iPad Pro 13-inch (M5, 16GB) and iPhone 17 Pro simulators on iOS 26.4 (runtime reports 26.4.1 / 23E254a), portrait orientation. Signed in to `tests/ios/UI/fixture_server.py` over localhost using only the supplied fixture account. The Timeline contains twelve teal fixture photo tiles.

Before light captures, ran `xcrun simctl ui <udid> appearance light`. Then ran `xcrun simctl ui <udid> appearance dark` and relaunched the app for dark captures. The app's default system theme was left unchanged. **Dark mode is supported and system appearance is honored on both devices**, confirmed visually by dark backgrounds and light text in the screenshots.

The temporary XCTest used `navigationRailToggle` for the iPad's 80pt collapsed rail and 280pt expanded pane, and tapped Library for the iPhone modal drawer. Captures use full-screen `XCUIScreen.main.screenshot()` PNG attachments exported with xcresulttool, without cropping or resizing. Every image includes navigation and populated Timeline content. JPEG previews were generated with sips at a maximum dimension of 1400 pixels; all are below 1.5MB.

## Files

| Full-resolution PNG | Dimensions | JPEG preview | Preview bytes |
|---|---|---|---:|
| ipad-collapsed-dark.png | 2064 × 2752 | preview-ipad-collapsed-dark.jpg | 72,039 |
| ipad-collapsed-light.png | 2064 × 2752 | preview-ipad-collapsed-light.jpg | 63,531 |
| ipad-expanded-dark.png | 2064 × 2752 | preview-ipad-expanded-dark.jpg | 90,976 |
| ipad-expanded-light.png | 2064 × 2752 | preview-ipad-expanded-light.jpg | 82,124 |
| iphone-drawer-dark.png | 1206 × 2622 | preview-iphone-drawer-dark.jpg | 91,666 |
| iphone-drawer-light.png | 1206 × 2622 | preview-iphone-drawer-light.jpg | 89,743 |

## Issues and limits

All four device/appearance XCTest runs passed. Light-mode iPad floating control labels appear very faint in the original capture; the sidebar and populated content are fully visible. The iPhone modal drawer naturally dims the visible content strip through the app's scrim. No application changes were made to alter either behavior.

No RGB sampling or quantitative blend-versus-panel conclusion was performed. These originals are provided for the supervisor's pixel analysis.

Work logs, capture script, retained test reference, result bundles, exported attachments, and cleanup verification are in `/Users/zyin/dev/momento_ios_sidebar_bg_work/`. An initial JPEG conversion attempt found Pillow unavailable; previews were successfully generated with macOS sips instead.
