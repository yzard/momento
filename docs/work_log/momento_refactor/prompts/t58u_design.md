You are designing only. Do not implement code, do not edit source files other than the design document named below, do not bump versions, do not build, do not commit, and do not start a second process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): adef50ca9880ab7a743b442d87131b0b2213b4ed
Android currently shipping: 1.0.23
Do not touch /home/zyin/dev/momento-security-ci. Keep git stash@{0} untouched.
Another unrelated task (receipt_master NAS cleanup) is running on this machine; do not touch /home/zyin/receipt_master_cleanup or any receipt_master files or containers.

Request t58u (user, verbatim):
"还有另外一个事情, momento的web版本的这个时间背景太没有apple design的品味了, 改掉它

还有就是momento的图标, 中间的风车有些图标小, 有些图标大, 例如android的app图标里的风车就大, 但是web的图标里的风车就小, 应该保持一致的比例, 而且风车应该比较大且突出"

User screenshots (look at both closely):
1) /home/zyin/momento_refactor/t58u/web_time_background.png
   Momento web Photos timeline, dark theme. Title "Photos", a search field, a Day period control, then a date section header "Monday, November 23, 2026" with "13 items" on a heavy, flat, opaque black slab, then a row of photo tiles. The user says this time/date background has no Apple design taste and must change.
2) /home/zyin/momento_refactor/t58u/app_icon.png
   A white rounded-square icon on black with a colorful 6-blade pinwheel in the center. The user says the pinwheel is inconsistently sized across surfaces: large on the Android launcher icon, small on the web icon. It must use one consistent proportion everywhere, and the pinwheel should be relatively large and prominent.

Part 1 — web timeline date/time header:
- Audit the current web date section header (component, styles, sticky behavior, tokens) on desktop and mobile widths, light and dark theme. Name the files.
- Design an Apple Photos–like treatment: refined typography hierarchy (date title vs. secondary item count), spacing, and material. It must not be a flat heavy opaque black slab. Stay consistent with existing Momento Apple UI decisions: gradient frosted-glass title bars (semi-transparent at the top fading to fully transparent below); floating chrome uses the same dark semi-transparent frosted glass (see docs/viewer_chrome_design.md and docs/period_locate_design.md and any glass tokens). Decide sticky vs. non-sticky behavior and how it layers with the page title bar while scrolling. Give exact tokens (font size/weight/tracking, colors with alpha, blur, gradient stops, paddings, heights) for light and dark theme, desktop and mobile. Reuse existing tokens where possible; name any new token.
- Decide whether Android/iOS timeline date headers need the same treatment for parity, or explicitly leave them out of scope with a reason (the user complaint is about web).
- Must not regress: mobile media tiles have no rounded corners (t50u); period selector highlight flush to the capsule ends (t51u); map Locate-me mirrors the hamburger (t51u); viewer filmstrip must not flicker (t52u); t48u/t49u glass look; accessibility (contrast, headings semantics), reduce-transparency/reduced-motion fallbacks.

Part 2 — icon pinwheel consistency:
- Audit EVERY icon asset in the repo: Android launcher (adaptive icon foreground/background/monochrome XML or PNG, mipmap densities, round icons, play store icon), web (favicon.ico/svg/png, apple-touch-icon, PWA manifest icons including maskable, any in-app logo used as the app icon), iOS AppIcon asset catalog and any SVG/PDF sources, and any generator scripts or master SVGs. For each, measure the pinwheel's visible diameter as a fraction of the full icon canvas (and of the platform safe zone where relevant, e.g. Android adaptive 108dp canvas / 66dp safe zone, maskable 80% safe area). Put this in a table.
- Pick ONE target proportion so the pinwheel is relatively large and prominent and looks the same across surfaces. Account for platform masks: Android adaptive icons get cropped by launcher masks; web maskable icons need the safe area; favicon at 16/32 px needs to stay legible; iOS applies its own corner mask. Specify the exact target (e.g. pinwheel diameter = X% of the visible rounded-square tile; for Android adaptive foreground, Y% of the 108dp canvas so it lands at X% of the masked icon). Specify the white tile, corner radius treatment, and padding per surface.
- Specify a single master source (prefer one SVG) and how every asset is regenerated from it (tool, sizes, file paths), so the proportion cannot drift again. If a generator script exists, extend it; otherwise specify one to add.
- Name every file to change.

Write the design to:
  /home/zyin/dev/momento/docs/date_header_icon_design.md

Also include:
- A screenshot/evidence plan for implementation: before/after web timeline date header (desktop and mobile widths, light and dark), and a contact sheet of all icon assets before/after at their real sizes plus an overlay showing the pinwheel proportion. Output directories: /home/zyin/momento_refactor/t58u/ (Arch) — /workspace may not be writable on this host.
- Tests to add (e.g. web component/visual assertions for the header material; an icon test that measures pinwheel bounding box ratio across generated assets).
- Release impact: which clients change (web always ships with the API image; Android changes only if launcher icon resources change; iOS source-only on this host).
- Out of scope.

Be specific enough that Codex can implement without inventing tokens or proportions. Do not implement.
