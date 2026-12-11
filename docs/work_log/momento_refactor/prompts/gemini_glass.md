You are implementing the Momento Apple glass redesign.

Repository: /home/zyin/dev/momento
Branch: main at 989e8c7 (first-pass review fixes are already committed; do not revert them).
Design (follow this document exactly): /home/zyin/dev/momento/docs/apple_glass_design.md
Agent guide: /home/zyin/dev/momento/AGENTS.md
Development commands: /home/zyin/dev/momento/docs/development.md
Branding constraints: /home/zyin/dev/momento/docs/branding.md, including the two deliberate deviations in design §6.0.

Write a running log to /home/zyin/momento_refactor/GLASS_PROGRESS.md after each phase. When finished, write /home/zyin/momento_refactor/IMPLEMENTATION_GLASS.md describing what changed, tests and commands run, screenshots if any, iOS status, and anything skipped.

## What to implement

Implement phases 1 through 8 from docs/apple_glass_design.md §9, in order:

1. Web tokens and shared primitives (C12, fold in C13). New components under src/frontend/components/ui/ as specified. Split Faces.tsx. Extend palette tests. Unit tests for the primitives. Do not assert class strings except the scrim-media contract on on-photo badges.
2. Web typography, radii, z-index / layer names.
3. Web glass chrome and accessibility fallbacks (§4 and §8).
4. Web screen restyles (§6.1). Behavior tests should keep passing; update only when a replaced component requires it. Visual change only — do not change API behavior.
5. Android tokens and glass (MomentoTokens.kt, MomentoGlass.kt, glass path on floating surfaces and docks, LocalMomentoGlassEnabled fallbacks). Builds and tests ONLY through ./build_android_client.sh verify. Also update the design-system tests named in §7.2.
6. Android screens in §6.1. Run verify again.
7. iOS alignment in §7.3. This host is Linux: do not run build_ios.sh or xcrun. Report as implemented, not built or tested.
8. Update docs/branding.md with the two §6.0 deviations, the glass/scrim rules, and reduced-transparency behavior. Do not duplicate the whole design doc.

After frontend phases, run from src/frontend: pnpm lint, pnpm test, and the TypeScript/build check used in the repo (pnpm --filter @momento/web build or the documented equivalent). Format changed files.

## Android instrumented-test

§7.2 asks for an instrumented performance gate. If `./build_android_client.sh instrumented-test` can start (KVM available) and finish in a reasonable time, run it and report the result, including whether the timeline header had to fall back to solid. If the emulator cannot start or the run is clearly blocked, record that and continue; do not loop on it. Never run host Gradle.

## Do not do

- Do not implement §10 out of scope items (backend/API/schema/Docker/deploy, new features, C15, new artwork, squircles, Room migration).
- Do not add Radix, shadcn, Headless UI, Framer Motion, class-variance-authority, Haze, RenderScript, or webfonts.
- Do not embed SF Pro.
- Do not commit, push, or deploy, and do not edit NAS compose, Caddy, or production data.
- Do not print secrets.
- Do not leave the tree uncompiling. The app must remain shippable after each phase.
- Do not rewrite unrelated files.

## Engineering rules

- Follow AGENTS.md: tests under tests/ mirroring src/; Android only via ./build_android_client.sh; before host tooling create build/tmp and set TMPDIR, TEMP, TMP to its absolute path. Do not delete build/tmp while other work might use it.
- Prefer the smallest change that matches the design.
- If a cited line number is stale, trust the described behavior.

When done, leave changes uncommitted (including the already-untracked docs/apple_glass_design.md), write the two markdown logs, print a short phase-by-phase summary, and exit.
