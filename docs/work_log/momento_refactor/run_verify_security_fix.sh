#!/bin/bash
set -euo pipefail
ROOT=/home/zyin/dev/momento
mkdir -p "$ROOT/build/tmp"
export TMPDIR="$ROOT/build/tmp" TEMP="$ROOT/build/tmp" TMP="$ROOT/build/tmp"
cleanup() { echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_security_fix.exit; }
trap cleanup EXIT
{
  echo "=== $(date -Is) backend fmt/clippy/test ==="
  cd "$ROOT/src/backend"
  cargo fmt --check
  cargo clippy --release --all-targets
  cargo test --release --all-targets

  echo "=== $(date -Is) common fmt/clippy/test ==="
  cd "$ROOT/src/common"
  cargo fmt --check
  cargo clippy --release --all-targets
  cargo test --release --all-targets

  echo "=== $(date -Is) backend_llm fmt/clippy/test ==="
  cd "$ROOT/src/backend_llm"
  cargo fmt --check
  cargo clippy --release --all-targets
  cargo test --release --all-targets

  echo VERIFY_OK
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_security_fix.log
