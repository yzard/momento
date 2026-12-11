You are expanding an existing design only. Do not implement code, do not bump versions, do not commit, and do not start a second concurrent process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 270275f424675bb880052c36a07a4459959be936
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

A first design pass for t48u should already exist at:
  /home/zyin/dev/momento/docs/viewer_chrome_design.md

Read that file, the reference screenshot /home/zyin/momento_refactor/viewer_reference_ios_photos.png, and the current app, then UPDATE the same design document in place (do not create a second design file). Add clearly marked sections for t49u and t50u. Keep t48u viewer decisions unless they conflict; if they do, resolve the conflict and say so.

## t49u (user verbatim)
"包括sandwich浮动按钮, 所有浮动按钮都应该改成同样的样式"

The restyle is not limited to the media viewer. EVERY floating button app-wide on web, Android and iOS must use the same iOS-Photos-style glass: dark translucent glass, white icons and text, circular for single buttons and capsule for groups, with the same tokens. This includes:
- The hamburger/menu ("sandwich") floating button
- FABs, the map Locate-me button, and floating back/close buttons
- Floating toolbars, selection-mode action bars, and any other overlay buttons

Requirements:
1. Centralize this in one shared floating-button component/token set per client, and list every usage that must be migrated (search the code; do not guess). Name files and component identifiers.
2. Reuse the same token table already decided for the viewer (fill, blur, tint, text, icon, pressed, disabled, sizes, radii). If a size variant is needed (e.g. map locate vs hamburger vs viewer back), define named variants, not ad-hoc colors.
3. Reaffirm or revise the light-mode decision now that this is app-wide, not only over a black photo. Document clearly: does light mode still use this same dark glass for floating overlays everywhere, or only over media? The iOS Photos viewer uses dark glass over media; hamburger/FABs also appear over light timelines and maps. Make an explicit, consistent decision and justify it.
4. Non-floating chrome (regular app bars, list rows, settings form controls, in-content buttons) stays out of scope unless it is actually an overlay/FAB. Say what is excluded.
5. Note safe-area, elevation/z-order, scrims, and accessibility (contrast of white icons on glass over both dark photos and light library backgrounds).
6. Update the screenshot plan to also cover the hamburger, a FAB or selection bar, and the map locate-me button, in light and dark, on web (mobile + desktop) and Android emulator.

## t50u / AL-12 (user verbatim)
"还有mobile client的所有timeline的media 平铺视图之前每个media是没有圆角的, 新版的有了, 应该改成没有圆角的"

In the mobile clients (Android, plus iOS source for parity), every timeline/grid media tile view now has rounded corners (a regression) — make all media grid tiles square-cornered again (corner radius 0), like before.

Requirements:
1. Search the code and find which commit introduced the rounding. Cite the commit, files, and the current radius.
2. Check every grid that shows media (timeline, albums, faces/places detail grids, search results, trash, map media, duplicates, and any other media tile grid). List each and the change required.
3. Web: say whether web tiles already have or lack rounding, and whether they should stay as-is or also go to radius 0 for parity. The user asked about mobile clients; do not silently change web unless you find it was also a regression and document the decision.
4. This is a radius-0 tile correction, not a redesign of the tile contents. Do not reintroduce rounding on media grids as part of the glass-button work.
5. Screenshot plan must include at least one Android (and web if useful) timeline/grid shot in /workspace/momento_shots/viewer_chrome/ and /home/zyin/momento_refactor/viewer_chrome/ showing square-cornered tiles.

Also keep t43u/t44u/t47u viewer behavior out of regression. Update tests you want (layout/radius assertions if feasible).

Write the complete updated design to /home/zyin/dev/momento/docs/viewer_chrome_design.md. Do not implement.
