#!/bin/bash
set -euo pipefail
LOG=/home/zyin/dev/momento/docs/work_log/momento_refactor/logs/codex_gradient_header.log
PROMPT=/home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/gradient_header.md
cd /home/zyin/dev/momento
# Model id from ~/.codex/models_cache.json: gpt-6.2-astra (current Astra).
# If Codex rejects this id, the script must fail; do not retry with another model.
codex exec \
  --model gpt-6.2-astra \
  --dangerously-bypass-approvals-and-sandbox \
  --skip-git-repo-check \
  --cd /home/zyin/dev/momento \
  "$(cat "$PROMPT")"
echo CODEX_EXIT=$?
