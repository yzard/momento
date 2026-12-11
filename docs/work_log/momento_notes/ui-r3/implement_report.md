# Momento web sign out

Sign out now appears in the Security section of Account Settings, below the password form. The sidebar account link still opens `/settings`.

## Local commits

Work started on clean `main` at `179b7de39f53168c8170c87146ba463983c20348`.

| Order | Commit | Change |
| --- | --- | --- |
| 1 | `f8640fdc2b52fc6e0231e89b2f5218f557617c19` | Added the Settings button, confirmation dialog, and regression tests. The sidebar still offered logout at this commit. |
| 2 | `b410b8d7b42078a8c69623c09433d77ee2286168` | Removed the sidebar logout button, its icon import, and its callback. Updated the sidebar, layout, and header tests. |

## Interaction

The Sign out button includes the LogOut icon. It opens the existing confirmation dialog with the accessible title “Sign out?” and initial focus on Cancel. Tab and Shift+Tab cycle between the two actions. Cancel and Escape dismiss the dialog, keep the session, and return focus to the button. Confirming calls `useAuth().logout()` once.

## Verification

| Command | Result |
| --- | --- |
| `pnpm --filter @momento/web test Settings.test.tsx` | All 8 Settings tests passed before commit 1. |
| `pnpm --filter @momento/web lint` | Passed. ESLint reported one fast-refresh warning at line 7 of the unchanged GlassSurface.tsx. |
| `pnpm --filter @momento/web test` | All 387 tests passed across 94 files. |
| `pnpm --filter @momento/web format:check` | Passed. |
| `pnpm --filter @momento/web exec tsc -b` | Passed. |
| `pnpm --filter @momento/web build` | Passed. Vite exported the production assets to `dist/frontend/`. |

Playwright opened the built app in Chrome with a local fixture account. The desktop viewport measured 1440 × 900. The mobile viewport measured 390 × 844. The expanded sidebar, collapsed sidebar, and mobile sheet all offered the account link and lacked a logout button or link. Cancel and Escape sent zero logout requests. Confirmation from mobile sent one POST to the fixture session deletion endpoint, and the app opened `/login`.

## Source search

- `rg -in 'log\s*out|sign\s*out' src/frontend/components/layout` returned zero matches.
- `rg -il 'log\s*out|sign\s*out' src/frontend/components src/frontend/pages` returned only `src/frontend/pages/Settings.tsx`. Line 157 labels the button. Line 164 sets the dialog title, and line 175 calls logout on confirmation.
- `rg -n 'to="/settings"' src/frontend/components/layout/Sidebar.tsx` matched the account link at line 286.

## Changed files

`git diff --stat 179b7de..HEAD` listed six files.

```text
 src/frontend/components/layout/Sidebar.tsx        | 44 ++++++++--------------
 src/frontend/pages/Settings.tsx                   | 46 ++++++++++++++++++++---
 tests/frontend/components/layout/Header.test.tsx  |  2 +-
 tests/frontend/components/layout/Layout.test.tsx  |  2 +-
 tests/frontend/components/layout/Sidebar.test.tsx | 36 ++++++++++++------
 tests/frontend/pages/Settings.test.tsx            | 36 +++++++++++++++++-
 6 files changed, 116 insertions(+), 50 deletions(-)
```

The working tree is clean. Local main is two commits ahead of origin/main. No push, deployment, or version bump took place. Android, iOS, and backend files are untouched. `src/android/version.txt` contains `1.0.29`.

## Screenshots

| View | Image | Pixels |
| --- | --- | --- |
| Settings with Sign out visible | [Settings](shots/web-settings-sign-out.png) | 1440 × 900 |
| Open confirmation dialog | [Confirmation](shots/web-settings-sign-out-confirm.png) | 1440 × 900 |
| Expanded account footer | [Footer](shots/web-sidebar-footer-after.png) | 287 × 223 |
| Collapsed sidebar | [Rail](shots/web-sidebar-collapsed-after.png) | 80 × 900 |

## Skill files opened

- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/references/client-navigation.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/code-formatting/SKILL.md`

