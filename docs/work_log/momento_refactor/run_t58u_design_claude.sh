#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T58U_PROMPT
T58U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t58u_design.md)"
{
  echo "=== $(date -Is) Claude design t58u date header + icon pinwheel ==="
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T58U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t58u_design_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t58u_design_claude.exit
