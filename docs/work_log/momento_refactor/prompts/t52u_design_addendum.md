You are updating the t51u design in place and adding a t52u investigation-plus-design section. Do not implement code, do not bump versions, do not commit, and do not start a second process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 10638781b824ec27696e750ac7ad1bf6cff0a5ee
Android currently shipping: 1.0.22
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

The first reviewer pass should already have written /home/zyin/dev/momento/docs/period_locate_design.md for t51u (period-selector end highlight flush to the capsule; map Locate-me mirrored with the hamburger). Read that document and keep its t51u decisions unless you find a factual error. Do not reopen t48u–t50u.

Added request t52u (user, verbatim):
"还有就是我在进入查看器左右滑动的时候那个媒体slider会闪烁，一并改好"

When swiping left/right in the viewer, the bottom media slider (filmstrip) flickers. The strip must stay stable and only the selection should move smoothly. Thumbnails in the strip must come from the cache with no blank or placeholder flash. Check web, Android, and iOS.

Likely candidates (confirm or rule out from code; do not guess): the strip remounting or recomposing per page change; thumbnails reloading or losing cached images; scroll re-centering animation resets; key changes; the 1.0.22 glass/transparency changes; the strip being a child of the pager rather than a stable viewer overlay; cache-key or request-identity changes that miss the thumbnail cache.

Also read, if they already exist, the independent investigation reports (they may still be in progress; use whatever is present, and do your own code reading regardless):
- /home/zyin/momento_refactor/INVESTIGATION_T52U_CODEX.md
- /home/zyin/momento_refactor/INVESTIGATION_T52U_GEMINI.md

Write your own investigation as well. Then update /home/zyin/dev/momento/docs/period_locate_design.md in place so it covers BOTH t51u and t52u in one document Codex can implement in a single 1.0.23 release. The t52u section must include:
- Root cause per client, with file paths and evidence
- Target behavior and concrete fix (files, what to change, how the strip stays mounted, how selection moves, how cached thumbnails paint with no flash)
- Tests, including a screen-recording or frame-sequence plan if feasible
- Screenshot / evidence plan. Output dirs remain /workspace/momento_shots/period_locate/ and /home/zyin/momento_refactor/period_locate/. t51u shots stay as already specified. For t52u, require before/after evidence of a left/right swipe in the viewer (screen recording or a frame sequence) on every client you change. If iOS cannot be captured on this Linux host, say so.
- What must not regress (t43u/t44u/t47u viewer behavior, t48u/t49u glass, t50u square tiles, zoom/pan, accessibility, safe areas)

Also write /home/zyin/momento_refactor/INVESTIGATION_T52U_reviewer.md with the investigation-only findings (root cause, candidate checklist, recommended fix, uncertainties).

Do not implement.
