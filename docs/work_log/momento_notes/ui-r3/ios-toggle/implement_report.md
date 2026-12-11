# iOS navigation rail implementation

Commit `afd6fcbc58836cf6e8c95c68876c00bc0b940def` on `main` applies the supplied design.

| File | Change |
| --- | --- |
| `src/ios/App/MainShell.swift` | The permanent rail changes its saved state inside a SwiftUI transaction that disables animations. The rail width and its content switch together. |
| `src/ios/App/NavigationDrawer.swift` | The button uses the collapsed state as its identity. SwiftUI recreates the button on each toggle so a pointer preview from the previous state can be discarded. |
| `tests/ios/UI/App/PhysicalBrowsingTests.swift` | The footer test requires a button width of at most 80 points when collapsed and more than 80 points when expanded. |

The existing Python fixture test passed (1 test). `git diff --check` passed. The commit contains only the three files above.

The fixture tests the fixture server. The iOS app and UI tests did not run, as requested. First-frame rendering under a stationary pointer, Reduce Motion, VoiceOver focus, and persistence after relaunch still need verification on Apple hardware or the simulator.

## Skill files opened

- `/home/zyin/.codex/skills/write-swift/SKILL.md`
- `/home/zyin/.codex/skills/apple-design/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/code-formatting/SKILL.md`
- `/home/zyin/.codex/skills/docker-build/SKILL.md`
