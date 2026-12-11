#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
{
  echo "=== $(date -Is) Codex gpt-6.2-astra t54u/t55u follow-up after mid-run clarifications ==="
  /usr/sbin/codex exec \
    --model gpt-6.2-astra \
    --dangerously-bypass-approvals-and-sandbox \
    --skip-git-repo-check \
    --cd /home/zyin/dev/momento \
    "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t54u_t55u_followup.md)"
  echo CODEX_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t54u_t55u_followup.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t54u_t55u_followup.exit
