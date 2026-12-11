#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T47U_PROMPT
T47U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t47u_investigate.md)

Write the complete report to /home/zyin/dev/momento/docs/work_log/momento_refactor/INVESTIGATION_T47U_CLAUDE.md. Overwrite that file. Do not implement."
{
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T47U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t47u_investigate_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t47u_investigate_claude.exit
