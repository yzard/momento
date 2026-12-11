#!/bin/bash
set -euo pipefail
ROOT=/home/zyin/dev/momento
mkdir -p "$ROOT/build/tmp"
export TMPDIR="$ROOT/build/tmp" TEMP="$ROOT/build/tmp" TMP="$ROOT/build/tmp"
cd "$ROOT/src/backend"
echo "=== $(date -Is) backend fmt ==="
cargo fmt --check
echo "=== $(date -Is) backend clippy ==="
cargo clippy --release --all-targets
echo "=== $(date -Is) backend test ==="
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
