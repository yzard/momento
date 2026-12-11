#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T52U_PROMPT
T52U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t52u_design_addendum.md)"
{
  echo "=== $(date -Is) reviewer t52u addendum + investigation (after t51u design) ==="
  bash -ic '~/.local/bin/reviewer -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T52U_PROMPT"'
  echo reviewer_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_design_reviewer.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_design_reviewer.exit
