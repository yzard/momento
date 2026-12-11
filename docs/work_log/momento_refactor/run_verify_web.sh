#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
mkdir -p build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp TEMP=/home/zyin/dev/momento/build/tmp TMP=/home/zyin/dev/momento/build/tmp
cd src/frontend
pnpm lint
pnpm test
pnpm build
