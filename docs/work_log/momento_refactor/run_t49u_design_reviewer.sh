#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T49U_PROMPT
T49U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t49u_t50u_design_addendum.md)"
{
  bash -ic '~/.local/bin/reviewer -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T49U_PROMPT"'
  echo reviewer_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t49u_design_reviewer.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t49u_design_reviewer.exit
