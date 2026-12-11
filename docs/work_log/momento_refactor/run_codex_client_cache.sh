#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
# Fail clearly if the model id is rejected; do not substitute.
codex exec \
  --model gpt-6.2-astra \
  --dangerously-bypass-approvals-and-sandbox \
  --skip-git-repo-check \
  --cd /home/zyin/dev/momento \
  "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/client_media_cache_implement.md)"
echo CODEX_EXIT=$?
