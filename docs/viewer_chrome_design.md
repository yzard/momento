# Viewer chrome, app-wide floating glass, and square media tiles (t48u, t49u, t50u)

- Date: 2026-12-01
- Base revision: `270275f` (main). Android shipping version: 1.0.21. This is a design only;
  nothing here is implemented, versioned, or committed.
- Scope:
  - **t48u**: the media viewer/player on Web (`src/frontend/`), Android (`src/android/`), and
    iOS (`src/ios/`). Sections 1–9.
  - **t49u**: every floating button, floating button group, and floating toolbar app-wide on
    the three clients. Section 10, and the edits to sections 3–5 marked "t49u".
  - **t50u / AL-12**: square (radius 0) media tiles in every mobile media grid. Section 11.
- Reference: `/home/zyin/momento_refactor/viewer_reference_ios_photos.png` (iOS Photos viewer,
  dark mode).
- Related contracts: [apple_glass_design.md](apple_glass_design.md) §3 and §5.10,
  [android_glass_plan.md](android_glass_plan.md) §4.2, [branding.md](branding.md),
  [ios-client.md](ios-client.md).

User requests (verbatim):
- t48u: "还有在media player的下面的media slider, 不应该有明显的带边框的背景, 还有所有浮动按钮的
  文字以及毛玻璃效果颜色应该给我贴的截图相似: 这个效果应该是web和mobile client都统一"
- t49u: "包括sandwich浮动按钮, 所有浮动按钮都应该改成同样的样式"
- t50u: "还有mobile client的所有timeline的media 平铺视图之前每个media是没有圆角的, 新版的有了,
  应该改成没有圆角的"

This document replaces the viewer parts of apple_glass_design.md §5.10 and android_glass_plan.md
§4.2, and the floating-control parts of apple_glass_design.md (floating surfaces, docks,
selection bars, map controls). Where they conflict, this document wins for floating controls
and media tiles. Do not invent other tokens. If a value is missing here, use the nearest token
in this document.

### Conflict resolutions between t48u and t49u/t50u

t49u extends the t48u viewer glass to the whole app. The t48u **values** stay. Four t48u
**decisions** change, because they were written for a viewer-only scope:

| # | t48u decision | Problem with an app-wide scope | Resolution |
|---|---|---|---|
| R1 | Glass tokens are named `viewer-glass-*`, `viewer-foreground`, `viewer-pressed`, and so on | The hamburger, FABs, and map controls are not part of the viewer. A `viewer-` prefix on them is misleading (naming-conventions) | Rename the material tokens to `floating-glass-*` / `floating-*` with the **same values** (§3.1). Tokens that only the viewer uses keep the `viewer-` prefix (`viewer-canvas`, `viewer-title-*`, `viewer-thumb-*`, `viewer-edge-inset`, and so on) |
| R2 | Web adds a `viewer` variant and an `icon-lg` size to `Button.tsx`, plus a `.viewer-glass` CSS class | Every floating control must go through one shared component | Web gets one shared component file, `components/ui/FloatingGlass.tsx`, and one CSS class `.floating-glass` (§10.3). Do not add a `viewer` Button variant or `icon-lg` |
| R3 | Android uses `LocalMomentoGlassAppearance` (`STANDARD`/`VIEWER`) to switch `momentoFloatingControlColors()` only inside the viewer | Floating controls are now always dark, so a scoped switch is wrong. Also `momentoFloatingControlColors()` currently colors themed panels (drawer, dialogs, page headers), which must stay themed | Do not add `MomentoGlassAppearance`. Split the colors into a theme-invariant `momentoFloatingGlassColors` and a themed `momentoGlassPanelColors(darkTheme)`. Put the shared floating composables in a new `app/designsystem/MomentoFloatingGlass.kt` (§10.4). The t48u `ViewerGlassButton` and `ViewerActionCluster` are not created; the viewer uses the shared composables |
| R4 | iOS `FloatingGlassButtonStyle` takes `height: CGFloat` | Ad-hoc heights are not named variants | `FloatingGlassButtonStyle(size: FloatingGlassSize)` with the named sizes `.regular`, `.large`, `.compact` (§10.5) |

One t48u token changes value. `viewer-focus-ring` was a white ring with a black offset. It
becomes `floating-focus-ring`: a white ring with an offset in the solid floating fill. Over the
black viewer canvas the two look the same. Over a light page the new ring stays visible.

No other t48u viewer decision is changed. In particular these stay: the always-dark viewer, the
panel-less filmstrip, the reference sizes, the title content, and the §6 regression contracts.

---

## 1. Reading of the request (t48u)

1. "media slider" means the **thumbnail filmstrip** at the bottom of the viewer. It is
   `ThumbnailStrip` on web, `ViewerFilmstrip` on Android, and the `viewerFilmstrip` scroll view
   on iOS. On Android it is now a `MomentoGlassSurface` with a 20 dp rounded rectangle, a 1 dp
   outline, and 16 dp elevation. On web it is a full-width `glass-chrome` bar with a top
   hairline. Both are the "obvious bordered background". The filmstrip must float directly on
   the black canvas, with no panel, border, fill, or shadow.
2. Android's video `VideoPlaybackControls` bar (play, seek slider, time, mute) is also a
   floating control. It keeps a surface because it contains buttons. It gets the same
   borderless floating glass as the other controls (§5.2).
3. "All floating buttons, text, and frosted-glass colors" means every control that floats over
   the viewer canvas: back/close, more, title/date pill, share, the middle action cluster,
   trash, the web previous/next buttons, and the Android video bar. They all use the tokens in
   §3. t49u extends the same rule to every floating control in the app (§10).

---

## 2. Reference analysis

Values were measured from the reference PNG (994 × 2016 px). The image is a scaled iPhone
screenshot at about 2.31 px/pt, so the pt values below are approximate.

| Element | Measured | Interpretation |
|---|---|---|
| Canvas | `rgb(1,1,1)` | pure black canvas |
| Glass fill over black (back, more, pill, share, cluster, trash) | `rgb(31–33)` uniform | one dark neutral glass; no hue |
| Glass top edge | 2–3 px brighter band, peak luminance ≈ 65–72 over a fill of 33, then fading | soft inner top highlight only |
| Glass side and bottom edges | ramp 4 → 16 → 29 → 31; no bright ring | **no outline**, no visible shadow |
| Back / more buttons | 96 px circles ≈ 42 pt | 44 pt circle |
| Title pill | 346 × 96 px ≈ 150 × 42 pt | 44 pt capsule that hugs its text |
| Title text | bold white, cap height ≈ 27 px | 17 pt semibold |
| Date/time text | white, slightly dimmer, cap height ≈ 20 px | 13 pt regular |
| Share / trash | 104 px circles ≈ 45 pt | 48 pt circle, larger than the top buttons |
| Middle cluster | 352 × 105 px ≈ 152 × 45 pt, three icons | 48 pt capsule: 3 × 48 slots + 2 × 4 padding |
| Trash icon | white, the same as share | destructive actions use white content on glass, not red |
| Horizontal edge inset | 67–85 px ≈ 29–37 pt | 24 (see §3.4) |
| Filmstrip thumbnails | 44 × 66 px ≈ 19 × 29 pt, selected 65 × 66 px ≈ 28 × 29 pt, gap 5–7 px ≈ 2–3 pt | 20 × 30 unselected, 30 × 30 selected, 2 gap |
| Filmstrip selection | selected item is wider; no border; unselected items are not dimmed | selection is shown by width only |
| Filmstrip → bottom row gap | 40 px ≈ 17 pt | 16 |
| Icons | white, SF regular weight, about 20–24 pt | outline icons, regular stroke |

---

## 3. Shared tokens

Token names are the same on every client.
- Web: CSS custom properties in `src/frontend/styles/index.css`. Each color is an HSL triplet
  without alpha, with the alpha in a separate token, so that
  `tests/frontend/styles/palette.test.ts` can parse it.
- Android: `app/designsystem/MomentoTokens.kt`. Floating tokens use the `momentoFloating*`
  prefix and viewer-only tokens use the `momentoViewer*` prefix.
- iOS: `Core/Interface/InterfaceMetrics.swift`, in `enum FloatingGlass` (floating tokens) and
  `enum ViewerChrome` (viewer-only tokens).

All `floating-*` and `viewer-*` tokens are **theme-invariant** (§4). On web, define them once in
the `:root` block only. Do not repeat them in `.dark`.

### 3.1 Color and material (t49u: renamed from `viewer-*`, values unchanged)

| Token | Web | Android | iOS | Notes |
|---|---|---|---|---|
| `viewer-canvas` | `0 0% 0%` (`#000000`) | `Color.Black` | `Color.black` | viewer background in both themes (viewer only) |
| `floating-glass-fill` | `0 0% 16%` (`#292929`) | `Color(0xFF292929)` | native `.glassEffect(.regular)` in a dark color scheme | over black composites to ≈ `rgb(33,33,33)`, matching the reference |
| `floating-glass-fill-alpha` (blur available) | `0.80` | `0.80f` (`BLUR` mode) | native | |
| `floating-glass-tint-alpha` (no blur) | – | `0.88f` (`TINT` mode) | – | Android before API 31 and in power save |
| `floating-glass-solid` | `0 0% 13%` at alpha `1` (`#212121`) | `Color(0xFF212121)` (`SOLID` mode) | native reduce-transparency | no backdrop support, reduced transparency, increased contrast |
| `floating-glass-blur` | `var(--glass-blur)` = 24 px | `momentoGlassBlurRadius` = 24 dp | native | reuse the existing chrome blur |
| `floating-glass-saturate` | `var(--glass-saturate)` = 180% | `momentoGlassSaturation` = 1.8 | native | reuse |
| `floating-glass-highlight` | inset `0 0.5px 0` white at alpha `0.16` | `drawGlassHighlight` with white at alpha `0.16f` | native | the only edge treatment |
| `floating-glass-outline` | none | none (no `BorderStroke`) | none | no visible ring |
| `floating-glass-shadow` | none | elevation `0.dp` | none | see §10.7 for why this also holds over light pages |
| `floating-foreground` | `0 0% 100%` | `Color.White` | `.white` | icons, labels, title, video time, and **destructive** actions |
| `floating-secondary-foreground` | `0 0% 100%` at alpha `0.85` | `Color.White.copy(alpha = 0.85f)` | `.white.opacity(0.85)` | subtitles, placeholders, hints |
| `floating-hover` | white at alpha `0.08` overlay | – | native | web pointer hover only |
| `floating-pressed` | white at alpha `0.14` overlay | `Color.White.copy(alpha = 0.14f)` composited over the fill | native `.interactive()` | |
| `floating-selected` (t49u, new) | white at alpha `0.22` | `Color.White.copy(alpha = 0.22f)` | `.white.opacity(0.22)` | selected slot in a group (timeline period). The same alpha as the current Android dark `selected` |
| `floating-disabled-content-alpha` | `0.40` | `0.40f` | `.disabled` system | the fill stays; only the content dims |
| `floating-focus-ring` | 2 px ring in `floating-foreground`, 2 px offset in `floating-glass-solid` | system focus indication | system | replaces t48u `viewer-focus-ring` (see the conflict table) |
| `floating-contrast-edge` | 1 px white at alpha `0.35` | – | – | only under `prefers-contrast: more` |

Destructive actions on floating glass (trash, Move to Trash, Delete forever, Empty Trash,
Delete album, Reject) use `floating-foreground`, the same as the reference trash button. The
icon, the label, and the existing confirmation dialog communicate the risk. Red text on the
glass does not reach 4.5:1 over a light backdrop (`#FF453A` over the white composite is ≈ 2.2:1),
so red stays only inside dialogs and menus.

Contrast check (worst case: a pure white backdrop under the glass, before blur):
`#292929` at 0.80 over white composites to ≈ `rgb(84,84,84)`. White text has ≈ 7.6:1 and white
at 0.85 has ≈ 6.0:1. `TINT` (0.88) composites to ≈ `rgb(67,67,67)` and is darker. Do not
decrease any floating alpha below the table values.

### 3.2 Typography

| Token | Size / line | Weight | Web | Android | iOS |
|---|---|---|---|---|---|
| `viewer-title` | 17 / 22 | 600 | `text-headline` | `typography.titleMedium` | `.headline` |
| `viewer-subtitle` | 13 / 18 | 400 | `text-footnote` | `typography.bodySmall` | `.footnote` |
| `viewer-video-time` | 12 / 16 | 500, tabular figures | `text-caption tabular-nums` | `typography.labelMedium` + `FontFeatureSettings("tnum")` | `.caption.monospacedDigit()` |
| `floating-label` (t49u) | 15 / 20 | 600 | `text-callout font-semibold` | `momentoFloatingLabel` = `labelLarge.copy(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = SemiBold)` | `.subheadline.weight(.semibold)` |
| `floating-count` (t49u) | 15 / 20 | 600, tabular figures | `text-callout font-semibold tabular-nums` | `momentoFloatingLabel` + `tnum` | `.subheadline.weight(.semibold).monospacedDigit()` |

`floating-label` is for text buttons on glass (Select, Done, Create album, Restore, period
labels). `floating-count` is for "N selected". Both lines of the viewer pill are single-line and
truncate with an ellipsis. iOS keeps `.minimumScaleFactor(0.8)`. At accessibility text sizes a
control grows taller; its minimum height stays the token in §3.3.

Title content, the same on all clients:
- `title` = place (first non-blank of `locationCity`, `locationState`, `locationCountry`), else
  the date.
- `subtitle` = `"<date>  <time>"` when a place exists, else `<time>`. Omit the subtitle when it
  is blank.
- Date and time come from `dateTaken`, else `createdAt`. Web formats them with
  `en-US` `{ month: 'short', day: 'numeric', year: 'numeric' }` and
  `{ hour: 'numeric', minute: '2-digit' }`. Android keeps `viewerTimestamp`. iOS keeps its
  `formatted(...)` calls. Unknown date shows `Unknown date`.
- Web no longer shows the original filename in the pill. The filename remains in the details
  panel (`MediaDetails`) and in the image `alt`.

### 3.3 Sizes and radii (t49u: named floating sizes)

The unit is px on web, pt on iOS, and dp on Android. Android is 4 larger for the 48 dp minimum
touch target.

**Named floating sizes.** Every floating control uses exactly one of these. Do not use other
heights.

| Size | Web / iOS | Android | Icon (web lucide / Android / iOS) | Use |
|---|---|---|---|---|
| `floating-regular` | 44 | 48 | 22 / 22 dp / `.title3` | controls at the **top** edge: viewer back, more, title pill; web hamburger; web viewer previous/next; iOS navigation-bar items; Android page-header back and trailing controls |
| `floating-large` | 48 | 52 | 24 / 24 dp / `.title2` | controls at the **bottom** edge: viewer share, cluster, trash; Android and iOS hamburger; search; period group; selection bars; map locate; Empty Trash; Android video bar |
| `floating-compact` | 36 visible, 44 hit area | 40 visible, 48 hit area | 18 / 20 dp / `.body` | action overlays on a card (album delete) |

The rule is: top edge → `regular`, bottom edge → `large` (the reference uses larger bottom
buttons), on a card → `compact`.

| Token | Value | Shape |
|---|---|---|
| single icon button | width = height = size | circle (`radius-full`) |
| group / toolbar | height = size | capsule (`radius-full`); the `sm:rounded-lg` of the web `SelectionBar` is removed |
| `floating-group-slot` | size × size | each icon action; no divider |
| `floating-group-padding-x` | 4 | |
| `floating-text-padding-x` | 16 | text button alone or inside a group |
| `floating-field-padding-x` | 18 | text field inside a capsule (Android/iOS timeline search) |
| `viewer-title-pill-padding-x` | 20 | |
| `viewer-video-bar-max-width` | 640 | Android only |
| `floating-icon-stroke` (web) | `strokeWidth={1.75}` | Android outlined icon set; iOS SF Symbols regular |
| `viewer-thumb-compact` | 20 × 30, selected 30 × 30, radius 3 | viewer filmstrip only (§11.4) |
| `viewer-thumb-regular` | 30 × 44, selected 44 × 44, radius 4 | viewer filmstrip only |
| `viewer-thumb-gap` | 2 | |
| `viewer-filmstrip-fade` | 24 | edge alpha mask, only where more items exist |
| `media-tile-radius` (t50u) | **0** on Android and iOS; web keeps `--radius-tile` 6 px (§11.3) | media grid tiles |

The t48u names map as follows: `viewer-top-button` → `floating-regular`; `viewer-bottom-button`
and `viewer-cluster-height` → `floating-large`; `viewer-cluster-slot` → `floating-group-slot`;
`viewer-cluster-padding-x` → `floating-group-padding-x`; `viewer-video-bar-height` →
`floating-large`. The values are unchanged.

Compact thumbnails apply to web below `md` (768 px), Android below 600 dp window width, and iOS
`horizontalSizeClass == .compact`. Regular thumbnails apply otherwise.

### 3.4 Spacing

| Token | Value | Notes |
|---|---|---|
| `viewer-edge-inset` | 24 | viewer only: horizontal inset of the outer controls, added to the horizontal safe-area inset |
| `viewer-control-gap` | 12 | viewer only: between back, title pill, and more |
| `floating-edge-inset` (t49u) | 16 | all other floating controls: inset from the safe-area edge. Replaces Android `12.dp`, iOS `.padding(12)` / `.padding(6)`, web `left-3` / `left-4` |
| `floating-top-inset` | 8 | below the top safe-area inset; web uses `max(16px, env(safe-area-inset-top))` |
| `floating-bottom-inset` | 8 | above the bottom safe-area inset (home indicator / gesture bar); web uses `max(16px, env(safe-area-inset-bottom))` |
| `floating-control-gap` (t49u) | 8 | between adjacent floating controls in one row (hamburger → selection bar → search) |
| `viewer-filmstrip-gap` | 16 | filmstrip bottom to the bottom control row |
| `viewer-video-bar-gap` | 12 | video bar bottom to the filmstrip |

The filmstrip spans the full width between the safe-area insets. It is not limited to 640 and it
has no edge inset; the fade mask handles the ends.

### 3.5 Motion

| Token | Value | Use |
|---|---|---|
| `viewer-chrome-fade` | `--motion-quick` 200 ms, `--ease-standard` | chrome show/hide, opacity only |
| `viewer-thumb-resize` | 200 ms, `--ease-standard` | selected thumbnail width and position change |
| `floating-press` | `--motion-press` 120 ms | press overlay |
| `floating-dock-in` | existing `animate-dock-in` / Android `momentoQuickTween()` | selection bar enter; unchanged |

With reduce motion: no width animation, no scroll animation, and the chrome switches without a
fade on web and iOS. Android follows the system animator scale.

---

## 4. Light-mode decision (t48u, extended by t49u)

**Decision: every floating control uses the same dark glass and white content in both app
themes, everywhere: over media, over the light timeline, over maps, and over light pages.** The
viewer is also always dark (black canvas). Non-floating chrome (app bars, panels, sheets,
dialogs, menus, lists, forms) keeps the app theme.

This is a change in light mode. Today, light-theme floating controls are white glass with black
content on all three clients (web `glass-chrome` white at 0.72; Android
`momentoFloatingControlColors(false)`; iOS native glass that adapts to light). After this change
they are dark glass with white content.

Rationale:

1. The user asked for one style: "所有浮动按钮都应该改成同样的样式" and "web和mobile client都统一".
   Adaptive glass (light in light mode) gives two styles. That contradicts the request.
2. The reference style is dark glass with white content. A light-mode variant of it does not
   exist in the reference, so making one up would be invented tokens.
3. Dark glass has one predictable contrast on any backdrop: ≥ 7.5:1 for white text over a white
   backdrop and ≥ 15:1 over black (§3.1). Light glass with black content fails over dark photos
   in the light-theme timeline, which is the common case in a photo grid.
4. Over a light page the dark control is clearly visible: the glass composite (≈ `rgb(84)`) has
   ≈ 7.6:1 against white. This is more than the 3:1 that WCAG 1.4.11 asks for, so no outline or
   shadow is needed (§10.7).
5. A floating control is not part of the page. A dark overlay reads as "above the content", in
   the same way as the iOS Photos dark mode and common photo-app FABs. Page chrome stays themed,
   so the light theme still looks light.
6. One theme-invariant token set is simpler to test and cannot drift between themes.

Alternatives that were rejected:
- *Dark glass only over media, light glass elsewhere.* The hamburger and the selection bar sit
  over the timeline, which is media and page at the same time. The style would change while
  you scroll, and two controls next to each other could have different styles.
- *Follow the app theme.* This is the current behavior. It does not match the reference in
  light mode, which is the problem that t49u reports.

Consequences:
- Web: the viewer root gets the `dark` class so that every themed token in its subtree (details
  panel, spinner, retry text) resolves to the dark values. Dialogs and sheets that portal outside
  the viewer (`ConfirmationDialog`, `AddToAlbumModal`) keep the app theme. Floating controls
  outside the viewer do **not** get a `dark` class. They use the theme-invariant `floating-*`
  tokens directly, so their portalled popovers stay themed.
- Android: floating controls read `momentoFloatingGlassColors`, which has no theme parameter.
  Panels (drawer, dialogs, page-header text, glass bar, menus) read
  `momentoGlassPanelColors(darkTheme)` and stay themed.
- iOS: floating controls apply `.environment(\.colorScheme, .dark)` to the control subtree only.
  The native glass then renders its dark variant and labels resolve to white. Menus and sheets
  that the controls present keep the app scheme (§10.5).
- The app theme preference does not change floating controls or the viewer. Settings needs no
  new option.
- [branding.md](branding.md): replace the paragraph "Android floating surfaces have shared raised
  elevation, a contrasting gray/white fill and a visible edge … the same capsule surface, border,
  fill and elevation as the circular controls." with: "Floating controls on every client use one
  theme-invariant dark glass (`#292929` at 0.80, blurred), white content, no border, and no
  elevation, in both themes. They come in three sizes: regular 44/48, large 48/52, and compact
  36/40 (pt-px/dp). Destructive floating actions use white content; red is kept for dialogs and
  menus. The media viewer is always dark and its filmstrip has no panel. Mobile media grid tiles
  are square. See viewer_chrome_design.md." Also update the sentence "Timeline date, Select,
  menu, period and search controls share a 56 dp height" to the §3.3 sizes.

---

## 5. Per-client mapping (viewer, t48u; t49u edits marked)

### 5.1 Web

Files: `components/viewer/Lightbox.tsx`, `components/viewer/ThumbnailStrip.tsx`,
`components/ui/FloatingGlass.tsx` (new, §10.3), `styles/index.css`. The viewer reaches every
page through `ManagedLightbox` (Timeline, Map, Albums, Deduplicate) and `useCollectionLightbox`
(CollectionOverlay); no caller changes are needed.

| Element | Current | Target |
|---|---|---|
| Canvas | `bg-background`, white in light mode | root `div[data-media-viewer]` gets `dark bg-black [color-scheme:dark]` |
| Top bar | full-width `GlassSurface material="header"` band (`glass-header` gradient, `p-4 pb-8`) | no band. Transparent `header`, a three-column grid `[auto_1fr_auto]` with `viewer-control-gap`, padded by `viewer-edge-inset` + safe area and `floating-top-inset` |
| Back/close | `X` glass icon button at the top **right** | `FloatingButton size="regular"` with `ChevronLeft` at the top **left**, `aria-label="Close viewer"` (keep the label) |
| More slot | `Info` toggle at the top right | `FloatingButton size="regular"` with `Info`, keeps `aria-label="Toggle details"` and `aria-pressed`. There is no web more menu; do not add one |
| Title | left-aligned `text-headline` date + `text-footnote` filename, no surface | centered `FloatingSurface shape="capsule" size="regular"` (§3.2 content), `min-w-0`, truncates inside the middle grid column, `justify-self-center` |
| Previous/next | 44 `glass` circles with `shadow-float` | `FloatingButton size="regular"`, no shadow, same position (`left-4`/`right-4` become `viewer-edge-inset`) |
| Filmstrip | `GlassSurface material="chrome"` + `hairline-t`, 56 × 56 tiles with `border-2` and 0.7 opacity | plain `div role="region" aria-label="Media thumbnails"`, transparent, no hairline. Compact/regular thumbnails (§3.3); selected is wider; no border; no opacity dimming; fade mask at scrollable edges |
| Bottom action row | none | none. Web has no share/trash/album action in the viewer. Do not add inert buttons (same rule as ios-client.md) |
| Stage layout | stage is `flex-1` above the in-flow strip | photos: the stage fills the whole viewer area left of the details panel; the filmstrip floats over it at `floating-bottom-inset`. Videos: the stage keeps a constant bottom padding equal to the filmstrip block height (thumb height + `viewer-filmstrip-gap` + bottom inset), so the native `<video controls>` are never covered and do not move when the chrome hides |
| Details panel | `aside` 320 px, `bg-card`, `hairline-l` | unchanged structure; it resolves to dark tokens through the `dark` scope. It stays opaque content, not glass |

The `.floating-glass` CSS and the `FloatingGlass.tsx` API are in §10.3. (t49u: this replaces the
t48u `.viewer-glass` class, the `viewer` Button variant, and the `icon-lg` size.)

Filmstrip geometry in `ThumbnailStrip.tsx`: replace the constant `ITEM_WIDTH = 60` with
`stride = thumbWidth + gap` and `extra = selectedWidth - thumbWidth`. Item `index` sits at
`left = index * stride + (index > currentIndex ? extra : 0)`. Total width is
`count * stride + extra - gap`. Centering uses the selected item's center. The virtualization
range math uses `stride`. Width and left transitions use `viewer-thumb-resize` and
`motion-reduce:transition-none`. Use `matchMedia('(min-width: 768px)')` through the existing
resize observer path to pick compact or regular. Keep `aria-current`, the `View media N` labels,
the focus ring, and the version/`StripImage` logic unchanged.

### 5.2 Android

Files: `feature/viewer/ViewerScreen.kt`, new `feature/viewer/ViewerChrome.kt`, and the shared
design-system files in §10.4.

Mechanism (t49u, replaces the t48u `MomentoGlassAppearance` mechanism; see R3): the viewer
uses the shared `MomentoFloatingIconButton`, `MomentoFloatingGroup`, and
`MomentoFloatingGlassSurface` from `app/designsystem/MomentoFloatingGlass.kt`. These always use
`momentoFloatingGlassColors`, no `BorderStroke`, and `0.dp` shadow elevation. Menus, sheets, and
dialogs that the viewer opens keep the themed panel glass.

`ViewerChrome.kt` contains only viewer-specific composition: `ViewerTitlePill(title, subtitle,
onClick)` (on `MomentoFloatingGlassSurface`, capsule, `floating-regular`), `ViewerTopControls`,
`ViewerBottomControls`, `VideoPlaybackControls` placement, and `ViewerFilmstrip`. Move them from
`ViewerScreen.kt` in the same change, so `ViewerScreen.kt` keeps the pager, state, and sheets.

| Element | Current | Target |
|---|---|---|
| Top band | `MomentoHeaderBackdrop` behind the top row | removed in all glass modes |
| Bottom scrim | `MomentoBottomScrim(safeBottom + 160.dp, black @0.45)` | removed in all glass modes (the `TINT` fill is 0.88, so the controls stay legible) |
| Back | 56 dp `MomentoFloatingButton`, `ArrowBack` | `MomentoFloatingIconButton(REGULAR)` (48 dp), `Icons.Outlined.ArrowBackIosNew` (mirror in RTL with `Modifier.scale(-1f, 1f)` when `LocalLayoutDirection` is `Rtl` if the icon has no AutoMirrored variant), label "Close media viewer" |
| Title | a plain clickable `Column` with no surface, `titleMedium` + `labelSmall` | `ViewerTitlePill`, centered and wrapping its content, max width = the remaining row width; `titleMedium` + `bodySmall`; click still toggles the information sheet; merged semantics with `Role.Button` |
| More | 56 dp `MomentoFloatingButton`, `MoreHoriz` | `MomentoFloatingIconButton(REGULAR)`, `Icons.Outlined.MoreHoriz`; the `MomentoDropdownMenu` is unchanged |
| Top row layout | `Row(...).padding(12.dp)`, `spacedBy(12.dp)` | `viewer-edge-inset` 24 dp horizontal + `floating-top-inset` 8 dp below `WindowInsets.safeDrawing` top; gap `viewer-control-gap` 12 dp |
| Video bar | `MomentoGlassSurface` rounded 20 dp, outline, elevation, `labelSmall` time | `MomentoFloatingGroup(LARGE)` (52 dp capsule), `labelMedium` tabular time, max width 640, `viewer-video-bar-gap` above the filmstrip. Keep `LocalMomentoBackdrop provides null` on video pages (`SurfaceView` cannot be captured), which selects `TINT` |
| Filmstrip | `MomentoGlassSurface` rounded 20 dp, 60 dp tall, max width 640, 32 × 44 dp tiles with a 2 dp white border on the current item | no surface. `LazyRow` directly on the canvas, full width between horizontal safe insets. Compact/regular tiles (§3.3), selected item wider, no border, radius 3/4 dp. Keep the `DstIn` alpha-mask fade (36 dp → `viewer-filmstrip-fade` 24 dp) and `filmstripEdgeVisibility`, `centeredFilmstripIndex`, and the settle-to-center navigation |
| Share | 56 dp `MomentoFloatingButton`, `Share` | `MomentoFloatingIconButton(LARGE)` (52 dp), `Icons.Outlined.IosShare`; the progress indicator becomes 24 dp |
| Middle actions | `ViewerActionDock` → `MomentoFloatingDock` with `AddPhotoAlternate`, `Info` | `MomentoFloatingGroup(LARGE)` with `MomentoFloatingGroupIconSlot` for `Icons.Outlined.AddPhotoAlternate` ("Add to album") and `Icons.Outlined.Info` ("Information"). Delete `ViewerActionDock` |
| Trash | 56 dp `MomentoFloatingButton`, `Delete` | `MomentoFloatingIconButton(LARGE)`, `Icons.Outlined.Delete`, white, label "Move media to Trash" |
| Bottom row layout | `padding(12.dp)`, spacedBy 8 | `viewer-edge-inset` 24 dp; `floating-bottom-inset` 8 dp above `WindowInsets.safeDrawing` bottom (never under the gesture bar); share at start, cluster centered, trash at end; filmstrip `viewer-filmstrip-gap` 16 dp above the row |
| Information pane (landscape) | opaque `ResizableMediaInformationPane` | unchanged |

`momentoViewerEdgeScrimAlpha` becomes unused; delete it and its references in the same change.
`ViewerScreen.kt` stops importing `momentoFloatingControlHeight`.

### 5.3 iOS

Files: `Feature/Viewer/MediaViewer.swift`, `Feature/Viewer/VideoPlaybackView.swift`,
`Core/Interface/FloatingGlassButtonStyle.swift`, `Core/Interface/InterfaceMetrics.swift`.

iOS already has the reference layout and the native material. Its changes are about the
filmstrip background, sizes, type, and (t49u) forcing the dark glass variant.

| Element | Current | Target |
|---|---|---|
| Bars | `.safeAreaBar(edge: .top/.bottom)` on the paging `TabView`; the system scroll-edge effect draws a soft band behind the filmstrip | keep `.safeAreaBar` (it preserves the t47u viewport) and add `.scrollEdgeEffectHidden(true, for: [.top, .bottom])` on the `TabView`. If the band is still visible in the simulator, move the bars to `.overlay(alignment:)` with `.safeAreaPadding` and re-verify t47u |
| Back | `FloatingGlassButtonStyle`, 44, `chevron.left` | `FloatingGlassButtonStyle(size: .regular)`; icon font `.title3` |
| Title pill | `.subheadline.weight(.semibold)` + `.caption` | `.headline` + `.footnote` with `FloatingGlass.secondaryForeground`; padding 20 horizontal |
| More | 44 `ellipsis` menu | `FloatingGlassButtonStyle(size: .regular)` |
| Filmstrip | 28/40 × 44 thumbs, radius 4, white 1.5 pt stroke on the selected item, 0.7 opacity for the others | compact/regular thumbs (§3.3) by `horizontalSizeClass`, no stroke, full opacity, gap 2; width animates with `.smooth` unless `reduceMotion`; add a horizontal `mask` with `viewer-filmstrip-fade` |
| Share / trash | `FloatingGlassButtonStyle` (44) | `FloatingGlassButtonStyle(size: .large)` (48) |
| Middle cluster | 3 × 44 slots + 6 padding, `.glassEffect(.regular.interactive(), in: .capsule)` | `.floatingGlassGroup(size: .large)`: 3 × 48 slots + 4 padding. The actions stay Albums, Information, and Save to Photos |
| Busy indicator | `ProgressView().padding().glassEffect()` | `ProgressView().floatingGlassStatus()` (§10.5) |
| Video controls | `VideoPlaybackView` capsule `.glassEffect(.regular, in: .capsule)` | `.floatingGlassGroup(size: .large)` |
| Spacing | horizontal 16, vertical 8 | `viewer-edge-inset` 24; top/bottom 8; filmstrip gap 16 |
| Glass | native `.regular.interactive()` in `GlassEffectContainer` | unchanged material; the dark color scheme comes from the shared modifier (§10.5); no custom tint unless the §10.5 fallback is needed |

`InterfaceMetrics.swift` adds:

```swift
enum ViewerChrome {
    static let edgeInset: CGFloat = 24
    static let controlGap: CGFloat = 12
    static let filmstripGap: CGFloat = 16
    static let thumbGap: CGFloat = 2
    static let filmstripFade: CGFloat = 24
    static let compactThumb = CGSize(width: 20, height: 30)
    static let compactSelectedThumb = CGSize(width: 30, height: 30)
    static let regularThumb = CGSize(width: 30, height: 44)
    static let regularSelectedThumb = CGSize(width: 44, height: 44)
}
```

`enum FloatingGlass` (sizes, insets, `secondaryForeground`) is in §10.5.

---

## 6. Must not regress

| Area | Contract | Check |
|---|---|---|
| t43u photo geometry | The decoded preview fills its upright aspect-fit frame. | Android `MomentoAsyncImageInstrumentedTest`; web Lightbox fit tests; the iOS `MediaPage` frame is untouched |
| t44u cache-first preview | The main photo shows a centered loader until its preview is ready. It never shows a thumbnail. Mobile clients pin the focused preview with a 4096 px long-edge limit and a 160 MiB cache. Downloads keep their writer. The filmstrip waits for the focused version. | web "reopens a versioned photo directly from memory and IndexedDB"; `ThumbnailStrip` version tests; Android/iOS loader tests. The filmstrip restyle and the t50u tile change must not change `StripImage`/`MediaThumbnail`/`ProgressiveMomentoImage` inputs, priorities, or `tiny` representation |
| t47u full-viewport aspect-fit | `s = min(vw / w, vh / h)` from the decoded upright preview; may exceed 1 | web "shows the loader on a preview miss…" and "enlarges a small landscape preview…". On web the stage gets larger for photos (the strip now floats); the rule is unchanged |
| Zoom/pan | Web double-click zoom and drag pan; Android pinch/pan with `boundedViewerPan`; iOS scroll-view zoom | Floating chrome must not capture gestures outside its own bounds. Android: the filmstrip `LazyRow` keeps its own bounds; no full-width click-catching box |
| Chrome auto-hide | Web 3 s with focus/paused-video holds; Android `ViewerChromeController`; iOS 4 s task | unchanged timings; hidden chrome is `pointer-events-none` (web) or not composed |
| Accessibility labels | All labels and identifiers unchanged: "Close viewer", "Toggle details", "Previous media", "Next media", "Media thumbnails", "View media N", "Open navigation", "Media selection", "Locate me", Android content descriptions and test tags (`timeline-menu-button`, `timeline-search-button`, `timeline-search-bar`, `timeline-period-dock`, `timeline-selection-control`, `shell-selection-actions`), iOS `viewerClose`, `viewerDateLocation`, `viewerMore`, `viewerFilmstrip`, `viewerThumbnail.<id>`, `viewerShare`, `viewerActions`, `viewerTrash`, `timelineDate`, `timelineSelection`, `timelineSearch`. Targets ≥ 44 px/pt and ≥ 48 dp. Selected thumbnail keeps `aria-current` / `.isSelected`; selected period keeps its radio/selected semantics | existing tests plus §8 |
| Safe areas / gesture bar | Controls stay inside safe areas; nothing sits under the Android gesture bar or the iOS home indicator; landscape side insets are respected; the Android IME pushes the bottom shell controls up (`imePadding`) | screenshots §7 in portrait and landscape; `TimelineSearchInstrumentedTest` |
| Reduce motion | Web `motion-reduce:` and `prefers-reduced-motion`; iOS `reduceMotion` for scroll and width; Android animator scale | §3.5 |
| Reduced transparency / contrast | Web solid fallback and contrast edge; Android `SOLID`; iOS native | §3.1 |
| Video | Web native controls stay uncovered; Android `PlaybackSeekBar` drag/commit; iOS native video controls | existing video tests |
| Selection | Selection bars publish through `PublishSelectionDock` (Android) and `SelectionActionsKey` (iOS); only one bar at a time; the hamburger stays reachable while selecting | `SelectionDockInstrumentedTest`; iOS UI scenario |
| Tile content (t50u) | Video duration badge, selection mark, selected inset/border, `stateDescription`, and click targets are unchanged; only the corner radius changes | §8 |
| Collection cards (t50u) | Album, place, and person cards keep their `radius-md` card shape; they are not media tiles | §11.2 |

---

## 7. Screenshot plan (for the implementation pass)

Save every image to both directories:
- `/workspace/momento_shots/viewer_chrome/`. On 2026-12-01 `/workspace` does not exist on this
  host. Create it if the implementer has permission; otherwise record that in the report and
  continue with the second directory.
- `/home/zyin/momento_refactor/viewer_chrome/`

Use a disposable playground with at least: one landscape photo that has a place, one portrait
photo without a place, one bright/white photo (worst-case contrast), one video, enough photos to
fill two grid screens (mix of dark and bright), one album, one place, one person, one item in
Trash, and media with GPS for the map. Do not use user media from `playground/` unless the user
allows it. Take "before" shots from `270275f` with the prefix `before_` for every row marked
"B".

Web uses Playwright through the existing frontend tooling at 1440 × 900 (desktop) and
390 × 844 DPR 3 (mobile). Android uses the API 35 `pixel_6` emulator inside
`./build_android_client.sh shell` or `instrumented-test` (the existing
`/home/zyin/momento_refactor/capture_android_shots.sh` runs inside that container), with the debug
APK from `./build_android_client.sh assemble-debug`. Never use host ADB or emulators. Note the
glass mode (`BLUR`/`TINT`/`SOLID`) for each Android shot. The map needs OSM tiles; if the
container has no network, use the map tile cache, or record that the base map is blank. The
floating controls are still the subject of the shot.

### 7.1 Viewer (t48u)

| File | Client | Setup | B |
|---|---|---|---|
| `web_desktop_light_photo.png` | Web desktop | light theme, landscape photo with place, chrome visible | B |
| `web_desktop_dark_photo.png` | Web desktop | dark theme, same photo | |
| `web_desktop_light_bright.png` | Web desktop | light theme, bright photo | |
| `web_desktop_light_video.png` | Web desktop | light theme, video paused, native controls visible | |
| `web_desktop_details_closed.png` | Web desktop | details panel closed | |
| `web_mobile_light_photo.png` | Web mobile | light theme, compact filmstrip | B |
| `web_mobile_dark_photo.png` | Web mobile | dark theme | |
| `web_mobile_reduced_transparency.png` | Web mobile | emulate `prefers-reduced-transparency` / `prefers-contrast: more` | |
| `android_portrait_photo.png` | Android | photo with place | B |
| `android_portrait_bright.png` | Android | bright photo | |
| `android_portrait_video.png` | Android | video page (`TINT` controls) | |
| `android_landscape_photo.png` | Android | landscape, information pane closed | |
| `android_light_theme_photo.png` | Android | app theme Light; must match the dark-theme shot | |
| `ios_portrait_photo.png` | iOS simulator (macOS only) | optional; if no macOS host is available, state it in the report | |

### 7.2 App-wide floating controls (t49u)

Every row is taken in **both** themes: replace `<theme>` with `light` and `dark`.

| File | Client | Setup | B |
|---|---|---|---|
| `web_mobile_<theme>_timeline_hamburger.png` | Web mobile | Timeline top, hamburger at the top left over the grid, scrolled so that it sits over a bright tile | B |
| `web_mobile_<theme>_selection_bar.png` | Web mobile | Timeline selection mode, 3 selected, `SelectionBar` with Add to album, Move to Trash, Clear, Done | B |
| `web_desktop_<theme>_selection_bar.png` | Web desktop | the same; desktop shows the sidebar and no hamburger (`md:hidden`), so this row covers the desktop floating bar | B |
| `web_mobile_<theme>_map_locate.png` | Web mobile | Map with clusters, Locate me button, location denied status capsule visible | B |
| `web_desktop_<theme>_map_locate.png` | Web desktop | Map with the Leaflet zoom control and Locate me | B |
| `web_desktop_<theme>_album_card_delete.png` | Web desktop | Albums, pointer hovering one card so the compact delete button shows | |
| `android_<theme>_timeline_shell.png` | Android | Timeline: hamburger, period group with one selected period, search button | B |
| `android_<theme>_timeline_search.png` | Android | search expanded with the keyboard open | |
| `android_<theme>_selection_dock.png` | Android | Timeline selection mode, 3 selected, selection dock next to the hamburger | B |
| `android_<theme>_map_locate.png` | Android | Map with Locate me at the bottom end | B |
| `android_<theme>_trash_fab.png` | Android | Trash with Empty Trash FAB and the Select control | B |
| `android_<theme>_albums_header.png` | Android | Albums with the Create album control and a card delete button | |
| `android_light_timeline_shell_tint.png` | Android | light theme, power save on (`TINT`) | |

### 7.3 Square media tiles (t50u)

| File | Client | Setup | B |
|---|---|---|---|
| `android_light_timeline_tiles.png` / `android_dark_timeline_tiles.png` | Android | Timeline grid, no selection | B |
| `android_light_timeline_tiles_corner_4x.png` | Android | crop of a 4-tile junction from the previous shot, scaled 400% with nearest-neighbor | B |
| `android_light_timeline_selected_tiles.png` | Android | selection mode with two selected tiles (the inset border must be square) | B |
| `android_light_album_detail_tiles.png` | Android | Album detail grid (`MomentoCollectionDetail`) | |
| `android_light_trash_tiles.png` | Android | Trash grid | |
| `web_mobile_light_timeline_tiles.png` | Web mobile | Timeline grid; documents that web tiles keep the 6 px radius (§11.3) | |
| `ios_light_trash_tiles.png` | iOS simulator (macOS only) | optional; Trash grid now square | |

Acceptance by eye, next to the reference:
- Viewer: no panel or border behind the filmstrip; circles and capsules show a dark neutral fill
  with no ring; white text and icons; the title pill is centered; the light and dark theme shots
  of the viewer are identical apart from content outside the viewer.
- Floating controls: in each light/dark pair, the floating controls are pixel-identical apart
  from the blurred backdrop. No control is white glass. No control has a ring or a shadow. The
  destructive actions are white. The hamburger, search, selection bar, and locate are the same
  material as the viewer buttons.
- Tiles: in the Android and iOS grids, tile corners meet as square 90° corners with only the
  2 dp gap between them. The web grid is unchanged.

---

## 8. Tests

Do not write tests that only restate class names. Each test below checks an observable contract.

### 8.1 Web (`pnpm test`; files mirror the source under `tests/frontend/`)

1. `styles/palette.test.ts`: parse the `floating-*` tokens from `:root`. Assert that `.dark`
   does not redefine any `--floating-*` or `--viewer-*` token (theme invariance). Composite
   `floating-glass-fill` at its alpha over `#000` and `#fff`. Assert that it is within ±3 of
   `rgb(33,33,33)` over black, that white has contrast ≥ 7 and white at 0.85 has ≥ 4.5 over the
   white composite, and that the solid fallback is opaque.
2. `components/ui/FloatingGlass.test.tsx` (new, mirrors `FloatingGlass.tsx`): each size renders
   the documented box (`regular` 44, `large` 48, `compact` 36 with a hit area ≥ 44). The
   component sets these from its exported `FLOATING_SIZE_PX` record through inline `width` and
   `height`, so jsdom can read them. An icon-only `FloatingButton` without `aria-label` fails
   the TypeScript check (a `// @ts-expect-error` case). `disabled` sets the `disabled`
   attribute and keeps the button out of the tab order. `FloatingGroup` exposes `role="toolbar"`
   with its label, and arrow keys move focus between its buttons. `FloatingStatus` exposes
   `role="status"`.
3. `components/layout/Header.test.tsx`: the hamburger is still found by the name "Open
   navigation", opens the drawer, and renders through `FloatingButton` (its
   `data-floating-size="regular"` hook, which the CSS also uses).
4. `components/ui/SelectionBar.test.tsx`: the toolbar name "Media selection", the count text,
   every action name, Clear, and "Finish selecting media" still work. Disabled actions stay
   disabled while `isProcessing`. Destructive actions keep their accessible names (the color is
   now white, so do not assert a destructive color).
5. `components/map/MapView.test.tsx`: the "Locate me" button is still found by name, now as an
   icon button. Clicking it calls `location.locate()`. The denied message is a `role="status"`.
6. `components/viewer/ThumbnailStrip.test.tsx`: update the virtualization tests to the new
   stride. Add: the selected item is wider than its neighbors; item rectangles (from inline
   `left`/`width`) never overlap and keep a 2 px gap; the selected item is centered in the
   viewport when possible; compact and regular sizes switch with a mocked `matchMedia`; the
   region has no glass surface or border of its own.
7. `components/viewer/Lightbox.test.tsx`: with the document in light theme, the viewer subtree
   resolves inside a `.dark` scope and the canvas is black; the title shows the place and
   `date  time`, falls back to the date, and never shows the filename; "Close viewer" precedes
   "Toggle details" in DOM/tab order; for a video, the native controls area is not overlapped
   by the filmstrip (the stage reserves its bottom padding). The existing fit, cache-first,
   navigation, retry, and video tests must pass unchanged.
8. `components/ui/Button.test.tsx`: keep the existing variant tests. No `viewer` variant is
   added, so there is nothing new here.
9. `components/ui/MediaTile.test.tsx`: unchanged (web tiles keep their radius).

### 8.2 Android (`./build_android_client.sh verify`, plus `instrumented-test` for instrumented tests)

JVM (`tests/android/io/github/yzard/momento/...`):
1. `app/designsystem/MomentoThemeTest.kt`: replace the floating-color tests with: the
   `momentoFloatingGlassColors` values (§3.1); the white content contrast ≥ 7 over the white
   composite for `BLUR` and `TINT`, and ≥ 4.5 for the secondary content; `SOLID` opaque.
   `momentoGlassPanelColors(false)` and `(true)` still differ (panels stay themed). Remove
   `assertEquals(6.dp, momentoTileRadius)` together with the token (§11.4).
2. `app/designsystem/AndroidVisualQaMatrixTest.kt`: switch its `momentoFloatingControlColors(dark)`
   calls to `momentoGlassPanelColors(dark)` for panels, and add the floating colors as a single
   theme-invariant row.
3. `app/designsystem/MomentoFloatingGlassTest.kt` (new): `momentoFloatingSizeDp` returns 48/52/40
   and a minimum touch target of 48 for every size; the `edge → size` rule helper, if one is
   extracted.
4. `feature/viewer/ViewerChromeTest.kt` (new, mirrors `ViewerChrome.kt`): the filmstrip item
   width/offset helper (pure function) for compact and regular, selected and not.

Instrumented (`tests/android/instrumented/io/github/yzard/momento/...`):
1. `app/designsystem/MomentoFloatingGlassInstrumentedTest.kt` (new): with
   `ThemePreference.LIGHT` and `DARK`, render each size of `MomentoFloatingIconButton` and a
   three-slot `MomentoFloatingGroup` once over a white box and once over a black box. Assert:
   the heights are 48/52/40 dp and the touch bounds ≥ 48 dp; the light and dark captures are
   equal within tolerance (theme invariance); a pixel 1 px outside each shape equals the
   backdrop (no shadow halo); a pixel 1 px inside the left edge is no brighter than the fill +
   0.06 (no outline ring); the fill over white is ≈ `rgb(84)` ± 8 in `BLUR` or ≈ `rgb(67)` ± 8 in
   `TINT`; an icon pixel is white.
2. Replace `feature/viewer/ViewerActionDockInstrumentedTest.kt` with
   `feature/viewer/ViewerChromeInstrumentedTest.kt`: in the viewer, the filmstrip capture
   between two thumbnails equals the black backdrop (no panel); clicks still reach Add to album
   and Information; the bottom buttons are 52 dp.
3. Update for the new sizes and composables, keeping their behavior assertions:
   `feature/timeline/FloatingControlsInstrumentedTest.kt`,
   `app/navigation/SelectionDockInstrumentedTest.kt`,
   `app/navigation/TimelineSearchInstrumentedTest.kt`,
   `app/designsystem/MomentoGlassInstrumentedTest.kt` (the outline assertions now apply only to
   panel glass), and `feature/map/MapLocationInstrumentedTest.kt` (find Locate me by content
   description instead of text).
4. t50u: `feature/media/MediaComponentsInstrumentedTest.kt` (new, mirrors `MediaComponents.kt`).
   Render `SelectableMediaThumbnail` at 120 × 120 dp over a green box, with a fake
   `AuthenticatedMediaRepository` that returns a solid red bitmap (reuse the fake loader of
   `MomentoAsyncImageInstrumentedTest`). Assert that the four corner pixels are red, not
   green, for `selected = false`. For `selected = true`, assert that the pixel at the inset
   frame's corner (6% inset) is the border color, which proves that the selected frame is also
   square. If the loader cannot be faked in this test, test a solid-color `Box` passed through
   the same extracted `Modifier.mediaTileFrame(selected)` that `SelectableMediaThumbnail` uses.
5. Keep `PlaybackSeekBarInstrumentedTest` and `MomentoAsyncImageInstrumentedTest` passing.

### 8.3 iOS (`./build_ios.sh verify` on macOS; on Linux report it as not run)

1. Swift Testing, `tests/ios/Feature/Viewer/MediaViewerTests.swift`: the thumbnail size helper
   for compact/regular and selected; the title/subtitle composition (place, no place, unknown
   date).
2. Swift Testing, `tests/ios/Core/Interface/FloatingGlassTests.swift` (new, mirrors
   `FloatingGlassButtonStyle.swift`): `FloatingGlassSize` heights 44/48/36 and hit areas ≥ 44.
3. The existing UI scenario (`tests/ios/UI/App/LaunchTests.swift`) finds every identifier in §6,
   checks that `viewerShare` and `viewerTrash` are 48 pt tall, and checks that the Library
   (hamburger) button is 48 pt tall.

---

## 9. Out of scope (t48u, updated for t49u)

- New viewer features: favorites, editing, web share/trash/album actions in the viewer, a web
  more menu, a custom web video player, and the iOS live-photo or text-recognition badges in
  the reference.
- The details/information panel content and layout, the mobile-web default of an open details
  panel, and the auto-hide timings.
- Media loading, caching, scheduling, and backend/API/schema changes.
- Android version bumps, releases, commits, and publishing are the caller's decision.
- Non-floating app chrome: see §10.2 for the exact list. (t49u removes "selection docks" and
  "map controls" from the t48u out-of-scope list. They are now in scope.)

---

## 10. t49u — one floating glass style app-wide

### 10.1 Definition

A control is **floating** when it has its own glass surface and is drawn over scrolling
content, media, or a map, instead of being laid out in an app bar, list, form, sheet, or dialog.
Every floating control uses `floating-glass` (§3.1), one named size (§3.3), white content, no
outline, and no shadow. A single action is a circle (icon) or a capsule (text). Two or more
adjacent actions form one capsule group, not separate glass pieces inside a glass bar.

### 10.2 What is excluded (stays as it is)

| Excluded | Web | Android | iOS | Reason |
|---|---|---|---|---|
| Page app bars and their in-bar buttons | `PageTitleBar`/`PageHeader` (sticky `glass-header` band) and everything in `actions`: `MediaSelectButton` (`variant="glass"`), the group-by `tinted` button, `SearchField`, the FaceGroupDetail "Select"/"All faces", the Places back link | `MomentoGlassBar` gradient band and its title, subtitle, title action (`timeline-date-control`) | native navigation title | regular app bar. The web `glass` Button variant stays for these in-bar uses |
| Section headers | `DateHeader` (sticky `glass-header`) | timeline date headers | – | sticky headers, not controls |
| Navigation drawer and sidebar | `Sidebar` (desktop and the mobile drawer panel) | `ModalDrawerSheet` THICK glass and its items | `NavigationDrawer` | panels; stay themed (`momentoGlassPanelColors`) |
| Dialogs, sheets, menus, popovers | `Dialog`, `ConfirmationDialog`, `AddToAlbumModal`, group-by menu | `MomentoDialogs`, `DayPickerDialog` and the other period pickers, the add-to-album sheet including its "Create new album" chip, `MomentoDropdownMenu` | `.sheet`, `Menu`, `.confirmationDialog`, sheet toolbars (map "Done", album editor) | panels with themed content |
| Content buttons | empty/error state Retry, settings, admin forms, password change, Deduplicate Start/Clean | settings rows, admin, `TextButton` "Load more", map error banner Retry | `MediaGrid` Retry `.glass`, `AdminView`/`AdminComponents` `.glass`, duplicates Start/Clean `.glass`, `ProminentGlassButtonStyle` | in-content controls |
| Selection marks and tile badges | `SelectionMark`, `CollectionCard` select toggle, `MediaTile` duration/type/date badges (`scrim-media`) | `MomentoSelectionMark`, face-card select `IconButton`, duration badge (`momentoMediaScrim`) | `SelectionMark`, `MediaGrid` duration label | content markers, not glass buttons; they keep the media scrim |
| Face rejection editors | FaceGroupDetail sticky panel (face-crop chooser) | `FacesScreen` face-group detail `bottomContent` (opaque surface) | – | content panels with images and form state |
| Timeline scrubber | `TimelineScrubber` thumb and its `bg-primary` date bubble | – | – | part of the scroll control |
| System map controls | Leaflet attribution and popups | osmdroid (zoom buttons already hidden) | `MapCompass`, `MapScaleView` | system or library chrome we do not own |
| Login card | – | auth `MomentoGlassSurface` THICK card | – | panel |

### 10.3 Web

**Shared component.** New file `src/frontend/components/ui/FloatingGlass.tsx`:

```ts
export type FloatingSize = 'regular' | 'large' | 'compact'
export const FLOATING_SIZE_PX: Record<FloatingSize, { box: number; hit: number; icon: number }> = {
  regular: { box: 44, hit: 44, icon: 22 },
  large: { box: 48, hit: 48, icon: 24 },
  compact: { box: 36, hit: 44, icon: 18 },
}
```

| Export | Purpose |
|---|---|
| `FloatingButton` (`forwardRef`, button props + `size: FloatingSize`, `icon?: ReactNode`) | Circle when it has only an icon (then `aria-label` is required by the type), capsule with `floating-text-padding-x` when it has text. Emits `data-floating-size`. `compact` adds an invisible `before:` hit area to 44 |
| `FloatingGroup` (`size`, `aria-label`, `role` defaults to `toolbar`) | Capsule container with `floating-group-padding-x`. Children are `FloatingGroupItem`s. Roving tab-index with arrow keys |
| `FloatingGroupItem` (`icon`, `label`, `showLabel: 'always' \| 'sm' \| 'never'`, `selected?`, `disabled?`) | Slot button without its own glass; hover/pressed/selected overlays from §3.1. `showLabel="sm"` reproduces the current `SelectionBar` behavior (icon only below `sm`) |
| `FloatingSurface` (`shape: 'circle' \| 'capsule'`, `size`, `as`) | Non-button glass (the viewer title pill) |
| `FloatingStatus` | Non-interactive capsule with `role="status"` and `aria-live="polite"`, `floating-label` text, optional spinner |

**CSS** in `index.css` `@layer components`, next to `.glass-chrome` (replaces the t48u
`.viewer-glass`):

```css
.floating-glass {
  background-color: hsl(var(--floating-glass-solid));
  color: hsl(var(--floating-foreground));
  box-shadow: inset 0 0.5px 0 hsl(0 0% 100% / var(--floating-glass-highlight-alpha));
}
@supports ((backdrop-filter: blur(1px)) or (-webkit-backdrop-filter: blur(1px))) {
  .floating-glass {
    background-color: hsl(var(--floating-glass-fill) / var(--floating-glass-fill-alpha));
    -webkit-backdrop-filter: blur(var(--glass-blur)) saturate(var(--glass-saturate));
    backdrop-filter: blur(var(--glass-blur)) saturate(var(--glass-saturate));
  }
}
```

`:root` adds `--floating-glass-fill: 0 0% 16%`, `--floating-glass-fill-alpha: 0.8`,
`--floating-glass-solid: 0 0% 13%`, `--floating-glass-highlight-alpha: 0.16`,
`--floating-foreground: 0 0% 100%`, `--floating-secondary-foreground-alpha: 0.85`,
`--floating-hover-alpha: 0.08`, `--floating-pressed-alpha: 0.14`,
`--floating-selected-alpha: 0.22`. Add `.floating-glass` to the existing
`prefers-reduced-transparency` and `prefers-contrast: more` blocks (solid fill, no backdrop
filter; contrast adds `0 0 0 1px hsl(0 0% 100% / 0.35)`), and to the `forced-colors` block
(`border: 1px solid CanvasText`, no shadow). Never combine `.floating-glass` with
`shadow-float`. Focus: `focus-visible:ring-2 ring-[hsl(var(--floating-foreground))]
ring-offset-2 ring-offset-[hsl(var(--floating-glass-solid))]`.

Leaflet zoom control (desktop only; mobile already hides it): style `.leaflet-control-zoom`
and its `a` children in the "Leaflet Customization" block as a vertical `floating-regular` group:
44 × 44 slots, `floating-glass`, `radius-full`, no border (`border: 0`), white `+`/`−`,
`floating-hover`/`floating-pressed` overlays, and the disabled class at the disabled alpha.

**Usages that must migrate (from a search of `src/frontend` at `270275f`):**

| File | Identifier | Current | Target |
|---|---|---|---|
| `components/layout/Header.tsx` | `Header` hamburger ("Open navigation", `Menu` icon) | `Button variant="glass" size="icon"` + `shadow-float`, `absolute left-4 top-4 z-chrome md:hidden` | `FloatingButton size="regular"`; position `left: max(16px, env(safe-area-inset-left) + 16px)`, `top: max(16px, env(safe-area-inset-top))`; `z-chrome` |
| `components/ui/SelectionBar.tsx` | `SelectionBar` | `GlassSurface material="chrome"` + `shadow-float`, `rounded-full sm:rounded-lg`, actions `plain`/`destructive` Buttons, Done `filled` icon | `FloatingGroup size="large" aria-label="Media selection"`; count in `floating-count`; actions → `FloatingGroupItem showLabel="sm"` (destructive is white); Clear → text item; Done → icon item `X` "Finish selecting media"; capsule at every width; keep `fixed bottom-[max(16px,env(safe-area-inset-bottom))]`, `z-dock`, `max-w-[720px]`, `animate-dock-in` |
| `pages/Timeline.tsx`, `components/albums/AlbumView.tsx`, `pages/Trash.tsx`, `pages/Deduplicate.tsx`, `pages/faces/FaceGroupList.tsx` | `<SelectionBar …>` callers | – | no prop changes; verify the `leadingContent` in FaceGroupList renders white on glass |
| `components/map/MapView.tsx` | "Locate me" button | `rounded bg-card p-2` text button at `absolute bottom-5 left-3 z-[1000]` | `FloatingButton size="large" aria-label="Locate me"` with `LocateFixed`; position `floating-edge-inset` from the left and `max(16px, env(safe-area-inset-bottom))` from the bottom; replace `z-[1000]` with a new Tailwind `zIndex` key `map-chrome: '1000'` (above Leaflet panes and controls) |
| `components/map/MapView.tsx` | "Location access is turned off." | `<p role="status" className="bg-card p-1">` | `FloatingStatus`, 8 px above the Locate button |
| `components/map/MapView.tsx` | "Loading map data..." | `GlassSurface material="chrome"` + `shadow-float` pill | `FloatingStatus` with spinner |
| `components/map/MapView.tsx` / `styles/index.css` | Leaflet `ZoomControl` (desktop) | Leaflet default white buttons | CSS restyle above |
| `components/timeline/TimelineView.tsx` | `TimelineActivityIndicators` "Updating timeline" | `GlassSurface material="chrome"` + `shadow-float` pill | `FloatingStatus` with spinner |
| `components/albums/AlbumList.tsx` | album card `trailingAction` "Delete {name}" | 32 px `scrim-media` circle, `hover:bg-destructive` | `FloatingButton size="compact"` with `X` (white; hover is `floating-hover`, not red); the `CollectionCard` hover-reveal wrapper is unchanged |
| `components/viewer/Lightbox.tsx` | `LightboxNavigation` previous/next, close, info, title | §5.1 | §5.1 |

`Button.tsx` keeps its existing variants (`glass` is still used by the in-bar controls in
§10.2). After the migration, `shadow-float` remains only on panels (Dialog, Sidebar drawer,
group-by menu, FaceGroupDetail panel) and on the scrubber bubble.

### 10.4 Android

**Shared component.** New file `app/designsystem/MomentoFloatingGlass.kt`. Tokens in
`MomentoTokens.kt`.

```kotlin
enum class MomentoFloatingSize(val height: Dp, val touch: Dp, val icon: Dp) {
    REGULAR(48.dp, 48.dp, 22.dp),
    LARGE(52.dp, 52.dp, 24.dp),
    COMPACT(40.dp, 48.dp, 20.dp),
}

data class FloatingGlassColors(
    val solid: Color,          // #212121
    val glass: Color,          // #292929 @0.80
    val tint: Color,           // #292929 @0.88
    val content: Color,        // White
    val secondaryContent: Color, // White @0.85
    val pressed: Color,        // White @0.14
    val selected: Color,       // White @0.22
    val highlight: Color,      // White @0.16
)
val momentoFloatingGlassColors: FloatingGlassColors
```

| Composable | Purpose |
|---|---|
| `MomentoFloatingGlassSurface(shape, size, modifier, content)` | The one floating material: `momentoFloatingGlassColors`, the `BLUR`/`TINT`/`SOLID` selection of `momentoSurfaceMode`, `drawGlassHighlight`, no `BorderStroke`, `shadowElevation = 0.dp`, `LocalMomentoBackdrop.current` as the backdrop. Provides floating content colors (`LocalContentColor` white, and a glass color scheme with white `onSurface`) to its content |
| `MomentoFloatingIconButton(size, icon, contentDescription, enabled, onClick, modifier)` | Circle. `COMPACT` pads its touch area to 48 dp with `minimumInteractiveComponentSize` |
| `MomentoFloatingTextButton(size, label, icon?, enabled, onClick, modifier)` | Capsule with `floating-text-padding-x` and `momentoFloatingLabel` |
| `MomentoFloatingGroup(size, modifier, content: RowScope.() -> Unit)` | Capsule with `floating-group-padding-x` |
| `MomentoFloatingGroupIconSlot(icon, contentDescription, enabled, selected, onClick)` / `MomentoFloatingGroupTextSlot(label, …, role)` | Slots without their own surface; pressed/selected overlays; `selected` uses `floating-selected` in a `CircleShape` |
| `MomentoFloatingStatus(text, modifier)` | Non-interactive capsule with `LiveRegionMode.Polite` |

Design-system changes in the same change:
- `MomentoTheme.kt`: rename `momentoFloatingControlColors(darkTheme)` /
  `momentoFloatingControlColors()` to `momentoGlassPanelColors(darkTheme)` /
  `momentoGlassPanelColors()`, rename `FloatingControlColors` to `GlassPanelColors`, and update
  every panel caller explicitly: `MomentoDialogs.kt` (3), `MomentoApplication.kt` (drawer),
  `TimelinePeriodPicker.kt` (dialog fill), `MomentoChrome.kt` (`MomentoPageHeader` subtitle and
  title-action icon), `MomentoGlass.kt` (`MomentoGlassSurface`, `MomentoHeaderBackdrop`).
  Delete `MomentoFloatingButton` and `momentoFloatingControlHeight` (56 dp).
- `MomentoGlass.kt`: `ProvideMomentoGlassContent(colors, content)` takes its content colors as an
  explicit argument, so panel glass and floating glass provide different colors.
  `MomentoGlassSurface` stays for panels only (THICK). `MomentoBottomScrim` is deleted (its two
  users, the viewer and `MomentoPageScaffold`, drop it; the floating glass carries its own
  contrast).
- `MomentoChrome.kt`: delete `MomentoFloatingDock`, `MomentoFloatingSurface`, and the floating
  path of `MomentoActionChip`. `MomentoActionChip` stays only for its in-sheet use (the
  add-to-album "Create new album", which is excluded in §10.2), so it keeps only the nested
  rendering and `momentoActionChipContainerColor`.
- `MomentoSelectionDock.kt`: `MomentoSelectionDock` becomes a `MomentoFloatingGroup(LARGE)`:
  count in `floating-count`, then one `MomentoFloatingGroupTextSlot` (icon + label) per action,
  then a Close icon slot "Clear selection". `MomentoSelectionActionButton` uses white for
  destructive actions. Keep the horizontal scroll inside the capsule. `PublishSelectionDock`,
  `LocalSelectionDock`, and `momentoSelectionCountLabel` are unchanged.

**Usages that must migrate (from a search of `src/android/app/src/main/java/io/github/yzard/momento` at `270275f`):**

| File | Identifier / tag | Current | Target |
|---|---|---|---|
| `app/navigation/ShellOverlay.kt` | menu `timeline-menu-button` "Open navigation menu" | `MomentoFloatingButton` 56 dp, `padding(12.dp)` | `MomentoFloatingIconButton(LARGE, Icons.Outlined.Menu)`; `floating-edge-inset` 16 dp, `floating-bottom-inset` 8 dp inside `safeDrawing` + `imePadding` |
| `app/navigation/ShellOverlay.kt` | search `timeline-search-button` (Open search / Search / Clear search) | `MomentoFloatingButton` 56 dp | `MomentoFloatingIconButton(LARGE)` |
| `app/navigation/ShellOverlay.kt` | `timeline-search-bar` (BasicTextField) | `MomentoFloatingSurface`, `start/end = 80.dp` | `MomentoFloatingGlassSurface(CircleShape, LARGE)`, `floating-field-padding-x`; text/cursor `content`, placeholder `secondaryContent`; side padding = 16 + 52 + 8 = 76 dp, computed from the tokens |
| `app/navigation/ShellOverlay.kt` | `TimelinePeriodDock` `timeline-period-dock` | `MomentoFloatingDock`, 48 dp slots, `colors.selected` | `MomentoFloatingGroup(LARGE)` with four `MomentoFloatingGroupTextSlot(role = RadioButton, selected)`; keep `selectableGroup()` |
| `app/navigation/ShellOverlay.kt` | `shell-selection-actions` row | `padding(start = 80.dp, end = 12.dp, bottom = 12.dp)` | `start` = 16 + 52 + 8 = 76 dp, `end` = 16 dp, `bottom` = 8 dp |
| `app/designsystem/MomentoSelectionDock.kt` | `MomentoSelectionDock`, `MomentoSelectionActionButton` | `MomentoFloatingDock` + `TextButton`s, red destructive | above |
| `feature/timeline/TimelineScreen.kt` | `MomentoSelectionDock` (Add to album, Move to Trash) | – | no call change |
| `feature/timeline/TimelineScreen.kt` | `TimelineSelectionControl` `timeline-selection-control` (Select/Done) | `MomentoFloatingDock` + `TextButton` | `MomentoFloatingTextButton(REGULAR)` |
| `feature/trash/TrashScreen.kt` | Empty Trash FAB "Empty Trash" | `MomentoFloatingButton` 56 dp, `padding(12.dp)` | `MomentoFloatingIconButton(LARGE, Icons.Outlined.DeleteForever)`, white; `floating-edge-inset`/`floating-bottom-inset` |
| `feature/trash/TrashScreen.kt` | `TrashSelectionControl` (Select / Select all / Clear all / Done (n)) | `MomentoFloatingSurface` + `TextButton`s | one control → `MomentoFloatingTextButton(REGULAR)`; two → `MomentoFloatingGroup(REGULAR)` with text slots |
| `feature/trash/TrashScreen.kt` | `MomentoSelectionDock` (Restore, Delete forever) | – | no call change |
| `feature/deduplicate/DeduplicateScreen.kt` | `MomentoSelectionDock` (Move to Trash) | – | no call change |
| `feature/faces/FaceSelectionPanel.kt` | `FaceSelectionPanel` → `MomentoSelectionDock` | – | no call change |
| `feature/albums/AlbumsScreen.kt` | header "Create album" | `MomentoActionChip` (floating path) | `MomentoFloatingTextButton(REGULAR, "Create album", Icons.Default.Add)` |
| `feature/albums/AlbumsScreen.kt` | `AlbumPrimaryActionDock` (Select, Edit, Delete) | `MomentoFloatingDock` + `TextButton`s, red Delete | `MomentoFloatingGroup(LARGE)` with text slots, white Delete |
| `feature/albums/AlbumsScreen.kt` | `AlbumSelectionActionDock` (count, remove, earlier, later, done) | `MomentoFloatingDock` + `IconButton`s | `MomentoFloatingGroup(LARGE)` with the count and icon slots |
| `feature/albums/AlbumsScreen.kt` | `AlbumTile` "Delete {name}" | 40 dp `IconButton` with `momentoMediaScrim` circle | `MomentoFloatingIconButton(COMPACT, Icons.Outlined.Delete)` |
| `feature/map/CurrentLocation.kt` | `CurrentLocation` "Locate me" | `TextButton { Text("Locate me") }` (no surface) | `MomentoFloatingIconButton(LARGE, Icons.Outlined.MyLocation, "Locate me")` |
| `feature/map/CurrentLocation.kt` | "Location access is turned off." | plain `Text` | `MomentoFloatingStatus` |
| `feature/map/NativeMapScreen.kt` | locate column | `padding(end = 12.dp, bottom = contentPadding…)`, `spacedBy(8.dp)` | `end` = `floating-edge-inset` 16 dp; keep `LocalMomentoBackdrop provides mapBackdrop` for blur |
| `app/designsystem/MomentoPageScaffold.kt` | detail back (`onBack`, `Icons.AutoMirrored.Filled.ArrowBack`) | bare `IconButton` in `MomentoGlassBar` | `MomentoFloatingIconButton(REGULAR)`. This is the floating back button of detail pages (albums, places, faces); it sits in the transparent gradient band next to floating trailing controls. `MomentoDetailPageHeader` in `MomentoChrome.kt` changes in the same way |
| `feature/viewer/ViewerScreen.kt` / `ViewerChrome.kt` | viewer controls | §5.2 | §5.2 |

### 10.5 iOS

**Shared component.** `Core/Interface/FloatingGlassButtonStyle.swift` becomes the single
floating-glass file (rename it to `FloatingGlass.swift` and move its mirrored test with it):

```swift
enum FloatingGlassSize { case regular, large, compact }   // 44 / 48 / 36 (hit 44)

enum FloatingGlass {
    static func height(_ size: FloatingGlassSize) -> CGFloat
    static func hitSize(_ size: FloatingGlassSize) -> CGFloat
    static let groupPadding: CGFloat = 4
    static let textPadding: CGFloat = 16
    static let fieldPadding: CGFloat = 18
    static let edgeInset: CGFloat = 16
    static let controlGap: CGFloat = 8
    static let secondaryForeground = Color.white.opacity(0.85)
    static let selected = Color.white.opacity(0.22)
}

struct FloatingGlassButtonStyle: ButtonStyle { let size: FloatingGlassSize }
extension View {
    func floatingGlassGroup(size: FloatingGlassSize) -> some View   // capsule group
    func floatingGlassField() -> some View                          // capsule TextField
    func floatingGlassStatus() -> some View                         // non-interactive capsule
}
```

Every one of these applies, in this order: `.environment(\.colorScheme, .dark)`,
`.foregroundStyle(.white)`, the size frame, `.contentShape`, and
`.glassEffect(.regular.interactive(), in: .capsule)` (`.regular` for status). The environment is
set **on the control only**, so the menus, sheets, and dialogs it presents use the app scheme.
`FloatingGlassControl.height` is deleted; callers use `FloatingGlass.height(.regular)`.

Fallback: if the simulator shows that the dark-scheme `.regular` glass over a white page is
lighter than the `rgb(84)` composite ± 10, add `.tint(Color(white: 0.16).opacity(0.8))` to the
glass in this one file. Do not tint at call sites.

**Usages that must migrate (from a search of `src/ios` at `270275f`):**

| File | Identifier | Current | Target |
|---|---|---|---|
| `App/MainShell.swift` | Library (hamburger, `line.3.horizontal`) for non-timeline pages | `FloatingGlassButtonStyle()`, `.padding(12)` | `FloatingGlassButtonStyle(size: .large)`; `FloatingGlass.edgeInset`; keep `GlassEffectContainer(spacing: FloatingGlass.controlGap)` |
| `App/MainShell.swift` | `TrailingSelectionActions` host | – | unchanged host; content below |
| `Feature/Library/CollectionsView.swift` | `selectionBar` (count, Merge/Reject, Restore/Delete, Trash, Done) | `.font(.caption)…frame(height: 44).glassEffect(in: .capsule)`; role `.destructive` turns red | `.floatingGlassGroup(size: .large)`, `floating-count` / `floating-label`; destructive buttons keep their `role` for semantics and use `.foregroundStyle(.white)` |
| `Feature/Library/CollectionsView.swift` | album card overlay "Delete {name}" | `.buttonStyle(.glass)`, `padding(8)` | `FloatingGlassButtonStyle(size: .compact)` |
| `Feature/Library/CollectionsView.swift` | `toolbarContent` (New album, Empty Trash, Select/Done, Select all/Clear all) | native toolbar items (system glass, adapts to light) | each item `.buttonStyle(FloatingGlassButtonStyle(size: .regular))` inside a `ToolbarItem` with `.sharedBackgroundVisibility(.hidden)`, the same pattern as `TimelineView` |
| `Feature/Library/TimelineView.swift` | toolbar `timelineDate`, `timelineSelection` | `FloatingGlassButtonStyle()` | `FloatingGlassButtonStyle(size: .regular)` |
| `Feature/Library/TimelineView.swift` | bottom Library button | `FloatingGlassButtonStyle()` | `(size: .large)` |
| `Feature/Library/TimelineView.swift` | selection capsule (All, count, Add to album, Trash) | `.font(.caption)…frame(height: 44).glassEffect(in: .capsule)` | `.floatingGlassGroup(size: .large)`; Trash white |
| `Feature/Library/TimelineView.swift` | `timelineSearch` TextField | `.frame(height: FloatingGlassControl.height).glassEffect(in: .capsule)` | `.floatingGlassField()` at `.large` |
| `Feature/Library/TimelineView.swift` | period capsule (day/week/month/year) | `.glassEffect(in: .capsule)`, selected `Color.primary.opacity(0.14)` | `.floatingGlassGroup(size: .large)`, selected `FloatingGlass.selected` |
| `Feature/Library/TimelineView.swift` | Search / Clear search button | `FloatingGlassButtonStyle()` | `(size: .large)` |
| `Feature/Library/TimelineView.swift` | bottom bar padding | `.padding(6)` | `FloatingGlass.edgeInset` horizontal, 8 bottom |
| `Feature/Library/CollectionDetail.swift` | toolbar Done (close) and album `ellipsis` menu | native toolbar items | `FloatingGlassButtonStyle(size: .regular)` with `.sharedBackgroundVisibility(.hidden)`. This is the floating close button of detail pages |
| `Feature/Library/CollectionDetail.swift` | album selection bar (Remove, Earlier, Later, Set cover) | `.buttonStyle(.glass)` buttons **inside** a `.glassEffect(in: .capsule)` (glass on glass) | one `.floatingGlassGroup(size: .large)` with plain icon slots |
| `Feature/Map/LibraryMapView.swift` | "Locate me" | `Button("Locate me").buttonStyle(.glass)` (text) | `Button("Locate me", systemImage: "location").labelStyle(.iconOnly).buttonStyle(FloatingGlassButtonStyle(size: .large))`, `FloatingGlass.edgeInset` |
| `Feature/Map/LibraryMapView.swift` | `.mapControls { … MapUserLocationButton() }` | a second, system locate button | remove `MapUserLocationButton()`, so there is one locate control with the app's "moved" logic. Keep `MapCompass` and `MapScaleView` (system controls, §10.2) |
| `Feature/Map/LibraryMapView.swift` | "Location access is turned off." | `Text(...).font(.caption)` | `.floatingGlassStatus()` |
| `Feature/Viewer/MediaViewer.swift`, `VideoPlaybackView.swift` | viewer controls | §5.3 | §5.3 |

### 10.6 Safe area and placement

- Every floating control is inset from the **safe area**, never from the window edge: web
  `env(safe-area-inset-*)` with the `max(16px, …)` form; Android `WindowInsets.safeDrawing`
  (and `imePadding` for the bottom shell); iOS the default safe area (`safeAreaBar`, overlays
  without `ignoresSafeArea`).
- Bottom controls sit `floating-bottom-inset` above the gesture bar or home indicator. Top
  controls sit `floating-top-inset` below the status bar or notch. Landscape side insets add to
  `floating-edge-inset`.
- The bottom row is: hamburger at the start, the center control (period group, search field,
  or selection bar) between, and search or an action at the end, with `floating-control-gap`
  between them. Content padding (`reserveBottomControls`, `pb-20`, the iOS 68 pt inset) must
  stay ≥ `floating-large` + `floating-bottom-inset` + 8. Today it is 68 pt / 80 px, which is
  enough. Android computes the value from the tokens instead of the 56 dp constant.

### 10.7 Elevation, z-order, and scrims

- **No shadow and no elevation** on any floating control (`floating-glass-shadow`). Over light
  pages the dark fill separates the control from the page (≈ 7.6:1). Over dark media the white
  icon carries the 3:1 non-text contrast (≈ 16:1 against the fill), as in the reference. A
  shadow over a black canvas only adds a halo, and a shadow over light pages would be the only
  difference between the two backdrops.
- Z-order does not change. Web: `z-chrome` (20) hamburger and status pills, `z-dock` (30)
  selection bar, `z-viewer-chrome` (2010) viewer, the new `z-map-chrome` (1000) map overlays;
  drawer, dialogs, and popovers stay above them. Android: `ShellOverlay` draws above page
  content; the drawer scrim, sheets, and dialogs draw above `ShellOverlay`. iOS: `safeAreaBar`
  and `overlay` above the content; `navigationOpen` scrim and drawer above them.
- **Scrims:** floating controls do not need scrims. Remove `MomentoBottomScrim` (viewer and
  `MomentoPageScaffold`) and the viewer header band. Keep the drawer scrim (iOS
  `Color.black.opacity(0.3)`, Android `ModalNavigationDrawer`, web `Layout` overlay) and the
  media scrims on tile badges (§10.2).

### 10.8 Accessibility

- Contrast (§3.1): white content ≥ 7.5:1 and secondary content ≥ 6:1 over the worst-case white
  backdrop; ≥ 15:1 over black. Over the timeline (bright or dark photos) and over light maps,
  the result is between these two cases. Disabled content (0.40) is exempt from WCAG contrast,
  but it must still be different from enabled content in the screenshots.
- Destructive actions are white (§3.1). Their meaning comes from the icon, the label (visible
  or `aria-label`/`contentDescription`/`accessibilityLabel`), and the confirmation dialog.
- Targets: `regular` and `large` meet 44 pt/px and 48 dp; `compact` has an enlarged hit area
  (44 / 48).
- Focus: web uses the `floating-focus-ring` (white ring, dark offset), which is visible on light
  and dark backdrops. Android and iOS use the system focus indication.
- Semantics: icon-only buttons need a label (the web type requires it). Groups expose
  `role="toolbar"` (web) or a merged container (Android `Modifier.semantics { isTraversalGroup
  = true }`); the period group keeps radio semantics. Status capsules are polite live regions.
- Reduced transparency, increased contrast, and forced colors use the solid fill and the
  contrast edge (web), `SOLID` (Android), and the native behavior (iOS).
- All labels, test tags, and identifiers in §6 stay the same.

---

## 11. t50u / AL-12 — square media tiles on mobile

### 11.1 Cause

The rounding came from commit **`5ad39f5`** "Restyle web and mobile clients with Apple-like
glass chrome" (2026-11-30):

- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoTokens.kt`
  added `val momentoTileRadius = 6.dp` (line 16 at `270275f`).
- `src/android/app/src/main/java/io/github/yzard/momento/feature/media/MediaComponents.kt`
  changed `SelectableMediaThumbnail` (lines 133–149 at `270275f`): it added
  `val tileShape = RoundedCornerShape(momentoTileRadius)`, `.clip(tileShape)` on the tile, and,
  for a selected tile, `.clip(tileShape).border(2.dp, onBackground, tileShape)` on the 0.94
  scaled inner image. Before that commit the tile had no clip (square), and selection was a
  black 0.38 overlay.
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoThemeTest.kt:129` asserts
  `assertEquals(6.dp, momentoTileRadius)`.
- `src/ios/Core/Interface/InterfaceMetrics.swift` added `radiusTile = 6`, but **no iOS code uses
  it**. The iOS `MediaGrid` stayed square (`.clipped()`).
- The same commit changed the grid gap from 1 to 2 (`momentoGridGap = 2.dp`,
  `InterfaceMetrics.gridGap = 2`). The user did not report the gap, so it stays 2. This is an
  open question for the user, not part of this fix.

Current radius: Android **6 dp** on every grid tile that uses `SelectableMediaThumbnail`; iOS
**0** in `MediaGrid` and **14 pt** (`radiusMedium`) on Trash tiles (§11.2).

### 11.2 Every media grid

| Grid | Android | iOS | Change |
|---|---|---|---|
| Timeline (also search results, which are the timeline with a query) | `TimelineScreen.kt` `LazyVerticalGrid` → `SelectableMediaThumbnail` (6 dp) | `TimelineView` → `MediaGrid` (square) | Android → 0 through `SelectableMediaThumbnail`; iOS none |
| Album detail | `AlbumsScreen.kt` → `MomentoCollectionDetail` → `MediaGrid` → `SelectableMediaThumbnail` (6 dp) | `CollectionDetail` → `MediaGrid` (square) | Android → 0 (shared); iOS none |
| Place detail | `PlacesScreen.kt` → `MomentoCollectionDetail` (6 dp) | `CollectionDetail` → `MediaGrid` | Android → 0 (shared); iOS none |
| Face-group detail | `FacesScreen.kt` → `MomentoCollectionDetail` (6 dp) | `CollectionDetail` → `MediaGrid` | Android → 0 (shared); iOS none |
| Trash | `TrashScreen.kt` `LazyVerticalGrid` → `SelectableMediaThumbnail` (6 dp) | `CollectionsView.trashContent` → `CollectionCover` (**14 pt**, rounded since before `5ad39f5`: it was 12) | Android → 0 (shared). iOS → 0: give `CollectionCover` a `cornerRadius: CGFloat` argument, update every caller explicitly (albums, places, faces, duplicates pass `InterfaceMetrics.radiusMedium`), and pass `0` from `trashContent`. Trash is a media grid, so the user's "all media grids" rule applies even though it was not part of the `5ad39f5` regression |
| Map media | none: a cluster tap opens the viewer directly (`currentShowMedia`) | map cluster sheet → `MediaGrid` (square) | none |
| Duplicates | `DeduplicateScreen.kt` `DeduplicateMediaCard`: M3 `Card` (`shapes.medium` 14 dp) with the image and filename/size text | `DuplicateMediaCard` → `CollectionCover` (14 pt) with text below | **none**. These are comparison cards with metadata, not media tiles, and they were rounded before `5ad39f5`. They follow the card rule, like album/place/person cards |
| Album, place, person lists | `MomentoCollectionCard` (14 dp) | `CollectionCover` (14 pt) | none: collection cards, not media tiles (§6) |
| Face-rejection crop row | `FacesScreen.kt` `LazyRow` of 64 dp face crops | `CollectionDetail` 72 pt face crops | none: face crops, not a media grid |
| Viewer filmstrip | `ViewerFilmstrip` | `viewerFilmstrip` | none: t48u keeps radius 3/4, not a grid |
| Timeline period pickers | `TimelinePeriodPicker.kt` grids | – | none: date grids, no media |

So on Android one shared composable fixes every media grid. On iOS only Trash changes.

### 11.3 Web

Web tiles are rounded today: `MediaTile.tsx` uses `rounded-tile` (`--radius-tile: 6px`) in
both tile variants (lines 276 and 329). Before `5ad39f5`, `PhotoGrid.tsx` used `rounded-lg`,
so web tiles were rounded before the restyle too. Web was **not** a regression, and the user
asked about the mobile clients. **Decision: web keeps the 6 px radius.** Web is not changed.
`--radius-tile` stays and is used only by web. If the user later wants parity, the web change
is one value (`--radius-tile: 0`), plus the `ThumbnailStrip` and `FaceGroupList` uses of
`rounded-tile`, which would then need their own token.

### 11.4 Changes

Android:
- `MediaComponents.kt` `SelectableMediaThumbnail`: remove `tileShape` and both `.clip(tileShape)`
  calls. The selected inner image keeps `graphicsLayer { scaleX = 0.94f; scaleY = 0.94f }` and
  the 2 dp `onBackground` border, with `RectangleShape`. Extract this as
  `internal fun Modifier.mediaTileFrame(selected: Boolean, borderColor: Color): Modifier` so the
  test in §8.2 can use it. The video badge, the selection mark, `stateDescription`, and
  `MediaThumbnail` inputs are unchanged.
- `MomentoTokens.kt`: delete `momentoTileRadius`. Leaving an unused 6 dp token would invite
  reintroducing the bug. Update `MomentoThemeTest.kt` (§8.2).
- The t48u filmstrip thumbnail radius (3/4 dp) is a viewer token (`viewer-thumb-*`), not
  `momentoTileRadius`. Do not use a tile token for it.

iOS:
- `CollectionCards.swift` `CollectionCover`: add the `cornerRadius` argument (§11.2), and update
  all five callers in `CollectionsView.swift` and `DuplicateMediaCard`.
- `InterfaceMetrics.swift`: delete the unused `radiusTile`.

Rule for t49u: the floating-glass work must not add a clip, a radius, or a glass surface to a
media tile. Tile overlays (selection mark, duration badge) stay inside the square tile with
their existing scrims.

### 11.5 Out of scope for t50u

- The grid gap (2 dp/pt; was 1 before `5ad39f5`). See the open question in §11.1.
- Tile contents, the selected-state design, badges, column counts, and loading.
- Web tiles (§11.3).

---

## 12. Open questions for the user

1. The grid gap became 2 dp/pt in `5ad39f5` (it was 1). Should the gap also go back to 1, or
   only the corners? This design changes only the corners.
2. Should web tiles also be square for parity (§11.3)? This design keeps 6 px.
