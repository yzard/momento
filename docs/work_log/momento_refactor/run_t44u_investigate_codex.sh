#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
OUT=/home/zyin/dev/momento/docs/work_log/momento_refactor/INVESTIGATION_T44U_CODEX.md
PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t44u_investigate.md)

Write the complete report to ${OUT}. Overwrite that file. Do not implement. Do not start a second Codex process."
{
  /usr/sbin/codex exec \
    --model gpt-6.2-astra \
    --dangerously-bypass-approvals-and-sandbox \
    --skip-git-repo-check \
    --cd /home/zyin/dev/momento \
    "$PROMPT"
  echo CODEX_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t44u_investigate_codex.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t44u_investigate_codex.exit
