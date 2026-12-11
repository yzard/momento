#!/bin/bash
set -uo pipefail
cd /home/zyin/dev/momento
{
  echo "=== $(date -Is) Codex gpt-6.2-astra AL-16 post_drain ==="
  bash -ic '/usr/sbin/codex exec --model gpt-6.2-astra --dangerously-bypass-approvals-and-sandbox --skip-git-repo-check --cd /home/zyin/dev/momento "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/al16_post_drain.md)"'
  echo CODEX_EXIT=$?
} > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_post_drain_codex.log 2>&1
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/al16_post_drain_codex.exit
