#!/bin/bash
set -uo pipefail
cd /home/zyin/dev/momento
mkdir -p /home/zyin/dev/momento/build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp TEMP=/home/zyin/dev/momento/build/tmp TMP=/home/zyin/dev/momento/build/tmp
{
  echo "=== $(date -Is) Codex gpt-6.2-astra t58u implement + release ==="
  bash -ic '/usr/sbin/codex exec --model gpt-6.2-astra --dangerously-bypass-approvals-and-sandbox --skip-git-repo-check --cd /home/zyin/dev/momento "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t58u_implement_and_release.md)"'
  echo CODEX_EXIT=$?
} > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t58u_implement_codex.log 2>&1
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t58u_implement_codex.exit
