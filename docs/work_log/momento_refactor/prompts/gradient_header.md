Change the top title/header bar glass on EVERY page of the Momento web and Android clients from a flat glass slab to a vertical gradient glass.

Repository: /home/zyin/dev/momento (branch main, HEAD 612fde0). Work in this tree only.

## Visual spec
- Top edge: semi-transparent frosted glass (use the existing chrome fill alpha / blur strength).
- Bottom edge: fully transparent.
- Smooth vertical fade. No hard bottom border, hairline, or edge shadow that reads as a line at the bottom of the bar.
- Blur must also fade if feasible:
  - Web: put backdrop-filter on a dedicated layer (::before/::after or a child) and apply `mask-image` / `-webkit-mask-image: linear-gradient(to bottom, ...)` so the blur and tint fade out while the title text stays fully opaque and readable.
  - Android: use a gradient alpha mask/brush on the blur and fill. The existing API < 31 (and TINT / SOLID) fallback must also be a vertical gradient (semi-transparent at the top, transparent at the bottom), not a flat slab.
- Light and dark both.

## Web (src/frontend)
- Add a dedicated header/title glass treatment (for example a `glass-header` material or fade variant). Do NOT apply this gradient to chips, buttons, dialogs, selection docks, or the sidebar.
- Today `PageHeader` in `src/frontend/components/layout/PageLayout.tsx` is typography only (not glass, not sticky). Make the top page title a sticky/fixed gradient-frosted header used on every page that has a title (Timeline, Albums, Settings, Trash, Faces, Places, Deduplicate, Admin, and any other pages with a top title). Adjust padding so page content can scroll underneath the header — that is how the gradient is visible over content.
- Timeline `src/frontend/components/timeline/DateHeader.tsx` currently uses flat `glass-chrome` plus `hairline-b`. Convert that sticky title to the same gradient treatment and remove the hard bottom line.
- Login (`src/frontend/pages/Login.tsx`): only add this if it already has a top title/header bar. Do not invent a top bar on a centered login card.
- Update `src/frontend/styles/index.css` and `src/frontend/components/ui/GlassSurface.tsx` as needed. When backdrop-filter is unsupported or reduced-transparency/forced-colors apply, keep a fading translucent tint (or the existing solid accessibility fallback) and still no hard bottom line.
- Update/add frontend tests (see `tests/frontend/components/layout/PageLayout.test.tsx` and any glass CSS tests).

## Android (src/android)
- `MomentoGlassBar` in `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoGlass.kt` currently uses `MomentoGlassEdge.BOTTOM_HAIRLINE` and a flat chrome fill. This is the top title bar used by `MomentoPageScaffold` on timeline, albums, settings, backup, etc. Change it to the vertical gradient fade with no bottom hairline.
- Apply the same treatment to every other top title/header bar (viewer top chrome, detail headers, login if it has a top bar). Prefer one shared primitive so every screen stays consistent.
- Fade both the tint and, in API 31+ BLUR mode, the blurred backdrop. TINT and SOLID must also fade to transparent at the bottom (SOLID may be more opaque at the top, but still a gradient, not a hard rectangle).
- Update unit and instrumented tests that assume a bottom hairline or a uniform header fill (`MomentoGlass*`, `MomentoChrome*`, `MomentoPageScaffold*`, `FloatingControls*`, visual QA tests).

## Out of scope
- Do not restyle floating action chips, selection docks, nav drawers, dialogs, or bottom bars as this header gradient.
- Do not bump `src/android/version.txt` (leave it at 1.0.14).
- Do not commit, push, or deploy.
- Do not print secrets, touch signing keys, edit Caddy, or create new services.
- Do not run `./build_android_client.sh` (the caller will run Android verify later; concurrent Docker Android jobs conflict).

## Tests you should run
- Frontend lint, tsc, and unit tests if they are quick. Fix failures you cause.

## When finished
Write /home/zyin/momento_refactor/IMPLEMENTATION_GRADIENT_HEADER.md describing the files changed and how the fade works on web and Android, including the API < 31 fallback. Then exit.
