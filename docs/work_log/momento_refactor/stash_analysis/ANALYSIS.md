# stash@{0} + wip_untracked analysis vs main 5ad39f5

Stash: `stash@{0}` "wip before origin/main ff 20261130-0104"
- WIP commit based on `acbfd99` (local main before fast-forward).
- Untracked parent `stash@{0}^3`.
- Stash itself was NOT dropped and must not be dropped until after this work is deployed.

`~/momento_refactor/wip_untracked/` holds copies of the 4 untracked files that differed from origin at fast-forward time. They are byte-identical to `stash@{0}^3`.

## Decision summary

No genuine unmerged code fixes remain. Do not apply the stash or copy wip_untracked onto main. Nothing is ambiguous enough to need a user decision except as noted (none).

## Tracked WIP (19 files vs acbfd99)

Intent of the local WIP, and status on current main:

1. **docker/Dockerfile** — COPY `apple-app-site-association` into `/app/static/.well-known/`. **Dropped (already on main).** File is identical to 5ad39f5.

2. **src/backend/app.rs** — Serve that file as `application/json`, treat it as a static asset even without a dot in the last path segment, and allow it on the public ingress allow-list. **Dropped (already on main).** Main also allow-lists later brand/webmanifest paths; the stash `matches!` line is just an older wrapping of the same `APPLE_ASSOCIATION_PATH` const. Tests in `tests/backend/app.rs` already cover GET/HEAD, content-type, and rejection of other `.well-known` paths.

3. **tests/backend/app.rs** — Tests for the association file. **Dropped (already on main).** All added assertions are present; leftover diff vs the stash tree is later main work.

4. **MomentoApplication.kt** — Provide `LocalSelectionDock` / `SelectionDockState` at the app root. **Dropped (already on main).**

5. **MomentoSelectionDock.kt** — Selection dock state + publish helper; allow zero selected count; disable clear when empty; horizontal scroll; replace CheckCircle/RadioButton with one circle + white check. **Dropped (already on main / superseded by glass).** Functional bits all landed. The one visual difference (stash filled the selected circle with `#007AFF`) was replaced on main by the branding-compliant dark fill `Color.Black.copy(alpha = 0.75f)` plus a white check, which `docs/branding.md` and the glass design require. Do not merge the blue fill back.

6. **MomentoSelectionDockTest.kt** — Allow `"0 selected"`, reject negative counts. **Dropped (identical to main).**

7. **ShellOverlay.kt** — Hide the timeline period dock while a selection dock is published; render `shell-selection-actions`. **Dropped (already on main).**

8. **AlbumsScreen.kt, DeduplicateScreen.kt, FacesScreen.kt, PlacesScreen.kt, TimelineScreen.kt, TrashScreen.kt, MomentoCollectionDetail.kt** — Thread `selecting=` into grids / publish the selection dock. **Dropped (already on main).** Remaining text diffs are glass typography/layout, not missing fixes.

9. **FaceSelectionPanel.kt** + instrumented test — Selection-panel behavior. **Dropped (identical to main).**

10. **MediaComponents.kt** — Add `selecting` so the selection mark shows for every tile in selection mode (not only already-selected ones), move mark to top-start, describe selected vs not. **Dropped (already on main).** Glass later added tile radius/scrim around the same behavior, so a naive line-diff looks different.

11. **ViewerScreen.kt** + **ViewerScreenTest.kt** — `viewerPlace()` (most specific non-blank city/state/country in the heading); back button; overflow menu (info/album/share/trash); tighter filmstrip. **Dropped (already on main).** Tests identical. Remaining hunks that do not match the stash literally are glass restyling of chrome that already includes `viewerPlace`, the menu, and the 52/32 dp filmstrip.

## Untracked in stash / wip_untracked

Most untracked files (docs, `apple-app-site-association`, `SelectionDockInstrumentedTest.kt`, etc.) are **identical to main** — they were committed on origin after `acbfd99` and arrived with the fast-forward. **Dropped (already on main).**

The four files that still differ (same in wip_untracked and stash^3) are **older local copies than main**. Merging them would regress origin fixes:

12. **.github/workflows/security.yml** — **Dropped (obsolete / would regress).** Stash re-adds `cargo audit --ignore` for RUSTSEC-2024-0436 and RUSTSEC-2026-0253 and drops the `src/common/Cargo.lock` audit. Main (5bf5f54 "Fix vulnerable dependency versions") audits backend, llm, and common with `--deny warnings` and no ignores.

13. **docs/android-client-code-audit.md** — **Dropped (cosmetic only).** Only trailing `\` vs two-space line breaks in the header. No technical change.

14. **docs/architecture/configuration.md** — **Dropped (stale vs 321874b).** Stash wording is the pre-fixture-fix description. Main documents the current behavior (generated templates, test credentials, replace-on-admin-reset-only).

15. **docs/architecture/media-pipeline.md** — **Dropped (stale vs 470df69 / 37440cf).** Stash says a missing preview path does not requeue completed metadata and that missing/changed bytes just fail the job. Main documents the repair-and-wait flow already deployed (queue metadata repair, wait without consuming a submission attempt, regenerate frames). Merging the stash doc would undocument a shipped fix.

## Not merged, no user decision needed

No schema or data-migration changes were in the stash. No leftover behavior change is still needed on 5ad39f5.
