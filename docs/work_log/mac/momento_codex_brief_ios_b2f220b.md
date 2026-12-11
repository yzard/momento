# Momento iOS quick retest @ b2f220b (MacBook Pro)

Do ALL build/test/simulator work yourself. No confirmation questions.
NEVER commit, NEVER push, NEVER deploy, NEVER contact Arch. No Claude Code.
Prefer ~/.codex/skills (write-swift, apple-design, general-coding) when relevant.
Authoritative report: `/Users/zyin/dev/momento_verify_b2f220b_shots/REPORT.md` (write incrementally).
Work logs: `/Users/zyin/dev/momento_verify_b2f220b_work/`. CLI last message = short summary only.

## State (supervisor already done)
- Checkout `/Users/zyin/dev/momento`, main, HEAD = `b2f220b57173655b8c3c4d91141e48a880a50597` (“Fix iOS rail toggle closure for Xcode 27.2”). Tree CLEAN, on origin/main.
- `git diff --stat afd6fcb..HEAD` is ONLY `src/ios/App/MainShell.swift | 5 +++--` (the prior Xcode 27.2 toggleRail typing workaround, now upstream).
- Stash `stash@{0}: On main: ios-7553fca-local-fixes` MUST remain; DO NOT apply or drop.
- Xcode 27.2 / xcodegen present. Create a disposable iPad Pro 13" (M5) sim for the spot check; delete it at the end. iPhone 17 Pro may be used by `./build_ios.sh verify`.
- Prior helpers (reference only): `/Users/zyin/dev/momento_verify_afd6fcb_work/VerificationAFDTests.swift` and capture.sh. A temporary UITest under tests/ios/UI/App/ is OK if REMOVED before finish so `git status --short` is empty and stash intact.
- Fixture: tests/ios/UI/fixture_server.py (ios-test / fixture-only). No real credentials. TMPDIR under build/tmp per AGENTS.md.

## Step A — compile + verify with NO local fixes (do NOT apply stash)
Run `./build_ios.sh verify` on Xcode 27.2, tee to `/Users/zyin/dev/momento_verify_b2f220b_work/verify.log`.
It MUST compile cleanly on untouched HEAD (the MainShell typing fix is in this commit). If it does not compile, stop, report the error, and do not invent extra fixes unless truly required — then report the exact diff and do not drop the stash.
Expected test result, matching last run: only the known LaunchTests mapCluster.fixture failure (Asia vs NY); ideally **97 passed, 1 failed, 5 skipped** (distinct). Report python counts, distinct passed/failed/skipped, parameterized counts if different, ANY other failure, and the xcresult path.

## Step B — iPad spot check (one collapse + one expand)
On a disposable iPad Pro 13" (M5) sim, sign in via the fixture only. On the permanent rail (start expanded if needed):
1. Tap `navigationRailToggle` to collapse; take a screenshot IMMEDIATELY (no sleep between tap and `XCUIScreen.main.screenshot` / `xcrun simctl io <udid> screenshot`).
2. Tap again to expand; immediate screenshot again.
Keep the pointer still over the toggle. Filenames:
- `/Users/zyin/dev/momento_verify_b2f220b_shots/ipad-collapse-immediate.png`
- `/Users/zyin/dev/momento_verify_b2f220b_shots/ipad-expand-immediate.png`
Also write JPEG previews <1.5MB: `preview-ipad-collapse-immediate.jpg`, `preview-ipad-expand-immediate.jpg`.
PASS only if there is no clipped “Co…” remnant and no stale chevron (expanded must show the full “Collapse navigation” label; collapsed is icon-only `>` by design — a missing “Expand navigation” text is NOT a failure). Record toggle.label immediately after each tap, plus rail/toggle widths if easy.

## Wrap-up
- `git status --short` empty; stash still `ios-7553fca-local-fixes`; record full HEAD SHA.
- Delete disposable sims; shut down booted sims you used; kill fixture servers. Confirm no Booted / no fixture_server.
- REPORT.md: SHA, diff stat afd6fcb..HEAD, tree/stash, build/test counts + xcresult path, spot-check PASS/FAIL with evidence, screenshot paths. No local fixes expected; if any, full diff and NOT PUSHED.
