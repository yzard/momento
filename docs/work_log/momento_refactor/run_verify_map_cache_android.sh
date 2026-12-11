#!/bin/bash
set -euo pipefail
ROOT=/home/zyin/dev/momento
mkdir -p "$ROOT/build/tmp"
export TMPDIR="$ROOT/build/tmp" TEMP="$ROOT/build/tmp" TMP="$ROOT/build/tmp"
cleanup() { echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_map_cache_android.exit; }
trap cleanup EXIT
{
  echo "=== $(date -Is) android verify (after MediaCacheTest + downloadAndroidApk fix) ==="
  cd "$ROOT"
  ./build_android_client.sh verify
  echo VERIFY_OK
} 2>&1 | tee /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/verify_map_cache_android.log
