You are designing only. Do not implement code, do not bump versions, do not commit, and do not start a second process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 270275f424675bb880052c36a07a4459959be936
Android currently shipping: 1.0.21
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

Request t48u (user, verbatim):
"还有在media player的下面的media slider, 不应该有明显的带边框的背景, 还有所有浮动按钮的文字以及毛玻璃效果颜色应该给我贴的截图相似:
这个效果应该是web和mobile client都统一"

Reference screenshot (look at this file closely and match it):
/home/zyin/momento_refactor/viewer_reference_ios_photos.png

It is an iOS Photos viewer in dark mode. It shows:
- Circular dark translucent frosted back (<) and more (…) buttons at the top corners.
- A centered capsule title pill with bold white place name "Rego Center" and a smaller white/grey "August 6 6:42 PM".
- Bottom: a borderless thumbnail filmstrip floating directly over the black background, with no panel, border or background.
- Bottom controls: a circular share button, a capsule grouping heart / info / adjust, and a circular trash button. All are dark translucent glass with white SF-style icons, subtle, with no visible hard borders.

Goal: on web, Android and iOS, in the viewer/media player:
1. Remove the obvious bordered background panel behind the bottom media slider/filmstrip.
2. Restyle ALL floating buttons/controls in the viewer to match the reference: dark translucent glass fill, white icons and text, title/date capsule style, grouped capsule for the middle actions, circular single buttons, and the same blur/tint colors. Use the same tokens across clients so the look is unified.
3. Consider whether light mode should keep this same dark glass over media; the iOS Photos viewer uses dark glass in the viewer. You must decide and document that decision.

Write a concrete design document to:
  /home/zyin/dev/momento/docs/viewer_chrome_design.md

The document must include:
- Visual goals and a token table (fill, blur, tint, text, icon, pressed, disabled, sizes, radii, spacing, typography) that web, Android, and iOS will share.
- Your light-mode decision and rationale.
- Per-client mapping: current viewer chrome vs target (filmstrip, top back/more, title/date pill, bottom action cluster, any other floating controls). Name the existing components/files.
- What must not regress: t43u placeholder geometry, t44u cache-first preview, t47u full-viewport aspect-fit, zoom/pan, accessibility, safe areas / gesture bar, reduce-motion.
- Screenshot plan for later implementation: web viewer light/dark, mobile + desktop; Android emulator viewer. Output directory /workspace/momento_shots/viewer_chrome/ and also /home/zyin/momento_refactor/viewer_chrome/.
- Tests you want (visual/layout assertions if feasible).
- Out of scope (do not redesign the whole app chrome, only the media viewer/player).

Be specific enough that Codex can implement without inventing tokens. Do not implement.
