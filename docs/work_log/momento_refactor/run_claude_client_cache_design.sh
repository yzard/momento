#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
bash -ic '~/.local/bin/claude -p --dangerously-skip-permissions --permission-mode bypassPermissions "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/client_media_cache_design.md)"'
echo CLAUDE_EXIT=$?
