#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
# Login-shell env is applied by the outer bash -ic.
exec /home/zyin/.local/bin/reviewer \
  -p \
  --dangerously-skip-permissions \
  --permission-mode bypassPermissions \
  "$(cat /home/zyin/dev/momento/docs/work_log/momento_refactor/prompts/reviewer_review.md)"
