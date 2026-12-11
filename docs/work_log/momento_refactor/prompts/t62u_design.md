You are investigating and designing a client change for Momento. Do the work yourself. Do not start a second reviewer or any Codex process. Do not implement. Do not commit, bump versions, build, or deploy. Do not print secrets.

Repo: /home/zyin/dev/momento, branch main, HEAD cc91e0230542a53e49eb7221a43133153bf27d07 (do not move HEAD). Android currently shipping 1.0.24. Production API image is 20261203-cc91e02.

User request (verbatim):
"我发现在mobile client查看器里看大图的时候，即使我们已经有cache了，还是先显示模糊的图，然后显示大图，而且换了orient也会这样，这部分的代码应该很简单，第一我们应该不现实粗糙的模糊图，直接显示居中的loading 图标，等收到大图或者有cache的大图就立刻显示"

English intent: In the mobile full-screen viewer, even when a large image is already cached, the viewer first shows a blurry/low-res image and then swaps to the large image. The same flash happens after an orientation change. This code should be simple. Desired behavior:
1. Do not show the rough/blurry placeholder in the viewer at all.
2. While waiting, show a centered loading indicator.
3. As soon as a cached large image is available, or the large image finishes downloading, display it immediately. No blur-up, no thumbnail-first flash.

Scope: mobile clients (Android and iOS). Check whether the web viewer shares the same path; only change web if it has the same flash. The report is about the mobile viewer.

History you must read (do not treat t44u thumbnail-first as something to preserve in the viewer):
- t44u / 1.0.20 shipped thumbnail-first presentation even on cache hits. That decision is being reversed for the full-screen viewer.
- t47u / 1.0.21 fixed upright preview aspect-fit. Keep that geometry.
- Later work (t48u–t52u filmstrip/chrome, t58u date header/icons, AL-16 writer CPU) must not regress. The filmstrip may still use thumbnails; this request is about the main full-screen image, not the filmstrip thumbs.

Investigate in the repo (Android Compose, iOS SwiftUI, and web if the same path exists):
- Where the viewer chooses thumbnail vs preview vs full/large image, including cache-hit paths and orientation/config-change remounts.
- Why a cached large image still shows a blurry frame first (generation reset, placeholder paint, Coil/Glide/AsyncImage crossfade, recomposition, size class change, etc.).
- The exact files, functions, and conditions. Be specific enough that Codex can implement without inventing behavior.

Design the change:
- Viewer main image: never paint the rough/blurry/low-res placeholder. Show a centered loading indicator until the large (full-quality viewer) image is ready from cache or network, then show it immediately with no blur-up and no thumbnail-first flash.
- On orientation change: same rule. If the large image is already in memory/cache, it must appear immediately after rotation with no blur flash. If it must reload, show the centered loader, not a thumbnail.
- Specify tokens for the loading indicator (reuse existing spinner/progress if one exists; size, color, contrast on light/dark, reduce-motion).
- Videos, live photos, zoom/pan, error/failed-load states, and shared/link viewers if they use the same surface: say what happens.
- Must not regress: upright aspect-fit (t47u), viewer chrome/glass, non-flickering filmstrip (t52u; filmstrip thumbs may stay), square mobile tiles, date header/capsule, pinwheel assets, accessibility, safe areas.
- Add tests: cache-hit open (no low-res frame), cache-miss (loader then large image, never a blurry placeholder), orientation/config change with a cached large image (no blur flash), and any web cases you include. Name test files.
- Screenshot/evidence plan: before/after of opening a cached large image and of rotating, on Android emulator if feasible; iOS source-only on this Linux host. Output dir: /home/zyin/momento_refactor/t62u/ (and /workspace/momento_shots/al17/ if writable).
- Release impact: Android version bump to 1.0.25 if Android changes; iOS source-only; web only if you include it (ships in the API image).
- Out of scope.

Write the design to:
  /home/zyin/dev/momento/docs/viewer_fullres_loading_design.md

Be specific (files, conditions, tokens). Do not implement.
