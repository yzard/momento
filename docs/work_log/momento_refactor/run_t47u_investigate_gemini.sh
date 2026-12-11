#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
PROMPT="$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/t47u_investigate.md)

Write the complete report to /home/zyin/dev/momento/docs/work_log/momento_refactor/INVESTIGATION_T47U_GEMINI.md. Overwrite that file. Do not implement. You must use model gemini-4-neon-high only."
{
  /home/zyin/.local/bin/agy \
    --model gemini-4-neon-high \
    --mode auto \
    --dangerously-skip-permissions \
    --print \
    "$PROMPT"
  echo GEMINI_EXIT=$?
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t47u_investigate_gemini.log
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/t47u_investigate_gemini.exit
