# Android glass findings (2026-11-30, base 4721a45 / 5ad39f5)

5ad39f5 did change Android, but the result can easily look like "nothing happened":

1. New primitives exist: `MomentoGlass.kt`, tokens, `LocalMomentoGlassEnabled`, backdrop capture, `MomentoGlassSurface`.
2. `MomentoGlassSurface` is used in only three places: two wrappers in `MomentoChrome.kt` (`MomentoActionChip`, `MomentoFloatingSurface`) and one surface in `ViewerScreen.kt`. Login, settings, backup, albums page chrome beyond the shared header/docks, sheets, and dialogs were not restyled as glass panels. `LoginScreen` (in `MomentoApplication.kt`) is a solid `Surface(color = MaterialTheme.colorScheme.background)`. `MomentoPageScaffold` paints an opaque `colorScheme.background` behind the page.
3. Real blur is gated by `isMomentoGlassAvailable`: API 31+, not in power-save mode, AND `ANIMATOR_DURATION_SCALE > 0`. minSdk is 26. If the user disabled animations (a common developer/system setting), glass is forced off even on API 35. There is no "translucent tint + scrim" path for older APIs or those gates — the fallback is a nearly opaque solid Surface (`container` alpha 0.98 light / 0.97 dark) plus elevation.
4. Even when glass is on, the tint is `glassContainer` at 0.72/0.70 alpha over a BlurEffect. If backdrop capture fails or the fill is too heavy, it still reads as milky/solid. Backdrop is only installed on some screens (shell overlay, timeline grid, viewer, page scaffolds that have overlay chrome).
5. `TimelineGlassPerformanceInstrumentedTest` is a scroll-budget test. It does not install a runtime performance gate that disables glass on real devices.

The user is right that the Android client does not look like the web glass treatment. The work was mostly tokens/primitives plus chrome/docks/viewer, with a solid fallback that hides the effect on many devices and screens.
