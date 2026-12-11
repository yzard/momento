# Momento R29 implementation

Local main started at `70a748cc647fd2b4cf0f20a473cef9c2fd2d1b15`. The Android version is `1.0.28`.

The verified local commit is `8132e1d2e8c33f806cfd710ebc166bab667f752e`. The worktree is clean and local main is one commit ahead of origin/main. Nothing was pushed or deployed. The backend and signing configuration received no changes.

`./build_android_client.sh verify` passed compilation, all 313 JVM tests, and Android lint. `./build_android_client.sh assemble-debug` produced the debug APK at `/home/zyin/dev/momento/dist/android/debug/momento-android-1.0.28-debug.apk`.

APK SHA-256: `0c6df28ac7388f44de25aa528d57418f97a95540187f339244eaf38d848639bc`.

## Navigation

The expanded web sidebar, Android pane, iOS pane, and phone drawers show an arrow beside each available first-level destination. Albums, Map, Places, Faces, and Trash always point right. Their arrows are part of the link or button. Children and footer Settings have no navigation arrow.

Timeline, Utility, and Admin have separate arrow buttons. Right means folded and down means open. The arrow changes the submenu and keeps the current page. The group row opens Timeline, Deduplicate, or Import. On mobile, entering from another group also reveals its children. Tapping a row again keeps its current expansion state.

Both mobile rails follow the web order for Photos, Videos, Screenshots, and Documents. They also show Utility and Admin children. Each child uses a smaller, centered icon, its destination label for accessibility, and its own selection highlight. On Photos, the rail highlights both Photos and Timeline. Tapping a child keeps the rail at 80 units. Only the footer toggle changes the rail width.

The web uses 16 px child icons and 32 px child rows. Android uses 18 dp icons and 36 dp rows. iOS uses small symbols and 36 pt rows. Mobile group headers offer separate 32-unit navigation and toggle targets. Mobile keeps its plural labels, capability filters, and saved expansion flags. Timeline starts open. Utility and Admin start folded. The web derives the default from the route and retains an explicit toggle until remount. Mobile places Admin children below the row. The web places them above its bottom-anchored Admin row. iOS provides help text and Android provides content descriptions.

Android updates one Compose state value in the tap handler. The width, label, and icon follow that value immediately, while DataStore saves the preference. iOS already toggles AppStorage synchronously. The footer now disables animation for its label and icon. The existing storage keys and the footer position remain in use.

Android also retains the current server capability result when resizing restarts the Compose effect. A server change or an explicit retry starts a new load. This keeps capability-dependent destinations available after rotation.

## Changed files

All paths are relative to the repository root.

| Platform | Files |
| --- | --- |
| Web | `src/frontend/components/layout/Sidebar.tsx`, `tests/frontend/components/layout/Sidebar.test.tsx` |
| Android | `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`, `tests/android/instrumented/io/github/yzard/momento/app/navigation/AdaptiveNavigationInstrumentedTest.kt` |
| iOS navigation | `src/ios/App/MainShell.swift`, `src/ios/App/NavigationDrawer.swift`, `tests/ios/UI/App/LaunchTests.swift`, `tests/ios/UI/App/PhysicalBrowsingTests.swift` |
| iOS compile fixes | `src/ios/App/MainShell.swift`, `src/ios/Core/Network/APIClient.swift`, `src/ios/Feature/Map/MapTileGrid.swift`, `tests/ios/Feature/Viewer/ViewerPrefetcherTests.swift` |
| iOS fixture | `tests/ios/UI/fixture_server.py`, `tests/ios/Build/test_fixture_server.py` |

## iOS scope

The shell gives Swift an explicitly typed main-actor closure. The API method for updating the user is now asynchronous. The tile grid specifies a list of pairs of doubles. The viewer test awaits access to the actor's load session.

The Python fixture binds directly to the loopback address and sets its own server name and port. The regression test replaces the DNS lookup with an exception, then binds a real socket and inspects its address, port, and name.

Native compilation and UI tests remain unverified. The two previously reported launch failures remain open. The map test still depends on a New York fixture marker being visible in the simulator's initial viewport. The Settings test still needs a native trace after Photos permission denial. Neither failure received a speculative change to application behavior. No physical Fold was tested.

## Web and Python verification

| Command | Result |
| --- | --- |
| `pnpm --filter @momento/web lint` | Passed with one existing React Fast Refresh warning in GlassSurface.tsx. |
| `pnpm --filter @momento/web test` | All 382 tests in 94 files passed. |
| `pnpm --filter @momento/web format:check` | Passed. |
| `pnpm --filter @momento/web exec tsc -b` | Passed. |
| `pnpm --filter @momento/web build` | Passed. Vite produced the web application under dist/frontend. |
| `python -Bm unittest discover -s tests/ios/Build -p test_fixture_server.py` | The loopback regression passed on Arch. |

Playwright captured the built web application in Chrome with a local admin fixture. The desktop viewport was 1440 × 900 and the phone viewport was 390 × 844. Files are under `/home/zyin/momento_notes/ui-r2/shots/`.

- `web-pane-timeline-closed.png`
- `web-pane-timeline-open.png`
- `web-phone-timeline-closed.png`
- `web-phone-timeline-open.png`

## Skills opened

- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/code-formatting/SKILL.md`
- `/home/zyin/.codex/skills/apple-design/SKILL.md`
- `/home/zyin/.codex/skills/write-swift/SKILL.md`

The shared navigation reference was `/home/zyin/.codex/skills/add-modify-codebase/references/client-navigation.md`.

## Android emulator verification

`./build_android_client.sh instrumented-test` passed all 96 tests on the Android 15 Docker emulator. Earlier runs exposed a second capability load after the window resized. The final navigation regression checks the request count and the continued presence of all four Timeline children.

The test tapped the Albums arrow, checked the selected destination, and found its arrow still pointing right. It checked each leaf for an unwanted down arrow or toggle. It also exercised Utility and Admin, checked the footer position, and opened the sign-out confirmation from Settings.

The emulator captured these files under `/home/zyin/momento_notes/ui-r2/shots/`. The landscape test uses a 1024 × 713 application viewport. It excludes the portrait emulator's system bars from the simulated landscape window.

| File | Visible state |
| --- | --- |
| `landscape-rail-submenu.png` | Timeline and its four child icons in the 80 dp rail, with the footer toggle at the bottom. |
| `landscape-pane-arrows.png` | Timeline open in the 280 dp pane. Later destinations continue below the scroll area. |
| `landscape-pane-folded-arrows.png` | All eight first-level arrows visible together with Timeline folded. |
| `landscape-pane-leaf-right.png` | Albums selected after a tap on its arrow. The arrow still points right. |
| `landscape-pane-utility-open.png` | Utility open, with Albums still selected. |
| `phone-drawer-arrows.png` | Phone drawer with the Timeline submenu, navigation arrows, and Settings at the bottom. |
| `settings-sign-out.png` | Sign out in Settings. |
