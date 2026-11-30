# Momento Apple glass redesign

- Date: 2026-11-30
- Base revision: `989e8c7` (main)
- Scope: Web (`src/frontend/`), Android (`src/android/`), iOS (`src/ios/`)
- Brand authority: [branding](branding.md). If this document and branding.md disagree, branding.md
  wins, except where §6.0 lists a deliberate glass deviation.

This is the only design for the work. An implementer should not invent other tokens, components,
or screen layouts. If a value is missing here, use the nearest token. Do not add a new literal.

---

## 1. Goals and non-goals

### Goals

1. Translucent chrome over photos. Toolbars, sticky date headers, docks, search, sheets, popovers,
   and viewer overlays use a frosted material. The photo grid shows through them while it scrolls.
2. SF-like typography. Apple platforms use San Francisco through system text styles. Web uses a
   system stack and one measured type scale. Android uses the system sans with the same scale.
3. One token system for all three clients. It covers color, translucent fills, type, radius,
   blur, shadow, hairline, motion, and z-order.
4. Shared web primitives (review C12) are the base. Each screen restyle is then a small edit.
5. Accessible by default. Text keeps its contrast on any backdrop. Reduced transparency, increased
   contrast, and reduced motion give a solid, static result.

### Non-goals

- No backend, API, schema, configuration, or data migration changes. No deploy.
- No new logo, colored chrome, accent hue, or tinted glass. The aperture artwork stays as it is.
- No new navigation model. Web keeps the sidebar. Android keeps the shell overlay and docks. iOS
  keeps `MainShell` and the drawer.
- No custom blur on iOS. Native `.glassEffect`, `.glass`, and `.glassProminent` stay.
- No webfont download. SF Pro may not be embedded on web or Android under its license.

---

## 2. Principles

1. **Glass is only for chrome.** Only surfaces that float above content are glass. Content is
   never glass: media tiles, collection cards, Settings rows, admin tables, and the viewer image.
2. **One glass layer at each point.** Do not stack two blurred surfaces. A sheet over a toolbar is
   the only exception, because the sheet's scrim covers the toolbar.
3. **No per-tile blur.** A badge, duration label, or selection mark on a thumbnail uses an opaque
   scrim (`scrim-media`), not `backdrop-filter`, `.ultraThinMaterial`, or `RenderEffect`.
4. **No small gray text on a photo.** Text on a photo sits on a glass surface or on
   `scrim-media`. That text uses `foreground`/`glass-foreground` or white. It is never
   `muted-foreground` and never smaller than caption (12 px).
5. **Typography carries the hierarchy, not boxes.** Use fewer borders and cards, a larger title,
   a semibold headline, and a body/footnote pair. Separators are hairlines.
6. **Restrained motion.** Animate only opacity and transform. Never animate the blur radius,
   `backdrop-filter`, or a size that causes layout. The press feedback is a small scale-down with
   an opacity change. With reduced motion, use a crossfade only.
7. **Neutral.** Every fill is black, white, or gray at some alpha. Semantic red is only for
   destructive actions and errors. The status colors stay as they are. iOS switch green stays.

---

## 3. Shared token system

Token names are the same on all platforms. On web each token is a CSS custom property in
`src/frontend/styles/index.css`. Tailwind exposes it through `src/frontend/tailwind.config.js`.
On Android each token is a Kotlin value in `designsystem/MomentoTheme.kt`, and the new glass and
type tokens go in `designsystem/MomentoTokens.kt`. On iOS the system materials and text styles are
used directly. Only the values that are not system values become constants in
`Core/Interface/InterfaceMetrics.swift`.

### 3.1 Color

The current neutral tokens in `index.css` stay with the same names and values. Web's
`tests/frontend/styles/palette.test.ts` reads the first `:root {` and `.dark {` blocks. New tokens
must therefore be in those same blocks. Store each HSL triplet without alpha, and store the alpha
as a separate unitless token. The test regex then still parses the file, and the alpha tokens are
ignored.

New web tokens (HSL triplets, saturation always `0%`):

| Token | Light | Dark | Use |
|---|---|---|---|
| `--glass-fill` | `0 0% 100%` | `0 0% 11%` | base of every glass surface |
| `--glass-fill-alpha` | `0.72` | `0.70` | chrome (toolbars, docks, search) |
| `--glass-thick-alpha` | `0.86` | `0.84` | sheets, popovers, menus, mobile drawer |
| `--glass-solid-alpha` | `0.97` | `0.97` | fallback, used when blur is unavailable or reduced |
| `--glass-foreground` | `0 0% 7%` | `0 0% 98%` | primary text and icons on glass |
| `--glass-secondary-foreground` | `0 0% 25%` | `0 0% 85%` | secondary text on glass (replaces `muted-foreground` on glass) |
| `--glass-edge` | `0 0% 0%` | `0 0% 100%` | outer edge color |
| `--glass-edge-alpha` | `0.10` | `0.14` | outer edge |
| `--glass-highlight-alpha` | `0.55` | `0.10` | 0.5 px inner top highlight, always white |
| `--glass-pressed-alpha` | `0.08` | `0.14` | pressed/selected overlay (`foreground` at this alpha) |
| `--scrim-media` | `0 0% 0%` | `0 0% 0%` | opaque on-photo scrim for badges |
| `--scrim-media-alpha` | `0.55` | `0.55` | (same in both themes, because it sits on a photo) |
| `--scrim-modal-alpha` | `0.32` | `0.55` | dim behind dialogs and sheets (black) |
| `--separator` | `0 0% 0%` | `0 0% 100%` | hairline separators |
| `--separator-alpha` | `0.12` | `0.16` | |
| `--sidebar` | `0 0% 97%` | `0 0% 6%` | desktop sidebar (opaque, see §5.7) |

Contrast check for these values. The worst case is a pure white or pure black backdrop under the
fill, before blur and saturate:

- Light: the 0.72 white fill over black composites to about `#B8B8B8`. `glass-foreground` gives
  ≈ 9:1 and `glass-secondary-foreground` (25%) gives ≈ 5:1.
- Dark: the 0.70 `#1C1C1C` fill over white composites to about `#5D5D5D`. `glass-foreground` gives
  ≈ 6.5:1 and `glass-secondary-foreground` (85%) gives ≈ 4.6:1.

Do not decrease any `*-alpha` value below the values in the table. Add a regression test to
`palette.test.ts`. The test composites each glass fill over `#000` and `#fff` in both themes. It
then asserts that `glass-foreground` has a contrast of at least 4.5 and that
`glass-secondary-foreground` has a contrast of at least 4.5. Add the glass foregrounds to the
achromatic `neutral` list.

Android mapping (`MomentoTheme.kt`, keep `lightColors`/`darkColors` unchanged):

- `FloatingControlColors` gets the new field `glassContainer`. Its value is `#FFFFFF` at 0.72 in
  light, and `#1C1C1E` at 0.70 in dark. `#1C1C1E` stays because branding requires it. The existing
  `container` (0.98/0.97) is the solid fallback.
- `outline` stays as it is (black 0.20 / white 0.30). This is branding's "visible edge".
- New `momentoMediaScrim = Color.Black.copy(alpha = 0.55f)`.

iOS mapping: use the system materials. The `InterfaceOnAccent` asset and
`SystemSwitchToggleStyle` stay. The media scrim is `Color.black.opacity(0.55)`.

### 3.2 Typography

Web `fontFamily.sans` and `display` (in `tailwind.config.js`):
`ui-sans-serif, system-ui, -apple-system, BlinkMacSystemFont, "SF Pro Text", "SF Pro Display",
"Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif, "Apple Color Emoji", "Segoe UI Emoji"`.
`display` uses the same stack. On Apple systems, `system-ui` selects SF and applies optical sizing
automatically. Add `-webkit-font-smoothing: antialiased` on `body`. Use `font-variant-numeric:
tabular-nums` for counts, durations, file sizes, and the scrubber.

One scale for all platforms. The values are px on web, sp on Android, and the named Dynamic Type
style on iOS:

| Token | Size / line | Weight | Tracking (web, Android) | iOS style | Android `Typography` slot |
|---|---|---|---|---|---|
| `large-title` | 34 / 41 | 700 | -0.022em | `.largeTitle` | `displaySmall` |
| `title` | 28 / 34 | 700 | -0.020em | `.title` | `headlineLarge` |
| `title2` | 22 / 28 | 600 | -0.017em | `.title2` | `headlineSmall` |
| `title3` | 20 / 25 | 600 | -0.015em | `.title3` | `titleLarge` |
| `headline` | 17 / 22 | 600 | -0.012em | `.headline` | `titleMedium` |
| `body` | 15 / 21 (web), 17 / 22 (Android) | 400 | -0.008em | `.body` | `bodyLarge` |
| `callout` | 14 / 20 (web), 16 / 21 (Android) | 400 | -0.006em | `.callout` | `bodyMedium` |
| `footnote` | 13 / 18 | 400 | 0 | `.footnote` | `bodySmall` |
| `caption` | 12 / 16 | 500 | 0 | `.caption` | `labelMedium` |
| `caption2` | 11 / 13 | 500 | 0.01em | `.caption2` | `labelSmall` |
| `button` | 15 / 20 (web), 17 / 22 (Android) | 600 | -0.008em | `.headline` in buttons | `labelLarge` |

Web exposes these sizes as Tailwind `fontSize` keys of the same names, for example
`text-headline` or `text-footnote`. Each key is a `[size, { lineHeight, letterSpacing,
fontWeight }]` tuple. The web body size is smaller than the iOS body size because the web client
is mostly used on desktop. The scale is responsive in one place only: `PageHeader` uses `title` on
screens below `md` and `large-title` at `md` and above.

Rules:

- Remove the decorative tracking styles: `uppercase tracking-widest` and `tracking-[0.2em]` labels
  in `Login.tsx`, `TimelineView.tsx`, and `AdminLayout.tsx`. Section labels use `footnote` with
  weight 600 in sentence case.
- `caption2` is the smallest size, and only for non-essential metadata on opaque surfaces. Format
  badges on tiles use `caption` with weight 600 (the current tiles use `text-[10px]`).
- Android uses `FontFamily.Default`. Do not bundle a font. iOS replaces the two remaining
  `.system(size:)` calls in `src/ios` with text styles, so that Dynamic Type scales them.

### 3.3 Radius

| Token | Value | Use |
|---|---|---|
| `radius-tile` | 6 | media tiles in grids |
| `radius-sm` | 10 | small buttons, badges, inputs inside a sheet |
| `radius-md` | 14 | cards (`CollectionCard`), inputs, menus (equals the current `--radius`) |
| `radius-lg` | 20 | dialogs, popovers, the desktop selection dock |
| `radius-xl` | 28 | bottom sheets (top corners only), Android `extraLarge` |
| `radius-full` | 9999 | capsules: floating controls, search, chips, count badges |

Web: rename Tailwind `borderRadius` to `tile/sm/md/lg/xl/full`. Each value maps to
`--radius-*`. `--radius` stays as an alias of `--radius-md`. Keep circular corners. Do not use the
CSS `corner-shape` property in this pass. Android: `momentoShapes` becomes `small=10,
medium=14, large=20, extraLarge=28`. iOS: use `.rect(cornerRadius:, style: .continuous)` or
`ConcentricRectangle`, and capsules for controls. `MainShell.swift:113`'s `cornerRadius: 16`
becomes the `radius-lg` constant.

### 3.4 Spacing and sizes

Spacing uses a 4-point grid: 4, 8, 12, 16, 20, 24, 32, 40. On web, use the default Tailwind
spacing scale and do not add custom values.

| Token | Web | Android | iOS |
|---|---|---|---|
| `control-height` | 44 px (`h-11`) | 56 dp (`momentoFloatingControlHeight`, branding) | 44 pt (`FloatingGlassControl.height`) |
| `toolbar-height` | 56 px | 56 dp | system |
| `grid-gap` | 2 px below `md`, 4 px at `md` and above | 2 dp | 2 pt |
| `page-inset` | existing `PageFrame` padding | existing `momentoPageLayout` | system margins |
| `dock-inset` | 16 px from the viewport edge, plus `env(safe-area-inset-bottom)` | 12 dp (existing) | system |

The tighter grid gap is a deliberate change. The current web gap is `gap-3` with `rounded-lg`. A
smaller gap gives a continuous photo field, so the glass chrome reads correctly over it.

### 3.5 Blur and saturation (web, Android)

| Material | Blur | Saturate | Fill alpha | Surfaces |
|---|---|---|---|---|
| `glass-chrome` | 24 px | 180% | `--glass-fill-alpha` | toolbars, sticky date header, docks, search, floating buttons, viewer overlays |
| `glass-thick` | 40 px | 180% | `--glass-thick-alpha` | sheets, dialogs, popovers, menus, mobile nav drawer |
| `glass-solid` | none | none | `--glass-solid-alpha` | fallback for all of the above |

Web tokens: `--glass-blur: 24px`, `--glass-thick-blur: 40px`, `--glass-saturate: 180%`. Android
uses the same radii in dp, and saturation is not used (no `ColorMatrix`). iOS uses the native
material and needs no values.

### 3.6 Shadows and hairlines

- `--hairline`: `1px`, and `0.5px` under `@media (min-resolution: 2dppx)`. Separators use
  `hsl(var(--separator) / var(--separator-alpha))`.
- Glass edge (web): `box-shadow: inset 0 0.5px 0 hsl(0 0% 100% / var(--glass-highlight-alpha)),
  0 0 0 var(--hairline) hsl(var(--glass-edge) / var(--glass-edge-alpha))`. This box-shadow
  replaces the `border` on glass surfaces. Branding's visible edge is kept.
- `--shadow-float`: light `0 8px 32px hsl(0 0% 0% / 0.12), 0 1px 3px hsl(0 0% 0% / 0.08)`, dark
  `0 8px 32px hsl(0 0% 0% / 0.50), 0 1px 3px hsl(0 0% 0% / 0.40)`. Used on docks, floating
  buttons, popovers, and dialogs. Toolbars that touch an edge have no shadow and use a bottom
  hairline.
- Content cards have no shadow at rest. They use the hairline edge only. Remove `shadow-sm` and
  `hover:shadow-md` from cards and tiles.
- Android: keep `momentoFloatingElevation = 16.dp` and the 1 dp outline (branding).

### 3.7 Motion

| Token | Value | Use |
|---|---|---|
| `--motion-press` | 120 ms | press scale to 0.97 with opacity 0.85 |
| `--motion-quick` | 200 ms | hover, selection, chrome show/hide fade |
| `--motion-sheet` | 320 ms | sheet, dialog, and drawer entry/exit |
| `--ease-standard` | `cubic-bezier(0.2, 0, 0, 1)` | general |
| `--ease-sheet` | `cubic-bezier(0.32, 0.72, 0, 1)` | sheets, drawer (iOS-like) |

Remove the `hover:-translate-y-0.5` lift and the `group-hover:scale-105` image zoom from cards.
The hover state is the `--glass-pressed-alpha` overlay only. Keep the Tailwind `fade-in`
animation. Change `slide-in` to 8 px with `--motion-sheet` and `--ease-sheet`. Android uses
`tween(200, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))`. iOS uses the system springs
(`.smooth`, `.snappy`) and does not use custom curves.

### 3.8 Z-layers (web)

The existing values are ad hoc: overlay `z-30`, sidebar `z-40`, dialog `z-50`, and lightbox
`z-[2000]`, which must stay above Leaflet's panes and controls (up to 1000). They become named
Tailwind `zIndex` keys:

| Key | Value | Contents |
|---|---|---|
| `z-content` | 0 | page content |
| `z-sticky` | 10 | sticky date header, in-page sticky toolbars |
| `z-chrome` | 20 | page toolbar, mobile menu button, timeline scrubber |
| `z-dock` | 30 | selection dock |
| `z-nav-scrim` | 35 | mobile drawer scrim |
| `z-nav` | 40 | sidebar and mobile drawer |
| `z-viewer` | 2000 | lightbox, collection overlay that covers a map |
| `z-viewer-chrome` | 2010 | viewer controls |
| `z-dialog` | 2100 | dialogs and sheets, also above the viewer |
| `z-toast` | 2200 | transient status |

`ConfirmationDialog` and `AddToAlbumModal` move to `z-dialog`. They can open from the viewer, and
the viewer is at `z-[2000]`.

---

## 4. Glass utility layer (web)

All `backdrop-filter` code is in one place: `@layer components` in `styles/index.css`. Components
use these classes and never use the raw Tailwind `backdrop-blur-*` utilities.

- `.glass-chrome` and `.glass-thick`. By default each class uses the solid fill
  (`--glass-solid-alpha`) with the edge shadow. Inside `@supports ((backdrop-filter: blur(1px))
  or (-webkit-backdrop-filter: blur(1px)))`, the class switches to its translucent alpha and
  applies `backdrop-filter: blur(var(--glass-blur)) saturate(var(--glass-saturate))`.
  Autoprefixer adds `-webkit-backdrop-filter` for Safari.
- `.glass-foreground` and `.glass-secondary`. These are text color helpers for content on glass.
- `.scrim-media`. Background `hsl(var(--scrim-media) / var(--scrim-media-alpha))`, white text, no
  blur.
- `.hairline-t`, `.hairline-b`, `.hairline-r`. Separator borders at `--hairline` width.
- `.press`. Transition of `transform` and `opacity` with `--motion-press`. On `:active` the scale
  is 0.97. The scale is disabled under reduced motion.
- The reduced-transparency block is described in §8.

Verification grep (run it before each phase is marked as done; it is not a unit test):
`rg -n "backdrop-blur|backdrop-filter" src/frontend --glob '!node_modules'`. The only result must
be `styles/index.css`.

---

## 5. Shared component inventory

Web primitives are in the new `src/frontend/components/ui/`, and their tests are in
`tests/frontend/components/ui/`. Each primitive is a typed function component that accepts
`className`. It uses `cn()` from `lib/utils.ts` and gets its variants from a typed map. Do not add
`class-variance-authority`. Android primitives stay in `app/designsystem/`. iOS primitives stay in
`Core/Interface/`.

### 5.1 MediaTile (C12)

This component replaces `PhotoGrid` `MediaItem`, `AlbumView` `AlbumMediaItem`, `Deduplicate`
`DuplicateMediaCard`, and `Trash` `TrashItem`.

- Props: `media`, `thumbnailUrl`, `selected: boolean | null` (`null` means not in selection
  mode), `onActivate`, `onToggleSelect`, `overlay: ReactNode | null` (bottom-left caption on
  `scrim-media`, for example the days remaining in Trash or the size in Deduplicate), `draggable`
  props passed through for the album ordering, and `hoverPreview: boolean`.
- Appearance: square, `radius-tile`, opaque `bg-muted` placeholder, image `object-cover` with
  native `loading="lazy"` and `decoding="async"` (C13 is folded in here; `useLazyImage` is
  removed where `MediaTile` replaces it). No border, no shadow.
- Badges: the format badge is top right and the duration is bottom right. Both use `scrim-media`
  capsules with `caption` 600 and white text. The video play glyph is in the center and uses
  `scrim-media` in a circle. It does not use a blur.
- States: hover shows `foreground` at `--glass-pressed-alpha` over the tile. A press uses
  `.press`. The focus-visible state is a 2 px `ring` inset. In selection mode the `SelectionMark`
  (unchanged: one circle with a white check) is at the top left. A selected tile scales to 0.94
  inside its cell and gets a 2 px `foreground` inner ring. Loading uses the pulse placeholder.
  Error shows the placeholder with an `ImageOff` icon at `muted-foreground`.
- Android: `feature/media/MediaComponents.kt` already has the tile. Apply the radius, scrim, and
  selected-state tokens. iOS: `Feature/Library/MediaGrid.swift`. Replace the per-tile
  `.ultraThinMaterial` badge (line 53) with the black 0.55 capsule.

### 5.2 CollectionCard (C12)

This component replaces `AlbumCard`, `PlaceCard`, and `FaceGroupCard`, and covers the people and
place covers.

- Props: `title`, `subtitle: string | null`, `count: number | null`, `coverUrl: string | null`,
  `aspect: 'square' | 'landscape'` (Places uses 3:2), `onActivate`, `trailingAction: ReactNode |
  null` (album delete), `selected: boolean | null` (face merge).
- Appearance: `radius-md`, hairline edge, cover image `object-cover`. The title, subtitle, and
  count are on a bottom gradient scrim (`black/0 → black/60`, 45% of the height), white text,
  `headline` title and `footnote` subtitle. The count is a `caption` 600 tabular number at the
  bottom right, which keeps the Places branding rule. With no cover, the card uses `bg-muted`,
  a centered icon, and text in `foreground` (no scrim).
- States: the same hover overlay, press, and focus rules as MediaTile. The trailing action is a
  32 px `scrim-media` circle. It is visible on touch devices, and on pointer devices it appears on
  hover or focus.
- Android: the album, place, and face cards in `AlbumsScreen.kt`, `PlacesScreen.kt`, and
  `FacesScreen.kt` get one `MomentoCollectionCard` in `designsystem/`. Keep the wrapping region
  names (branding).

### 5.3 Button (C12)

Variants:

| Variant | Fill | Text | Use |
|---|---|---|---|
| `filled` | `primary` (black in light, white in dark) | `primary-foreground` | the primary action in a group |
| `tinted` | `secondary` | `secondary-foreground` | secondary actions on opaque surfaces |
| `glass` | `.glass-chrome` | `glass-foreground` | floating controls over content |
| `plain` | none (hover uses `--glass-pressed-alpha`) | `foreground` | toolbar and inline actions |
| `destructive` | none, or `destructive/10` on hover | `destructive` | Trash, Delete, Clear |
| `destructive-filled` | `destructive` | `destructive-foreground` | confirm in destructive dialogs only |

- Sizes: `md` is 44 px high with `button` type and 16 px horizontal padding. `sm` is 32 px with
  `callout` 600, only in dense admin tables. `icon` is 44×44. All sizes use `radius-full`
  capsules, except a full-width form submit, which uses `radius-md`.
- States: hover, `.press`, focus-visible ring, and disabled at opacity 0.4 with
  `cursor-not-allowed`. Loading replaces the leading icon with a spinner, keeps the width, and
  sets `aria-busy`.
- `MediaSelectButton` becomes `Button variant="glass"` with a leading icon.
- Android: `MomentoActionChip` stays as the glass button. iOS: `FloatingGlassButtonStyle` maps to
  glass, `ProminentGlassButtonStyle` maps to filled, `.glass` maps to tinted, and `role:
  .destructive` maps to destructive.

### 5.4 PageState (C12)

Move `components/common/PageState.tsx` to `components/ui/PageState.tsx`. Update all callers and
move `tests/frontend/components/common/PageState.test.tsx`. Absorb the bespoke empty, loading,
and error blocks in `TimelineView.tsx`, `Faces.tsx` `FaceGroupsStatus`, and the other pages.

- Props: `kind: 'empty' | 'loading' | 'error'`, `icon`, `title`, `description: string | null`,
  `action: ReactNode | null`.
- Appearance: no dashed box and no icon tile. The content is centered with a 40 px icon in
  `muted-foreground`, a `title3` title, a `callout` description in `muted-foreground` (max 36ch),
  and the action as a `tinted` Button. `loading` shows a spinner in place of the icon and has no
  title (only `aria-live="polite"` text). `error` uses `destructive` for the icon only, and its
  title stays `foreground`.
- Android: `feature/media/PageState.kt` gets the same layout. iOS: `ContentUnavailableView`,
  already used in `MediaGrid.swift`, with the `.glass` retry button.

### 5.5 SelectionBar / selection dock (C12)

This component replaces `MediaSelectionToolbar`, `Deduplicate` `DeduplicateSelectionBar`,
`Faces` `FaceMergeToolbar`, and the `Trash` `TrashToolbar` selection actions. Delete
`MediaSelectionToolbar.tsx` and move its test to `tests/frontend/components/ui/SelectionBar.test.tsx`.

- Props: `selectedCount`, `isProcessing`, `actions: SelectionAction[]` (`{ label, icon, onClick,
  destructive, disabled }`), `onClear: (() => void) | null`, `onDone`.
- Appearance: a floating `.glass-chrome` capsule (`radius-full` below `sm`, `radius-lg` at `sm`
  and above). It is fixed at the bottom center at `dock-inset`, uses `z-dock` and
  `--shadow-float`, and is at most 720 px wide. On the left: the count in `headline` tabular
  ("3 selected"). Remove the explanatory sentence. On the right: actions as `plain` Buttons,
  destructive actions in red, then Clear (`plain`), then Done (`icon`, `filled`, X glyph).
  Below `sm`, actions are icon-only with `aria-label` and the row scrolls horizontally. This
  matches `TrailingSelectionActions` on iOS.
- Entry and exit: translate 16 px with a fade over `--motion-sheet`. Reduced motion uses a fade
  only. Pages reserve bottom padding equal to the dock height while selection mode is active.
- Android: `MomentoSelectionDock`. iOS: the existing toolbar and `TrailingSelectionActions`.

### 5.6 GlassSurface (new, web only)

`<GlassSurface material="chrome" | "thick" as="div" | "header" | "nav">` applies the §4 classes
and nothing more. Docks, toolbars, search, and sheets use it. It is the only component that knows
the material class names.

### 5.7 Navigation chrome

- **Web desktop sidebar** (`components/layout/Sidebar.tsx`). This surface is not glass. It sits
  beside the content, so there is no backdrop to show. It uses the opaque `--sidebar` fill and a
  `hairline-r`. The active item is a `radius-sm` row filled with `foreground` at
  `--glass-pressed-alpha`, with `foreground` text and icon. The inactive item is
  `muted-foreground`. Labels use `callout` 500. Remove the bordered and shadowed active pill. The
  brand mark and the "Momento" `title3` wordmark stay. The version footer is plain `caption` text
  in `muted-foreground`. Remove the boxed `primary/5` version pill. The account row and logout
  order stay.
- **Web mobile drawer.** The same component uses `.glass-thick` and opens over a black scrim at
  `--scrim-modal-alpha`. The menu button (`Header.tsx`) is a `glass` icon Button.
- **Android shell** (`app/navigation/ShellOverlay.kt`, `MomentoFloatingDock`,
  `TimelinePeriodDock`). These surfaces are glass (§7.2). The 56 dp heights and capsule shapes
  stay.
- **iOS shell** (`App/MainShell.swift`, `NavigationDrawer.swift`). These stay native. Group the
  adjacent floating controls in a `GlassEffectContainer` so that they merge and morph together.

### 5.8 Search field

- Web `components/ui/SearchField.tsx` replaces the Timeline search input. It is a 44 px
  `.glass-chrome` capsule when it sits over content, and a `tinted` capsule when it sits on an
  opaque page header. It has a leading magnifier icon in `glass-secondary`, `body` text, a
  placeholder in `glass-secondary` (not lighter), and a trailing clear button (an X in a 20 px
  circle) when the field has a value. Focus shows a 2 px ring. `Escape` clears the field and then
  blurs it.
- Android: in the ShellOverlay search, the placeholder alpha changes from 0.7 to the `content`
  color at 0.75 on glass. The field keeps the 56 dp expanded height (branding).
- iOS: the existing `TimelineView.swift` capsule stays.

### 5.9 Sheets and dialogs

- Web `components/ui/Dialog.tsx` is the base for `ConfirmationDialog` and `AddToAlbumModal`
  (both are migrated to it). It has a centered `.glass-thick` panel, `radius-lg`,
  `--shadow-float`, and a maximum width of 420 px. The scrim is black at `--scrim-modal-alpha`
  and has no blur. The title is `headline`, the body is `callout` in `muted-foreground`, and the
  actions are right-aligned with cancel `plain` and confirm `filled` or `destructive-filled`. It
  traps focus and closes on `Escape`. Below `sm` the panel becomes a bottom sheet: full width,
  `radius-xl` top corners, a 36×5 grabber, and `--ease-sheet` entry.
- Popovers and menus (filters, sort, choice buttons): `.glass-thick`, `radius-md`, 44 px rows
  with hairline separators, and a check mark on the current choice (branding: "dropdowns mark the
  current choice").
- Android: `MomentoAlertDialog`, `MomentoModalBottomSheet`, and `MomentoDropdownMenu`
  (`MomentoDialogs.kt`) use the thick material (`glassThickContainer` 0.86/0.84 with
  `FLAG_BLUR_BEHIND` at 40 dp when cross-window blur is enabled, `tintThickContainer`
  0.90/0.88 over the modal scrim otherwise, and `container` 0.98/0.97 in `SOLID` mode).
  Menus use the thick tint/solid fill because popups have no blur-behind. See
  [android_glass_plan.md](android_glass_plan.md).
- iOS: native `.sheet` with `presentationBackground` left at the system default. Do not override
  it with a material.

### 5.10 Viewer chrome

- Web (`components/viewer/Lightbox.tsx`, `ThumbnailStrip.tsx`, `MediaDetails.tsx`):
  - The canvas is an opaque `bg-background`. Remove `bg-background/95 backdrop-blur-sm` from
    line 363, because a full-screen blur over the app has no visible benefit.
  - Controls float over the image on `.glass-chrome`. The close and info buttons are `icon`
    glass Buttons at the top right. The prev and next buttons are 44 px glass circles. The date
    and title are a glass capsule at the top left in `headline` with a `footnote` subtitle. The
    thumbnail strip is a glass bar at the bottom.
  - The controls auto-hide after 3 s without pointer activity and reappear on movement, a key
    press, or focus, with an opacity fade over `--motion-quick`. They never hide while a control
    has focus or while a video is paused.
  - The details panel (`aside`, 320 px) is opaque `card` with a `hairline-l`. It is scrolling
    content, so it is not glass. Section titles use `footnote` 600 and values use `callout`.
- Android (`feature/viewer/ViewerScreen.kt`, `ViewerChromeController.kt`): the top capsules and
  the bottom controls become `MomentoGlassSurface`, and the existing show/hide controller stays.
  `PlaybackSeekBar` sits on the glass bottom bar.
- iOS (`Feature/Viewer/MediaViewer.swift`): this already uses
  `.glassEffect(.regular.interactive(), in: .capsule)`. Group the controls in a
  `GlassEffectContainer` and keep the video controls as they are.

---

## 6. Screen-by-screen changes

### 6.0 Deliberate deviations from branding.md

1. **Android floating fill alpha.** When glass is enabled (API 31+, §8), `MomentoFloatingSurface`
   uses `glassContainer` (white 0.72 / `#1C1C1E` 0.70) behind a real blur. This replaces the
   near-opaque 0.98/0.97. The hue, the 1 dp edge, and the elevation stay. When glass is disabled
   the current values stay unchanged. Reason: a near-opaque fill hides the blur completely.
2. **Web tile grid gap and radius** (§3.4). The tighter grid is needed so the glass reads as a
   material over the photos.

Everything else in branding.md stays as it is. This includes the Settings row layout, the Places
count at the bottom right, the map single-badge rule, the account action stack, the iOS switch
green, the 56 dp Android controls, and the selection mark.

### 6.1 Screen table

| Screen | Web | Android | iOS |
|---|---|---|---|
| **Login** | `Login.tsx`: the right panel holds the form, centered at 360 px, with no card. Brand mark at 64 px, then the `large-title` "Momento", then a `callout` subtitle. Inputs are 44 px `tinted` `radius-md`. Submit is a full-width `filled` Button. Remove the uppercase labels and use `footnote` 600 labels. The left panel keeps its artwork on `bg-muted`. No glass. | Thick glass card (`MomentoGlassSurface`, `THICK`) over decorative brand artwork (`momentoArtworkKnockoutWhite`); see [android_glass_plan.md](android_glass_plan.md). | No change beyond the text styles. |
| **Timeline** | `Timeline.tsx` / `TimelineView.tsx` / `DateHeader.tsx`: the page header scrolls with the content. `DateHeader` becomes the single sticky `.glass-chrome` strip (`z-sticky`, 56 px, `title3` date, `footnote` count in `glass-secondary`, no pill, `hairline-b`), full bleed over the grid. The search, filters, and Select controls sit in the page header. The "Updating timeline" chip becomes a glass capsule. The scrubber label becomes a `filled` capsule with `caption` tabular text and the track becomes a hairline. Remove the radial dot pattern from `Layout.tsx`. | `TimelineScreen.kt` / `ShellOverlay.kt`: the date, Select, menu, period, and search controls become glass (56 dp is kept). Grid gap 2 dp. | Already glass. Replace the tile badge material (§5.1) and group the toolbar capsules in a `GlassEffectContainer`. |
| **Albums** | `AlbumList.tsx`: a grid of `CollectionCard`s. "New album" is a `filled` Button in the header. `AlbumView.tsx`: a grid of `MediaTile`s with drag ordering kept, header with back as a `plain` icon, `title` name, `footnote` count, and the `SelectionBar`. | `AlbumsScreen.kt`: `MomentoCollectionCard` and the glass dock. | `CollectionsView.swift`: keep `.glass`. Use the text styles. |
| **Places** | `Places.tsx`: `CollectionCard aspect="landscape"`, count at the bottom right (branding). The detail view reuses `MediaTile`. Pagination status uses `footnote` in `muted-foreground`. | `PlacesScreen.kt`: the card keeps the two-line region wrap. | Text styles only. |
| **Faces** | Split `Faces.tsx` (690 lines) into `pages/faces/FaceGroupList.tsx` and `pages/faces/FaceGroupDetail.tsx` with a thin `pages/Faces.tsx` route, and move its tests to match (C12). The group cards are `CollectionCard` with `selected` for merge mode. The merge actions use `SelectionBar`. | `FacesScreen.kt` / `FaceSelectionPanel.kt`: the selection panel becomes a glass dock. | Text styles only. |
| **Map** | `MapView.tsx`: the Leaflet zoom and attribution controls use `.glass-chrome` through the CSS overrides in `index.css` (replace `card / 0.92`). The marker bubble keeps the representative thumbnail and the single count badge at the upper right (branding). The badge stays an opaque `foreground` fill. The collection overlay over the map is `z-viewer`. | `NativeMapScreen.kt`: the floating map buttons become glass. The osmdroid tiles are the backdrop source (§7.2). | Already native. No change. |
| **Viewer** | §5.10. | §5.10. | §5.10. |
| **Trash** | `Trash.tsx`: a grid of `MediaTile`s with a `footnote` overlay for the days remaining, `SelectionBar` with Restore (`plain`) and Delete (destructive), and "Empty trash" as a `destructive` Button in the header. The confirmation uses `Dialog`. | `TrashScreen.kt`: the glass dock. | Text styles only. |
| **Deduplicate** | `Deduplicate.tsx`: each group is a section with a `headline` title and a hairline, and its `MediaTile`s show a `scrim-media` overlay with the size and dimensions. Totals use a `footnote` tabular row. `SelectionBar` replaces `DeduplicateSelectionBar`. | `DeduplicateScreen.kt`: the glass dock. | Not present. |
| **Settings** | `Settings.tsx`: grouped inset lists. Each group is `card` with `radius-md`, has a `footnote` 600 group label above it, and uses 44 px rows with hairline separators inset 16 px. The row layout, the right-aligned choices, the account stack, and the red Clear action follow branding exactly. No glass. | Typography and separators only. `SettingsControlRow.kt` keeps its layout. | Native `Form`. No change. |
| **Admin (web)** | `pages/admin/AdminLayout.tsx` and the `components/admin/*` panels: the same grouped `card` sections as Settings. Tables have hairline row separators and `callout` cells, and the headers use `footnote` 600 in `muted-foreground`. Remove the uppercase `primary/10` badge. The status colors stay semantic. Buttons use `Button` (`sm` allowed). No glass. | `AdminScreen.kt`: typography only. | `AdminView.swift`: keep the existing glass. Text styles only. |

---

## 7. Platform implementation notes

### 7.1 Web

- Files: `styles/index.css` (tokens, §4 classes, §8 fallbacks), `tailwind.config.js` (font
  family, `fontSize`, `borderRadius`, `zIndex`, and `transitionTimingFunction` keys mapped to the
  tokens), the new `components/ui/{Button,MediaTile,CollectionCard,PageState,SelectionBar,GlassSurface,SearchField,Dialog}.tsx`,
  and then the screens in §6.
- Libraries already in the repo: Tailwind 3.4, `clsx` and `tailwind-merge` (through `cn`),
  `lucide-react`, and autoprefixer. **Do not add** Radix, shadcn, Headless UI, Framer Motion,
  `class-variance-authority`, or webfonts. Focus trapping in `Dialog` is a small local hook in
  `hooks/useFocusTrap.ts`.
- `lib/theme.ts` `applyTheme`: keep the `theme-color` values `#ffffff`/`#000000`.
- Tests: add unit tests for each `components/ui` primitive's behavior. Cover the selection
  toggle, the disabled and loading button, Dialog `Escape` and focus return, SearchField clear
  and `Escape`, and the PageState kinds. Move and update the existing tests for replaced
  components. Do not assert class strings, except the one contract that matters: on-photo badges
  use `scrim-media`. Extend `palette.test.ts` as described in §3.1.
- Commands (from [development](development.md)): `pnpm --filter @momento/web test`, `lint`,
  `format:check`, the TypeScript build, and a visual check of the light and dark themes with
  `run_playground.sh`.

### 7.2 Android

- Files: `designsystem/MomentoTheme.kt` (typography, shapes, `glassContainer`),
  `designsystem/MomentoChrome.kt` (`FloatingSurface` gets the glass path), the new
  `designsystem/MomentoGlass.kt`, `MomentoSelectionDock.kt`, `MomentoPageScaffold.kt` (it owns the
  backdrop source), `app/navigation/ShellOverlay.kt`, and the screens in §6.
- Backdrop blur without a new library. The Compose BOM `2024.12.01` (UI 1.7.x) provides
  `rememberGraphicsLayer()`, `GraphicsLayer.record`, `drawLayer`, and `BlurEffect`.
  - `MomentoBackdrop` is a holder for one `GraphicsLayer`, created by
    `rememberMomentoBackdrop()` in `MomentoPageScaffold`.
  - `Modifier.momentoBackdropSource(backdrop)` goes on the content root only (the `LazyVerticalGrid`
    container or the map view host). It records `drawContent()` into the layer once per frame and
    then draws that layer. **Never apply it to each tile.** The thumbnails are recorded once as
    part of the grid's display list.
  - `MomentoGlassSurface(backdrop, shape)` sits in the overlay. It must be a sibling of the
    source, not a descendant, or the layer would record itself. It reads its offset relative to
    the source, then records the translated and clipped source layer into its own small
    surface-sized `GraphicsLayer` with `renderEffect = BlurEffect(24.dp.toPx(), 24.dp.toPx(),
    TileMode.Clamp)`. It draws that layer, then the `glassContainer` fill, then the outline. The
    blur cost scales with the area of the chrome, not the area of the screen.
  - When `LocalMomentoGlassState` resolves to `TINT` (below API 31, power-save on, or
    `backdrop == null`), surfaces use visibly translucent tint fills (`tintContainer` 0.80/0.78
    for chrome, `tintThickContainer` 0.90/0.88 for thick) with top/bottom edge scrims on photo
    pages. `SOLID` (`container` 0.98/0.97) is used only when reduce transparency is enabled.
    In `BLUR` mode, `MomentoGlassSurface` chains a 1.8× saturation `ColorMatrixColorFilter`
    with a padded `RenderEffect` blur; nested glass surfaces render plain (`ProvideMomentoGlassContent`).
    See [android_glass_plan.md](android_glass_plan.md).
- Do not use `Modifier.blur` on content, `RenderScript`, or `Haze` and other third-party blur
  libraries. Do not make a blurred copy of each thumbnail bitmap. Coil loads stay as they are.
- Performance budget: on the emulator, `TimelineGlassPerformanceInstrumentedTest` scrolls a
  2,000-item timeline in `SOLID`, `TINT`, and `BLUR` modes through `instrumented-test` and
  asserts that `TINT` and `BLUR` stay within a bounded budget relative to `SOLID` (no runtime
  gate turns glass off). See [android_glass_plan.md](android_glass_plan.md).
- All builds and tests go through `./build_android_client.sh verify` and `instrumented-test`. Do
  not run host Gradle. Update `tests/android/.../designsystem/MomentoThemeTest.kt`,
  `MomentoChromeTest.kt`, and `AndroidVisualQaMatrixTest.kt` for the new typography and the glass
  color contrast. These tests must cover both the glass-enabled and glass-disabled colors.

### 7.3 iOS

- Files: `Core/Interface/` (add `InterfaceMetrics.swift` with the radius and scrim constants), and
  `Feature/Library/MediaGrid.swift`, `TimelineView.swift`, `CollectionsView.swift`,
  `App/MainShell.swift`, and `Feature/Viewer/MediaViewer.swift`.
- Changes: replace the per-tile `.ultraThinMaterial` (`MediaGrid.swift:53`) with the opaque
  scrim. Add `GlassEffectContainer` around the clustered floating controls. Replace the
  `.system(size:)` fonts with text styles. Keep `.toolbarBackground(.hidden)` where the shell
  already draws glass. Give custom animations a `@Environment(\.accessibilityReduceMotion)`
  branch.
- Keep `FloatingGlassButtonStyle`, `ProminentGlassButtonStyle` (`InterfaceOnAccent` foreground),
  `SystemSwitchToggleStyle`, and `SelectionMark` as they are.
- **This Linux host cannot verify iOS.** There is no Xcode, simulator, or device. The iOS
  changes must be reported as "implemented, not built or tested". Run the tests in `tests/ios/`
  (`PaletteTests`, `SystemSwitchTests`, and the library tests) on a Mac before the release.

---

## 8. Accessibility and reduced-transparency fallbacks

| Signal | Web | Android | iOS |
|---|---|---|---|
| Reduce transparency | `@media (prefers-reduced-transparency: reduce)`: `.glass-*` get `backdrop-filter: none` and the `--glass-solid-alpha` fill. | Three modes via `LocalMomentoGlassState`: `BLUR` on API 31+ with power-save off and reduce transparency off; `TINT` below API 31 or in `PowerManager.isPowerSaveMode` (visibly translucent tint plus edge scrims); `SOLID` when Samsung `accessibility_reduce_transparency == 1`. `ANIMATOR_DURATION_SCALE` is not an input. No new Settings row. See [android_glass_plan.md](android_glass_plan.md). | Native glass and materials follow `accessibilityReduceTransparency` automatically. |
| Increased contrast | `@media (prefers-contrast: more)`: solid fill, `--glass-edge-alpha` 0.35, `--separator-alpha` 0.30. `glass-secondary` uses the `glass-foreground` value. | Follow the system font scale. The fallback edge is already visible. | Native. |
| Forced colors | `@media (forced-colors: active)`: no blur and no shadows, `border: 1px solid CanvasText` on glass. | – | – |
| No backdrop support | `@supports` default path (solid). | API below 31 path (`TINT`). | – |
| Reduce motion | `@media (prefers-reduced-motion: reduce)`: no scale or translate, crossfades only, `.press` changes opacity only. The existing `motion-reduce:` utilities stay. | Compose animations follow the system animator scale; static glass (`BLUR`/`TINT`) stays active when animations are reduced or off. See [android_glass_plan.md](android_glass_plan.md). | `accessibilityReduceMotion` on the custom transitions. System transitions are already handled. |

Additional rules:

- Text on photos: only on glass, on `scrim-media`, or on the CollectionCard gradient. That text is
  never `muted-foreground` and never below 12 px.
- Touch targets are at least 44 px on web and iOS and 48 dp on Android (existing controls are 56).
- Focus: every interactive glass element shows the 2 px `ring` with a `ring-offset` in the
  background color. Viewer chrome stays visible while it has keyboard focus.
- Note that Safari does not yet support `prefers-reduced-transparency`. Apple users who need a
  solid surface get one through Increase Contrast (`prefers-contrast: more`), which Safari
  supports. This is a known gap.

---

## 9. Implementation plan (for gemini-4-neon-high)

Each phase ends with a passing web test, lint, format, and TypeScript check. The Android phases
also end with a passing `./build_android_client.sh verify`. The app must ship after every phase.
Do not commit or deploy unless the user asks.

**Phase 1: tokens and shared primitives (C12). No visible redesign yet.**
1. Add every §3 token and the §4 classes to `index.css` and `tailwind.config.js`. Keep the old
   token names working so the existing screens do not change.
2. Create `components/ui/` with `Button`, `MediaTile`, `CollectionCard`, `PageState` (moved),
   `SelectionBar`, `GlassSurface`, `SearchField`, and `Dialog`, and their tests.
3. Replace the six tile implementations, `MediaSelectionToolbar`, `DeduplicateSelectionBar`,
   `FaceMergeToolbar`, and the Trash selection toolbar with the primitives. Migrate
   `ConfirmationDialog` and `AddToAlbumModal` onto `Dialog`. Split `Faces.tsx`. Fold C13 into
   `MediaTile` (native lazy loading). Delete the replaced code and move the tests.
4. Extend `palette.test.ts` (§3.1).
5. Run the verification grep from §4. At this point the remaining blur classes in Lightbox,
   PhotoGrid badges, ConfirmationDialog, DateHeader, Header, and AlbumCard should be gone or moved
   into the primitives.

**Phase 2: web typography, radius, and z-layers.** Switch the font stack and the type scale.
Apply the `PageHeader` and `PageState` typography. Remove the uppercase tracking labels. Apply
the named `zIndex` keys everywhere. Visually check the light and dark themes.

**Phase 3: web chrome and glass.** Make the sticky `DateHeader` glass. Apply the sidebar and
mobile drawer, the floating `SelectionBar` dock, the search, the Leaflet controls, and the
lightbox chrome with auto-hide and an opaque canvas. Apply the §8 media queries. Check every
signal manually in the browser DevTools rendering emulation (`prefers-reduced-transparency`,
`prefers-contrast`, `forced-colors`, `prefers-reduced-motion`).

**Phase 4: web screens.** Restyle Login, Albums, Places, Faces, Map, Trash, Deduplicate,
Settings, and Admin as described in §6.1. This phase is only a visual change. The behavior tests
must pass without modification.

**Phase 5: Android tokens and glass.** Update the typography, the shapes, and `glassContainer`.
Add `MomentoGlass.kt`, wire the source into `MomentoPageScaffold`, and switch
`MomentoFloatingSurface` and `MomentoSelectionDock` to glass with the fallback. Run `verify`, then
`instrumented-test`, including the §7.2 performance gate. Update the design-system tests for both
glass paths.

**Phase 6: Android screens.** Apply `MomentoCollectionCard`, the tile scrim, the grid gap, the
viewer chrome, the map buttons, and the typography as described in §6.1. Run `verify` and
`instrumented-test` again.

**Phase 7: iOS alignment.** Make the §7.3 changes. **These cannot be built or tested on this
Linux host.** Report them as unverified, and list the Mac commands and tests that remain.

**Phase 8: documentation.** Update `docs/branding.md` with the two deliberate deviations (§6.0),
the glass and scrim rules, and the reduced-transparency behavior. Keep this design doc as the
reference, and do not duplicate it in branding.md.

---

## 10. Out of scope

- Backend, API, schema, configuration, Docker, and deploy changes.
- New features: collapsing large titles that depend on scroll, a reduce-transparency setting in
  the app, haptics, and new gestures (for example, swipe to dismiss on web).
- Timeline paging rework (C15) and the other review items outside C12 and C13.
- New or regenerated brand artwork, launcher icons, and favicons.
- Continuous (squircle) corners on web and Android.
- The Android Room upgrade issue and any other data or state reset.
