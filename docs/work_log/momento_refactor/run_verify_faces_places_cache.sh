#!/bin/bash
set -euo pipefail
ROOT=/home/zyin/dev/momento
mkdir -p "$ROOT/build/tmp"
export TMPDIR="$ROOT/build/tmp" TEMP="$ROOT/build/tmp" TMP="$ROOT/build/tmp"
cleanup() { echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_faces_places_cache.exit; }
trap cleanup EXIT
{
  echo "=== $(date -Is) backend fmt/clippy/test ==="
  cd "$ROOT/src/backend"
  cargo fmt --check
  cargo clippy --release --all-targets
  cargo test --release --all-targets

  echo "=== $(date -Is) web lint/tsc/test/build ==="
  cd "$ROOT/src/frontend"
  pnpm lint
  pnpm exec tsc -b --pretty false
  pnpm test
  pnpm build

  echo "=== $(date -Is) android verify ==="
  cd "$ROOT"
  ./build_android_client.sh verify

  echo VERIFY_OK
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_faces_places_cache.log
