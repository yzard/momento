#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/gemini_android_glass.md)"
exec /home/zyin/.local/bin/agy \
  --model gemini-4-neon-high \
  --mode auto \
  --dangerously-skip-permissions \
  --print \
  "$PROMPT"
