#!/bin/bash
set -euo pipefail
ROOT=/home/zyin/dev/momento
mkdir -p "$ROOT/build/tmp"
export TMPDIR="$ROOT/build/tmp" TEMP="$ROOT/build/tmp" TMP="$ROOT/build/tmp"
cd "$ROOT/src/frontend"
echo "=== $(date -Is) lint ==="
pnpm lint
echo "=== $(date -Is) tsc ==="
pnpm exec tsc -b --pretty false
echo "=== $(date -Is) test ==="
pnpm test
echo "=== $(date -Is) build ==="
pnpm build
echo "=== $(date -Is) android verify ==="
cd "$ROOT"
./build_android_client.sh verify
echo VERIFY_OK
