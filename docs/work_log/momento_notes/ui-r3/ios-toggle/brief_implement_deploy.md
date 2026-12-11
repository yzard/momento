# iOS rail toggle fix + deploy (Codex astra, gpt-6.2-astra)

Repo: ~/dev/momento at 5d25238 (= origin/main, clean). Web Sign out + User Management already deployed as 5d25238. This job adds the iOS toggle fix, then deploys.

Follow design exactly: ~/momento_notes/ui-r3/ios-toggle/design.md

## Installed skills — USE THESE
~/.codex/skills (canonical ~/dev/skills). Load:
- write-swift
- apple-design
- add-modify-codebase
- general-coding
- code-formatting
- docker-build (for the deploy half)
List exact skill files opened.

## Part 1 — Implement (local commit, no push yet until verify)
Apply design edits A–C:
1. MainShell.swift: replace inline toggle with `toggleRailCollapsed` using `Transaction(animation: nil)` + `disablesAnimations = true` + `withTransaction`.
2. NavigationDrawer.swift: keep existing `.transaction { $0.animation = nil }` and add `.id(collapsed)` last on the toggle Button.
3. PhysicalBrowsingTests.swift: add the frame-width assertion in verifyNavigationFooter after the existing minY assert.

Do NOT change Android/web. Do NOT bump Android version (stays 1.0.29).
Do NOT try to build iOS. Run the Python fixture test if still present as a sanity check only.
Commit: `Fix iOS rail toggle stale collapse label`
Write ~/momento_notes/ui-r3/ios-toggle/implement_report.md and implement_status.txt (OK/FAIL + sentence) with SHA, files, why the fix should stop clipped/stale content, skills opened.

## Part 2 — Deploy (after the commit)
Same standard process. FINAL_SHA = the new commit. SHORT = 7-char. TAG=20261206-$SHORT
1. Push origin/main fast-forward only (no force). Wait for rust-audit + frontend-audit.
2. NEW rollback tag BEFORE build: zhuoyin/momento:rollback-20261206-5d25238
   Current prod image: sha256:7d0fa93a6813ccad339ad13ed8c9544483b833f633f82af3e812f748d3e10fed (= 20261206-5d25238 / latest)
   Tag on Arch and NAS. Do NOT delete rollback-20261206-179b7de or rollback-20261206-70a748c on Arch.
3. Build API-only (BUILD_LLM=false), keystore /home/zyin/signs/momento-client-signing. Version stays 1.0.29. Release cleanup of dist/android/debug is EXPECTED — copy any debug apk to ~/momento_notes/ui-r3/artifacts/ first if present.
4. docker save TAG+latest | ssh nas docker load
5. ssh nas 'docker compose -f /data/docker/6_photo.yaml up -d --pull never --force-recreate --no-deps momento-api'
6. Health: GET / /login /settings 200; unauthenticated POSTs 401; public APK sha256 vs previous (report CHANGED/UNCHANGED); confirm Settings Sign out still in served JS; container healthy.
7. Push Hub dated + latest; NAS keep only latest. Never delete Hub tags, never touch Caddy, never print secrets, never delete protected DB snapshots.

Write ~/momento_notes/ui-r3/ios-toggle/deploy_report.md and ~/momento_notes/ui-r3/ios-toggle/deploy_status.txt.
Logs under ~/momento_notes/ui-r3/ios-toggle/deploy/ (mkdir).
