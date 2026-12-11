#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T62U_PROMPT
T62U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t62u_design.md)"
{
  echo "=== $(date -Is) Claude design t62u viewer no-blur, loader until full image ==="
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T62U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t62u_design_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t62u_design_claude.exit
