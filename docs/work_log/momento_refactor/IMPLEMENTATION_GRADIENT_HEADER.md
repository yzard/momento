# Gradient title bars

Momento’s web and Android title bars fade from the existing chrome color at the top to transparent at the bottom. Only the background fades. Titles and controls retain their opacity. The bars have no bottom border or edge shadow.

## Web

Page titles stick to the top of their scroll area. The title bar extends across the page gutters. Its padding leaves room for the mobile navigation button. Album, face, and place detail headers use the same treatment. The media viewer uses it behind the date and filename.

Timeline puts its page title, dates, and grid in one scroll area. A `ResizeObserver` measures the title after its controls wrap or resize. The active date, scrubber, and marker tracking use that height.

The `glass-header::before` layer uses the existing light or dark chrome tint, 24 px blur, and saturation. A vertical alpha mask fades the entire layer. Browsers without backdrop filtering retain the fading tint. Browsers without mask support draw a gradient fill directly.

Reduced transparency and increased contrast disable blur and use the stronger accessibility tint. Forced colors uses the system canvas color. The centered login form and the web map have no page title bar.

## Android

`MomentoPageScaffold`, the detail header, and the viewer use `MomentoHeaderBackdrop`. Each draws the title and controls above this background. Backup settings use the Settings scaffold.

On API 31 and later, BLUR samples the recorded content behind the header with the existing blur radius and chrome tint. A vertical alpha mask multiplies the opacity of this background layer. The first frame uses the tint fallback until a backdrop is available.

On API levels below 31, TINT uses a vertical brush from the theme’s chrome tint to transparent. Power saving and unavailable backdrops also use TINT. SOLID uses the more opaque accessibility fill at the top and fades to transparent at the bottom.

## Verification

Frontend TypeScript project checks passed with `tsc -b`. All 299 frontend unit tests passed across 79 files. ESLint reported zero errors and one existing Fast Refresh warning for the shared material map in `GlassSurface.tsx`.

Headless Chrome rendered the actual web page and date header components over a scrolling stripe pattern. At 500 px and 1000 px, both headers stayed in position in light and dark themes. Stripe contrast increased toward the bottom and returned to nearly full contrast at the last pixel.

Chrome also confirmed the reduced-transparency, increased-contrast, and forced-colors styles. These checks used local fixtures. Android compilation, unit tests, instrumented tests, and device rendering remain pending. Android version is `1.0.14`.

## Changed files

Paths are relative to the Momento repository.

### Web implementation

- `src/frontend/components/albums/AlbumView.tsx`
- `src/frontend/components/layout/PageLayout.tsx`
- `src/frontend/components/timeline/DateHeader.tsx`
- `src/frontend/components/timeline/TimelineView.tsx`
- `src/frontend/components/ui/GlassSurface.tsx`
- `src/frontend/components/viewer/Lightbox.tsx`
- `src/frontend/hooks/useTimelineNavigation.ts`
- `src/frontend/pages/Places.tsx`
- `src/frontend/pages/Timeline.tsx`
- `src/frontend/pages/faces/FaceGroupDetail.tsx`
- `src/frontend/styles/index.css`

### Android implementation

- `src/android/app/src/main/java/io/github/yzard/momento/app/MomentoApplication.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoChrome.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoGlass.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoPageScaffold.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/app/designsystem/MomentoTheme.kt`
- `src/android/app/src/main/java/io/github/yzard/momento/feature/viewer/ViewerScreen.kt`

### Regression tests

- `tests/android/instrumented/io/github/yzard/momento/app/designsystem/MomentoGlassInstrumentedTest.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoChromeTest.kt`
- `tests/android/io/github/yzard/momento/app/designsystem/MomentoGlassTest.kt`
- `tests/frontend/components/layout/PageLayout.test.tsx`
- `tests/frontend/components/timeline/TimelineView.test.tsx`
- `tests/frontend/hooks/useTimelineNavigation.test.tsx`
- `tests/frontend/pages/Timeline.test.tsx`
