# Admin User Management table

The Username column shows `admin` and its Reserved badge side by side. The Actions column shows Concurrency, Deactivate, and Delete. The Concurrency button uses “Generation concurrency for {username}” as its accessible name and tooltip. Deactivate and Delete stay disabled for the reserved account.

The table sizes its columns to their contents. Text stays on one line within each cell. The Actions cell wraps whole buttons when space is tight. Smaller side padding below the extra-large breakpoint gives the controls more room. The table scrolls horizontally if a value exceeds the available width.

## Local commit

Work started on clean `main` at `b410b8d7b42078a8c69623c09433d77ee2286168`. Git shows the following commits in order, oldest first.

| Commit | Subject |
| --- | --- |
| `f8640fdc2b52fc6e0231e89b2f5218f557617c19` | Add a confirmed Sign out action to web Settings |
| `b410b8d7b42078a8c69623c09433d77ee2286168` | Remove Sign out from the web sidebar footer |
| `5d25238ce1e83d606b14126b2941dc3edfbb3ae5` | Keep Admin user-management columns aligned |

The new commit contains only `src/frontend/components/admin/UserManagement.tsx` and `tests/frontend/components/admin/UserManagement.test.tsx`. The test locates the reserved account by row. It checks the column order, the username and badge in the first cell, and the three buttons in the last cell.

## Web verification

| Command | Result |
| --- | --- |
| `pnpm --filter @momento/web lint` | Passed. ESLint reported one existing fast-refresh warning in `GlassSurface.tsx` at line 7. |
| `pnpm --filter @momento/web test` | All 387 tests in 94 files passed, including the Sign out tests. |
| `pnpm --filter @momento/web format:check` | Passed. |
| `pnpm --filter @momento/web exec tsc -b` | Passed. |
| `pnpm --filter @momento/web build` | Passed. The build exported the web app to `dist/frontend/`. |

## Browser results

Playwright opened the built app in Chrome at `/admin/users` with three local fixture accounts. In all three views, the headers aligned with their cells. Each control fit inside its cell and the visible table. The reserved account’s Concurrency button opened its own dialog.

| Screenshot | Viewport | Table width | Actions per row |
| --- | --- | --- | --- |
| [Collapsed sidebar](shots/users-table-rail-collapsed.png) | 1440 × 900 | 1228 px | Three buttons on one line |
| [Expanded sidebar](shots/users-table-sidebar-expanded.png) | 1440 × 900 | 1020 px | Three buttons on one line |
| [Narrow desktop with expanded sidebar](shots/users-table-narrow.png) | 1024 × 900 | 620 px | Three buttons stacked in the Actions column |

A separate fixture used a long email address at the narrow width. The table scrolled 442 px horizontally to expose every action. The page fit the viewport.

## Skill files opened

- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/code-formatting/SKILL.md`

The worktree is clean. Local main is three commits ahead of origin/main. Android, iOS, backend, and version files are untouched. No push or deployment took place.
