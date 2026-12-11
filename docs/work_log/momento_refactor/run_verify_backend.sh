#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
mkdir -p build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp TEMP=/home/zyin/dev/momento/build/tmp TMP=/home/zyin/dev/momento/build/tmp
cd src/backend
cargo fmt --check
cargo clippy --release --all-targets
cargo test --release --all-targets
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_backend_glass.exit
