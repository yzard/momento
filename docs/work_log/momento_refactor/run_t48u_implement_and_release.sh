#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
mkdir -p /home/zyin/dev/momento/build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp
export TEMP=/home/zyin/dev/momento/build/tmp
export TMP=/home/zyin/dev/momento/build/tmp
{
  echo "=== $(date -Is) Codex gpt-6.2-astra implement + release t48u/t49u/t50u ==="
  /usr/sbin/codex exec \
    --model gpt-6.2-astra \
    --dangerously-bypass-approvals-and-sandbox \
    --skip-git-repo-check \
    --cd /home/zyin/dev/momento \
    "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t48u_implement_and_release.md)"
  echo CODEX_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t48u_implement_and_release.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t48u_implement_and_release.exit
