#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export T63U_PROMPT
T63U_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t63u_investigate.md)"
{
  echo "=== $(date -Is) Claude investigate t63u viewer converted full-res rendition ==="
  bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$T63U_PROMPT"'
  echo CLAUDE_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t63u_investigate_claude.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t63u_investigate_claude.exit
