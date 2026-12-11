#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
codex exec \
  --model gpt-6.2-astra \
  --dangerously-bypass-approvals-and-sandbox \
  --skip-git-repo-check \
  --cd /home/zyin/dev/momento \
  "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/progressive_loading_implement.md)"
echo CODEX_EXIT=$?
