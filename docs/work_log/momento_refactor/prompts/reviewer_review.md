You are reviewing the Momento repo at /home/zyin/dev/momento (branch main, commit 470df69).

Write a pragmatic code review to this exact file, overwriting if it exists:
  /home/zyin/dev/momento/docs/review_reviewer.md

Language: English is fine for the doc (code identifiers stay as-is). Be concrete and concise.

Scope:
- Backend: src/backend, src/common, and src/backend_llm only as it affects correctness/complexity of the running service.
- Web frontend: src/frontend
- Mobile clients may be mentioned when they share bugs or architecture issues with the above, but the primary request is frontend + backend review. Glance at src/android and src/ios for serious bugs that would affect the later redesign, and include those briefly.

Look for:
1. Real bugs: correctness, security, data loss, race conditions, authz, error handling, leaked resources, broken API contracts, test gaps that hide failures. Give severity: Critical / High / Medium / Low.
2. Unnecessarily complex architecture: duplicate abstractions, over-layering, dead code, confusing control flow, state that could be simplified. Propose a simpler design only when the change is practical to do in one implementation pass.

Rules:
- Keep the scope pragmatic. Prefer a short prioritized list of actionable fixes over an exhaustive audit.
- Cite file paths and, when useful, function or type names. No huge code dumps.
- Do not change application source code. Only write docs/review_reviewer.md (and you may mkdir docs if needed).
- Do not print, copy, or invent secrets, passwords, API keys, or signing material.
- Do not propose destructive production data migrations. If a fix would need one, flag it as requiring user approval.
- Do not try to commit, push, or deploy.
- Ignore generated build artifacts, node_modules, and dist/.
- Existing docs (docs/architecture, AGENTS.md, docs/plan.md) are context, not the deliverable. Do not rewrite them.

Suggested structure for docs/review_reviewer.md:
- Title, date (2026-11-30), reviewed revision (470df69)
- Executive summary (half page or less)
- Bugs, grouped by severity, each with: ID, area (backend/web/android/ios), symptom, evidence (path), recommended fix, risk if deferred
- Architecture / complexity issues, each with: ID, what's overly complex, simpler alternative, effort (S/M/L), whether it should be in the first implementation pass
- Recommended first implementation pass: a numbered, ordered list of fixes that gemini-4-neon can implement without a data migration or a rewrite. Exclude stylistic nits and large redesigns (the Apple glass redesign is a later, separate task).
- Out of scope / needs user decision

When the file is written, print a one-page summary of the highest-priority findings and the exact path of the doc, then exit.
