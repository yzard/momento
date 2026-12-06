# Apple-style timeline date header and consistent icon pinwheel (t58u)

- Date: 2026-12-03
- Base revision: requested `adef50c`. The checkout HEAD at design time is `8114e9f` (`e2c8139`
  SQLite writer CPU, `8114e9f` pin-project-lite). Neither commit touches the frontend, branding, or
  launcher resources, so this design applies to both. The design pass did not move HEAD.
- Android shipping version: 1.0.23. This is a design only. Nothing here is implemented,
  versioned, or committed.
- Follows [viewer_chrome_design.md](viewer_chrome_design.md) (t48u/t49u/t50u) and
  [period_locate_design.md](period_locate_design.md) (t51u/t52u). All floating-glass values come
  from those documents. This design changes no glass value.

User request (verbatim):
"还有另外一个事情, momento的web版本的这个时间背景太没有apple design的品味了, 改掉它

还有就是momento的图标, 中间的风车有些图标小, 有些图标大, 例如android的app图标里的风车就大, 但是web的图标里的风车就小, 应该保持一致的比例, 而且风车应该比较大且突出"

Screenshots:
- `/home/zyin/momento_refactor/t58u/web_time_background.png` (4716 × 482, web, dark theme)
- `/home/zyin/momento_refactor/t58u/app_icon.png` (144 × 172, a white tile on black)

---

# Part 1: web timeline date header

## 1. Audit of the current header

| Item | Current value | Source |
|---|---|---|
| Component | `DateHeader` = `GlassSurface material="header"` with an `<h3>` date and a `<span>` count | `src/frontend/components/timeline/DateHeader.tsx` |
| Caller | Once for each `<section data-timeline-group>`, inside `<div className="pr-4 md:pr-20">` | `src/frontend/components/timeline/TimelineView.tsx:232-234` |
| Sticky | `sticky top-[var(--timeline-header-height)] z-sticky` (10). It sits directly under the sticky page header wrapper (`sticky top-0 z-chrome`, `TimelineView.tsx:219`). `--timeline-header-height` is measured with a `ResizeObserver`. | `DateHeader.tsx:46`, `TimelineView.tsx:116-126,198` |
| Box | `h-14` (56 px), `px-3`, `mb-2`, inset to the content column: it starts after the `PageFrame` padding (16/24/32/40 px) and ends before the scrubber gutter (`pr-4` mobile, `md:pr-20` desktop) | as above |
| Material | `.glass-header::before`: `--background` at `--glass-fill-alpha`, blur 24 px, saturate 180 %, masked with `linear-gradient(to bottom, black, transparent)` | `src/frontend/styles/index.css:129-171` |
| Light tokens | fill `0 0% 100%` / 0.72; foreground `0 0% 7%`; secondary `0 0% 25%` | `index.css:49-54` |
| Dark tokens | fill `0 0% 11%` / 0.70; foreground `0 0% 98%`; secondary `0 0% 86%` | `index.css:102-107` |
| Type | Date `text-title3` (20/25, 600, −0.015 em); count `text-footnote tabular-nums glass-secondary` (13/18, 400), pushed to the far right (`justify-between`) | `DateHeader.tsx:48-49`, `tailwind.config.js:44,48` |
| Count copy | Always `"{n} items"` (also "1 items") | `DateHeader.tsx:49` |
| Heading level | `<h3>` under the page `<h1>`. There is no `<h2>`, so a heading level is skipped. | |
| Fallbacks | `prefers-reduced-transparency`, `prefers-contrast: more`, `forced-colors` → solid tint (alpha 0.97), no blur | `index.css:157-171` |
| Tests | `TimelineView.test.tsx:84-87` asserts that the date header has `glass-header` | `tests/frontend/components/timeline/TimelineView.test.tsx` |

Why it reads as a "flat heavy black slab" (screenshot 1):

1. **It is a box with hard vertical edges.** The page title bar is full bleed (`-mx-*`), but the
   date header is inset on the left by the page padding and on the right by the scrubber gutter.
   On the dark canvas, its 11 % gray tint draws a visible rectangle (x = 18…1980 in the
   screenshot) that is separate from the title bar.
2. **A second band starts under the title bar.** The title-bar gradient fades to transparent at
   its bottom edge. The date header then starts again at full tint 56 px lower. That gives two
   stacked bands: the title bar, then the date slab.
3. **It is heavy and dashboard-like.** The 56 px bar holds a 20 px date and a small count pushed
   to the opposite edge. Apple Photos uses no bar: it shows bold type directly on the canvas, with
   the secondary text next to the title.
4. Light theme has the same geometry: a white 72 % frosted box over a white canvas. It is almost
   invisible over the canvas, but it is a hard-edged frosted rectangle over photos.

Mobile (< 768 px) has the same structure, with the right edge at `pr-4`. There is no scrubber
(`TimelineScrubber` is `hidden md:block`). The sticky header is the only date context on mobile.

## 2. Decision

Apple Photos does not draw backing behind section titles. Day/month titles are bold type on the
canvas, and they scroll with their photos. The current date while scrolling comes from a separate
element that floats over the content. Momento already has that pattern: floating dark glass
capsules (t49u).

1. **`DateHeader` becomes plain typography on the canvas.** No material, no blur, no tint, no
   border, no shadow. It is **not sticky**. It scrolls under the existing page title bar like any
   other content. That removes both the slab and the second band.
2. **Date context while scrolling is a new floating capsule, `TimelineDateCapsule`.** It uses the
   existing floating-glass material (#292929 at 80 %, blur 24 px, saturate 180 %, white
   content). This is the same in light and dark theme, as for all other floating chrome. It appears
   only when the in-flow header of the topmost visible section has scrolled under the title bar.
   It fades in. It sits 8 px below the title bar, aligned with the left edge of the grid. It
   replaces what the sticky header did, and it also gives mobile date context (mobile has no
   scrubber).
3. The page title bar (`PageTitleBar`, `.glass-header`) is **unchanged**: it is the gradient
   frosted bar (semi-transparent at the top, fading to transparent). Layering from back to front:
   canvas and grid with in-flow date headers → title bar (`z-chrome` wrapper) → date capsule and
   scrubber overlay (`z-chrome`, after it in DOM order).

Rejected alternatives:
- Keep sticky but use a full-bleed fade. Any backing that is still visible over the canvas
  recreates a band. Any backing that is invisible over the canvas leaves the text unreadable over
  bright photos.
- Put the current date inside the title bar as a subtitle. This adds a third row to the already
  stacked mobile title bar (title, search, controls), and the header height would change while
  scrolling.

## 3. Tokens

All values are px. They reuse existing tokens. One new **spacing token** name is introduced for
the docs only (no CSS variable): `timeline-date-header-gap-bottom`.

### 3.1 In-flow `DateHeader` (light and dark theme)

| Token / property | Mobile (< 768) | Desktop (≥ 768) | Tailwind |
|---|---|---|---|
| Date title | 17 / 22, weight 600, tracking −0.012 em (`headline`) | 22 / 28, weight **700**, tracking −0.017 em (`title2` + bold) | `text-headline md:text-title2 md:font-bold` |
| Date color | light `0 0% 7%` (18.1 : 1 on white); dark `0 0% 98%` (19.8 : 1 on black) | same | `text-foreground` |
| Count | 13 / 18, 400, tabular figures (`footnote`) | same | `text-footnote tabular-nums` |
| Count color | light `0 0% 40%` (5.7 : 1 on white); dark `0 0% 68%` (9.4 : 1 on black) | same | `text-muted-foreground` |
| Layout | one row, `flex items-baseline gap-2` (8 px); the count follows the title directly (it is no longer at the far right); the title truncates (`min-w-0 truncate`), the count does not shrink (`shrink-0`) | same | |
| Padding x | 0 (the text aligns with the left edge of the tile grid) | 0 | |
| Padding top | 0 (the space above comes from the previous `PhotoGrid` `pb-6` 24 px + section `mb-2` 8 px = 32 px; the first section gets the title bar's `pb-6` 24 px) | 0 | |
| `timeline-date-header-gap-bottom` | 8 | 10 | `pb-2 md:pb-2.5` |
| Resulting row height | 30 | 38 | no fixed `h-*` |
| Background / blur / edge / shadow / z | none | none | no `GlassSurface`, no `sticky`, no `z-*` |

Markup: `<header data-timeline-date-header className="flex items-baseline gap-2 pb-2 md:pb-2.5">`
with `<h2>` (date) and `<span>` (count). `<h2>` fixes the skipped heading level under the page
`<h1>`. Count copy: `1 item`, otherwise `{n} items` (use `toLocaleString('en-US')` for n).

### 3.2 `TimelineDateCapsule` (same in light and dark theme)

| Property | Value | Source |
|---|---|---|
| Surface | `FloatingSurface size="regular" shape="capsule"` (44 px tall, `radius-full`, `.floating-glass`: `--floating-glass-fill` 0 0% 16% at 0.8, blur 24 px, saturate 180 %, inner highlight alpha 0.16, white content) | `components/ui/FloatingGlass.tsx`, t49u `floating-regular` (top edge) |
| Padding x | 16 (`px-4`, `floating-text-padding-x`) | t49u §3.3 |
| Text | `floating-label` 15 / 20, 600: `text-callout font-semibold`, white (`--floating-foreground`), single line, `truncate` | t49u §3.2 |
| Content | The date title only (no count). ≥ 640 px (`sm`): long format, the same as the header. < 640 px: short format (§3.3). | |
| Position | Inside the existing overlay container (`absolute inset-x-0 bottom-0 top-[var(--timeline-header-height)] z-chrome`, `TimelineView.tsx:201`). `absolute top-2` (8 px, `floating-top-inset`), `left-4 sm:left-6 md:left-8 xl:left-10` (the same as the `PageFrame` padding, so it aligns with the grid edge). | |
| Max width | `max-w-[calc(100%-2rem)]`. While `isFetching` is true and the viewport is < 640 px: `max-sm:max-w-[calc(100%-13.5rem)]`, so the capsule truncates and does not cover the "Updating timeline" status. | |
| Visibility | Visible when the `[data-timeline-date-header]` of the topmost visible section has `bottom ≤ viewportTop` (the in-flow title is fully under the title bar). Otherwise hidden. It is never visible together with its own in-flow title. | §4 |
| Motion | `opacity` 0 ↔ 1, `--motion-quick` 200 ms, `--ease-standard`. When hidden: `opacity-0 invisible`. `motion-reduce:transition-none` (switches instantly). No translate or scale. | t48u §3.5 `viewer-chrome-fade` |
| Interaction / a11y | `pointer-events-none`, `aria-hidden="true"` (the same date is already present as an `<h2>`; announcing every scroll change would be noise) | |
| Reduce transparency / contrast / forced colors | Inherited from `.floating-glass` (`index.css:246-266`): solid `--floating-glass-solid`, a stronger edge with `prefers-contrast: more`, and `Canvas`/`CanvasText` with `forced-colors` | |

Also move `FloatingStatus` "Updating timeline" (`TimelineView.tsx:90`) from `top-4` to `top-2`.
Then both capsules sit on one 8 px line under the title bar. Its `right-4` is unchanged.

### 3.3 Date strings

Extract the formatting from `DateHeader` into `src/frontend/lib/timelineDate.ts`:
`formatTimelineGroupDate(date: string, groupBy: GroupBy, width: 'long' | 'short'): string`.

| `groupBy` | long (header, capsule ≥ 640) | short (capsule < 640) |
|---|---|---|
| day | `Monday, November 23, 2026` (`en-US`, weekday long, month long) | `Mon, Nov 23, 2026` (weekday short, month short) |
| week | `Week 47, 2026` | the same |
| month | `November 2026` | `Nov 2026` |
| year | `2026` | the same |
| `Unknown` | `Unknown Date` | the same |

The short width is chosen in the capsule with a `matchMedia('(min-width: 640px)')` subscription
(use a shared hook if one exists under `src/frontend/hooks/`; otherwise add
`useMediaQuery(query: string): boolean` there, plus a mirrored test).

## 4. Implementation notes (web)

- `src/frontend/hooks/useTimelineNavigation.ts` `useActiveTimelineMarker` already finds the
  topmost visible section on each scroll (`firstSection`). Extend that same pass. Do not add a
  second scroll listener or an `IntersectionObserver`. Also return
  `pinnedGroupDate: string | null`: the value is `firstSection.dataset.timelineGroup` when that
  section's `[data-timeline-date-header]` has `getBoundingClientRect().bottom <= viewportTop`,
  otherwise `null`. Update state only when the value changes. Compute `pinnedGroupDate` even when
  `markers` is empty. Keep the existing `markers.length === 0` early return only for the marker
  index part. Update the caller in `TimelineView.tsx`.
- `TimelineView.tsx` renders `<TimelineDateCapsule date={...} groupBy={groupBy} isFetching={isFetching} />`
  in the overlay container, next to `TimelineActivityIndicators`. The capsule keeps the last
  non-null date in a ref, so the fade-out shows the text that was visible.
- Leave the `<div className="pr-4 md:pr-20">` scrubber gutter as it is. The header now follows
  that gutter without drawing a box, so the gutter is no longer visible.
- `z-sticky` stays in use (`PageTitleBar`, `CollectionCard`). Do not remove the token.

## 5. Native clients

**Out of scope, no parity change.** Android `TimelineScreen.kt` is a flat `LazyVerticalGrid`
with no date section headers. Its date context is the bottom period capsule and the period
picker (t51u). iOS `Feature/Library/MediaGrid.swift` is also a flat `LazyVGrid` with no section
headers. Neither client has the slab that the user complained about. Adding date sections to the
native clients would be a new feature, not a parity fix.

## 6. Must not regress

| Contract | How this design preserves it |
|---|---|
| t50u: mobile media tiles are square with no rounded corners | `PhotoGrid` / `MediaTile` are not changed |
| t51u: period highlight flush to the capsule ends; Locate me mirrors the hamburger | Android/iOS only; not touched |
| t52u: viewer filmstrip must not flicker | `ThumbnailStrip` / `Lightbox` are not touched. The capsule is outside the viewer. |
| t48u/t49u glass look | No glass token changes. The page title bar is unchanged. The capsule reuses `FloatingSurface`. |
| Accessibility | `<h2>` dates; contrast ≥ 5.7 : 1 for all text (§3.1). The capsule text is white on `--floating-glass-solid` in the worst case (≥ 15 : 1). The capsule is `aria-hidden`. |
| Reduce transparency / contrast / forced colors | The header has no material. The capsule inherits the existing fallbacks. |
| Reduced motion | The capsule has no transition with `prefers-reduced-motion: reduce` |
| Scroll anchoring and paging | Headers stay in normal flow. The anchor logic in `useTimelinePaging` is not changed. |

---

# Part 2: one pinwheel proportion for every icon

## 7. Audit

All committed assets are exported by `src/branding/tooling/generate.py` from one raster master,
`src/branding/resources/momento.png` (1254 × 1254, opaque white). The generator only **resizes**
the master. It applies no per-platform geometry. Measured with the threshold "max channel
distance from white > 40". The pinwheel bounding box in the master is x 279…969, y 259…998:
**690 × 739 px**, centered at (624.0, 628.5). Its larger extent is the vertical vertex-to-vertex
height. "Extent" below always means that height.

| Asset | Canvas | Pinwheel extent / canvas | Visible tile seen by the user | Extent / visible tile | Note |
|---|---|---|---|---|---|
| `src/branding/resources/momento.png` | 1254 | 0.589 | — | — | master |
| `src/frontend/public/favicon.ico` (16, 32, 48, 64) | 16–64 | 0.589 | full square, no rounding | **0.59** | browser tab |
| `src/frontend/public/brand/momento-32.png` | 32 | 0.625 (rounding) | full square | 0.59–0.63 | PNG favicon |
| `src/frontend/public/brand/momento-180.png` | 180 | 0.589 | iOS mask on the full canvas | **0.59** | apple-touch-icon |
| `src/frontend/public/brand/momento-192.png` | 192 | 0.589 | full canvas (OS may round it) | **0.59** | manifest `any`; also web `BrandMark` (sidebar, login) |
| `src/frontend/public/brand/momento-512.png` | 512 | 0.590 | full canvas | **0.59** | manifest `any` |
| Web manifest maskable icon | — | — | — | — | **missing** |
| `src/ios/.../AppIcon.appiconset/AppIcon.png` | 1024 | 0.589 | iOS mask on the full canvas | **0.59** | single universal 1024; no SVG/PDF; no dark/tinted variants |
| `src/ios/.../BrandMark.imageset/BrandMark.png` | 256 | 0.590 | `clipShape` radius 18/72 and 10/36 | 0.59 | `MomentoApp.swift:66`, `NavigationDrawer.swift:15` |
| `src/android/.../drawable-nodpi/ic_launcher_foreground.png` | 432 = 108 dp | 0.590 = **63.7 dp** | launcher mask shows the center 72 dp | **0.88** | 96 % of the 66 dp safe-zone diameter; nearly touches a circle mask |
| `src/android/.../drawable-nodpi/ic_launcher_monochrome.png` | 432 | 0.590 | center 72 dp | **0.88** | themed icon |
| `src/android/.../drawable/ic_launcher_background.xml` | — | — | — | — | solid `#FFFFFF` |
| `src/android/.../mipmap-anydpi-v26,v33/ic_launcher{,_round}.xml` | — | — | — | — | adaptive; `_round` is not referenced (`AndroidManifest.xml:15` has no `roundIcon`) |
| `src/android/.../mipmap-{m,h,xh,xxh,xxxh}dpi/ic_launcher{,_round}.png` | 48–192 | 0.583–0.597 | — | — | **never used**: `minSdk = 26`, so `mipmap-anydpi-v26` always wins |
| `src/android/.../drawable-nodpi/momento_brand.png` | 512 | 0.590 | `clip(RoundedCornerShape(size/4))` | 0.59 | `MomentoBrandMark` (login 72 dp, drawer 36 dp) |
| Android auth backdrop | — | uses `ic_launcher_foreground` at 1.2 × min(w, h) with a white knockout | — | pinwheel = 0.707 × min(w, h) | `MomentoApplication.kt:503-509` |
| Play Store icon | — | — | — | — | none: the APK is self-distributed (`/momento-android.apk`) |
| `src/frontend/public/site.webmanifest` | — | — | — | — | two `any` entries, no `maskable` |

Screenshot 2 (`app_icon.png`): white tile 72 px, pinwheel 40 × 42 px → **0.58** of the tile. This
is one of the 0.59 web/iOS surfaces.

**Root cause:** every platform gets the same picture, but Android's adaptive launcher shows only
the center 72/108 = 2/3 of the foreground. That magnifies the pinwheel from 59 % to 88 % on
Android only.

## 8. Target geometry

**One rule:** pinwheel extent (vertex-to-vertex height) = **72 % of the visible white tile**.
The pinwheel is centered on its bounding-box center. Width follows from the artwork
(690/739 × 72 % = 67.2 %).

Why 72 %: it is larger and more prominent than the current web/iOS 59 %, as the user asked. It
stays clear of every mask: Android's 88 % almost touches a circular mask (vertex at 88 % of the
mask radius) and fills 96 % of the 66 dp safe zone. At 72 %, the brand mark reads as large as
the main glyph of Apple's first-party icons while keeping an even white margin.

Corner treatment for self-tiled assets (the tile is drawn by us, not by an OS mask): rounded
rectangle with radius **22.37 % of the tile side** (the iOS/macOS icon corner proportion). Draw
it as circular arcs, supersampled 4× and downsampled with LANCZOS for anti-aliasing. Outside the
tile is transparent.

| Surface | Geometry class | Tile in canvas | Pinwheel extent / canvas | Pinwheel / visible tile | Mask and safe-area check |
|---|---|---|---|---|---|
| iOS `AppIcon.png` 1024 | A: full bleed, opaque RGB | 100 % | 72.0 % (737 px) | 72 % | iOS applies its own mask; the vertices are at 36 % from the center, far from the corners |
| `momento-180.png` (apple-touch-icon) | A | 100 % | 72.0 % (129.6 px) | 72 % | iOS mask |
| `favicon.ico` 16/32/48/64, `momento-32.png` | B: rounded tile on transparent RGBA | 100 %, r = 22.37 % | 72.0 % (16 px → 11.5 px) | 72 % | no OS mask |
| `momento-192.png`, `momento-512.png` (manifest `any`, web `BrandMark`) | B | 100 %, r = 22.37 % | 72.0 % | 72 % | no OS mask is assumed |
| **new** `momento-maskable-512.png` (manifest `maskable`) | C-maskable: full bleed, opaque | visible minimum = the 80 % safe circle | 57.6 % (295 px) | 72 % of the 80 % safe zone | circumradius 28.8 % < 40 % safe radius |
| Android `ic_launcher_foreground.png` 432 (108 dp) | C-adaptive: full bleed, opaque white (the background is white too) | visible 72 dp = 66.7 % | **48.0 % (51.84 dp, 207.4 px)** | 72 % of 72 dp | circumradius 25.9 dp < 33 dp safe zone (79 % of the safe diameter); clear of circle and squircle masks |
| Android `ic_launcher_monochrome.png` 432 | C-adaptive alpha silhouette | as above | 48.0 % | 72 % | derived from the composed foreground (the current difference-mask method) |
| Android `momento_brand.png` 512 | B | 100 %, r = 22.37 % | 72.0 % | 72 % | remove the Compose clip |
| iOS `BrandMark.png` 256 | B | 100 %, r = 22.37 % | 72.0 % | 72 % | remove the SwiftUI `clipShape` |

In-app brand marks take their corners from the asset (class B) so that the corner exists in one
place only:
- Web: remove `rounded-sm` (`Sidebar.tsx:345`), `rounded-md` (`Login.tsx:46`), and `rounded-lg`
  (`Login.tsx:94`). Keep sizes and margins.
- Android: `MomentoBrandMark` drops `.clip(RoundedCornerShape(size / 4))`.
- iOS: drop `.clipShape(.rect(cornerRadius: 18))` (`MomentoApp.swift:66`) and
  `.clipShape(.rect(cornerRadius: 10))` (`NavigationDrawer.swift:15`).
- Android auth backdrop (`MomentoApplication.kt:503-509`): change it to
  `R.drawable.momento_brand` with `artworkSize = minOf(maxWidth, maxHeight) * 0.982f`, so the
  backdrop pinwheel keeps its current 0.707 × min(w, h) (0.707 / 0.72 = 0.982). The white
  knockout removes the white tile, and the transparent corners stay transparent. The
  `ic_launcher_foreground` drawable is then used only by the launcher.

Delete the unused or unreachable Android resources. They are a drift surface and no code or
manifest reaches them:
- `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` and `ic_launcher_round.png` (10 files)
- `mipmap-anydpi-v26/ic_launcher_round.xml`, `mipmap-anydpi-v33/ic_launcher_round.xml`

If `./build_android_client.sh verify` lint then fails on a missing launcher density, do not
suppress the lint. Restore only `ic_launcher.png` for each density, generated as geometry class B
by the generator.

## 9. Single source and generator

There is no vector source. The artwork is a raster made with an image generation tool
(`docs/branding.md`). Tracing it to SVG would change its gradients, and redrawing the artwork is
out of scope. Therefore:

- **Artwork master:** `src/branding/resources/momento.png` (unchanged).
- **Geometry master:** one constant table at the top of `src/branding/tooling/generate.py`. It is
  the only place where proportions exist:

  ```python
  PINWHEEL_TILE_RATIO = 0.72          # pinwheel extent / visible tile
  TILE_CORNER_RATIO = 0.2237          # self-drawn tile corner radius / tile side
  ADAPTIVE_VISIBLE_RATIO = 72 / 108   # Android launcher visible area / foreground canvas
  MASKABLE_SAFE_RATIO = 0.80          # W3C maskable safe-circle diameter / canvas
  PINWHEEL_THRESHOLD = 40             # max channel distance from white that counts as pinwheel
  ```

Generator algorithm (Pillow 12.0.0, `uv run` as today):

1. Load the master. It must be square (existing check). Measure the pinwheel bounding box with
   `PINWHEEL_THRESHOLD`. Raise `ValueError` if the bounding box is empty or touches the master
   edge.
2. Build the **tile master**: a white square with side `S = round(bbox_height / PINWHEEL_TILE_RATIO)`
   (= 1026 for the current master), centered on the bounding-box center. Pad with white where the
   crop goes past the master. No upscaling of the artwork is needed at any output size ≤ 1024.
3. Class A (full bleed RGB): `tile_master.resize((n, n), LANCZOS)`.
4. Class B (rounded RGBA): class A at `n`, then `putalpha` of a rounded-rectangle mask drawn at
   4n with radius `round(4n × TILE_CORNER_RATIO)` and downsampled to n with LANCZOS.
5. Class C-adaptive: pad the tile master with white to side `round(S / ADAPTIVE_VISIBLE_RATIO)`
   (= 1539), centered, then resize to 432. Monochrome: the existing difference-to-white alpha
   method, applied to this composed foreground.
6. Class C-maskable: pad to `round(S / MASKABLE_SAFE_RATIO)` (= 1283), then resize to 512.
7. `favicon.ico`: save the class-B 64 px image with `sizes=[(16,16),(32,32),(48,48),(64,64)]`.
   Each frame must be class B (verified by the test in §11). If Pillow downsampling breaks the
   tolerance at 16 px, build each size with step 4 at its own n and pass `append_images`.

Outputs (paths and sizes):

| Path | Size | Class |
|---|---|---|
| `src/frontend/public/favicon.ico` | 16, 32, 48, 64 | B |
| `src/frontend/public/brand/momento-32.png` | 32 | B |
| `src/frontend/public/brand/momento-180.png` | 180 | A |
| `src/frontend/public/brand/momento-192.png` | 192 | B |
| `src/frontend/public/brand/momento-512.png` | 512 | B |
| `src/frontend/public/brand/momento-maskable-512.png` (**new**) | 512 | C-maskable |
| `src/ios/Resources/Assets.xcassets/AppIcon.appiconset/AppIcon.png` | 1024 | A |
| `src/ios/Resources/Assets.xcassets/BrandMark.imageset/BrandMark.png` (+ `Contents.json`, unchanged) | 256 | B |
| `src/android/app/src/main/res/drawable-nodpi/ic_launcher_foreground.png` | 432 | C-adaptive |
| `src/android/app/src/main/res/drawable-nodpi/ic_launcher_monochrome.png` | 432 | C-adaptive alpha |
| `src/android/app/src/main/res/drawable-nodpi/momento_brand.png` | 512 | B |

The generator stops writing the legacy mipmap PNGs. Regeneration command (unchanged, from the
repository root):

```sh
mkdir -p build/tmp
export TMPDIR="$PWD/build/tmp" TEMP="$PWD/build/tmp" TMP="$PWD/build/tmp"
uv run --cache-dir build/tmp/brand-uv-cache src/branding/tooling/generate.py
```

The existing byte-equality test (`test_platform_assets_match_one_master`) makes any hand edit or
forgotten regeneration fail CI. That is how drift is prevented.

## 10. Files to change

Part 1 (web):
- `src/frontend/components/timeline/DateHeader.tsx`: plain typography, `<h2>`, pluralized count, uses `lib/timelineDate.ts`
- `src/frontend/components/timeline/TimelineDateCapsule.tsx` (**new**)
- `src/frontend/components/timeline/TimelineView.tsx`: render the capsule; `FloatingStatus` `top-4` → `top-2`; consume `pinnedGroupDate`
- `src/frontend/hooks/useTimelineNavigation.ts`: `pinnedGroupDate` from the existing pass
- `src/frontend/lib/timelineDate.ts` (**new**); `src/frontend/hooks/useMediaQuery.ts` (**new**, only if no equivalent exists)
- `docs/apple_glass_design.md`: lines 18, 203, 251, 501, and 639 still describe a sticky glass `DateHeader`. Change them to "in-flow typography + `TimelineDateCapsule`" and link this document.

Part 2 (icons):
- `src/branding/tooling/generate.py`
- All outputs in the §9 table (regenerated, not hand-edited)
- Delete the 10 legacy mipmap PNGs and 2 `ic_launcher_round.xml` files (§8)
- `src/frontend/public/site.webmanifest`: add `{"src": "/brand/momento-maskable-512.png", "sizes": "512x512", "type": "image/png", "purpose": "maskable"}`
- `src/backend/app.rs` `public_path_allowed`: add `"/brand/momento-maskable-512.png"`; `tests/backend/app.rs` brand asset list: add the same path
- `src/frontend/components/layout/Sidebar.tsx`, `src/frontend/pages/Login.tsx`: remove the `rounded-*` classes on `BrandMark`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoBrandMark.kt`: remove the clip
- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`: auth backdrop drawable and size factor
- `src/ios/App/MomentoApp.swift`, `src/ios/App/NavigationDrawer.swift`: remove `clipShape`
- `src/android/version.txt`: 1.0.23 → **1.0.24** (implementation pass only)
- `docs/branding.md`: replace "Symbol occupies approximately 60 percent" with the §8 rule and the geometry classes, list the maskable icon, and note the removal of the legacy mipmaps

## 11. Tests

Web (`pnpm test`, files mirror the source under `tests/frontend/`):
- `tests/frontend/components/timeline/DateHeader.test.tsx` (**new**): renders an `h2` with the
  long date; the root has no `glass-header`/`glass-chrome`/`floating-glass` class and no
  `sticky` class; the count reads `1 item` and `13 items`; `Unknown` → `Unknown Date`.
- `tests/frontend/components/timeline/TimelineView.test.tsx`: replace the `glass-header`
  assertion (lines 84-87) with "the date header is not glass and not sticky". Add: when
  `[data-timeline-date-header]` of the first section reports `bottom` above the header height
  (mock `getBoundingClientRect`), the capsule becomes visible with that date and has
  `aria-hidden="true"`. When the in-flow header is visible, the capsule is hidden.
- `tests/frontend/components/timeline/TimelineDateCapsule.test.tsx` (**new**): uses
  `FloatingSurface` (`floating-glass`, `data-floating-size="regular"`); short format below
  640 px; `max-sm` width restriction only while fetching; `motion-reduce:transition-none` present.
- `tests/frontend/lib/timelineDate.test.ts` (**new**): the §3.3 table, both widths.
- `tests/frontend/hooks/useTimelineNavigation.test.ts` (existing or new): `pinnedGroupDate` is
  `null` when no header is covered, and it changes once per section boundary.
- `tests/frontend/components/layout/Sidebar.test.tsx`, `tests/frontend/pages/Login.test.tsx`:
  update them only if they assert the removed `rounded-*` classes.

Branding (`uv run --cache-dir build/tmp/brand-uv-cache --with Pillow==12.0.0 python -m unittest tests/branding/tooling/test_generate.py`, with `TMPDIR` set to `build/tmp`):
- Keep `test_platform_assets_match_one_master` and `test_rejects_non_square_master`.
- **New `test_pinwheel_extent_is_72_percent_of_visible_tile`:** for every generated asset (and
  each ICO frame), measure the pinwheel bounding box with `PINWHEEL_THRESHOLD`. For RGBA assets,
  composite them on white first (monochrome: alpha > 40). Divide the extent by the visible tile
  (class A/B: canvas; C-adaptive: canvas × 2/3; C-maskable: canvas × 0.8). Assert
  `|ratio − 0.72| ≤ max(0.01, 1.5 / visible_px)`, and assert that the bbox center is within
  `max(1, 0.01 × canvas)` px of the canvas center.
- **New `test_adaptive_pinwheel_inside_safe_zone`:** every foreground or monochrome pixel above
  the threshold is within 33/108 × 432 = 132 px of the center.
- **New `test_tile_classes`:** class A and C are RGB and opaque with white corners; class B is
  RGBA with alpha 0 at (0, 0), alpha 255 at the center, and an opaque white pixel at
  (0.2237 × n, 0.5 n).
- Update `test_launchers_have_opaque_white_tiles_and_monochrome_has_no_tile`: `momento-192.png`
  moves to the class-B check.
- **New `test_rejects_master_without_pinwheel`:** an all-white master raises `ValueError`.

Backend: `tests/backend/app.rs` already iterates the brand asset list. Adding the maskable path
covers the allowlist.

Android (`./build_android_client.sh verify`): there is no icon unit test today. `verify` lint
covers the resource deletions. The visual check is in §12. iOS: `PaletteTests.sharedBrandMarkLoads`
still holds (256 ≥ 192, square). On this Linux host, report it as not run.

## 12. Screenshot and evidence plan

Save everything to `/home/zyin/momento_refactor/t58u/`. `/workspace` may not be writable on
this host. Try to save there too, and record in the report if it is not possible. Use a disposable
playground (no user media from `playground/` without permission) with at least three days of
photos, including one day with exactly 1 item and one bright/white photo at the top of a section.
Take the "before" shots from the base revision (prefix `before_`) and the "after" shots from the
implementation (prefix `after_`).

Web, Playwright through the existing frontend tooling, at 1440 × 900 (desktop) and 390 × 844
DPR 3 (mobile), for light and dark:
1. `{before,after}_timeline_top_{desktop,mobile}_{light,dark}.png`: scroll 0, with the first date
   header under the title bar.
2. `{before,after}_timeline_scrolled_{desktop,mobile}_{light,dark}.png`: scrolled so that a
   section boundary is mid-viewport and the capsule is visible over a bright photo.
3. `after_timeline_fetching_mobile_dark.png`: the capsule and "Updating timeline" are both visible
   without overlapping.
4. `after_timeline_reduced_transparency_desktop_dark.png` (emulate `prefers-contrast: more` in
   Chromium, which uses the same fallback path) and `after_timeline_forced_colors_desktop_light.png`.
5. Regression shots: `after_viewer_filmstrip_mobile_dark.png` and
   `after_timeline_tiles_mobile_light.png` (square tiles, t50u).

Icons:
1. `icons_contact_sheet_before.png` and `icons_contact_sheet_after.png`: every asset from §7/§9 at
   its real pixel size on a mid-gray (#808080) background, labeled with its path and size. Each
   Android adaptive icon is shown three times, masked by a circle, a squircle, and a rounded square
   (72 dp visible at 4×). The maskable icon is masked by the 80 % circle.
2. `icons_overlay_after.png`: each asset scaled to 512 with a red rectangle on the measured
   pinwheel bbox, a cyan rectangle on the visible tile, and the measured ratio printed (expected
   0.72 ± tolerance). For Android, also a green circle for the 66 dp safe zone.
3. `icons_report_after.json`: the measured ratios (the same numbers as the test).
4. Real-surface captures: the Chromium tab favicon (light and dark browser chrome) and the web
   sidebar and login `BrandMark` from Playwright. The Android launcher home screen and themed icon
   (API 35 `pixel_6`, inside `./build_android_client.sh shell`/`instrumented-test`, debug APK from
   `assemble-debug`; never host ADB) and the Android login backdrop. The iOS app icon cannot be
   captured on this host; report that.

Put the contact sheet and overlay script in `build/tmp/` (disposable). Do not commit it to `src/`.
The tests in §11 are the permanent guard.

## 13. Release impact

| Client | Changes | Ships |
|---|---|---|
| Web | Date header, capsule, favicons, PWA icons, maskable manifest entry, `BrandMark` corners | yes, with the API image (`build_docker.sh`). Browsers cache favicons; a hard reload may be needed. |
| Backend | Static allowlist line for the maskable icon | yes, the same API image |
| Android | Launcher foreground/monochrome, `momento_brand`, mipmap deletions, `MomentoBrandMark` and auth backdrop | **yes, 1.0.24**: launcher icon resources change. Installed launchers may cache the old icon until the app update. |
| iOS | `AppIcon.png`, `BrandMark.png`, two `clipShape` removals | source only on this host (no macOS build) |
| llm-service | none | no |

## 14. Out of scope

- Redrawing or vectorizing the pinwheel artwork, or changing its colors.
- iOS 18 dark/tinted app icon variants, and an iOS icon-composer (`.icon`) source.
- Native (Android/iOS) timeline date sections (§5).
- Changes to the page title bar material, glass tokens, period selector, Locate me, viewer, or
  tile geometry.
- Date-format localization beyond the existing `en-US` formatting.
- The tile radius of web media tiles (`--radius-tile`) and other web grids.
