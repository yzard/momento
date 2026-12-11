#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t52u_investigate.md)

Write the complete report to /home/zyin/dev/momento/docs/work_log/momento_refactor/INVESTIGATION_T52U_CODEX.md. Overwrite that file. Do not implement. Do not start a second Codex process."
{
  echo "=== $(date -Is) Codex gpt-6.2-astra investigate t52u filmstrip flicker ==="
  /usr/sbin/codex exec \
    --model gpt-6.2-astra \
    --dangerously-bypass-approvals-and-sandbox \
    --skip-git-repo-check \
    --cd /home/zyin/dev/momento \
    "$PROMPT"
  echo CODEX_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_investigate_codex.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_investigate_codex.exit
