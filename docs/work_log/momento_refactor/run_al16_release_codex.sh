#!/bin/bash
set -uo pipefail
cd /home/zyin/dev/momento
mkdir -p /home/zyin/dev/momento/build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp TEMP=/home/zyin/dev/momento/build/tmp TMP=/home/zyin/dev/momento/build/tmp
{
  echo "=== $(date -Is) Codex gpt-6.2-astra AL-16 release + deploy ==="
  bash -ic '/usr/sbin/codex exec --model gpt-6.2-astra --dangerously-bypass-approvals-and-sandbox --skip-git-repo-check --cd /home/zyin/dev/momento "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/al16_release_deploy_cont.md)"'
  echo CODEX_EXIT=$?
} > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_release_codex2.log 2>&1
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_release_codex2.exit
