You are expanding an existing design only. Do not implement code, do not bump versions, do not commit, and do not start a second concurrent process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 270275f424675bb880052c36a07a4459959be936
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

A first design pass for t48u should already exist at:
  /home/zyin/dev/momento/docs/viewer_chrome_design.md

Read that file, the reference screenshot /home/zyin/momento_refactor/viewer_reference_ios_photos.png, and the current app, then UPDATE the same design document in place (do not create a second design file). Add a clearly marked section for t49u. Keep t48u viewer decisions unless they conflict; if they do, resolve the conflict and say so.

New scope (t49u, user verbatim): "包括sandwich浮动按钮, 所有浮动按钮都应该改成同样的样式"

The restyle is not limited to the media viewer. EVERY floating button app-wide on web, Android and iOS must use the same iOS-Photos-style glass: dark translucent glass, white icons and text, circular for single buttons and capsule for groups, with the same tokens. This includes:
- The hamburger/menu ("sandwich") floating button
- FABs, the map Locate-me button, and floating back/close buttons
- Floating toolbars, selection-mode action bars, and any other overlay buttons

Requirements for the updated design:
1. Centralize this in one shared floating-button component/token set per client, and list every usage that must be migrated (search the code; do not guess). Name files and component identifiers.
2. Reuse the same token table already decided for the viewer (fill, blur, tint, text, icon, pressed, disabled, sizes, radii). If a size variant is needed (e.g. map locate vs hamburger vs viewer back), define named variants, not ad-hoc colors.
3. Reaffirm or revise the light-mode decision now that this is app-wide, not only over a black photo. Document clearly: does light mode still use this same dark glass for floating overlays everywhere, or only over media? The iOS Photos viewer uses dark glass over media; hamburger/FABs also appear over light timelines and maps. Make an explicit, consistent decision and justify it.
4. Non-floating chrome (regular app bars, list rows, settings form controls, in-content buttons) stays out of scope unless it is actually an overlay/FAB. Say what is excluded.
5. Note safe-area, elevation/z-order, scrims, and accessibility (contrast of white icons on glass over both dark photos and light library backgrounds).
6. Update the screenshot plan to also cover the hamburger, a FAB or selection bar, and the map locate-me button, in light and dark, on web (mobile + desktop) and Android emulator. Output directories remain /workspace/momento_shots/viewer_chrome/ and /home/zyin/momento_refactor/viewer_chrome/.
7. Keep t43u/t44u/t47u viewer behavior out of regression.

Write the complete updated design to /home/zyin/dev/momento/docs/viewer_chrome_design.md. Do not implement.
