#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
bash -ic '~/.local/bin/reviewer -p --dangerously-skip-permissions --permission-mode bypassPermissions "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/client_media_cache_design.md)"'
echo reviewer_EXIT=$?
