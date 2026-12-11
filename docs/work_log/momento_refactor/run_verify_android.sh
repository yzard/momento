#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
mkdir -p build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp TEMP=/home/zyin/dev/momento/build/tmp TMP=/home/zyin/dev/momento/build/tmp
./build_android_client.sh verify
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_android_glass.exit
