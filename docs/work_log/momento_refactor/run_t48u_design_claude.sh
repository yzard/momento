#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T48U_PROMPT
T48U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t48u_viewer_chrome_design.md)"
{
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T48U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t48u_design_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t48u_design_claude.exit
