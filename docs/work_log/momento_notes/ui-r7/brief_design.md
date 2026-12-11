# Momento UI R7 — Android design/investigation only (Claude Code)

Repo: ~/dev/momento at 89157cea516a699588b52841a76787c3af22b237 (= origin/main = production, Android 1.0.31, clean). Read AGENTS.md.
Do NOT edit source. Do NOT commit, push, or deploy. No iOS or web work. Do not contact any other machine.
Write findings to ~/momento_notes/ui-r7/design.md and one-line status to ~/momento_notes/ui-r7/design_status.txt (OK/FAIL + sentence).
If any item truly requires a shared/iOS/web change, say so explicitly in design.md under "SHARED CHANGE NEEDED" and do not design around it silently.

## Installed skills — USE THESE
~/.claude/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins). Load:
- general-coding
- project-structure
- add-modify-codebase/references/client-navigation.md (navigation contracts matter here: keep pages/MapView mounted, no remount keys)
- code-formatting only if relevant
No Android/Compose skill exists; do not invent skills. Do not load write-swift/apple-design/animation/wiki/grilling/sql/docker/REST.
List exact skill files opened in design.md.

## Four Android-only items (user tested on a physical Samsung Z Fold, live 1.0.31)

1) Unfolded collapsed rail arrows: expanded 280dp pane shows a right arrow (or chevron for expandable items) on every top-level item; collapsed 80dp rail only shows one on some items. Make the collapsed rail consistent: every top-level item shows its arrow the same way the pane does. Find exactly why some items lack it (e.g. RailItem only draws for groups, or for items with submenu). Recall the earlier rule: no-submenu items always RIGHT arrow (never toggles; tap navigates); items with submenu show down/right chevron that toggles.

2) Unfolded Map title: remove the floating dark-glass capsule from b809ce0 (MomentoPageHeaderStyle.FLOATING). No capsule and no frosted band, just the title. Keep legible over tiles without a background if possible (e.g. text shadow). Propose exact typography + shadow (color, alpha, offset, blur) for light and dark, and how to keep the BACKDROP style for other pages. Consider whether FLOATING should become a bare-title style (rename if appropriate; no compatibility shims).

3) Unfolded portrait should always show the permanent sidebar (rail/pane with same toggle + persistence), like landscape. Today portrait falls back to the modal drawer. Current breakpoint: `permanentNavigation(widthDp, heightDp)` = `widthDp >= 840 || (widthDp >= 600 && widthDp > heightDp)` in MainShellState.kt, from LocalConfiguration. Investigate a signal that distinguishes the unfolded inner display (e.g. smallestScreenWidthDp >= 600, which is ~ inner Fold both orientations but excludes phones and the cover screen; or androidx.window FoldingFeature/posture; or equivalent) without giving normal phones a permanent rail. Check what dependencies exist (androidx.window present or not; avoid adding heavy deps unless needed). Give Fold inner / cover / typical phone / tablet dp numbers and show the proposed predicate's truth table. Account for split-screen / multi-window where screenWidthDp shrinks. Update MainShellStateTest expectations and AdaptiveNavigationInstrumentedTest (the R6 H1 test asserted portrait 750×832 -> modal; that contract flips).

4) Folded cover hamburger drawer must match the unfolded landscape expanded sidebar: same style, colors (content-background blend, no glass), arrows (same per-item arrows/chevrons), and open/close animation. Reuse the same pane composable so they cannot drift. Keep what a modal needs (scrim/tap-outside dismissal/back) unless it clashes; decide and report what to keep. This overrides the earlier R4 "modal drawer stays glass" decision for Android only (iOS/web unchanged). Explain how animation parity is achieved (e.g. same width/slide; the permanent pane's expand/collapse vs modal open/close — define what "match" can realistically mean and pick a concrete approach; e.g. both use the same horizontal slide/width animation spec).

## Also
- Note existing tests covering rail/pane/drawer/glass that change (AdaptiveNavigationInstrumentedTest, MomentoPageScaffoldInstrumentedTest floating capsule test, MomentoThemeTest, R4 phone-drawer-differs assertion which flips).
- Screenshot plan (BEFORE at 89157ce product code, AFTER) via the existing instrumented saveScreenshot mechanism at density 1 with forced windows. Approximate sizes: unfolded inner landscape ~ 1024×713 dp (as used before) — also propose a Fold-inner-like landscape and portrait pair (e.g. ~ 880×780 / 780×880, or the real Z Fold inner dp you determine); folded cover ~ 411×914 or narrower cover-like (e.g. 344×882). Required coverage: collapsed rail arrows light+dark; Map title; unfolded portrait sidebar; folded drawer side-by-side with unfolded expanded pane (style/arrows), plus an animation parity evidence (e.g. mid-animation frames of both). Names under ~/momento_notes/ui-r7/shots/ and labeled BEFORE|AFTER composites under ~/momento_notes/ui-r7/cmp/ (ImageMagick, label strips, trap cleanup). Include a side-by-side folded-drawer|unfolded-pane composite for BEFORE and for AFTER.
- Implement constraints for Codex: local commits only on top of 89157ce (no push/deploy/force); bump Android to 1.0.32 / 1000032 in a separate version.txt-only commit; Android build/test only via ./build_android_client.sh (Docker) with TMPDIR/TEMP/TMP = absolute $PWD/build/tmp; no iOS/web edits; no release APK; run verify + instrumented-test and record counts and any pre-existing failures.

Write a precise Codex file list (exact files, functions, API changes, what not to touch).
