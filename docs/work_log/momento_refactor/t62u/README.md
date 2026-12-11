# T62U viewer evidence

The Android 15 Docker emulator used a loopback test server. The preview was a blue 4032 × 3024 PNG. The normal and filmstrip thumbnails were red. The media record declared a portrait aspect ratio to test upright preview fitting.

The before directory contains captures from cc91e0230542a53e49eb7221a43133153bf27d07. The after directory contains captures from the release source. Each PNG is a Compose capture. Frame numbers refer to consecutive test-clock frames. The emulator disables system animations, so the loading indicator appears static.

| Capture | Observation |
| --- | --- |
| cached_open_frame0 through frame5 | The focused preview and its two neighbors loaded before reopening. Baseline frames 0 through 2 were gray. Release frames 0 through 5 showed the preview. |
| rotate_frame0 through frame5 | The test recreated the Activity and attached the viewer with a landscape viewport. Both versions showed blue in all six samples. |
| miss_pending and miss_preview | The server held the preview response. The baseline showed red. The release showed a centered indicator on black and then blue. The release made zero normal-thumbnail requests. |
| before/isolated | This baseline sequence opened the cached image without neighbor pressure. It stayed blue. |
| viewer_compare.png | The columns show baseline and release captures. In the recreation row, the red square belongs to the filmstrip. |

The baseline prepared a 2400 × 1800 software bitmap on this emulator. The release prepared a native-size 4032 × 3024 hardware bitmap. The seed.txt files record actual Android allocation sizes.

The gated recreation test used the full ViewerScreen in a ComponentActivity host. It exercised Android Activity recreation and the viewport refit. It did not rotate a physical device. No production or playground media was used.

The release logs are android-verify-release.log, after/android-emulator-release.log, and frontend-tests.log. The final instrumentation XML is in after/instrumented-results.xml. Baseline assertion failures against the new contract are expected. Earlier diagnostic logs record fixture and lifecycle issues found during implementation.

iOS source received a Swift 6.2 syntax parse. iOS build, tests, and device execution were not executed on this host.
