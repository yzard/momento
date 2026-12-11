You are writing a concrete Android-specific glass implementation plan for Momento. Do not implement code. Do not commit, push, or deploy.

Repository: /home/zyin/dev/momento
Current commit: 4721a45 on main (glass redesign already landed as 5ad39f5; WebDAV cache is 4721a45). Today is 2026-11-30.

Write the plan to this exact file, overwriting if it exists:
  /home/zyin/dev/momento/docs/android_glass_plan.md

Read first:
- /home/zyin/momento_refactor/stash_analysis/ANDROID_GLASS_FINDINGS.md (this is the honest investigation; confirm or correct it from the code)
- docs/apple_glass_design.md and docs/branding.md (honor brand: neutral black/white/gray, semantic colors only for destructive/status, selection mark is one circle with a white check)
- src/android/.../designsystem/MomentoGlass.kt, MomentoChrome.kt, MomentoPageScaffold.kt, MomentoTheme.kt, MomentoTokens.kt
- LoginScreen in src/android/.../app/MomentoApplication.kt
- Timeline, Viewer, Albums, Settings (including backup settings), ShellOverlay / nav / top bar, sheets/dialogs

## The problem

The user looked at the Android client and said the glass/translucent style was not applied ("你没改啊"). They want Android to match the web: real translucency/blur.

## Requirements for the plan

- Use real translucency/blur: RenderEffect / Compose BlurEffect on API 31+.
- On older APIs (minSdk 26) and when blur is genuinely unavailable: a visibly translucent tinted surface plus a scrim — not the current nearly opaque 0.97/0.98 solid fill. Text contrast must stay accessible.
- Do not treat `ANIMATOR_DURATION_SCALE == 0` as a reason to disable glass. Reduced-motion can keep a static blur/tint. Power-save or a real reduce-transparency setting may still fall back to the translucent-tint path.
- Per-screen plan, concrete and implementable, for: timeline, viewer, albums, settings, backup (the Settings backup section / related UI), login, nav bar / top bar, sheets/dialogs. For each screen: which surfaces become glass, which existing composables to change, how the backdrop is sourced, and what the pre-31 fallback looks like.
- Fix or replace the current primitive if the fill is too opaque or backdrop capture is unreliable, so glass is actually visible over photo grids.
- No backend/API/schema changes. No data migrations. No iOS/web work unless a shared token name must stay in sync in branding.md / apple_glass_design.md (prefer not).
- Keep performance reasonable: blur chrome, docks, headers, sheets, viewer overlays — not every thumbnail.
- Accessibility: contrast on glass; reduced-transparency path as above.
- Tests: update or add JVM tests for the availability/fallback rules, and keep or adjust TimelineGlassPerformanceInstrumentedTest. Do not require a new screenshot framework (there is no Paparazzi/Roborazzi).
- Do not bump versionName and do not commit.

## Deliverable structure for docs/android_glass_plan.md

1. Title, date 2026-11-30, base revision 4721a45
2. Short findings: why 5ad39f5 does not look like glass on Android (confirm or correct the investigation)
3. Primitive changes (MomentoGlassSurface / fallback / enablement)
4. Per-screen plan (the screens listed above)
5. Files to touch and test plan
6. Out of scope

Write it tightly enough that gemini-4-neon-high can implement it without further product decisions.
