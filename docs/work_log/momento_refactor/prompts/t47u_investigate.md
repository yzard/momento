You are investigating a bug only. Do not implement a fix, do not edit the repo, do not commit, and do not start a second investigation process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 7f3cc9caff2c5214d11b571e1022b03a023732fd
Android currently shipping: 1.0.20
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

Bug t47u (user, verbatim, likely Android but you must check web and iOS too):
"大图在查看器显示的时候，是，呃，读出来，但是没有拉伸到，呃，那个屏幕的最大，就是说占用屏幕的所有的位置，呃，需要保持比例，然后显示到最大。"

Meaning: the large/preview image in the media viewer is loaded and shown, but it is not scaled up to the maximum size that fits the screen. It must keep its aspect ratio and be aspect-fitted to occupy as much of the available viewport as possible.

User screenshot (phone, Android gesture bar, portrait): /home/zyin/momento_refactor/viewer_small_bug.jpg
Look at that file. It shows a portrait photo displayed small in the center, about 40% of the width, with large black margins on all four sides. That is wrong. A portrait photo on a portrait screen should grow until one axis hits the viewport edge, with only the leftover letterbox on the other axis if needed.

This is likely a regression from the 1.0.19/1.0.20 metadata-sized placeholder box (t43u/t44u). Check these candidates from code; confirm or rule them out, do not guess:
- pixel dimensions from metadata used as dp / CSS px / points
- a container capped at the image's intrinsic size instead of filling the viewport
- EXIF-rotated width/height swap (orientation 5-8) so the box is computed from the unoriented size
- wrap-content / wrapContent / shrink-wrapped layout instead of fill
- a scale, density, or device-pixel-ratio mistake
- ContentScale / object-fit / scaledToFit applied inside a box that is already smaller than the viewport
- zoom/pan or the t44u cache-first path leaving a wrong size

Required investigation:
1. Root-cause from code on Android, web, and iOS. Include a reproduction/test idea if feasible.
2. For each client, say: how the viewer sizes the preview and the placeholder; whether they share a box; what size that box becomes for a typical portrait photo (e.g. 3000x4000) on a portrait phone and on a landscape phone; whether EXIF orientation is honored; whether zoom/pan still has a full-viewport basis.
3. Recommended fix, aligned with the intended behavior below (do not apply it).

Intended fix (recommendation only; do not implement):
- The viewer image is aspect-fit to the full available viewport, at maximum size with preserved ratio, on all clients, for both portrait and landscape, with EXIF orientation honored.
- The placeholder and preview share that same full-viewport aspect-fit box.
- Zoom/pan still works from that correctly fitted size.
- Add tests asserting the fitted size equals the viewport-constrained size (min(viewportWidth/imageWidth, viewportHeight/imageHeight) applied to both axes, or the equivalent layout assertion).

Write the complete report to the output path named in the wrapper that launched you. Overwrite that file. The report must include:
- Root cause per client (Android, web, iOS), with file paths and the evidence you read
- Candidate checklist (confirmed or ruled out)
- Recommended fix
- Tests you would add
- Anything you are unsure about

Be concrete. Cite the code you actually read. Look at the screenshot.
