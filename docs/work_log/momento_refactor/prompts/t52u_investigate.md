You are investigating a bug only. Do not implement a fix, do not edit the repo, do not commit, and do not start a second investigation process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 10638781b824ec27696e750ac7ad1bf6cff0a5ee
Android currently shipping: 1.0.22
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

This is t52u, added mid-run during t51u (period-selector end highlight + map Locate-me mirror). Investigate only this flicker bug. Do not work on t51u in this report.

Bug t52u (user, verbatim):
"还有就是我在进入查看器左右滑动的时候那个媒体slider会闪烁，一并改好"

Meaning: after entering the media viewer, when swiping left/right to the previous/next item, the bottom media slider (filmstrip) flickers. It should stay stable; only the selection should move smoothly. Thumbnails in the strip must come from cache with no blank or placeholder flash.

The user did not attach a recording. Check web, Android, and iOS. Likely candidates (confirm or rule out from code; do not guess):
- the strip remounting or recomposing on each page/item change
- a key change (item id, index, library, theme, glass surface) that tears down the strip
- thumbnails reloading or losing cached images, or briefly showing a placeholder/blank
- scroll re-centering / animate-to-current reset on every page change (jump, fade, or unmount)
- a 1.0.22 glass/transparency change (borderless filmstrip, blur/tint, always-dark viewer) that causes a redraw flash
- the strip being a child of the pager/page rather than a stable overlay owned by the viewer
- identity of thumbnail requests changing (cache key, URL, size) so hits are missed

Required investigation:
1. Root cause from code on Android, web, and iOS. Name the filmstrip/slider components and how they are parented relative to the pager.
2. For each client, say: what happens to the strip's composition/identity, thumbnail sources, and scroll position when the current item changes via a swipe; whether cached thumbnails are reused; whether any animation or key would produce a visible flicker; whether 1.0.22 glass changes are involved.
3. Recommended fix, aligned with the intended behavior below (do not apply it).

Intended fix (recommendation only; do not implement):
- The filmstrip stays mounted for the lifetime of the viewer session. It must not remount, blank, or flash placeholders when the current item changes.
- Only the selection highlight/indicator moves, smoothly, to the new thumbnail.
- If the strip needs to keep the selected thumb in view, scrolling must not reset or flicker the whole strip; no jump-to-start or opacity blink.
- Thumbnails in the strip are served from the existing media-unit / thumbnail cache (t42u/t44u) on a hit, with no network-required first paint and no empty-box flash for already-cached items.
- Do not regress t43u placeholder geometry, t44u cache-first preview, t47u full-viewport aspect-fit, t48u/t49u glass look, t50u square mobile tiles, zoom/pan, accessibility, or safe areas.

Write the complete report to the output path named in the wrapper that launched you. Overwrite that file. The report must include:
- Root cause per client (Android, web, iOS), with file paths and the evidence you read
- Candidate checklist (confirmed or ruled out)
- Recommended fix, specific enough for a later implementation (files, what to change, tests)
- Tests you would add (including a screen recording or frame-sequence plan if feasible)
- Anything you are unsure about

Be concrete. Cite the code you actually read. Do not implement.
