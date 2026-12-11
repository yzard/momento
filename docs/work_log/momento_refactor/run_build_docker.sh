#!/bin/bash
set -euo pipefail
cd /home/zyin/dev/momento
mkdir -p build/tmp
export TMPDIR=/home/zyin/dev/momento/build/tmp
export TEMP=/home/zyin/dev/momento/build/tmp
export TMP=/home/zyin/dev/momento/build/tmp
export TAG=20261130-5ad39f5
./build_docker.sh /home/zyin/signs/momento-client-signing
echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/build_docker.exit
