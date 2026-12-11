#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t52u_investigate.md)

Write the complete report to /home/zyin/dev/momento/docs/work_log/momento_refactor/INVESTIGATION_T52U_GEMINI.md. Overwrite that file. Do not implement. You must use model gemini-4-neon-high only."
{
  echo "=== $(date -Is) Gemini gemini-4-neon-high investigate t52u filmstrip flicker ==="
  /home/zyin/.local/bin/agy \
    --model gemini-4-neon-high \
    --mode auto \
    --dangerously-skip-permissions \
    --print \
    "$PROMPT"
  echo GEMINI_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_investigate_gemini.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t52u_investigate_gemini.exit
