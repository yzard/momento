# Momento Admin User Management table layout — implement (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento. Local main is already TWO commits ahead of origin/main:
- f8640fd Add a confirmed Sign out action to web Settings
- b410b8d Remove Sign out from the web sidebar footer
Working tree should be clean. Do NOT amend those commits. Add ONE new commit for this table fix, then stop (no push/deploy in this job — a follow-up deploy brief will cover both Sign out and this table together).

User (verbatim): 「但是我没看到这个用户名，把这个表的格式规整好」
Context: Admin → User Management, especially with the sidebar collapsed. The reserved admin row looks broken: “Generation concurrency” wraps under the username so “admin” is hard or impossible to see, and the Reserved badge sits under that button text. The user thought it was another account. Actions (Deactivate) are also clipped.

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins). Load:
- add-modify-codebase
- project-structure
- general-coding
- code-formatting
Do not invent skills. List exact skill files opened in the report.

## Rules
- Web-only. Do NOT touch Android/iOS, version.txt, backend. Do NOT push or deploy. Do NOT bump Android version.
- Set TMPDIR/TEMP/TMP to absolute build/tmp.
- Keep a way to sign out (already on Settings). Do not reintroduce sidebar Sign out.

## Fix (src/frontend/components/admin/UserManagement.tsx UsersTable)
Current table: hairline overflow-x-auto, table w-full min-w-[780px], Actions is a flex row of three buttons including the long label "Generation concurrency". That label spills / wraps so the reserved admin username is hard to see.

Requirements:
1. Columns stay in place: Username (with Reserved badge), Email, Role, Status, Actions. Username must stay visible.
2. "Generation concurrency" must read as an action in the Actions column, not as a second name under Username.
3. Action labels must not wrap into other columns when the rail is collapsed or the window is narrow.
4. Acceptable tactics (pick what keeps the row regular): wrap INSIDE the Actions cell only; shorten the label (e.g. "Concurrency" with title/aria-label still "Generation concurrency for {username}"); horizontal scroll (already have overflow-x-auto — keep/strengthen it); column min-widths / whitespace-nowrap on Username/Email/Role/Status; Actions column with a min-width and flex-wrap or stacked buttons.
5. Reserved badge stays next to the username (same cell), readable, not under action text.
6. Check both expanded and collapsed sidebar and a reasonably narrow desktop width (~1024 or less content area).

Update tests/frontend/components/admin/UserManagement.test.tsx:
- Assert the reserved admin username text is visible / present in the Username column area.
- Assert "Generation concurrency" (or the shortened accessible name) is a button whose accessible name still conveys generation concurrency, and that Deactivate for the reserved row is disabled as today.
- Add a layout-oriented assertion if practical (e.g. username text content in the first cell of the reserved row; action buttons are inside the last cell). Prefer role/name queries over brittle CSS.

## Verify
pnpm --filter @momento/web lint; test; format:check; exec tsc -b; build. All must pass (including the existing Sign out tests).

## Screenshots into ~/momento_notes/ui-r3/shots/
- users-table-rail-collapsed.png (Admin User Management with sidebar collapsed; reserved admin row clear)
- users-table-sidebar-expanded.png (same with expanded sidebar)
- users-table-narrow.png if practical (narrow desktop / forced narrow content)
Use Playwright + local fixture as before.

## Commit
One clear commit on local main, e.g. `Keep Admin user-management columns aligned`.
Do not include Sign out files unless a tiny test fix is required (should not be).

## Report
~/momento_notes/ui-r3/table_report.md and ~/momento_notes/ui-r3/table_status.txt (OK/FAIL + sentence): starting SHA (should be b410b8d), new commit hash, files changed, what layout tactic you used (short label? wrap in Actions? min-widths?), test results, screenshot paths, skills opened, confirmation Android/iOS/version untouched and nothing pushed. Also confirm git log shows the two Sign out commits still present before this new one.
