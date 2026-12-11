You are designing only. Do not implement code, do not bump versions, do not commit, and do not start a second process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 10638781b824ec27696e750ac7ad1bf6cff0a5ee
Android currently shipping: 1.0.22
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

This is a follow-up to the just-shipped t48u/t49u/t50u glass chrome (docs/viewer_chrome_design.md, commit 1063878, APK 1.0.22). Stay consistent with those glass tokens. Do not reopen tile radius, filmstrip, or unrelated chrome.

Request t51u (user, verbatim):
"还要改下，web client的timeline view的下面的period selector选最左边和最右边的时候highlight没有cover到最左边，你看截图，还有就是locate me 图标和sandwich 按钮不同级高度，截图也有，应该改成sandwich按钮对称的位置"

The user said "web client", but the attached screenshots may actually be Android (or another mobile client). You must inspect the screenshots, then audit the current web, Android, and iOS implementations, and design a fix for every client that has either issue so the three clients stay unified.

Bug screenshots (look at these files closely):
1) /home/zyin/momento_refactor/t51u_period_selector.jpg
   Mobile-width timeline, dark theme, bottom Day / Week / Month / Year capsule between the hamburger (left) and search (right). The selected "Day" highlight pill is inset: a dark glass rim is visible to the left of the highlight, so the highlight does not reach the capsule's left end. The same inset will presumably appear on the right when "Year" is selected.
2) /home/zyin/momento_refactor/t51u_locate_me.jpg
   Map view. The circular Locate-me control at the bottom right sits noticeably higher than the hamburger/sandwich circle at the bottom left. They are not mirrored. A selected-cluster thumbnail sits near the hamburger; OpenStreetMap attribution is at the bottom right. Honor safe areas / gesture / navigation bars and do not collide with attribution or that thumbnail in a way that breaks the mirror.

Required visual outcome:
1) Period selector: when the first item (Day) or the last item (Year) is selected, the selected highlight must fill flush to that end of the outer capsule. The inner highlight pill should hug the capsule's end with a matching end radius, consistent with the existing iOS-style glass segmented control. Middle items (Week, Month) should keep a visually even highlight. Do not leave a gutter/padding gap at the selected end.
2) Map Locate-me must sit at the hamburger's exact mirror position: same control size, same bottom offset, and the same edge inset (right inset equals the hamburger's left inset), honoring safe areas. If a client currently uses a different size, bottom offset, or horizontal inset, make them match. Do not invent a new floating-button style; reuse the shared glass tokens and components from t49u.

Write a concrete design document to:
  /home/zyin/dev/momento/docs/period_locate_design.md

The document must include:
- Confirmation of which clients currently show each bug (web, Android, iOS), with file/component names and the current spacing/padding/offset math that causes it.
- The target layout math, specific enough that Codex can implement without inventing numbers: highlight flush behavior (how padding, track insets, and end radii work for first/last vs middle items); Locate-me mirror geometry (size, bottom offset, horizontal inset, safe-area rules, what to do about map attribution and any selected-cluster thumbnail).
- Per-client mapping: current vs target, files to change, and any shared tokens or layout constants to add or reuse.
- What must not regress: t48u/t49u glass look, t50u square mobile tiles, t43u/t44u/t47u viewer behavior, accessibility, safe areas, reduce-motion.
- Screenshot plan for later implementation. Output directories: /workspace/momento_shots/period_locate/ and /home/zyin/momento_refactor/period_locate/. Required shots: period selector with Day selected and with Year selected (before and after), and map with hamburger + Locate-me (before and after). Cover every client you change (web mobile and desktop if the web map/timeline show the issue; Android emulator; iOS source notes if iOS cannot be captured on this Linux host).
- Tests you want (layout/pixel assertions if feasible: highlight flush to capsule ends; Locate-me and hamburger share size, bottom, and mirrored insets).
- Out of scope: do not redesign the period labels, do not change period behavior, do not restyle non-floating chrome, do not move other map controls unless required for the mirror.

Be specific enough that Codex can implement without inventing tokens or offsets. Do not implement.
