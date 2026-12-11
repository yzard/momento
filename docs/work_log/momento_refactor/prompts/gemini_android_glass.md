You are implementing the Android glass/translucency plan in /home/zyin/dev/momento, branch main, HEAD 4721a45.

Implement the plan EXACTLY as written in:

  /home/zyin/dev/momento/docs/android_glass_plan.md

That document is the contract. Follow its primitive changes, enablement rules, tokens, per-screen work, files to touch, and test plan.

## Constraints

- Android only (plus the Android-specific sentences in docs/apple_glass_design.md and docs/branding.md that the plan lists). No backend, iOS, or web feature work. No schema or data migration.
- No production deploy, no git commit, no push.
- Do not bump versionName or src/android/version.txt.
- Do not add a third-party blur library, RenderScript, or a screenshot framework.
- Honor branding: neutral black/white/gray; semantic colors only for destructive/status; selection mark is one circle with a white check.
- Build and test Android only through `./build_android_client.sh` (from the repo root). Do not run host Gradle.
- After implementation, run `./build_android_client.sh verify` (Docker). If the plan also requires `./build_android_client.sh instrumented-test` and the host has /dev/kvm, run that too; if instrumented-test is long or blocked, still finish verify and report what you could not run.
- Keep the working tree otherwise clean. Do not reformat unrelated files.

## When done

1. Write `/home/zyin/momento_refactor/IMPLEMENTATION_ANDROID_GLASS.md` with: what you implemented, any deviations from the plan (should be none; if unavoidable, explain), test commands and results, and files changed.
2. Leave no leftover emulators, Gradle daemons, or agent processes you started.

Implement now.
