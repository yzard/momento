#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T51U_PROMPT
T51U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t51u_period_locate_design.md)"
{
  echo "=== $(date -Is) Claude design t51u period selector + locate-me ==="
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T51U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t51u_design_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t51u_design_claude.exit
