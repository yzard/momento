# Momento web Sign out move — implement (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento at 179b7de (= origin/main, clean). Read AGENTS.md. Web-only change.
User (verbatim): 「先在网页版 Settings 里加 Sign out，再从侧边栏去掉」

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills/<name>/SKILL.md; AGENTS.md wins). Load and follow:
- add-modify-codebase (and references/client-navigation.md if relevant)
- project-structure
- general-coding
- code-formatting
No dedicated React skill exists. Do not invent skills. Do not load apple-design/write-swift/animation/wiki/grilling/sql/REST/fastapi/docker-build here.
List the exact skill files you opened in the report.

## Rules
- Do NOT push, deploy, or bump any version. Android/iOS source must NOT change. src/android/version.txt stays 1.0.29.
- No backend changes. Never print credentials. Android/Docker not needed in this job.
- Set TMPDIR/TEMP/TMP to absolute build/tmp (mkdir -p).
- Do the work in TWO local commits on main, in this order (so web is never left without a sign-out path):
  Commit 1: add Sign out to web Settings (src/frontend/pages/Settings.tsx + tests). Sidebar untouched.
  Commit 2: remove Sign out (the Logout icon button, LogOut import, and any now-unused code/props) from the sidebar footer in src/frontend/components/layout/Sidebar.tsx, update tests.
- Do not change anything else in the sidebar (arrows, rail, toggle, account avatar link to /settings stay).

## Commit 1 spec
- Add a Sign out control to the web Settings page, in the account area (look at how Settings.tsx is laid out; put it with the account/user info or password section, clearly labeled "Sign out").
- Match the Android pattern (src/android .../feature/settings/AccountSettingsSection.kt:52-78): a Sign out button with a LogOut icon; clicking opens a confirmation dialog titled "Sign out?" with Cancel and a confirm "Sign out" action; only confirm calls useAuth().logout(). Cancel keeps the session. Use the web app's existing dialog/modal component if one exists (search components/ui); do not add a new dependency. Keyboard accessible (focus, Escape cancels), proper roles/aria.
- Tests (tests/frontend/pages/Settings.test.tsx): Sign out button present; click opens confirmation; Cancel does not call logout; confirm calls logout exactly once.
- Tests must follow existing patterns; keep AuthContext mock style used in existing Settings tests.

## Commit 2 spec
- Remove the Logout button from SidebarAccountControls in Sidebar.tsx (the avatar/name link to /settings stays), drop the unused LogOut import and the unused `logout` destructure, and fix layout so the account row still looks right (name/avatar left, nothing dangling).
- Update tests/frontend/components/layout/Sidebar.test.tsx (and Layout/Header tests if they reference Logout): assert no "Logout"/"Sign out" control exists in the sidebar (expanded and collapsed, desktop and mobile sheet) and the account link to /settings still exists.
- Confirm by grep that web still has a sign-out path (Settings) and nothing else references the removed code.

## Verify (all must pass)
pnpm --filter @momento/web lint; test; format:check; exec tsc -b; build.

## Screenshots (Playwright on built app with a local fixture as you did for ui-r2 web shots; see ~/momento_notes/ui-r2/shots/web-*.png and the previous implement log for how) into ~/momento_notes/ui-r3/shots/:
- web-settings-sign-out.png (Settings with Sign out visible)
- web-settings-sign-out-confirm.png (confirmation dialog open)
- web-sidebar-footer-after.png (expanded sidebar footer, no Sign out)
- web-sidebar-collapsed-after.png if practical
Best effort; if Playwright is impractical, say so.

## Report
Write ~/momento_notes/ui-r3/implement_report.md and ~/momento_notes/ui-r3/implement_status.txt (OK/FAIL + sentence): starting SHA, the two commit hashes + what each changed, files changed, how Sign out works (dialog), grep proof of no remaining sidebar sign out and a remaining Settings path, test results, screenshot paths, skills opened, confirmation nothing pushed and Android/iOS untouched (git diff --stat 179b7de..HEAD must list only src/frontend and tests/frontend).
