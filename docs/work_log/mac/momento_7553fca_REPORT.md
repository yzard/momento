# Momento iOS verification — 7553fca

Completed with the full-suite failures described below. Checkout: `/Users/zyin/dev/momento`, existing main checkout (no separate worktree).
HEAD: `7553fca570d9e2bef96812b04fc1f91ceb5da06d`.
Initial `git status --short` and `git log --oneline @{upstream}..HEAD` were empty: no pre-existing local changes or locally unpushed commits observed. No remote contacted.

All actions local. NOT PUSHED.

## Verification

Command: `./build_ios.sh verify`, with TMPDIR/TEMP/TMP under repository `build/tmp`; full output: `/Users/zyin/dev/momento_verify_work/verify.log`.

Initial verification attempts: Python 2/2 passed; both stopped with `UI fixture did not start` before Xcode testing. Logs: `verify.log`, `verify-retry.log`. A faulthandler diagnostic located the startup block in `socket.getfqdn` called by `HTTPServer.server_bind`; see `fixture-diagnostic.log` in the work directory. Applying a local fixture-only DNS-free loopback bind, with a regression test. No application changes.

After fixture fix: Python 3/3 passed, then Xcode compilation failed at `APIClient.swift:234`: `await` in synchronous `updateUser`. Local fix adds `async` to that method; its only APIClient caller in SettingsView already uses `try await`. Build log: `verify-fixed.log`. Full verification restarted as `./build_ios.sh verify`, log `verify-final.log`.

Next compilation exposed ambiguous numeric tuple inference in `MapTileGrid.visible`: the antimeridian ternary inferred `[Any]`. Added explicit `[(Double, Double)]` annotation only; existing MapTileGrid tests cover grid and antimeridian behavior. Log: `verify-final.log`. Restart: `./build_ios.sh verify`, log `verify-complete.log`.

Third compiler blocker: MainShell.pages produced `failed to produce diagnostic for expression`. Made the optional main-actor `openLibrary` closure type explicit in a local binding, preserving the permanent-rail nil behavior. Log: `verify-complete.log`. Restart log: `verify-main-shell.log`.

The explicit binding exposed the precise MainShell compiler error: nonisolated closure could not convert to `@MainActor @Sendable`. Added `@MainActor in` to the closure. Final candidate verification log: `verify-main-actor.log`.

Toolchain: Xcode 27.2 (27B52). Requested iPhone 17 Pro and iPad Pro 13-inch (M5) simulators both use installed iOS 26.4 runtime. All simulator operations target this Mac only.

App compilation then succeeded; test compilation found an actor-isolated access in ViewerPrefetcherTests (`let session = api.loads`). Added the required `await`. Restart log: `verify-tests.log`.

Unit execution in `verify-tests.log`: XCTest 20 executed, zero failures; Swift Testing 77 tests in 23 suites, zero failures. UI suite still running.

## Screenshot verification plan

A temporary `Verification7553Tests.swift` will be copied into `tests/ios/UI/App/`, used to capture full-screen XCTest PNG attachments and accessibility trees, then removed. Its archival copy and exact commands are in `/Users/zyin/dev/momento_verify_work/Verification7553Tests.swift` and `capture.sh`. Dedicated disposable simulators of the requested iPhone/iPad models will isolate screenshot login and persistence checks from older simulator Keychain sessions. Only the local fixture credentials will be entered. Captures will be exported to the requested shots directory and visually inspected.

## Full-suite result (completed)

`./build_ios.sh verify` after local compile/fixture fixes completed with exit 65. Authoritative xcresult: `/Users/zyin/.local/state/momento/ios/verification-20261206-131108.xcresult`; log `/Users/zyin/dev/momento_verify_work/verify-tests.log`; machine-readable summary `verify-summary.json`.

- Python build checks: **3 passed, 0 failed**.
- Xcode summary: **103 distinct tests: 96 passed, 2 failed, 5 skipped**. Including parameterized executions, device summary reports **110 passed, 2 failed, 5 skipped**.
- Unit output: 20 XCTest cases passed; Swift Testing reports 77 tests in 23 suites passed. These output counts differ from xcresult's distinct/parameterized aggregation; do not sum them with its totals.
- UI: login/rotation and photo/video controls passed. Library browsing failed at LaunchTests.swift:172 waiting for `mapCluster.fixture`. Settings failed at line 410 waiting for `Back up now` after the actual Photos denial prompt. Physical-device tests were intentionally skipped.
- Failure evidence: map accessibility tree shows Asia/China viewport while the fixed fixture marker is New York (40.7, -74). The settings failure tree shows Timeline after denying Photos, rather than the expected retained Settings page. These broader failures are not evidence that navigation/date-picker acceptance checks passed or failed.
- Exported original-suite evidence: `/Users/zyin/dev/momento_verify_work/verify-attachments/`.

Phone drawer captured and visually inspected (`iphone-drawer.png`, 1206×2622): the 280-point-wide glass background reaches the top and bottom pixel rows, including status-bar and home-indicator safe areas. Its exposed upper-right/lower-right corners are square. It is not a rounded floating card. Content remains inset safely; rounded selected navigation rows are independent of the rectangular drawer background.

Temporary screenshot-helper iterations: v1 encountered the native password-save window's stale touch target; v2 successfully captured the drawer but tapped the Jump-to-date row label rather than its nested switch (accessibility value remained 0). Helper now relaunches after login and taps the switch at its observed right-hand position. These are helper automation corrections, not application changes. A post-test simctl capture produced an inactive black screen and is excluded from acceptance evidence.

## Rail and Library findings

The focused v3 runs passed 1/1 on each disposable simulator (phone `B1DDC9E5-E130-4633-BE2D-1F9A77FA72DE`; iPad `FB4007ED-2F09-42E2-BF1B-DCD1392D783E`). Portrait iPad screen is 1032×1376 points, landscape 1376×1032. A permanent left rail is present in both; expanded width is 280 points, collapsed width 80 points. Icons-only collapse survives terminate/relaunch; the toggle still reads `Expand navigation` after relaunch. Screenshots visually confirm that state.

Timeline's **Library button is hidden/absent**, not redirected to another page, when the permanent rail is present. XCTest asserted `app.buttons["Library"].exists == false` in portrait, after relaunch, and landscape. Source confirms `openLibrary = nil` for permanent rail and TimelineView renders the button only when that closure exists. Compact phone retains the button and opens the modal drawer.

Visual caveat outside the requested shape/persistence behavior: white floating-control labels have very poor contrast on the light fixture background in these captures. This is existing `.foregroundStyle(.white)` styling in FloatingGlass, not changed here. Immediate rail-toggle screenshots also showed a brief old-label transition; stable relaunch screenshot confirms the actual collapsed state. Calendar popup itself is readable and fully on-screen on phone and iPad. Actual year-wheel capture is being completed separately (the v3 year selector matched Timeline's date button and is not accepted as year-overlay evidence).

Corrected year-overlay checks: **phone v4 1 passed / 0 failed; iPad v4 1 passed / 0 failed**. Both explicitly wait for the native picker wheels after tapping the popup's Month button. Phone screenshot shows December/2026 wheels fully contained in the popup, with no clipped year overlay or incorrect-height calendar. Result bundles: `/Users/zyin/.local/state/momento/ios/capture-7553-phone-v4.xcresult` and `capture-7553-ipad-v4.xcresult`. Logs archived as `capture-phone-v4.log` and `capture-ipad-v4.log`.

## Exact focused build/test commands

Working directory for all commands: `/Users/zyin/dev/momento`. Host environment: `TMPDIR=$PWD/build/tmp TEMP=$PWD/build/tmp TMP=$PWD/build/tmp PYTHONDONTWRITEBYTECODE=1`. The entrypoint creates its own child temp directory under that root. Fixture origin for the focused runs was `http://127.0.0.1:63465`; only `ios-test` / `fixture-only` were entered. Turquoise media squares are the fixture's deliberately tiny synthetic PNGs, not missing user photos.

The initial screenshot script created isolated devices with:

```sh
xcrun simctl create 'Momento 7553 Phone QA' com.apple.CoreSimulator.SimDeviceType.iPhone-17-Pro com.apple.CoreSimulator.SimRuntime.iOS-26-4
xcrun simctl create 'Momento 7553 iPad QA' com.apple.CoreSimulator.SimDeviceType.iPad-Pro-13-inch-M5-16GB com.apple.CoreSimulator.SimRuntime.iOS-26-4
```

Both use runtime version 26.4.1. Final year-overlay builds/tests:

```sh
./build_ios.sh project
xcodebuild -project build/ios/Momento.xcodeproj -scheme Momento -derivedDataPath build/ios/DerivedData -configuration Debug CODE_SIGN_IDENTITY=- MOMENTO_UI_TEST_ORIGIN=http://127.0.0.1:63465 -parallel-testing-enabled NO -only-testing:MomentoUITests/Verification7553Tests -destination 'platform=iOS Simulator,id=B1DDC9E5-E130-4633-BE2D-1F9A77FA72DE' -resultBundlePath /Users/zyin/.local/state/momento/ios/capture-7553-phone-v4.xcresult test
xcodebuild -project build/ios/Momento.xcodeproj -scheme Momento -derivedDataPath build/ios/DerivedData -configuration Debug CODE_SIGN_IDENTITY=- MOMENTO_UI_TEST_ORIGIN=http://127.0.0.1:63465 -parallel-testing-enabled NO -only-testing:MomentoUITests/Verification7553Tests -destination 'platform=iOS Simulator,id=FB4007ED-2F09-42E2-BF1B-DCD1392D783E' -resultBundlePath /Users/zyin/.local/state/momento/ios/capture-7553-ipad-v4.xcresult test
```

The final settled iPad capture repeats the last command with `capture-7553-ipad-v5.xcresult`, using the temporary helper's 1.2-second settling delay before each screenshot. Exact orchestration including fixture startup/exit trap is archived in `capture.sh` and `capture-ipad-settled.sh` under the work directory. No tracked build-script changes.

PNG screenshots are full-screen `XCUIScreen.main.screenshot()` attachments, exported with `xcrun xcresulttool export attachments --path RESULT --output-path DIRECTORY`, then renamed from the export manifest. JPEG previews use `sips -s format jpeg -s formatOptions 80 -Z 1400 INPUT.png --out preview-NAME.jpg`. All original PNGs are preserved at simulator resolution.

## Final acceptance result

- Build: succeeds after the minimal local fixes below. Full verification is **not green**: 96 distinct passed / 2 failed / 5 skipped, plus Python 3/3 passed.
- Requested phone drawer shape: **PASS**, edge-to-edge rectangular background.
- Requested iPad portrait/landscape permanent rail: **PASS**, expanded and icons-only states captured.
- Collapsed persistence after relaunch: **PASS**, backed by explicit XCTest label/absence assertions and screenshots.
- Timeline Library button with permanent rail: **absent/hidden**, does not navigate anywhere.
- Native Timeline filters, calendar, month/year overlay: **PASS for the requested visual checks** on phone and iPad; both wheels remain within the popup. No custom height/clipping regression observed. Date selection submission to backend was not part of this focused visual check.
- Final settled iPad v5: **1 test passed, 0 failed**, with no transient old toggle label in final PNGs. Final phone v4: **1 test passed, 0 failed**. Earlier v3/v4 iPad passes are additional iterations, not additional unique tests.
- Existing light-background floating-control contrast remains a documented visual limitation. The broader map and Photos-denial UI test failures remain unresolved; this report does not claim a fully passing suite.

## Screenshot files

All paths are on this Mac in `/Users/zyin/dev/momento_verify_7553fca_shots/`. PNGs and matching accessibility-tree text files are from phone v4 and iPad v5 XCTest attachments. All 12 JPEG previews were checked to be below 1,500,000 bytes (largest: 113,693 bytes).

| Case | Full-resolution PNG | JPEG preview | Preview bytes |
|---|---|---|---:|
| ipad-datepicker-year | [ipad-datepicker-year.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-datepicker-year.png) | [preview-ipad-datepicker-year.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-datepicker-year.jpg) | 107513 |
| ipad-datepicker | [ipad-datepicker.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-datepicker.png) | [preview-ipad-datepicker.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-datepicker.jpg) | 113693 |
| ipad-filters | [ipad-filters.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-filters.png) | [preview-ipad-filters.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-filters.jpg) | 97283 |
| ipad-landscape-collapsed | [ipad-landscape-collapsed.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-landscape-collapsed.png) | [preview-ipad-landscape-collapsed.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-landscape-collapsed.jpg) | 59078 |
| ipad-landscape | [ipad-landscape.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-landscape.png) | [preview-ipad-landscape.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-landscape.jpg) | 78898 |
| ipad-rail-collapsed | [ipad-rail-collapsed.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-rail-collapsed.png) | [preview-ipad-rail-collapsed.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-rail-collapsed.jpg) | 56989 |
| ipad-rail-expanded | [ipad-rail-expanded.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-rail-expanded.png) | [preview-ipad-rail-expanded.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-rail-expanded.jpg) | 75329 |
| ipad-rail-relaunch | [ipad-rail-relaunch.png](/Users/zyin/dev/momento_verify_7553fca_shots/ipad-rail-relaunch.png) | [preview-ipad-rail-relaunch.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-ipad-rail-relaunch.jpg) | 56989 |
| iphone-datepicker-year | [iphone-datepicker-year.png](/Users/zyin/dev/momento_verify_7553fca_shots/iphone-datepicker-year.png) | [preview-iphone-datepicker-year.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-iphone-datepicker-year.jpg) | 81506 |
| iphone-datepicker | [iphone-datepicker.png](/Users/zyin/dev/momento_verify_7553fca_shots/iphone-datepicker.png) | [preview-iphone-datepicker.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-iphone-datepicker.jpg) | 90563 |
| iphone-drawer | [iphone-drawer.png](/Users/zyin/dev/momento_verify_7553fca_shots/iphone-drawer.png) | [preview-iphone-drawer.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-iphone-drawer.jpg) | 76992 |
| iphone-filters | [iphone-filters.png](/Users/zyin/dev/momento_verify_7553fca_shots/iphone-filters.png) | [preview-iphone-filters.jpg](/Users/zyin/dev/momento_verify_7553fca_shots/preview-iphone-filters.jpg) | 72441 |

## Cleanup and final worktree

Temporary screenshot test removed from the repository; archived Swift helper and runner scripts remain in `/Users/zyin/dev/momento_verify_work/`. Task-owned `build/ios` and `build/tmp/verify7553` were removed. Both disposable QA simulators were shut down and deleted. The originally supplied iPhone simulator is shut down; the original iPad was not modified. `simctl list devices booted` showed no booted simulators. Fixture subprocesses exited via traps; the final fixture PID was confirmed absent. No user media or real accounts were used.

HEAD remains `7553fca570d9e2bef96812b04fc1f91ceb5da06d`. Six files have local uncommitted fixes, no unrelated work appeared. The new regression file uses intent-to-add so that the full diff includes it despite the existing case-insensitive `build/` ignore pattern; no content is staged. `git diff --check` passed.

No commits were created. **NOT PUSHED.** No deployment, SSH, remote Git operation, or contact with Arch/another development machine was performed. API tests used the loopback fixture; native MapKit may use its normal system map services.

## Full local diff

Also saved verbatim at `/Users/zyin/dev/momento_verify_work/fixes.diff`. Changes cover the DNS-free local fixture bind and its regression test, missing Swift concurrency annotations, and explicit map tuple typing. No visual redesign or production data change.

```diff
diff --git a/src/ios/App/MainShell.swift b/src/ios/App/MainShell.swift
index 303323a..4a0875c 100644
--- a/src/ios/App/MainShell.swift
+++ b/src/ios/App/MainShell.swift
@@ -121,13 +121,14 @@ struct MainShell: View {
     }
 
     private func pages(permanent: Bool, modalOpen: Bool) -> some View {
-        ZStack {
+        let openLibrary: (@MainActor () -> Void)? = permanent ? nil : { @MainActor in navigationOpen = true }
+        return ZStack {
             ForEach(Destination.allCases.filter { visited.contains($0) || $0 == selected }) { destination in
                 NavigationStack {
                     content(destination)
                         .accessibilityHidden(selected != destination || modalOpen)
                         .environment(\.pageActive, selected == destination && !modalOpen)
-                        .environment(\.openLibrary, permanent ? nil : { navigationOpen = true })
+                        .environment(\.openLibrary, openLibrary)
                         .navigationTitle(destination.rawValue)
                         .toolbar(selected == destination && !modalOpen ? .visible : .hidden, for: .navigationBar)
                         .toolbarBackground(.hidden, for: .navigationBar)
diff --git a/src/ios/Core/Network/APIClient.swift b/src/ios/Core/Network/APIClient.swift
index 591e4fb..52ee40c 100644
--- a/src/ios/Core/Network/APIClient.swift
+++ b/src/ios/Core/Network/APIClient.swift
@@ -227,7 +227,7 @@ actor APIClient {
         session = saved
     }
 
-    func updateUser(_ user: User) throws {
+    func updateUser(_ user: User) async throws {
         guard var saved = session else { return }
         saved.user = user
         try vault.write(saved)
diff --git a/src/ios/Feature/Map/MapTileGrid.swift b/src/ios/Feature/Map/MapTileGrid.swift
index 196d7df..8a5e48b 100644
--- a/src/ios/Feature/Map/MapTileGrid.swift
+++ b/src/ios/Feature/Map/MapTileGrid.swift
@@ -16,7 +16,7 @@ enum MapTileGrid {
     static func visible(_ bounds: BoundingBox, zoom: Int) -> Set<MapTileID> {
         let p = precision(zoom), side = 1 << ((p-6)/2)
         var tiles = Set<MapTileID>()
-        let ranges = bounds.west <= bounds.east ? [(bounds.west,bounds.east)] : [(bounds.west,180),(-180,bounds.east)]
+        let ranges: [(Double, Double)] = bounds.west <= bounds.east ? [(bounds.west,bounds.east)] : [(bounds.west,180),(-180,bounds.east)]
         for (west,east) in ranges {
             for x in index(west,360,side)...index(east,360,side) {
                 for y in index(bounds.south,180,side)...index(bounds.north,180,side) {
diff --git a/tests/ios/Build/test_fixture_server.py b/tests/ios/Build/test_fixture_server.py
new file mode 100644
index 0000000..7fd0596
--- /dev/null
+++ b/tests/ios/Build/test_fixture_server.py
@@ -0,0 +1,17 @@
+import importlib.util
+from pathlib import Path
+import unittest
+from unittest.mock import patch
+
+
+class FixtureServerTests(unittest.TestCase):
+    def test_loopback_binding_does_not_resolve_hostnames(self):
+        path = Path(__file__).parents[1] / "UI" / "fixture_server.py"
+        spec = importlib.util.spec_from_file_location("ios_fixture_server", path)
+        fixture = importlib.util.module_from_spec(spec)
+        spec.loader.exec_module(fixture)
+        with patch("socket.getfqdn", side_effect=AssertionError("DNS is unavailable")):
+            with fixture.LoopbackHTTPServer(("127.0.0.1", 0), fixture.Handler) as server:
+                self.assertEqual(server.server_address[0], "127.0.0.1")
+                self.assertGreater(server.server_port, 0)
+                self.assertEqual(server.server_name, "localhost")
diff --git a/tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift b/tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift
index ec0cc69..8bf9b96 100644
--- a/tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift
+++ b/tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift
@@ -30,7 +30,7 @@ struct ViewerPrefetcherTests {
 
     @Test func focusChangeCancelsUnwantedWorkAndKeepsAnOverlappingRead() async throws {
         let api = APIClient(transport: .shared, session: nil)
-        let session = api.loads
+        let session = await api.loads
         let (events, started) = AsyncStream<String>.makeStream()
         let (release, finish) = AsyncStream<Bool>.makeStream()
         func start(_ path: String) -> Task<Data, Error> {
diff --git a/tests/ios/UI/fixture_server.py b/tests/ios/UI/fixture_server.py
index a193db2..215ba67 100644
--- a/tests/ios/UI/fixture_server.py
+++ b/tests/ios/UI/fixture_server.py
@@ -7,6 +7,7 @@ import re
 from collections import Counter
 from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
 from pathlib import Path
+from socketserver import TCPServer
 from threading import Lock
 
 USER = dict(id=1, username="ios-test", email="ios@example.invalid", role="admin", isReserved=False,
@@ -208,11 +209,19 @@ class Handler(BaseHTTPRequestHandler):
         self.upload_reply(upload_id)
 
 
+class LoopbackHTTPServer(ThreadingHTTPServer):
+    def server_bind(self):
+        # This loopback fixture does not need HTTPServer's potentially blocking DNS lookup.
+        TCPServer.server_bind(self)
+        self.server_name = "localhost"
+        self.server_port = self.server_address[1]
+
+
 if __name__ == "__main__":
     parser = argparse.ArgumentParser()
     parser.add_argument("--port-file", type=Path, required=True)
     args = parser.parse_args()
-    server = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
+    server = LoopbackHTTPServer(("127.0.0.1", 0), Handler)
     args.port_file.write_text(str(server.server_address[1]))
     try:
         server.serve_forever()
```
