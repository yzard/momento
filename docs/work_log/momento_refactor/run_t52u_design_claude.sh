#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T52U_PROMPT
T52U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t52u_design_addendum.md)"
{
  echo "=== $(date -Is) Claude t52u addendum + investigation (after t51u design) ==="
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T52U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_design_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_design_claude.exit
