#!/bin/bash
set -uo pipefail
cd /home/zyin/dev/momento
{
  echo "=== $(date -Is) Codex gpt-6.2-astra AL-16 backend CPU fix ==="
  /usr/sbin/codex exec \
    --model gpt-6.2-astra \
    --dangerously-bypass-approvals-and-sandbox \
    --skip-git-repo-check \
    --cd /home/zyin/dev/momento \
    "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/al16_cpu_fix_implement.md)"
  echo CODEX_EXIT=$?
} > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_cpu_fix_codex.log 2>&1
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_cpu_fix_codex.exit
