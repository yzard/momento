You are designing an Apple translucent (glass / vibrancy / blur / SF-like typography) redesign for Momento.

Repository: /home/zyin/dev/momento
Current commit: 989e8c7 on main (first-pass review fixes are already committed; do not revert them).
Write the design to this exact file, overwriting if it exists:
  /home/zyin/dev/momento/docs/apple_glass_design.md

Read first (do not rewrite these files):
- docs/branding.md (brand constraints — this redesign must honor them)
- docs/review_reviewer.md section C12 (shared web tile/UI primitives should be the first implementation step)
- src/frontend/styles/index.css and src/frontend/tailwind.config.js
- src/frontend/components/layout/ and key pages (Timeline, Albums, Places, Faces, Login, Settings, viewer)
- src/android/.../designsystem/ (MomentoTheme.kt and chrome/dock components)
- src/ios/Core/Interface/ (already has FloatingGlassButtonStyle, ProminentGlassButtonStyle, native .glass / .glassProminent)

Language: English is fine. Be concrete and implementable. No huge code dumps; cite paths and token names.

## Goal

Redesign the web client and both mobile clients in an Apple-like translucent style:
- Frosted glass toolbars, tab/sidebar chrome, sheets, search, selection docks, and floating controls
- Vibrancy / backdrop blur over photo-heavy backgrounds (timeline grids, viewers)
- SF-like typography: San Francisco on Apple platforms; on the web a close system stack (ui-sans-serif, system-ui, "SF Pro Text", "SF Pro Display", -apple-system, BlinkMacSystemFont) with a measured type scale (title, headline, body, callout, footnote, caption)
- Soft continuous corners, thin hairline separators, restrained motion
- Light and dark themes

## Constraints (must honor)

- Keep the existing brand: neutral black / white / gray interface; semantic colors only for destructive and status; selection mark is one circle with a white check; existing Momento aperture artwork and logos stay. Do not invent a colorful UI chrome or a new logo.
- docs/branding.md layout conventions for Settings rows, Places counts, map badges, account actions, and iOS switch green remain unless you have a strong glass-specific reason, which you must call out.
- Accessibility is required: glass must keep text contrast; provide a reduced-transparency / reduce-motion path (system settings on iOS/Android; a CSS/media-query fallback on web). Do not put small gray type on a busy photo without a scrim.
- No backend API or schema changes. No data migrations. No production deploy.
- iOS already uses native glass. Extend and align it; do not replace working `.glass` / `.glassProminent` with a custom blur that looks worse.
- Android should use Compose materials / RenderEffect blur (or an existing in-repo approach) in a way that stays performant on a photo grid. Say how to avoid blurring every thumbnail.
- Web should use backdrop-filter with a non-blur fallback. Prefer tokens in CSS + Tailwind, not one-off magic numbers.
- Performance: blur is expensive. Specify which surfaces are glass (chrome, docks, sheets, viewer overlays) and which stay opaque (media tiles themselves, large scrolling content).

## Deliverable structure for docs/apple_glass_design.md

1. Title, date (2026-11-30), base revision (989e8c7)
2. Goals and non-goals
3. Principles (glass over photos, typography, motion, contrast)
4. Shared token system: color (light/dark, including translucent fills), typography scale, radius, spacing, blur/saturate values, shadows/hairlines, z-layers
5. Shared component inventory. Start with C12: MediaTile, CollectionCard, Button, PageState, SelectionBar / dock, plus Navigation chrome, Search field, Sheets/dialogs, Viewer chrome. Describe appearance and states for each.
6. Screen-by-screen notes for web, Android, and iOS: Login, Timeline, Albums, Places, Faces, Map, Viewer, Trash, Deduplicate, Settings, Admin (web). Keep this tight — what changes, not a prose walkthrough of current UI.
7. Platform implementation notes (files to touch, libraries already in the repo, what not to add)
8. Accessibility and reduced-transparency fallbacks
9. Ordered implementation plan for gemini-4-neon-high: phases that keep the app shippable after each phase. Phase 1 must extract/share primitives (C12) and tokens; later phases restyle screens. Call out anything that cannot be verified on this Linux host (iOS build).
10. Out of scope

## Rules

- Do not change application source code. Only write docs/apple_glass_design.md.
- Do not commit, push, or deploy.
- Do not print secrets.
- Keep the doc pragmatic enough that another agent can implement it in one pass without inventing a second design.

When the file is written, print a short summary of the token system, the component inventory, and the implementation phases, then exit.
