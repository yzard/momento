#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
export AL16_PROMPT
AL16_PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/al16_cpu_investigate.md)"
{
  echo "=== $(date -Is) reviewer AL-16 momento-api CPU investigation ==="
  bash -ic '~/.local/bin/reviewer -p --dangerously-skip-permissions --permission-mode bypassPermissions "$AL16_PROMPT"'
  echo reviewer_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_cpu_reviewer.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_cpu_reviewer.exit
