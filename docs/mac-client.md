# Momento for Mac

Run `./build_mac.sh` from the checkout with Xcode, XcodeGen, an Apple Development signing identity and macOS 26 or later.
The locally signed app is in `dist/mac/Momento.app`. This build targets the build Mac.
Set `MOMENTO_SERVER` to prefill a different HTTPS origin. The login field stays editable.

The Mac Catalyst target uses the iPad navigation, library, viewer, account and administration
screens. The Mac timeline also supports dragging the right edge to a month. Web session cookies
and Android APK updates are specific to those clients.

## Backup sources

- Use **Settings → Back up this device** to authorize Photos. Camera filtering applies to this source.
- Use **Settings → Import Folder** to upload existing and new media in a chosen directory and
  its subdirectories without needing Photos permission. Files remain in place. Choose a dedicated
  directory, as all supported files in it are eligible.
- On Mac, the menu bar icon opens the window, selects a directory, pauses or resumes uploads,
  stops watching, or quits. Closing the last window hides the Dock icon and releases the browser views and in-memory
  media caches. Photo backups and folder uploads continue in the same process. Double-click the
  menu bar icon to reopen Momento. Single-click or right-click for commands. Quit stops scanning.
- Apple clients compare successive scans five seconds apart, ignore hidden files and links,
  and verify the original hash. The folder selection is scoped to the server and user.
- iPhone and iPad rescan on activation and request background processing. Android uses the
  system folder picker, a persisted read grant and WorkManager on app start and periodic backup.
  Background timing depends on OS scheduling, network policy and provider availability.
  If a provider revokes access, select the directory again.

## Verification

Run `./build_mac.sh test` for the Mac unit suite. To include upload tests, start
`python3 tests/ios/UI/fixture_server.py --port-file build/tmp/fixture-port` after creating
`build/tmp`. In another terminal run
`./build_mac.sh test "MOMENTO_UI_TEST_ORIGIN=http://127.0.0.1:$(cat build/tmp/fixture-port)"`.
The fixture validates ranges and hashes without connecting to a personal server.

## Password AutoFill

For a server you administer, build with
`MOMENTO_TEAM=ABCDE12345 MOMENTO_AUTOFILL_DOMAIN=photos.example.com ./build_mac.sh`.
Use the Apple team that owns the bundle ID and sign in to that team in Xcode.
The build requests a Catalyst development profile and verifies the signed domain.
Serve the generated `build/tmp/mac-association` JSON at
`https://photos.example.com/.well-known/apple-app-site-association`, merging existing app IDs.
The login form offers the system password picker for that HTTPS origin only. Changing servers
clears the form. The selected macOS credential provider must support passwords for native apps.

## Automated releases

Set repository variable APPLE_RELEASE_ENABLED to true after provisioning.
Push to main or dispatch Apple clients on main. Both unsigned builds run first.
The iOS job uploads to App Store Connect for TestFlight processing. Review
export compliance and tester access in App Store Connect. The Mac job signs
and notarizes a DMG. GitHub publishes the stapled DMG without replacing the
latest Android release. Docker images are not published.

Restrict the ios-release and mac-release environments to main. Each needs
APPLE_TEAM_ID, ASC_ISSUER_ID, ASC_KEY_ID, ASC_KEY_BASE64 (team API key),
SIGNING_P12_BASE64, SIGNING_PASSWORD and PROFILE_BASE64. Use Apple Distribution
and an App Store profile for iOS, Developer ID Application and a Developer ID
profile for Mac. Both profiles must include Associated Domains. Supply secret
values through standard input to gh secret set. Keep signing files outside Git.

Run ./build_apple_release.sh ios check or ./build_apple_release.sh mac check
with Xcode and XcodeGen for unsigned builds.
