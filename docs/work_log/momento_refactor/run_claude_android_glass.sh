#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
exec /home/zyin/.local/bin/claude \
  -p \
  --dangerously-skip-permissions \
  --permission-mode bypassPermissions \
  "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/claude_android_glass.md)"
