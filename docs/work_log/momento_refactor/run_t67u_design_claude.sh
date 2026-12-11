#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T67U_PROMPT
T67U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t67u_design.md)"
{
  echo "=== $(date -Is) Claude design t67u unified preview JPEG + backfill ==="
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T67U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t67u_design_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t67u_design_claude.exit
