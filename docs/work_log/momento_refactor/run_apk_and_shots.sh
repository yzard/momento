#!/bin/bash
set -euo pipefail
ROOT=/home/zyin/dev/momento
SHOTS=/home/zyin/dev/momento/docs/work_log/momento_refactor/android_shots
KEYSTORE=/home/zyin/signs/momento-client-signing
LOG=/home/zyin/dev/momento/docs/work_log/momento_refactor/logs/apk_and_shots.log
IMAGE=momento-android-toolchain:android-emulator-3a4b8ffd2f0f29935127e54792eaffd23164a8f77c76de8ade0ffdee913b4c3d
cleanup() { echo $? > /home/zyin/dev/momento/docs/work_log/momento_refactor/logs/apk_and_shots.exit; }
trap cleanup EXIT
cd "$ROOT"

echo "=== $(date -Is) assemble-debug ==="
./build_android_client.sh assemble-debug

DEBUG_APK=/home/zyin/dev/momento/dist/android/debug/momento-android-1.0.14-debug.apk
[[ -s "$DEBUG_APK" ]] || { echo "missing debug apk"; exit 1; }

echo "=== $(date -Is) emulator screenshots ==="
mkdir -p "$SHOTS"
BUILD_SHOTS=$(mktemp -d /tmp/momento-android-shots-XXXX)
# reuse a writable build dir
docker run --rm \
  --user "$(id -u):$(id -g)" \
  --device /dev/kvm \
  --group-add "$(stat -c '%g' /dev/kvm)" \
  --volume "$ROOT:/workspace:ro" \
  --volume "$BUILD_SHOTS:/build" \
  --volume "$SHOTS:/shots" \
  --volume "$DEBUG_APK:/apk/app-debug.apk:ro" \
  --volume /home/zyin/dev/momento/docs/work_log/momento_refactor/capture_android_shots.sh:/capture.sh:ro \
  --entrypoint bash \
  "$IMAGE" /capture.sh

echo "=== $(date -Is) signed release ==="
# Keep exactly one release APK in dist/android for later docker API embed.
# Move previous 1.0.13 artifacts aside first.
mkdir -p /home/zyin/dev/momento/docs/work_log/momento_refactor/dist-android-1.0.13
if compgen -G "$ROOT/dist/android/momento-client-android-1.0.13.*" > /dev/null; then
  mv "$ROOT/dist/android/momento-client-android-1.0.13.apk" /home/zyin/dev/momento/docs/work_log/momento_refactor/dist-android-1.0.13/ || true
  mv "$ROOT/dist/android/momento-client-android-1.0.13.aab" /home/zyin/dev/momento/docs/work_log/momento_refactor/dist-android-1.0.13/ || true
fi
./build_android_client.sh release --keystore-dir "$KEYSTORE"
ls -l "$ROOT/dist/android/"
echo APK_AND_SHOTS_OK
rm -rf "$BUILD_SHOTS"
