#!/bin/bash
set -euo pipefail
IMAGE="momento-android-toolchain:android-emulator-3a4b8ffd2f0f29935127e54792eaffd23164a8f77c76de8ade0ffdee913b4c3d"
BUILD_TMP="/tmp/momento-android-shots-progressive"
docker run --rm \
  --user "$(id -u):$(id -g)" \
  --device /dev/kvm \
  --group-add "$(stat -c '%g' /dev/kvm)" \
  --volume "/home/zyin/dev/momento:/workspace:ro" \
  --volume "$BUILD_TMP:/build" \
  --volume "/home/zyin/dev/momento/docs/work_log/momento_refactor/progressive_shots/android:/shots" \
  --volume "/home/zyin/dev/momento/dist/android/momento-client-android-1.0.16.apk:/apk/app-debug.apk:ro" \
  --volume /home/zyin/dev/momento/docs/work_log/momento_refactor/capture_android_shots.sh:/capture.sh:ro \
  --entrypoint bash \
  "$IMAGE" /capture.sh
ls -l /home/zyin/dev/momento/docs/work_log/momento_refactor/progressive_shots/android
echo ANDROID_SHOTS_OK
rm -rf "$BUILD_TMP"
